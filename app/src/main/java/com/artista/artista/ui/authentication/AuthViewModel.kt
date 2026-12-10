// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.authentication

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.notifications.ArtworkNotificationManager
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.user.UsernameCache
import com.artista.artista.model.user.UsernameCacheInMemory
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import com.artista.artista.ui.profile.isValidUsername
import com.artista.artista.ui.profile.normalizeUsername
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the application knows about the authentication session.
 *
 * A sealed interface rather than a nullable user, because the three situations are mutually
 * exclusive and two of them must never be confused: before the repository has restored the
 * persisted session, nobody is signed out *or* signed in - the answer is simply not known yet, and
 * drawing the sign-in screen would offer to sign in a user who already is.
 *
 * @author timo-by
 */
sealed interface AuthSession {

  /** The repository has not reported a session yet, so nothing can be decided from it. */
  data object Restoring : AuthSession

  /** The repository reported that nobody is signed in. */
  data object SignedOut : AuthSession

  /**
   * A user is signed in.
   *
   * @property user the signed-in user
   */
  data class SignedIn(val user: AuthUser) : AuthSession
}

/**
 * What the application knows about the username of the signed-in user.
 *
 * The three states map onto the three compositions of the signed-in branch: a progress indicator
 * while the profile has not been read, the onboarding screen when it has no name, and the graph
 * otherwise. A profile that cannot be read resolves to [Ready], so a user is never kept out of the
 * app because the check could not run.
 *
 * @author timo-by
 */
sealed interface UsernameOnboarding {

  /** The profile has not been read yet, so nothing can be decided from it. */
  data object Unknown : UsernameOnboarding

  /** The profile was read or created, and it holds no non-blank username. */
  data object NeedsName : UsernameOnboarding

  /** The profile holds a username, or the check failed and lets the user through. */
  data object Ready : UsernameOnboarding
}

/**
 * Immutable UI state of the authentication flow.
 *
 * The failure of the last repository operation is part of the state rather than a one-shot event,
 * like on the other screens of the app: it survives a configuration change, and the screen keeps
 * showing what went wrong while the user retries.
 *
 * It carries the failures of the repository only. The outcome of the Credential Manager interaction
 * is kept by the screen instead: it comes from a platform dialog the ViewModel cannot see, and it
 * must not outlive the composition, so the two are never merged into a single field.
 *
 * [repositoryErrorMessageRes] is only ever set while [session] is [AuthSession.SignedOut]: signing
 * in is the only operation whose failure is reported, and a failed sign-in leaves the session
 * signed out, so the sign-in screen is always composed when there is a message to show.
 *
 * @property session what is known about the current session
 * @property isLoading whether an authentication operation is in progress
 * @property repositoryErrorMessageRes localized message of the last failed repository operation, or
 *   `null` when there is nothing to report
 * @property isProfileInitializationInProgress whether the profile is being checked or initialized
 * @property profileInitializationFailed whether profile initialization needs to be retried
 * @property usernameOnboarding whether the signed-in user still has to choose a username
 * @author timo-by
 */
data class AuthUiState(
    val session: AuthSession = AuthSession.Restoring,
    val isLoading: Boolean = false,
    @param:StringRes val repositoryErrorMessageRes: Int? = null,
    val isProfileInitializationInProgress: Boolean = false,
    val profileInitializationFailed: Boolean = false,
    val usernameOnboarding: UsernameOnboarding = UsernameOnboarding.Unknown,
)

/**
 * Coordinates authentication for the sign-in screen.
 *
 * Depends only on [AuthRepository], never on a concrete Firebase implementation, so the logic stays
 * unit-testable with a fake. Failures are reported as an [AppException] by [launchCatching] and
 * turned into a user-facing message by [toMessageRes], so the backend's own message - meant for
 * logs - never reaches the user.
 *
 * The Credential Manager interaction is not coordinated here: it can only be driven from the UI,
 * which reports its own outcome (see [AuthScreen]).
 *
 * @param repository the authentication repository
 * @param userRepository storage of the user profiles
 * @param notificationManager coordinates notification cache and geofence lifecycle, if configured
 * @param usernameCache local copy of the username, so a launch can open without waiting for the
 *   profile read
 * @author timo-by, hixeum
 */
class AuthViewModel(
    private val repository: AuthRepository,
    private val userRepository: UserRepository,
    private val notificationManager: ArtworkNotificationManager? = null,
    private val usernameCache: UsernameCache = UsernameCacheInMemory(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(AuthUiState())

  /**
   * The UI state observed by the sign-in screen.
   *
   * Backed by [_uiState]; the session is kept in sync with [AuthRepository.authState] so the single
   * source of truth is the repository, not the ViewModel.
   *
   * @author timo-by
   */
  val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

  /**
   * The user whose profile initialization already ran for the current session, or `null` when no
   * session has been initialized yet.
   *
   * @author timo-by
   */
  private var profileInitializedUserId: UserId? = null

  /**
   * The profile initialization running for the current session, or `null` when none is running.
   *
   * Held so that it can be cancelled: an initialization reads and writes over the network, and one
   * still running when its session ends must neither write to the profile nor report a failure on
   * behalf of the session that replaced it.
   *
   * @author timo-by
   */
  private var profileInitializationJob: Job? = null

  /**
   * The username save running for the current session, or `null` when none is running.
   *
   * Held for the same reason as [profileInitializationJob]: the write outlives the tap that started
   * it, so a save still running when the session ends must not report its failure on behalf of the
   * session that replaced it.
   */
  private var usernameSaveJob: Job? = null

  init {
    viewModelScope.launchCatching(
        tag = TAG,
        // A stream that fails means the session can no longer be tracked at all, which the user has
        // to know about, so it is reported like a failed operation.
        onError = ::reportStreamFailure,
    ) {
      repository.authState.collect { user ->
        _uiState.update { it.copy(session = sessionFor(user)) }
        // Every session goes through here, including the one restored from the on-device cache,
        // which never reaches signIn.
        onSessionChanged(user)
      }
    }
  }

  /**
   * Starts a sign-in from the given Google ID token.
   *
   * Sets [AuthUiState.isLoading] to `true` synchronously, before launching any coroutine, so the
   * loading state is observable as soon as this call returns and a re-entrant call (a double tap)
   * is ignored rather than starting a second sign-in. The call is also ignored while a user is
   * already signed in. A new attempt dismisses the message of the previous one.
   *
   * @param idToken the Google ID token returned by Credential Manager
   * @author timo-by
   */
  fun signIn(idToken: String) {
    if (_uiState.value.isLoading || (_uiState.value.session is AuthSession.SignedIn)) return
    _uiState.update { it.copy(isLoading = true, repositoryErrorMessageRes = null) }
    viewModelScope.launchCatching(tag = TAG, onError = ::report) {
      try {
        // Throwing is what lets launchCatching classify the failure: an AppException from the
        // repository is reported as is, anything else becomes AppException.Unknown, and both are
        // logged.
        val authUser = repository.signIn(idToken).getOrThrow()
        initializeProfileIfNeeded(authUser, ProfileInitializationTrigger.SIGN_IN)
      } finally {
        // Reset however the operation ends, so a failure does not leave the button spinning.
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /**
   * Starts the profile initialization of the session the repository has just reported.
   *
   * A session restored from the on-device cache never goes through [signIn], so the initialization
   * has to be reachable from the authentication state too: without it, the profile of an account
   * signed in before the picture existed would stay unsynchronized for as long as it is never
   * signed out.
   *
   * @param user the user the repository reported, or `null` when nobody is signed in
   * @author timo-by
   */
  private fun onSessionChanged(user: AuthUser?) {
    if (user == null) {
      // The session is over: the next one is a new session and gets initialized again, and an
      // initialization still running now works for a session that no longer exists.
      releaseSessionClaim()
      notificationManager?.let { manager ->
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error -> Log.e(TAG, "Could not clear nearby notifications", error) },
        ) {
          manager.clear()
        }
      }
      return
    }
    // Initialization reports its own failure through [AuthUiState.profileInitializationFailed],
    // which the signed-in graph turns into a retry action, so this launch has nothing to report.
    viewModelScope.launch {
      initializeProfileIfNeeded(user, ProfileInitializationTrigger.RESTORED_SESSION)
      val currentSession = _uiState.value.session
      if (currentSession is AuthSession.SignedIn && currentSession.user.uid == user.uid) {
        reconcileNotifications(user.uid)
      }
    }
  }

  /**
   * Forgets the initialized session, so that the next one is initialized in its turn.
   *
   * Cancelling what is still running is what keeps the initialization of a finished session from
   * touching the profile and the state of the session that follows it.
   *
   * @author timo-by
   */
  private fun releaseSessionClaim() {
    profileInitializedUserId = null
    profileInitializationJob?.cancel()
    profileInitializationJob = null
    usernameSaveJob?.cancel()
    usernameSaveJob = null
    // The verdict belongs to the session it was computed for, so the next one starts undecided.
    _uiState.update { it.copy(usernameOnboarding = UsernameOnboarding.Unknown) }
  }

  /**
   * What started a profile initialization, which decides how its outcome is delivered.
   *
   * @author timo-by
   */
  private enum class ProfileInitializationTrigger {
    /**
     * A sign-in the user asked for. [signIn] waits for the initialization, so its spinner covers
     * it, and a failure is always reported.
     */
    SIGN_IN,

    /**
     * A session reported by [AuthRepository.authState], usually one restored from the on-device
     * cache at launch. Nothing waits for the initialization, and a launch without a connection
     * stays quiet.
     */
    RESTORED_SESSION,
  }

  /**
   * Initializes the profile of [user], at most once per session.
   *
   * The session is claimed before suspending, which is what makes one initialization happen even
   * though both entry points have something to say about the same sign-in: [signIn] initializes the
   * user it has just signed in, and the authentication state reports that same sign-in to the
   * collector this ViewModel starts. A repeated notification of an unchanged user never reaches
   * this method in production - [AuthRepository.authState] drops those - so the guard is about the
   * two branches the app really runs rather than about the backend repeating itself, and it is what
   * keeps a session that reports itself again from reading the profile a second time.
   *
   * @param user the signed-in user
   * @param trigger what started this initialization, which decides how its outcome is delivered
   * @author timo-by
   */
  private suspend fun initializeProfileIfNeeded(
      user: AuthUser,
      trigger: ProfileInitializationTrigger,
  ) {
    if (profileInitializedUserId == user.uid) {
      profileInitializationJob?.join()
      return
    }
    profileInitializedUserId = user.uid
    // A new claim is a new question: whatever the previous session answered does not apply, and the
    // gate must not draw either composition until this read answers.
    _uiState.update { it.copy(usernameOnboarding = UsernameOnboarding.Unknown) }
    // The previous initialization has to be over before this one touches the state, so that its
    // last update cannot land on the session this one belongs to.
    profileInitializationJob?.cancelAndJoin()
    val job = viewModelScope.launch {
      ensureProfileExists(
          user,
          silentOnNetworkFailure = trigger == ProfileInitializationTrigger.RESTORED_SESSION,
      )
    }
    profileInitializationJob = job
    // A sign-in waits for its initialization so that its spinner covers it. A restored session
    // has no spinner to cover it with, and its failure has a retry action of its own.
    job.join()
  }

  private suspend fun reconcileNotifications(userId: UserId) {
    val manager = notificationManager ?: return
    try {
      manager.reconcile(userId)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (exception: Exception) {
      Log.e(TAG, "Could not reconcile nearby notifications", exception)
    }
  }

  /**
   * Ensures that the profile of the given [user] is stored and carries their picture.
   *
   * If no profile exists for [user], a default one is created, picture included. If a profile
   * already exists, it is kept as it is and only its picture is refreshed from the provider. Only
   * [AppException.NotFound] means that the profile is absent; other failures keep the user signed
   * in and expose a retry action.
   *
   * @param user the signed-in user, as reported by the authentication repository
   * @param silentOnNetworkFailure whether a [AppException.Network] failure is left unreported, as
   *   it is for a session restored at launch: being offline is then the normal state of the
   *   returning user, not something they did, and the profile screen already stays quiet about it
   *   for the same reason
   * @author hixeum
   */
  private suspend fun ensureProfileExists(
      user: AuthUser,
      silentOnNetworkFailure: Boolean = false,
  ) {
    _uiState.update { it.copy(isProfileInitializationInProgress = true) }
    try {
      // A name already known on this device opens the app without waiting for the read, which is a
      // network round trip whenever the profile is not in the Firestore cache.
      if (usernameCache.getUsername(user.uid)?.isNotBlank() == true) {
        _uiState.update {
          if (it.usernameOnboarding == UsernameOnboarding.Unknown) {
            it.copy(usernameOnboarding = UsernameOnboarding.Ready)
          } else {
            it
          }
        }
      }
      // Only the lookup's NotFound means the profile is absent, so only it can justify a default
      // profile. The same failure from the refresh means the document disappeared under us: a
      // failure to retry, never a profile to recreate over the data it holds.
      val storedProfile = findProfile(user.uid)
      if (storedProfile == null) {
        userRepository.createUser(
            User(uid = user.uid, preference = UserPreference(), photoUrl = user.photoUrl),
        )
        // A profile is created without a name, so the gate asks for one, and no cached name may
        // send the next launch into the app.
        usernameCache.clearUsername(user.uid)
        _uiState.update {
          it.copy(
              usernameOnboarding = UsernameOnboarding.NeedsName,
              profileInitializationFailed = false,
          )
        }
      } else {
        // A blank name carries no information, exactly as on the screens that display it.
        val storedName = storedProfile.userName?.takeIf { it.isNotBlank() }
        // Keep the local copy in step with what the server holds, so the next launch can trust it.
        if (storedName == null) usernameCache.clearUsername(user.uid)
        else usernameCache.saveUsername(user.uid, storedName)
        // The name is known before the picture is touched, so the verdict is decided now: a picture
        // write can stay queued offline, and waiting for it would keep the user on the spinner.
        _uiState.update {
          it.copy(
              usernameOnboarding =
                  if (storedName == null) UsernameOnboarding.NeedsName
                  else UsernameOnboarding.Ready,
              profileInitializationFailed = false,
          )
        }
        refreshProfilePicture(storedProfile, user.photoUrl)
      }
    } catch (exception: CancellationException) {
      // Keep lifecycle cancellation observable to the parent coroutine.
      throw exception
    } catch (exception: Exception) {
      // Authentication already succeeded; keep the user signed in and make profile recovery
      // visible, unless the launch was simply offline: a snackbar at every start without a
      // connection would only be noise, and the next session that has a connection heals the
      // picture.
      Log.e(TAG, "Failed to initialize the signed-in user's profile.", exception)
      val isSilentNetworkFailure = silentOnNetworkFailure && (exception is AppException.Network)
      _uiState.update {
        it.copy(
            // Fail open only while nothing is decided: a failure that arrives after the name was
            // read belongs to the picture, and must not let a nameless user through.
            usernameOnboarding =
                if (it.usernameOnboarding == UsernameOnboarding.Unknown) UsernameOnboarding.Ready
                else it.usernameOnboarding,
            profileInitializationFailed = !isSilentNetworkFailure,
        )
      }
    } finally {
      _uiState.update { it.copy(isProfileInitializationInProgress = false) }
    }
  }

  /**
   * Reads the stored profile of [uid].
   *
   * A user without a profile is an expected answer rather than a failure, so it is reported as
   * `null` instead of as an [AppException]: only the caller can tell "this account has no profile
   * yet" from "the profile could not be read", and only the first justifies creating one.
   *
   * @param uid identifier of the user whose profile to read
   * @return the stored profile, or `null` when the user has none yet
   * @author timo-by
   */
  private suspend fun findProfile(uid: UserId): User? =
      try {
        userRepository.getUser(uid)
      } catch (_: AppException.NotFound) {
        null
      }

  /**
   * Writes the picture the provider reports into [storedProfile], when it has a new one.
   *
   * A picture the user chose from an artwork is not the provider's to refresh: it is left alone on
   * every sign-in and every restore, which is what keeps the choice from being silently undone at
   * the next launch. A provider that reports no picture leaves the stored one alone too: a
   * transient hiccup, or a picture hidden by a privacy setting, must not wipe it. A picture that
   * already matches is not written either, so restoring a session costs no write.
   *
   * Only the picture is written, not the profile that was read: the profile screen and the
   * preferences screen read the profile and write it back whole, so replacing the document here
   * could revert one of their saves landing between this read and this write.
   *
   * @param storedProfile the profile as it is stored
   * @param providerPictureUrl the picture the provider reports, or `null` when it reports none
   * @author timo-by
   */
  private suspend fun refreshProfilePicture(storedProfile: User, providerPictureUrl: String?) {
    if (storedProfile.photoSource != PhotoSource.PROVIDER) return
    if (providerPictureUrl == null || providerPictureUrl == storedProfile.photoUrl) return
    userRepository.updatePhotoUrl(storedProfile.uid, providerPictureUrl, PhotoSource.PROVIDER)
  }

  /**
   * Retries checking or creating the profile for the currently signed-in user.
   *
   * @author hixeum
   */
  fun retryProfileInitialization() {
    val session = _uiState.value.session as? AuthSession.SignedIn ?: return
    if (_uiState.value.isProfileInitializationInProgress) return

    // Let a later failed attempt transition back to true and display a fresh snackbar.
    _uiState.update { it.copy(profileInitializationFailed = false) }
    // Tracked like the initialization it repeats, so that a sign-out cancels it and it cannot
    // report a failure on behalf of a session that has ended.
    profileInitializationJob?.cancel()
    profileInitializationJob =
        viewModelScope.launchCatching(tag = TAG, onError = ::report) {
          ensureProfileExists(session.user)
        }
  }

  /**
   * Saves the username the user chose on the onboarding screen and lets them into the app.
   *
   * The app opens at once and the write runs in the background: offline, a Firestore write stays
   * queued until the connection returns, so waiting would keep the user on the screen with the name
   * already on their device. Only the name is written, and the profile is created when the sign-in
   * creation failed. The name is cached locally at the same time, so the next launch opens without
   * waiting for the profile read. A failed write is reported through
   * [AuthUiState.profileInitializationFailed], whose retry reads the profile again and asks for the
   * name again while it is missing.
   *
   * @param newName the username as typed by the user; ignored if it is blank, too long or holds
   *   characters other than letters, digits and spaces
   * @author timo-by
   */
  fun saveUsername(newName: String) {
    // The screen disables Continue for an invalid name; checking again keeps the state valid
    // whatever the caller.
    if (!isValidUsername(newName)) return
    if (_uiState.value.usernameOnboarding != UsernameOnboarding.NeedsName) return
    val session = _uiState.value.session as? AuthSession.SignedIn ?: return
    val username = normalizeUsername(newName)
    _uiState.update { it.copy(usernameOnboarding = UsernameOnboarding.Ready) }
    // Tracked so that a sign-out cancels it: the write outlives the tap that started it, and its
    // failure must not raise the profile warning on the next user's session.
    usernameSaveJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { _ -> _uiState.update { it.copy(profileInitializationFailed = true) } },
        ) {
          // The cache is what lets the next launch open without waiting for the read, so it holds
          // the name as soon as this one is accepted, and forgets it when the write is refused.
          usernameCache.saveUsername(session.user.uid, username)
          try {
            // Only the name is written, without reading the profile first: a write alone is queued
            // offline, and a profile missing after a failed sign-in initialization is created here.
            userRepository.updateUsername(session.user.uid, username)
          } catch (exception: CancellationException) {
            // A sign-out cancels the save, but the write may still land, so the cached name stays.
            throw exception
          } catch (exception: Exception) {
            usernameCache.clearUsername(session.user.uid)
            throw exception
          }
        }
  }

  /**
   * Signs the current user out.
   *
   * Like [signIn], sets [AuthUiState.isLoading] to `true` synchronously so a re-entrant call is
   * ignored, is a no-op while nobody is signed in, and dismisses the message of the previous
   * attempt.
   *
   * @author timo-by
   */
  fun signOut() {
    if (_uiState.value.isLoading || (_uiState.value.session !is AuthSession.SignedIn)) return
    _uiState.update { it.copy(isLoading = true, repositoryErrorMessageRes = null) }
    viewModelScope.launchCatching(
        tag = TAG,
        // Deliberately not reported: a failed sign-out leaves the session signed in, so the state
        // already says the sign-out did not happen. The message would have nowhere to appear
        // either, since it is only shown on the sign-in screen - which is not composed while a
        // user is signed in.
        onError = {},
    ) {
      try {
        repository.signOut().getOrThrow()
      } finally {
        _uiState.update { it.copy(isLoading = false) }
      }
    }
  }

  /**
   * Dismisses the message of the last failed repository operation.
   *
   * The screen calls this as soon as the user starts a new attempt, before the Credential Manager
   * interaction has even resolved. Without it, the message of the previous attempt would still be
   * set when a newer interaction ends, and the screen would describe an attempt that is not the one
   * that just finished.
   *
   * @author timo-by
   */
  fun clearRepositoryError() {
    _uiState.update { it.copy(repositoryErrorMessageRes = null) }
  }

  /**
   * Returns the session the repository reported.
   *
   * @param user the user reported by [AuthRepository.authState], or `null` when nobody is signed in
   * @return the session matching [user]
   * @author timo-by
   */
  private fun sessionFor(user: AuthUser?): AuthSession =
      if (user == null) AuthSession.SignedOut else AuthSession.SignedIn(user)

  /**
   * Reports the failure of the authentication state stream.
   *
   * A stream that fails means the session can no longer be tracked at all: nothing else will ever
   * be emitted, so the session must not stay [AuthSession.Restoring] forever and a message has to
   * say why.
   *
   * @param error the failure reported by [launchCatching]
   * @author timo-by
   */
  private fun reportStreamFailure(error: AppException) {
    // Nothing will report a session again, so an initialization still running works for a session
    // that can no longer be tracked either.
    releaseSessionClaim()
    notificationManager?.let { manager ->
      viewModelScope.launchCatching(
          tag = TAG,
          onError = { clearError ->
            Log.e(TAG, "Could not clear nearby notifications", clearError)
          },
      ) {
        manager.clear()
      }
    }
    _uiState.update {
      it.copy(session = AuthSession.SignedOut, repositoryErrorMessageRes = error.toMessageRes())
    }
  }

  /**
   * Records the message of a failure so the screen keeps showing what went wrong.
   *
   * @param error the failure reported by [launchCatching]
   * @author timo-by
   */
  private fun report(error: AppException) {
    _uiState.update { it.copy(repositoryErrorMessageRes = error.toMessageRes()) }
  }

  /** Holds the log tag and the factory that creates [AuthViewModel]. */
  companion object {
    /** Log tag identifying messages emitted by [AuthViewModel]. */
    private const val TAG = "AuthViewModel"

    /**
     * Creates a factory for an [AuthViewModel] with its repository dependencies.
     *
     * The application builds the ViewModel from
     * [com.artista.artista.model.authentication.AuthRepositoryProvider.repository], the same way
     * the other screens are given their repositories; the factory is what keeps that choice in the
     * composition root, so the UI layer only ever names the [AuthRepository] interface.
     *
     * @param repository the authentication repository
     * @param userRepository storage of the user profiles
     * @param notificationManager coordinates notification cache and geofence lifecycle, if
     *   configured
     * @param usernameCache local copy of the username, so a launch can open without waiting for the
     *   profile read
     * @return a factory that creates [AuthViewModel] instances
     * @author timo-by, hixeum
     */
    fun provideFactory(
        repository: AuthRepository,
        userRepository: UserRepository,
        notificationManager: ArtworkNotificationManager? = null,
        usernameCache: UsernameCache = UsernameCacheInMemory(),
    ): ViewModelProvider.Factory = viewModelFactory {
      initializer { AuthViewModel(repository, userRepository, notificationManager, usernameCache) }
    }
  }
}
