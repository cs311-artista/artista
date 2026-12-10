// Co-authored-by: Gemini <gemini@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.AddressRepository
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.Location
import com.artista.artista.model.notifications.ArtworkNotificationManager
import com.artista.artista.model.user.UserId
import com.artista.artista.model.walking.distanceMeters
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State of the human-readable address shown in place of the artwork coordinates.
 *
 * Sealed rather than separate flags, so exactly one of these states applies at a time.
 *
 * @author Timz3rr
 */
sealed interface ArtworkAddressState {
  /** The artwork has no coordinates, so there is no address to look up. */
  data object NoLocation : ArtworkAddressState

  /** The address of the artwork coordinates is being looked up. */
  data object Loading : ArtworkAddressState

  /**
   * The address of the artwork coordinates was found.
   *
   * @property address the full address on one line
   */
  data class Found(val address: String) : ArtworkAddressState

  /** The artwork has coordinates, but no address could be found for them. */
  data object Unavailable : ArtworkAddressState
}

/**
 * State of the distance from the user to the artwork.
 *
 * Sealed rather than a nullable distance, so a distance still being computed is not mistaken for
 * one that cannot be computed.
 *
 * @author Timz3rr
 */
sealed interface ArtworkDistanceState {
  /** The artwork has no coordinates, so there is no distance to compute. */
  data object NoLocation : ArtworkDistanceState

  /** The user location is being read to compute the distance. */
  data object Loading : ArtworkDistanceState

  /**
   * The distance from the user to the artwork was computed.
   *
   * @property meters the straight-line distance in meters, always a finite number
   */
  data class Found(val meters: Double) : ArtworkDistanceState

  /**
   * The user location could not be read (missing permission, error), or the distance could not be
   * computed from it, so the distance is unknown.
   */
  data object Unavailable : ArtworkDistanceState
}

/**
 * Turns a computed distance into the state shown to the user.
 *
 * Near-antipodal points can make the haversine NaN (rounding pushes asin past 1), and the screen
 * would crash rounding it, so such a distance is shown as unknown instead. Kept apart from the
 * computation so it can be tested with NaN directly: which coordinates give NaN depends on the
 * floating-point results of the machine.
 *
 * @param meters the computed distance in meters
 * @return [ArtworkDistanceState.Found] for a finite distance, [ArtworkDistanceState.Unavailable]
 *   otherwise
 * @author Timz3rr
 */
internal fun distanceStateOf(meters: Double): ArtworkDistanceState =
    if (meters.isFinite()) ArtworkDistanceState.Found(meters) else ArtworkDistanceState.Unavailable

/**
 * Immutable UI state model for the artwork details screen[cite: 1].
 *
 * @property artwork the active artwork model currently viewed, or null if uninitialized[cite: 1]
 * @property isLoading true while the artwork is being fetched
 * @property isSaved true if this artwork is currently bookmarked in local storage[cite: 1]
 * @property isSaveInProgress true while a bookmark change is being persisted
 * @property isNotificationActive true if the user has enabled nearby-artwork notifications for this
 *   artwork
 * @property isNotificationRegistrationInProgress true while a notification registration change is
 *   being persisted
 * @property hasLoadFailed true when the latest artwork fetch failed
 * @property loadErrorMessageResId localized message for the latest artwork fetch failure
 * @property errorMessageResId localized message for the most recent repository failure
 * @property addressState state of the address of the artwork coordinates, stored with a saved
 *   artwork or looked up
 * @property distanceState state of the distance from the user to the artwork
 * @property isArtistSaveInProgress true while an artist preference change is being persisted
 * @property isSignedIn whether a user is signed in
 * @property isArtistPreferencesLoading whether saved artist preferences are being loaded
 * @property hasArtistPreferencesLoadFailed whether loading saved artist preferences failed
 * @property savedArtistIds artist identifiers saved by the current user
 * @property isArtistSaved true if the current user has saved the artwork's artist
 * @author hixeum, Timz3rr
 */
data class ArtworkScreenUIState(
    val artwork: Artwork? = null,
    val isLoading: Boolean = true,
    val isSaved: Boolean = false,
    val isSaveInProgress: Boolean = false,
    val isNotificationActive: Boolean = false,
    val isNotificationRegistrationInProgress: Boolean = false,
    val hasLoadFailed: Boolean = false,
    @param:StringRes val loadErrorMessageResId: Int? = null,
    @param:StringRes val errorMessageResId: Int? = null,
    val addressState: ArtworkAddressState = ArtworkAddressState.NoLocation,
    val distanceState: ArtworkDistanceState = ArtworkDistanceState.NoLocation,
    val isArtistSaveInProgress: Boolean = false,
    val isSignedIn: Boolean = false,
    val isArtistPreferencesLoading: Boolean = false,
    val hasArtistPreferencesLoadFailed: Boolean = false,
    val savedArtistIds: Set<ArtistId> = emptySet(),
) {
  val isArtistSaved: Boolean
    get() = artwork?.artist?.uid in savedArtistIds
}

internal fun ArtworkScreenUIState.isToggleInProgress(): Boolean =
    isSaveInProgress || isNotificationRegistrationInProgress

/**
 * ViewModel managing UI state and persistence operations for [ArtworkScreen][cite: 1].
 *
 * Operates strictly with [SavedArtworksRepository] abstractions to preserve MVVM boundaries[cite:
 * 1].
 *
 * @param artworkId the [ArtworkId] of the artwork whose information is to be displayed on screen
 * @param wikiDataRepository repository responsible for calls to the external [Artwork] source
 * @param savedArtworksRepository repository responsible for checking, saving, and deleting
 *   artworks[cite: 1]
 * @param addressRepository repository turning the artwork coordinates into a readable address
 * @param locationProvider provider of the user location, used to compute the distance to the
 *   artwork
 * @param authRepository provides the current signed-in user for artist preferences
 * @param savedArtistsRepository manages the saved artist IDs in user profiles
 * @param notificationManager manager for nearby-artwork notifications; injectable for testing
 * @author hixeum, Timz3rr
 */
class ArtworkScreenViewModel(
    private val artworkId: ArtworkId,
    private val wikiDataRepository: WikiDataRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
    private val addressRepository: AddressRepository,
    private val locationProvider: LocationProvider,
    private val authRepository: AuthRepository,
    private val savedArtistsRepository: SavedArtistsRepository,
    private val notificationManager: ArtworkNotificationManager? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ArtworkScreenUIState())

  /** Exposes read-only state for UI observation to ensure unidirectional data flow[cite: 1]. */
  val uiState: StateFlow<ArtworkScreenUIState> = _uiState.asStateFlow()

  private var activeNotificationIds: Set<ArtworkId> = emptySet()

  // Declared before init: init starts the first load, which can assign this field right away on
  // the main dispatcher, and a later initializer would then reset it to null.
  private var addressJob: Job? = null
  // Declared before init for the same reason as addressJob.
  private var distanceJob: Job? = null
  private var artistLoadJob: Job? = null
  private var signedInUid: UserId? = null

  init {
    setArtwork(artworkId)
    viewModelScope.launch { authRepository.authState.collect(::onAuthStateChanged) }
    notificationManager?.let { manager ->
      viewModelScope.launchCatching(
          tag = TAG,
          onError = { error ->
            _uiState.update { it.copy(errorMessageResId = error.toMessageRes()) }
          },
      ) {
        manager.notifyingArtworkIds.collect { ids ->
          activeNotificationIds = ids
          _uiState.update { it.copy(isNotificationActive = it.artwork?.uid in ids) }
        }
      }
    }
  }

  /**
   * Sets the target artwork and verifies its persistence status asynchronously against the
   * repository[cite: 1].
   *
   * @param artworkId the artworkId of the entity to display and monitor[cite: 1]
   */
  fun setArtwork(artworkId: ArtworkId) {
    _uiState.update {
      it.copy(
          isLoading = true,
          hasLoadFailed = false,
          loadErrorMessageResId = null,
          errorMessageResId = null,
      )
    }

    viewModelScope.launchCatching(
        tag = TAG,
        onError = { error ->
          _uiState.update {
            it.copy(
                artwork = null,
                isLoading = false,
                isSaved = false,
                hasLoadFailed = true,
                loadErrorMessageResId = error.toMessageRes(),
                errorMessageResId = error.toMessageRes(),
            )
          }
        },
    ) {
      // The saved-artwork reads throw Unauthorized when nobody is signed in, which only means the
      // artwork cannot be saved: displaying an artwork should not depend on being logged in.
      val cached = readSavedArtworkOrNull { getCachedSavedArtwork(artworkId) }
      if (cached != null) {
        // Shown right away so a saved artwork opens instantly, even offline.
        showArtwork(cached, isSaved = true)
        refreshSavedArtwork(artworkId, cached)
        return@launchCatching
      }

      val saved = readSavedArtworkOrNull { getSavedArtwork(artworkId) }
      // getArtwork documents NotFound for a missing artwork but its signature is nullable, so a
      // null answer is reported the same way instead of showing an empty screen.
      val artwork =
          saved
              ?: wikiDataRepository.getArtwork(artworkId)
              ?: throw AppException.NotFound("No artwork found for uid $artworkId")
      showArtwork(artwork, isSaved = saved != null)
    }
  }

  /**
   * Runs a saved-artwork read, treating a signed-out user as "not saved".
   *
   * @param read the read to run on [savedArtworksRepository]
   * @return the artwork read, or null if it is not saved or no user is signed in
   */
  private suspend fun readSavedArtworkOrNull(
      read: suspend SavedArtworksRepository.() -> Artwork?
  ): Artwork? =
      try {
        savedArtworksRepository.read()
      } catch (_: AppException.Unauthorized) {
        null
      }

  /**
   * Replaces a cached saved artwork with its up-to-date data, once the network answers.
   *
   * The cached artwork is already on screen, so a failed refresh (e.g. offline) only keeps it there
   * instead of failing the screen. If the refresh shows the artwork is no longer saved (e.g. the
   * user unsaved it on another device), the bookmark is turned off, unless the user is toggling it
   * right now.
   *
   * @param artworkId identifier of the displayed artwork
   * @param cached the artwork currently displayed, read from the local cache
   */
  private suspend fun refreshSavedArtwork(artworkId: ArtworkId, cached: Artwork) {
    val fresh =
        try {
          savedArtworksRepository.getSavedArtwork(artworkId)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (exception: Exception) {
          // Any failure, not only an AppException: an exception reaching launchCatching would run
          // its onError and wipe the cached copy that is already on screen.
          Log.w(
              TAG,
              "Could not refresh saved artwork '$artworkId', keeping the cached copy",
              exception,
          )
          return
        }
    if (fresh == null) {
      // A successful read returning null means the artwork is no longer saved. Keeping the
      // bookmark on would make the next tap fail with NotFound.
      // Either toggle my be saving the artwork right now, which this read can predate, so neither
      // the bell nor the bookmark is touched while one is running.
      if (_uiState.value.isToggleInProgress()) return
      try {
        if (notificationManager?.isNotifying(artworkId) == true) {
          notificationManager.disable(artworkId)
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (exception: Exception) {
        Log.e(TAG, "Could not disable notifications for unsaved artwork '$artworkId'", exception)
        val appException = exception as? AppException ?: AppException.Unknown(cause = exception)
        _uiState.update { it.copy(errorMessageResId = appException.toMessageRes()) }
      }
      // Chcked again on the state being updated: a toggle my have started while disabling.
      _uiState.update { if (it.isToggleInProgress()) it else it.copy(isSaved = false) }
      return
    }
    if (fresh == cached) return
    _uiState.update { it.copy(artwork = fresh) }
    // The address is reloaded when it changed too: the cached copy can predate an address stored
    // since, e.g. from another device, which then shows even if the lookup here failed.
    if (fresh.location != cached.location || fresh.address != cached.address) {
      loadAddress(fresh)
    }
    if (fresh.location != cached.location) {
      loadDistance(fresh.location)
    }
  }

  /**
   * Displays a loaded artwork and starts looking up its address and its distance from the user.
   *
   * @param artwork the artwork to display
   * @param isSaved whether the current user has saved it
   */
  private fun showArtwork(artwork: Artwork, isSaved: Boolean) {
    _uiState.update {
      it.copy(
          artwork = artwork,
          isLoading = false,
          isSaved = isSaved,
          isNotificationActive = artwork.uid in activeNotificationIds,
          hasLoadFailed = false,
          loadErrorMessageResId = null,
          errorMessageResId = null,
      )
    }
    loadAddress(artwork)
    loadDistance(artwork.location)
  }

  /**
   * Shows the address of the artwork coordinates, replacing any lookup still in flight.
   *
   * The address stored with a saved artwork is shown as is; otherwise it is looked up, and stored
   * with the artwork if the user has saved it by the time it is found. The lookup runs apart from
   * the artwork load, so a failed lookup only marks the address unavailable instead of failing the
   * whole screen.
   *
   * @param artwork the displayed artwork
   */
  private fun loadAddress(artwork: Artwork) {
    // A lookup started for a previous load would otherwise answer late and overwrite this one.
    addressJob?.cancel()
    val location = artwork.location
    if (location == null) {
      _uiState.update { it.copy(addressState = ArtworkAddressState.NoLocation) }
      return
    }
    // A saved artwork carries the address stored with it, so it shows even offline, without a
    // lookup. A blank one is looked up again, since it would show as an empty address.
    if (!artwork.address.isNullOrBlank()) {
      _uiState.update { it.copy(addressState = ArtworkAddressState.Found(artwork.address)) }
      return
    }
    _uiState.update { it.copy(addressState = ArtworkAddressState.Loading) }
    addressJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = {
              _uiState.update { it.copy(addressState = ArtworkAddressState.Unavailable) }
            },
        ) {
          val address =
              addressRepository.getAddress(
                  Coordinate(latitude = location.latitude, longitude = location.longitude)
              )
          _uiState.update { it.copy(addressState = ArtworkAddressState.Found(address)) }
          // Read once found, so an artwork saved during the lookup gets its address too, and one
          // unsaved during it does not.
          if (_uiState.value.isSaved) storeAddress(artwork.uid, address)
        }
  }

  /**
   * Stores a found address with the saved artwork, so it shows later without a lookup.
   *
   * It runs in its own coroutine because a Firestore write does not complete while offline and must
   * not keep the lookup waiting. A failure is only logged by [launchCatching], without an error
   * message, since the address is still shown and will be looked up and stored next time.
   *
   * @param uid identifier of the saved artwork
   * @param address the address found for its coordinates
   */
  private fun storeAddress(uid: ArtworkId, address: String) {
    viewModelScope.launchCatching(tag = TAG, onError = {}) {
      savedArtworksRepository.saveArtworkAddress(uid, address)
    }
  }

  /**
   * Computes the straight-line distance from the user to the artwork, replacing any computation
   * still in flight.
   *
   * It runs apart from the artwork load, so a missing permission or an unknown user location only
   * marks the distance unavailable instead of failing the whole screen.
   *
   * @param location the coordinates of the displayed artwork, or null if it has none
   */
  private fun loadDistance(location: Location?) {
    // A computation started for a previous load would otherwise answer late and overwrite this one.
    distanceJob?.cancel()
    if (location == null) {
      _uiState.update { it.copy(distanceState = ArtworkDistanceState.NoLocation) }
      return
    }
    // Set right away so a distance to the previous coordinates is never shown for new ones.
    _uiState.update { it.copy(distanceState = ArtworkDistanceState.Loading) }
    distanceJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = {
              _uiState.update { it.copy(distanceState = ArtworkDistanceState.Unavailable) }
            },
        ) {
          val user = locationProvider.getUserLocation()
          val distance =
              distanceMeters(
                  Coordinate(latitude = user.latitude, longitude = user.longitude),
                  Coordinate(latitude = location.latitude, longitude = location.longitude),
              )
          _uiState.update { it.copy(distanceState = distanceStateOf(distance)) }
        }
  }

  /** Retries loading the artwork currently associated with this screen. */
  fun retryArtwork() {
    setArtwork(artworkId)
  }

  /**
   * Toggles the bookmark status of the current artwork with an optimistic update[cite: 1].
   *
   * Flips the visual bookmark state immediately for responsive UI, rolling back only if the
   * repository persistence operation fails[cite: 1].
   */
  fun toggleSaveArtwork() {
    val currentState = _uiState.value
    val artwork = currentState.artwork ?: return
    if (currentState.isToggleInProgress()) return
    val wasSaved = currentState.isSaved

    // 1. Optimistic UI update
    _uiState.update {
      it.copy(
          isSaved = !wasSaved,
          isSaveInProgress = true,
          errorMessageResId = null,
      )
    }

    // 2. Perform background write to repository
    viewModelScope.launchCatching(
        tag = TAG,
        onError = { error ->
          _uiState.update {
            it.copy(
                isSaved = wasSaved,
                isSaveInProgress = false,
                errorMessageResId = error.toMessageRes(),
            )
          }
        },
    ) {
      try {
        if (wasSaved) {
          savedArtworksRepository.removeArtworkFromSaved(artwork.uid)
        } else {
          // The found address is saved with the artwork, so it shows offline from now on.
          val address = (currentState.addressState as? ArtworkAddressState.Found)?.address
          savedArtworksRepository.saveArtwork(artwork.copy(address = address ?: artwork.address))
        }
      } finally {
        _uiState.update { it.copy(isSaveInProgress = false) }
      }
    }
  }

  /**
   * Toggles the nearby-artwork notification status of the current artwork with an optimistic
   * update.
   *
   * @author 5kyPhy
   */
  fun toggleNotification() {
    val currentState = _uiState.value
    if (currentState.isToggleInProgress() || currentState.artwork == null) return
    val wasNotificationActive = currentState.isNotificationActive
    val artwork = currentState.artwork

    _uiState.update {
      it.copy(
          isNotificationRegistrationInProgress = true,
          errorMessageResId = null,
      )
    }

    viewModelScope.launchCatching(
        tag = TAG,
        onError = { error ->
          _uiState.update {
            it.copy(
                isNotificationRegistrationInProgress = false,
                errorMessageResId = error.toMessageRes(),
            )
          }
        },
    ) {
      try {
        val manager =
            notificationManager
                ?: throw AppException.Unknown("Notification manager is not configured")
        if (wasNotificationActive) {
          manager.disable(artwork.uid)
        } else {
          if (artwork.location == null) {
            throw AppException.ArtworkLocationUnavailable(
                "Artwork '${artwork.uid}' has no location"
            )
          }
          manager.ensureCanEnable(artwork.uid)
          if (!currentState.isSaved) {
            savedArtworksRepository.saveArtwork(artwork)
            _uiState.update { state ->
              if (state.artwork?.uid == artwork.uid) state.copy(isSaved = true) else state
            }
          }
          manager.enable(artwork)
        }
      } finally {
        _uiState.update { it.copy(isNotificationRegistrationInProgress = false) }
      }
    }
  }

  /**
   * Toggles whether the current user's preferences include the artwork's artist.
   *
   * The UI changes optimistically and reverts if the profile update fails.
   *
   * @author IJJA3141
   */
  fun toggleSaveArtist() {
    val state = _uiState.value
    val artist = state.artwork?.artist ?: return
    val uid = signedInUid ?: return
    if (
        state.isArtistPreferencesLoading ||
            state.hasArtistPreferencesLoadFailed ||
            state.isArtistSaveInProgress
    )
        return

    val wasSaved = state.isArtistSaved
    _uiState.update {
      it.copy(
          savedArtistIds =
              if (wasSaved) it.savedArtistIds - artist.uid else it.savedArtistIds + artist.uid,
          isArtistSaveInProgress = true,
          errorMessageResId = null,
      )
    }
    viewModelScope
        .launchCatching(
            tag = TAG,
            onError = { error ->
              if (signedInUid == uid) {
                _uiState.update {
                  it.copy(
                      savedArtistIds =
                          if (wasSaved) it.savedArtistIds + artist.uid
                          else it.savedArtistIds - artist.uid,
                      isArtistSaveInProgress = false,
                      errorMessageResId = error.toMessageRes(),
                  )
                }
              }
            },
        ) {
          if (signedInUid == uid) {
            savedArtistsRepository.setArtistSaved(uid, artist.uid, saved = !wasSaved)
          }
        }
        .invokeOnCompletion { _uiState.update { it.copy(isArtistSaveInProgress = false) } }
  }

  private fun onAuthStateChanged(authUser: AuthUser?) {
    val uid = authUser?.uid
    if (signedInUid == uid) return
    artistLoadJob?.cancel()
    signedInUid = uid
    _uiState.update {
      it.copy(
          savedArtistIds = emptySet(),
          isSignedIn = uid != null,
          isArtistPreferencesLoading = uid != null,
          hasArtistPreferencesLoadFailed = false,
      )
    }
    uid?.let(::loadSavedArtist)
  }

  private fun loadSavedArtist(uid: UserId) {
    artistLoadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              if (signedInUid == uid) {
                _uiState.update {
                  it.copy(
                      isArtistPreferencesLoading = false,
                      hasArtistPreferencesLoadFailed = true,
                      errorMessageResId = error.toMessageRes(),
                  )
                }
              }
            },
        ) {
          val savedArtistIds = savedArtistsRepository.getSavedArtistIds(uid).toSet()
          if (signedInUid == uid) {
            _uiState.update {
              it.copy(
                  savedArtistIds = savedArtistIds,
                  isArtistPreferencesLoading = false,
                  hasArtistPreferencesLoadFailed = false,
              )
            }
          }
        }
  }

  /**
   * Clears the repository error after the screen has displayed it.
   *
   * @author hixeum
   */
  fun clearErrorMessage() {
    _uiState.update { it.copy(errorMessageResId = null) }
  }

  companion object {
    private const val TAG = "ArtworkScreenViewModel"

    /**
     * Creates a [ViewModelProvider.Factory] instance supplying dependencies to
     * [ArtworkScreenViewModel][cite: 1].
     *
     * @param artworkId the ID of the artwork to display
     * @param wikiDataRepository the repository for fetching wiki data
     * @param savedArtworksRepository the repository for managing saved artworks
     * @param addressRepository the repository turning coordinates into addresses
     * @param locationProvider the provider of the user location
     * @param authRepository the repository for the current signed-in user
     * @param savedArtistsRepository the repository for saved artist preferences
     * @param notificationManager the manager for nearby-artwork notifications
     * @return factory capable of producing instances of [ArtworkScreenViewModel][cite: 1]
     */
    fun provideFactory(
        artworkId: ArtworkId,
        wikiDataRepository: WikiDataRepository,
        savedArtworksRepository: SavedArtworksRepository,
        addressRepository: AddressRepository,
        locationProvider: LocationProvider,
        authRepository: AuthRepository,
        savedArtistsRepository: SavedArtistsRepository,
        notificationManager: ArtworkNotificationManager? = null,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ArtworkScreenViewModel::class.java)) {
              return ArtworkScreenViewModel(
                  artworkId,
                  wikiDataRepository,
                  savedArtworksRepository,
                  addressRepository,
                  locationProvider,
                  authRepository,
                  savedArtistsRepository,
                  notificationManager,
              )
                  as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
