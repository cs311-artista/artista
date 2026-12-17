// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.R
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.PendingUsernameRename
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.user.UsernameCache
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import java.text.Normalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Maximum number of characters of a username, counted after trimming. */
const val MAX_USERNAME_LENGTH = 20

/**
 * Cleans up a username before it is validated or saved.
 *
 * @param name the username as typed by the user.
 * @return the trimmed username in Unicode NFC form.
 * @author Timz3rr
 */
fun normalizeUsername(name: String): String =
    // NFC turns "e" + combining acute accent into a single "é", so accents typed or pasted in
    // decomposed form count as letters and as one character for the length limit.
    Normalizer.normalize(name.trim(), Normalizer.Form.NFC)

/**
 * Checks whether a username entered by the user can be saved.
 *
 * The name is checked once normalized by [normalizeUsername], the form in which it is saved. It
 * must be non-empty, at most [MAX_USERNAME_LENGTH] characters long, and contain only letters
 * (accents included), digits and spaces.
 *
 * @param name the username as typed by the user.
 * @return true if the username can be saved, false otherwise.
 * @author Timz3rr
 */
fun isValidUsername(name: String): Boolean =
    normalizeUsername(name).isNotEmpty() && findUsernameIssue(name) == null

/**
 * Counts the characters of a username as the edit dialog counter shows them.
 *
 * Leading spaces are ignored, since they are always removed on save. Trailing spaces are counted,
 * because while the user types, a space at the end may still be followed by a letter, and the
 * counter should move on each keystroke. An accent typed in decomposed form counts as one
 * character, as in [isValidUsername].
 *
 * @param name the username as typed by the user.
 * @return the number of characters to display in the counter.
 * @author krfpn
 */
fun countUsernameCharacters(name: String): Int =
    Normalizer.normalize(name.trimStart(), Normalizer.Form.NFC).length

/** A rule broken by a username that is not empty, so that the UI can tell the user which one. */
enum class UsernameIssue {
  /** The name is longer than [MAX_USERNAME_LENGTH] characters. */
  TOO_LONG,

  /** The name holds a character other than a letter, a digit or a space. */
  INVALID_CHARACTERS,
}

/**
 * Finds the rule a username breaks, once normalized by [normalizeUsername].
 *
 * An empty name is not reported: the user has simply not typed anything yet, so there is nothing to
 * warn them about, even though [isValidUsername] rejects it. When both rules are broken, the
 * invalid characters are reported, since removing them may also fix the length.
 *
 * @param name the username as typed by the user.
 * @return the broken rule, or null when the name breaks none.
 * @author krfpn
 */
fun findUsernameIssue(name: String): UsernameIssue? {
  val normalized = normalizeUsername(name)
  return when {
    // A plain space is checked instead of isWhitespace() so that tabs and line breaks are rejected.
    !normalized.all { it.isLetterOrDigit() || it == ' ' } -> UsernameIssue.INVALID_CHARACTERS
    normalized.length > MAX_USERNAME_LENGTH -> UsernameIssue.TOO_LONG
    else -> null
  }
}

/**
 * UI state of the user profile screen.
 *
 * @property username the display name of the user, or null when the user has not chosen one.
 * @property photoUrl link of the profile picture of the user, or null when they have none, so that
 *   the screen shows its placeholder whatever the reason the picture is missing (absent from the
 *   profile, still loading, or failed to download).
 * @property photoSource what set [photoUrl], or null when there is no picture, so the sheet marks
 *   as current only a choice the user actually holds.
 * @property providerPhotoUrl link of the picture the identity provider reports, or null when it has
 *   none, so the sheet can offer it.
 * @property errorMessageResId string resource of the message shown when loading or saving the
 *   profile fails, or null when there is nothing to show.
 * @property friendCode code other users enter to add this user as a friend, which is their user id,
 *   or null when nobody is signed in.
 * @author Timz3rr
 */
data class UserProfileUiState(
    val username: String? = null,
    val photoUrl: String? = null,
    val photoSource: PhotoSource? = null,
    val providerPhotoUrl: String? = null,
    @param:StringRes val errorMessageResId: Int? = null,
    val friendCode: String? = null,
)

/**
 * Holds the state displayed by the user profile screen, and keeps the username of the signed-in
 * user in sync with the user repository, which stays the source of truth, and with a local copy
 * that lets the name be displayed offline.
 *
 * @param authRepository source of the signed-in user, whose profile is loaded and saved
 * @param userRepository storage of the user profiles
 * @param usernameCache local copy of the username, so that it can be displayed offline
 * @author Timz3rr
 */
class UserProfileViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val usernameCache: UsernameCache,
) : ViewModel() {

  private val _uiState = MutableStateFlow(UserProfileUiState())

  /**
   * The current state of the user profile screen.
   *
   * @author Timz3rr
   */
  val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

  /** Identifier of the signed-in user, or null when nobody is signed in. */
  private var signedInUid: UserId? = null

  // A slow load for a user who has since signed out could finish last and display their name for
  // the next user, and a save replaced by a newer rename or a sign-out must not report or cache
  // anything, so only the latest load or save of the current user is kept running.
  private var profileJob: Job? = null

  // A picture write of its own, so that saving the provider picture does not cancel a rename that
  // is still running, and so the sheet can tell a write in flight from an idle screen.
  private var pictureJob: Job? = null

  // A picture read of its own, so that a write can stop it and so that two refreshes cannot both
  // land, the older one last.
  private var refreshJob: Job? = null

  // A rename replaced while still running was never saved, so a failed rename goes back to this
  // name and not to the one displayed just before it.
  private var lastSavedUsername: String? = null

  /** Whether a rename is pending or being checked with the server. */
  private var renamePending = false

  init {
    // A plain launch is enough: collecting the auth state only listens to sign-ins and sign-outs
    // and does not fail. The profile load, which can fail, is protected by launchCatching in
    // onAuthStateChanged.
    viewModelScope.launch { authRepository.authState.collect(::onAuthStateChanged) }
  }

  /**
   * Loads the profile of the user who just signed in, or clears the one of the user who left.
   *
   * @param authUser the signed-in user, or null when nobody is signed in
   */
  private fun onAuthStateChanged(authUser: AuthUser?) {
    // A repeated notice of the user already displayed changes nothing, and acting on it would stop
    // the load, the save or the picture write still running for them. Production drops an unchanged
    // user before emitting, and this keeps the invariant on the ViewModel's own side.
    if (authUser != null && authUser.uid == signedInUid) return
    // Stops the load or save of the previous user: if Alice signs out and Bob signs in while her
    // slow load is still running, its late result would otherwise replace Bob's name with Alice's.
    profileJob?.cancel()
    // Stops the picture write as well, for the same reason: its failure handler would otherwise put
    // the picture of the user who left back on the screen of the next one.
    pictureJob?.cancel()
    lastSavedUsername = null
    renamePending = false
    if (authUser == null) {
      // Nobody signed in from the start (e.g. before Google sign-in is wired): a username already
      // displayed belongs to no one who left, so it is kept.
      signedInUid?.let(::forgetUser)
      signedInUid = null
      return
    }
    signedInUid = authUser.uid
    // Clears the previous user's name and picture, so neither is displayed while the new profile
    // loads: on a shared phone, their face must not stay on the next user's screen. The friend code
    // is known at once: it is the user id, so it needs no load and can be shared even offline.
    _uiState.update {
      it.copy(
          username = null,
          photoUrl = null,
          photoSource = null,
          // From the session, so the sheet can offer it even when the profile cannot be read.
          providerPhotoUrl = authUser.photoUrl?.takeIf { url -> url.isNotBlank() },
          friendCode = authUser.uid,
      )
    }
    launchProfileJob(
        onError = { error ->
          // Being offline is expected when a cached name is displayed: the user has what they need
          // on screen, so a toast at every start without connection would only be noise.
          val offlineWithName = error is AppException.Network && _uiState.value.username != null
          if (!offlineWithName) {
            _uiState.update { it.copy(errorMessageResId = error.toMessageRes()) }
          }
        },
    ) {
      loadProfile(authUser.uid)
    }
  }

  /**
   * Removes what is kept about a user who signed out.
   *
   * @param uid identifier of the user who left
   */
  private fun forgetUser(uid: UserId) {
    _uiState.update {
      it.copy(
          username = null,
          photoUrl = null,
          photoSource = null,
          providerPhotoUrl = null,
          friendCode = null,
      )
    }
    // Cleared so that no name stays on a shared phone and a rename cancelled by the sign-out cannot
    // leave a stale value. Not part of profileJob, which the next sign-in would cancel.
    viewModelScope.launch { usernameCache.clearUsername(uid) }
  }

  /**
   * Restores a pending rename or displays the cached name before loading the stored profile.
   *
   * @param uid identifier of the user
   */
  private suspend fun loadProfile(uid: UserId) {
    val pendingRename = usernameCache.getPendingRename(uid)
    if (pendingRename != null) {
      renamePending = true
      lastSavedUsername = pendingRename.previousUsername
      _uiState.update { it.copy(username = pendingRename.requestedUsername) }
      var profileReadError: AppException? = null
      // The rest of the profile (the picture) must load too, but offline this read can fail, and
      // that must not stop the verdict below. Its name is Firestore's local view, which still
      // holds the queued write, so it is shown but not cached: the reconcile writes the
      // confirmed name.
      try {
        findUser(uid)?.let { setUser(it) }
      } catch (exception: AppException) {
        // Offline is expected while a queued rename waits; other read failures should be visible.
        if (exception !is AppException.Network) profileReadError = exception
      }
      reconcilePendingRename(uid, pendingRename, profileReadError)
      return
    }

    val cachedUsername = usernameCache.getUsername(uid)
    lastSavedUsername = cachedUsername
    _uiState.update { it.copy(username = cachedUsername) }
    // No profile leaves the cache alone: a rename made offline is cached before its profile reaches
    // Firestore, so a missing profile does not mean the cached name is wrong.
    val user = findUser(uid) ?: return
    setUser(user)
    val storedUsername = _uiState.value.username
    lastSavedUsername = storedUsername
    writeCache(uid, storedUsername)
  }

  /**
   * Waits for Firestore to confirm or reject a rename left pending by an earlier process.
   *
   * @param uid identifier of the user
   * @param pendingRename the rename persisted before the process stopped
   * @param profileReadError a non-offline error reading the rest of the profile, if any
   */
  private suspend fun reconcilePendingRename(
      uid: UserId,
      pendingRename: PendingUsernameRename,
      profileReadError: AppException?,
  ) {
    val savedUsername =
        try {
          userRepository.awaitUsernameSync(uid)?.takeIf { it.isNotBlank() }
        } catch (exception: AppException) {
          currentCoroutineContext().ensureActive()
          // A transient failure cannot decide the rename; retain it for the next profile load.
          if (exception is AppException.Network) return
          usernameCache.resolvePendingRename(uid, pendingRename.previousUsername)
          lastSavedUsername = pendingRename.previousUsername
          renamePending = false
          _uiState.update { state ->
            if (signedInUid != uid) {
              state
            } else {
              state.copy(
                  username = pendingRename.previousUsername,
                  errorMessageResId = R.string.error_username_sync_failed,
              )
            }
          }
          return
        }
    currentCoroutineContext().ensureActive()
    usernameCache.resolvePendingRename(uid, savedUsername)
    lastSavedUsername = savedUsername
    renamePending = false
    _uiState.update { state ->
      if (signedInUid != uid) {
        state
      } else {
        state.copy(
            username = savedUsername,
            errorMessageResId =
                if (savedUsername == pendingRename.requestedUsername) {
                  profileReadError?.toMessageRes()
                } else {
                  R.string.error_username_sync_failed
                },
        )
      }
    }
  }

  /**
   * Starts the given work as the new [profileJob].
   *
   * @param onError reports a failure of [block] that happened while the job was still running
   * @param undo reverts, before [onError] runs, what [block] already wrote
   * @param block the work to run
   */
  private fun launchProfileJob(
      onError: (AppException) -> Unit,
      undo: suspend () -> Unit = {},
      block: suspend () -> Unit,
  ) {
    profileJob =
        viewModelScope.launchCatching(tag = TAG, onError = onError) {
          try {
            block()
          } catch (exception: CancellationException) {
            throw exception
          } catch (exception: Exception) {
            // launchCatching only keeps a failure arriving after cancellation from onError. It runs
            // too late to protect undo, which would overwrite what the next user or rename cached.
            ensureActive()
            undo()
            throw exception
          }
        }
  }

  /**
   * Makes the cache hold the given name.
   *
   * @param uid identifier of the user
   * @param username the name to cache, or null to remove the entry of the user
   */
  private suspend fun writeCache(uid: UserId, username: String?) {
    if (username == null) usernameCache.clearUsername(uid)
    else usernameCache.saveUsername(uid, username)
  }

  /**
   * Displays the given user on the profile screen.
   *
   * @param user the user whose profile is displayed.
   * @author Timz3rr
   */
  fun setUser(user: User) {
    // copy() keeps the other state fields instead of resetting them to their defaults.
    _uiState.update { state ->
      // A write in flight owns the picture: the profile this user comes from may have been read
      // before the write landed, and its picture is the one the write is replacing.
      val pictureIsBeingWritten = pictureJob?.isActive == true
      state.copy(
          // A blank name carries no information: no displayed name means the placeholder is shown
          // instead.
          username = user.userName?.takeIf { it.isNotBlank() },
          // A blank link names no picture, so it counts as no picture, as a blank name counts as no
          // name. A blank link would otherwise be requested over the network and fail.
          photoUrl =
              if (pictureIsBeingWritten) state.photoUrl
              else user.photoUrl?.takeIf { it.isNotBlank() },
          friendCode = user.uid,
          // No picture means no owner: nothing for the sheet to mark as the current choice.
          photoSource =
              if (pictureIsBeingWritten) state.photoSource
              else if (user.photoUrl.isNullOrBlank()) null else user.photoSource,
      )
    }
  }

  /**
   * Replaces the displayed username with the one entered by the user, and saves it for the
   * signed-in user.
   *
   * The new name is displayed and cached at once, and replaces a save still running. Only the name
   * is written, so the other fields of the profile are kept and a profile is created if the user
   * has none yet. Offline, the save does not fail: it stays pending until the connection returns.
   * The previous saved name is retained alongside a pending write. If the server refuses the write
   * during this session or after a cold start, the last name really saved is displayed and cached
   * again and an error message is exposed. When nobody is signed in, the name is only kept in
   * memory.
   *
   * @param newName the username as typed by the user; ignored if [isValidUsername] rejects it.
   * @author Timz3rr, patrickmcdan
   */
  fun updateUsername(newName: String) {
    // The dialog already disables saving an invalid name; checking again keeps the state valid
    // whatever the caller.
    if (!isValidUsername(newName)) return
    val username = normalizeUsername(newName)
    val uid = signedInUid

    // Avoid queuing a write whose accepted and rejected server values would be indistinguishable.
    if (uid != null && username == lastSavedUsername && !renamePending) {
      _uiState.update { it.copy(username = username) }
      return
    }
    // A load still running would overwrite the new name with the stored one when it finishes, and
    // a save still running is replaced by this one.
    profileJob?.cancel()
    _uiState.update { it.copy(username = username) }

    // Nobody signed in (as in the UI tests and the preview): there is no one to save the name for,
    // so it is only kept in memory.
    uid ?: return
    renamePending = true
    launchProfileJob(
        onError = { error ->
          // The name was displayed before being saved, so a failed save puts the last saved one
          // back and the screen shows the error in a toast. A successful save needs nothing more.
          _uiState.update {
            it.copy(
                username = lastSavedUsername,
                errorMessageResId = error.toMessageRes(),
            )
          }
        },
        undo = {
          usernameCache.resolvePendingRename(uid, lastSavedUsername)
          renamePending = false
        },
    ) {
      // Both the optimistic name and its rollback value must survive until Firestore syncs.
      usernameCache.savePendingRename(uid, lastSavedUsername, username)
      // Only the name is written, without reading the profile first: offline, reading a profile
      // missing from Firestore's local cache fails, while a write alone is queued until the
      // connection returns, and the preferences saved by other screens are left untouched.
      userRepository.updateUsername(uid, username)
      usernameCache.resolvePendingRename(uid, username)
      lastSavedUsername = username
      renamePending = false
    }
  }

  /**
   * Clears the error message after the screen has shown it.
   *
   * @author Timz3rr
   */
  fun clearErrorMessage() {
    _uiState.update { it.copy(errorMessageResId = null) }
  }

  /**
   * Replaces the displayed picture with the one the identity provider reports, and stores it as
   * provider-owned.
   *
   * Ignored when nobody is signed in, when the provider reports no picture, when a write is already
   * running, and when the Google picture already is the displayed one: writing again would cost a
   * round trip for nothing.
   *
   * @author timo-by
   */
  fun useProviderPicture() {
    val uid = signedInUid ?: return
    val providerUrl = _uiState.value.providerPhotoUrl ?: return
    if (pictureJob?.isActive == true) return
    val previous = _uiState.value
    if (previous.photoSource == PhotoSource.PROVIDER && previous.photoUrl == providerUrl) return
    // A read still running would put the stored picture back when it finishes, undoing the write.
    refreshJob?.cancel()
    // Displayed before it is saved, so the picture reacts at once.
    _uiState.update { it.copy(photoUrl = providerUrl, photoSource = PhotoSource.PROVIDER) }
    pictureJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              // The store still holds the previous picture, so displaying the provider one would
              // make the sheet mark as current a choice that was never saved. A session change
              // cancels this write, so the handler never runs for a user who has left.
              _uiState.update {
                it.copy(
                    photoUrl = previous.photoUrl,
                    photoSource = previous.photoSource,
                    errorMessageResId = error.toMessageRes(),
                )
              }
            },
        ) {
          userRepository.updatePhotoUrl(uid, providerUrl, PhotoSource.PROVIDER)
        }
  }

  /**
   * Re-reads the picture of the signed-in user, leaving the displayed name alone.
   *
   * The picker writes the picture on another destination, behind this ViewModel's back, so the
   * banner would otherwise keep showing the previous picture until the next session read the
   * profile. Only the picture is read, so the name does not blank out and come back on every visit.
   *
   * A failure is silent: the picture already displayed is the one the user had a moment ago, and an
   * error message for a cosmetic refresh would be noise.
   *
   * @author timo-by
   */
  fun refreshPicture() {
    val uid = signedInUid ?: return
    // The answer of an earlier refresh is older than the one asked for now, so it is stopped rather
    // than raced.
    refreshJob?.cancel()
    refreshJob =
        viewModelScope.launchCatching(tag = TAG, onError = {}) {
          val user = findUser(uid) ?: return@launchCatching
          // A read the write stopped may still return, because a backend read is not interrupted:
          // the picture it holds is the one the write is replacing, so its answer is dropped.
          currentCoroutineContext().ensureActive()
          val pictureUrl = user.photoUrl?.takeIf { it.isNotBlank() }
          val source = if (pictureUrl == null) null else user.photoSource
          // Ignored when the session moved on while the read was in flight, so the next user never
          // inherits the picture of the previous one, and while a write runs, where the answer is
          // the picture that write is about to replace.
          _uiState.update { state ->
            if (signedInUid == uid && pictureJob?.isActive != true) {
              state.copy(photoUrl = pictureUrl, photoSource = source)
            } else {
              state
            }
          }
        }
  }

  /**
   * Reads the profile of a user.
   *
   * @param uid identifier of the user
   * @return the stored profile, or null when the user has none yet, as on their first sign-in
   */
  private suspend fun findUser(uid: UserId): User? =
      try {
        userRepository.getUser(uid)
      } catch (exception: AppException.NotFound) {
        // Caught here because launchCatching would report it as a failure, while it is expected.
        null
      }

  /** Holds the log tag and the factory that creates [UserProfileViewModel]. */
  companion object {
    /** Log tag identifying messages emitted by [UserProfileViewModel]. */
    private const val TAG = "UserProfileViewModel"

    /**
     * Creates a factory for a profile ViewModel with its repository dependencies.
     *
     * @param authRepository source of the signed-in user
     * @param userRepository storage of the user profiles
     * @param usernameCache local copy of the username, so that it can be displayed offline
     * @return a factory that creates [UserProfileViewModel] instances
     * @author Timz3rr
     */
    fun provideFactory(
        authRepository: AuthRepository,
        userRepository: UserRepository,
        usernameCache: UsernameCache,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(UserProfileViewModel::class.java)) {
              return UserProfileViewModel(authRepository, userRepository, usernameCache) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
