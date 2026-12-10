// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserRepository
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state of the profile picture picker.
 *
 * @property artworks the saved artworks the user can use as a picture, in the order they are saved.
 *   Artworks without an image are left out: they hold no picture to store.
 * @property currentPhotoUrl the picture the profile holds right now, or null when it has none.
 * @property currentPhotoSource what set [currentPhotoUrl], or null when there is no picture, so
 *   that the screen marks as current only a choice the user actually holds.
 * @property isLoading whether the pictures the picker can offer are being gathered.
 * @property hasLoadFailed whether the last load failed. Unlike [loadErrorMessageResId], it stays
 *   set once the message has been shown, so the screen keeps offering a retry.
 * @property loadErrorMessageResId string resource of the message shown when gathering fails.
 * @property savingArtworkUid uid of the artwork being written as the picture, or null when no write
 *   runs. The screen spins that tile, and it is what [isSaving] is read from.
 * @property errorMessageResId string resource of the message shown when writing the picture fails.
 * @author timo-by
 */
data class ProfilePicturePickerUiState(
    val artworks: List<Artwork> = emptyList(),
    val currentPhotoUrl: String? = null,
    val currentPhotoSource: PhotoSource? = null,
    val isLoading: Boolean = true,
    val hasLoadFailed: Boolean = false,
    @param:StringRes val loadErrorMessageResId: Int? = null,
    val savingArtworkUid: ArtworkId? = null,
    @param:StringRes val errorMessageResId: Int? = null,
) {

  /**
   * Whether a picture is being written.
   *
   * Derived from [savingArtworkUid] rather than stored beside it, so the two can never disagree
   * about whether a write runs.
   */
  val isSaving: Boolean
    get() = savingArtworkUid != null

  /**
   * Whether the user has no saved artwork to use as a picture, kept apart from [hasLoadFailed] so
   * that the screen invites them to save one instead of reporting a failure that never happened.
   */
  val isEmpty: Boolean
    get() = !isLoading && !hasLoadFailed && artworks.isEmpty()
}

/**
 * Holds the state of the profile picture picker, and writes the picture the user picks into their
 * profile.
 *
 * It offers the artworks the user saved, so a user can change their picture without uploading
 * anything, and records what set the picture so the provider leaves an artwork the user chose alone
 * on the next sign-in.
 *
 * @param authRepository source of the signed-in user, whose picture is written
 * @param userRepository storage of the user profiles, read for the current picture and written when
 *   one is picked
 * @param savedArtworksRepository source of the artworks the user can use as a picture
 * @author timo-by
 */
class ProfilePicturePickerViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ProfilePicturePickerUiState())

  /** The current state of the profile picture picker. */
  val uiState: StateFlow<ProfilePicturePickerUiState> = _uiState.asStateFlow()

  /** Identifier of the signed-in user, or null when nobody is signed in. */
  private var signedInUid: UserId? = null

  private val _pictureSaves = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  /**
   * Notifies each picture this picker wrote, so the profile knows to read it again on the way back
   * without reading it on every visit.
   *
   * @author timo-by
   */
  val pictureSaves: SharedFlow<Unit> = _pictureSaves.asSharedFlow()

  // A load or a write of a user who has since signed out would offer their artworks to the next
  // user, or set a picture for an account nobody looks at: only the latest one is kept running.
  private var loadJob: Job? = null
  private var saveJob: Job? = null

  init {
    // A plain launch is enough: collecting the auth state only listens to sign-ins and sign-outs
    // and does not fail. The load and the write, which can fail, are protected by launchCatching.
    viewModelScope.launch { authRepository.authState.collect(::onAuthStateChanged) }
  }

  /**
   * Gathers again the pictures the user can pick, replacing a load still running rather than
   * leaving it to finish last and display an older list.
   *
   * @author timo-by
   */
  fun refresh() {
    val uid = signedInUid ?: return
    load(uid)
  }

  /**
   * Uses the given artwork as the picture of the signed-in user.
   *
   * Ignored while another write runs, when nobody is signed in, when the artwork holds no picture,
   * and when it is already the picture: writing again would cost a round trip for nothing.
   *
   * @param artwork the artwork to use as the picture
   * @author timo-by
   */
  fun selectArtwork(artwork: Artwork) {
    val pictureUrl = artwork.imageUrl?.takeIf { it.isNotBlank() } ?: return
    val state = _uiState.value
    if (state.isSaving) return
    val isAlreadyThePicture =
        state.currentPhotoSource == PhotoSource.ARTWORK && state.currentPhotoUrl == pictureUrl
    if (isAlreadyThePicture) return
    val uid = signedInUid ?: return
    _uiState.update { it.copy(savingArtworkUid = artwork.uid, errorMessageResId = null) }
    saveJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              // The stored picture is untouched, so the screen keeps displaying the previous one.
              _uiState.update {
                it.copy(savingArtworkUid = null, errorMessageResId = error.toMessageRes())
              }
            },
        ) {
          userRepository.updatePhotoUrl(uid, pictureUrl, PhotoSource.ARTWORK)
          _uiState.update {
            it.copy(
                savingArtworkUid = null,
                currentPhotoUrl = pictureUrl,
                currentPhotoSource = PhotoSource.ARTWORK,
                errorMessageResId = null,
            )
          }
          // Only after the write landed: a failed one keeps the stored picture, and the profile has
          // nothing to read.
          _pictureSaves.emit(Unit)
        }
  }

  /**
   * Clears the error of a failed write once the screen has displayed it.
   *
   * @author timo-by
   */
  fun clearErrorMessage() {
    _uiState.update { it.copy(errorMessageResId = null) }
  }

  /**
   * Gathers the pictures of the user who just signed in, or forgets the one who left.
   *
   * A repeated notification of the same user is ignored: it would cancel an in-flight save and
   * reload the picture the pick was about to replace. Production drops unchanged users, but the
   * ViewModel holds that invariant on its own, as the authentication ViewModel does.
   *
   * @param authUser the signed-in user, or null when nobody is signed in
   */
  private fun onAuthStateChanged(authUser: AuthUser?) {
    if (authUser != null && authUser.uid == signedInUid) return
    loadJob?.cancel()
    saveJob?.cancel()
    if (authUser == null) {
      signedInUid = null
      // Nothing is loading and nothing will be: a picker left loading would spin forever.
      _uiState.value = ProfilePicturePickerUiState(isLoading = false)
      return
    }
    signedInUid = authUser.uid
    // Clears the previous user's pictures: on a shared phone, they must not be offered.
    _uiState.update {
      it.copy(
          artworks = emptyList(),
          currentPhotoUrl = null,
          currentPhotoSource = null,
          savingArtworkUid = null,
          errorMessageResId = null,
      )
    }
    load(authUser.uid)
  }

  /**
   * Reads the profile of a user and the artworks they can use as a picture.
   *
   * @param uid identifier of the user whose pictures are gathered
   */
  private fun load(uid: UserId) {
    _uiState.update {
      it.copy(isLoading = true, hasLoadFailed = false, loadErrorMessageResId = null)
    }
    // A previous load's answer is older than the one requested now, so it is stopped, not raced.
    loadJob?.cancel()
    loadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              _uiState.update {
                it.copy(
                    artworks = emptyList(),
                    isLoading = false,
                    hasLoadFailed = true,
                    loadErrorMessageResId = error.toMessageRes(),
                )
              }
            },
        ) {
          val profile = findProfile(uid)
          val pictureUrl = profile?.photoUrl?.takeIf { it.isNotBlank() }
          val savedArtworks = savedArtworksRepository.getSavedArtworks()
          _uiState.update {
            it.copy(
                artworks = savedArtworks.filter(::canBeAPicture),
                currentPhotoUrl = pictureUrl,
                // No picture means no owner: nothing for the screen to mark as the current choice.
                currentPhotoSource = if (pictureUrl == null) null else profile.photoSource,
                isLoading = false,
                hasLoadFailed = false,
                loadErrorMessageResId = null,
            )
          }
        }
  }

  /**
   * Reads the profile of a user, treating a missing one as a user who set no picture yet.
   *
   * @param uid identifier of the user whose profile is read
   * @return the stored profile, or null when the user has none
   */
  private suspend fun findProfile(uid: UserId): User? =
      try {
        userRepository.getUser(uid)
      } catch (_: AppException.NotFound) {
        null
      }

  /**
   * Tells whether an artwork holds a picture the user can use.
   *
   * @param artwork the artwork to check
   * @return true when the artwork has an image to store as the picture
   */
  private fun canBeAPicture(artwork: Artwork): Boolean = artwork.imageUrl?.isNotBlank() == true

  /** Holds the log tag and the factory that creates [ProfilePicturePickerViewModel]. */
  companion object {
    /** Log tag identifying messages emitted by [ProfilePicturePickerViewModel]. */
    private const val TAG = "ProfilePicturePickerViewModel"

    /**
     * Creates a factory for a profile-picture-picker ViewModel with its dependencies.
     *
     * @param authRepository source of the signed-in user
     * @param userRepository storage of the user profiles
     * @param savedArtworksRepository source of the artworks the user can use as a picture
     * @return factory that creates [ProfilePicturePickerViewModel] instances
     * @author timo-by
     */
    fun provideFactory(
        authRepository: AuthRepository,
        userRepository: UserRepository,
        savedArtworksRepository: SavedArtworksRepository,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ProfilePicturePickerViewModel::class.java)) {
              return ProfilePicturePickerViewModel(
                  authRepository,
                  userRepository,
                  savedArtworksRepository,
              )
                  as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
