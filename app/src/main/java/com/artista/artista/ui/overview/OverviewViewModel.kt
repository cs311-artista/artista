// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.artwork.applyFilter
import com.artista.artista.model.artwork.artistOptions
import com.artista.artista.model.artwork.locationOptions
import com.artista.artista.model.artwork.museumOptions
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.user.UserId
import com.artista.artista.model.walking.distanceMeters
import com.artista.artista.resources.C
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * How the Overview screen lays out nearby artworks.
 *
 * @author hixeum
 */
enum class OverviewDisplayMode {
  /** Two-column grid of image tiles. */
  GRID,

  /** Single column of detailed cards. */
  LIST,
}

/**
 * Immutable state displayed by the Overview screen.
 *
 * @property artworks nearby artwork entries excluding those in [closeSavedArtworks]
 * @property savedArtworkIds identifiers of artworks saved by the user
 * @property savedArtistIds identifiers of artists saved by the user
 * @property remoteArtworkSearchRadiusKm the search radius used in which artworks should be fetched
 *   from the remote repository.
 * @property closeSavedArtworks saved artworks within
 *   [OverviewViewModel.CLOSE_SAVED_ARTWORK_RADIUS_METERS] of the user, closest first and matching
 *   [activeFilter]
 * @property displayMode whether nearby artworks are shown as a grid or as a list
 * @property activeFilter criteria currently applied to the artwork entries
 * @property artistOptions distinct artists from artworks with images
 * @property museumOptions distinct museums from artworks with images
 * @property locationOptions distinct location names from artworks with images
 * @property hasLocationPermission whether the user granted the location permissions
 * @property userLocation last known location of the user, or null before it is acquired
 * @property errorMessageRes localized error resource, or null when there is no error
 * @property saveErrorMessageRes localized save-operation error resource, or null when there is no
 *   error
 * @property artistPreferenceErrorMessageRes localized saved-artist load error, or null when there
 *   is no error
 * @property isLoading whether the nearby artworks are being loaded while none is loaded yet
 * @property isRefreshing whether a reload requested by pulling the screen down is running
 * @property refreshErrorMessageRes localized error of the last failed pull to refresh, to show
 *   once, or null when there is none
 * @author patrickmcdan, hixeum, Timz3rr, krfpn
 */
data class OverviewUiState(
    val artworks: List<Artwork> = emptyList(),
    val savedArtworkIds: Set<ArtworkId> = emptySet(),
    val savedArtistIds: Set<ArtistId> = emptySet(),
    val remoteArtworkSearchRadiusKm: Double? = null,
    val closeSavedArtworks: List<Artwork> = emptyList(),
    val displayMode: OverviewDisplayMode = OverviewDisplayMode.GRID,
    val activeFilter: ArtworkFilter = ArtworkFilter(),
    val artistOptions: List<String> = emptyList(),
    val museumOptions: List<String> = emptyList(),
    val locationOptions: List<String> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val userLocation: UserLocation? = null,
    @param:StringRes val errorMessageRes: Int? = null,
    @param:StringRes val saveErrorMessageRes: Int? = null,
    @param:StringRes val artistPreferenceErrorMessageRes: Int? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    @param:StringRes val refreshErrorMessageRes: Int? = null,
)

/**
 * Provides the artwork entries displayed by the Overview screen.
 *
 * The repository is injected so data access remains outside the UI layer.
 *
 * @param artworkRepository repository used to load the artwork entries
 * @param savedArtworksRepository repository used to load and update saved artworks
 * @param locationProvider provider used to obtain the user's location
 * @param authRepository repository used to observe the current user
 * @param savedArtistsRepository repository used to load saved artist preferences
 * @author patrickmcdan, hixeum
 */
class OverviewViewModel(
    private val artworkRepository: WikiDataRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
    private val locationProvider: LocationProvider,
    private val authRepository: AuthRepository,
    private val savedArtistsRepository: SavedArtistsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(OverviewUiState())
  private var allArtworks: List<Artwork> = emptyList()
  private var savedArtworks: List<Artwork> = emptyList()
  private var signedInUid: UserId? = null
  private var savedArtistLoadJob: Job? = null

  val uiState: StateFlow<OverviewUiState> = _uiState.asStateFlow()

  private val pendingSavedArtworkIds = mutableSetOf<ArtworkId>()

  private var loadJob: Job? = null

  init {
    refreshUiState()
    viewModelScope.launch { authRepository.authState.collect(::onAuthStateChanged) }
  }

  private fun onAuthStateChanged(authUser: AuthUser?) {
    val uid = authUser?.uid
    if (signedInUid == uid) return

    savedArtistLoadJob?.cancel()
    signedInUid = uid
    _uiState.update { state ->
      val (artworks, closeSavedArtworks) =
          artworkSections(state.userLocation, state.activeFilter, emptySet())
      state.copy(
          savedArtistIds = emptySet(),
          artworks = artworks,
          artistPreferenceErrorMessageRes = null,
      )
    }
    uid?.let(::loadSavedArtistIds)
  }

  /**
   * Loads the saved artist IDs of [uid] and applies them to the UI state.
   *
   * Cancels any load that is still running before starting a new one. The result is dropped if the
   * signed-in user is no longer [uid] when the load finishes.
   *
   * @param uid the user whose saved artists should be loaded
   */
  private fun loadSavedArtistIds(uid: UserId) {
    savedArtistLoadJob?.cancel()
    savedArtistLoadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              if (signedInUid == uid) {
                _uiState.update { it.copy(artistPreferenceErrorMessageRes = error.toMessageRes()) }
              }
            },
        ) {
          val savedArtistIds = savedArtistsRepository.getSavedArtistIds(uid).toSet()
          if (signedInUid == uid) {
            _uiState.update { state ->
              val (artworks, closeSavedArtworks) =
                  artworkSections(state.userLocation, state.activeFilter, savedArtistIds)
              state.copy(
                  savedArtistIds = savedArtistIds,
                  artworks = artworks,
                  artistPreferenceErrorMessageRes = null,
              )
            }
          }
        }
  }

  /**
   * Reloads the signed-in user's saved artists so Overview reflects preference changes made on
   * another screen.
   *
   * @author IJJA3141
   */
  fun refreshSavedArtistIds() {
    signedInUid?.let(::loadSavedArtistIds)
  }

  /**
   * Clears the saved-artist preference error after the UI has shown it.
   *
   * @author IJJA3141
   */
  fun clearArtistPreferenceError() {
    _uiState.update { it.copy(artistPreferenceErrorMessageRes = null) }
  }

  /**
   * Refreshes the Overview state by loading nearby and saved artworks from the repositories.
   *
   * Both sections are built from the saved artworks read by this load, in a single state update, so
   * an artwork is never shown in both. A failure to read saved artworks is reported as a save error
   * and leaves the previous saved-artworks snapshot in place, while nearby artworks still load. The
   * state is loading until the nearby load succeeds or fails, but only when no artworks are loaded
   * yet. A call while a load is still running is ignored, so only one load updates the state at a
   * time.
   *
   * @author patrickmcdan, Timz3rr
   */
  fun refreshUiState() = loadArtworks(isPullToRefresh = false)

  /**
   * Reloads everything Overview shows after the user pulled the screen down: the nearby and saved
   * artworks, as in [refreshUiState], and the saved artists.
   *
   * [OverviewUiState.isRefreshing] stays true until the artworks load ends, whether it succeeds or
   * fails. A failure keeps what the screen shows and sets [OverviewUiState.refreshErrorMessageRes]
   * instead. A pull while a load is already running follows that load instead of starting another
   * one.
   *
   * @author krfpn
   */
  fun refresh() {
    _uiState.update { it.copy(isRefreshing = true) }
    loadArtworks(isPullToRefresh = true)
    // Runs when the load ends, however it ends (right away if it already has), so the indicator
    // always stops.
    loadJob?.invokeOnCompletion { _uiState.update { it.copy(isRefreshing = false) } }
    refreshSavedArtistIds()
  }

  /**
   * Loads the nearby and saved artworks as described in [refreshUiState].
   *
   * @param isPullToRefresh whether the user pulled the screen down: its indicator then shows the
   *   progress instead of the loading spinner, and a failure is reported by
   *   [OverviewUiState.refreshErrorMessageRes] instead of replacing the screen with the error
   */
  private fun loadArtworks(isPullToRefresh: Boolean) {
    // Refreshes from init, the permission callback and resumes would otherwise start an identical
    // load: ignoring them keeps the running load's progress and a single load at a time, so an
    // older result can never overwrite a newer one. A failed load (e.g. quickly, without
    // permission) is no longer active, so the next refresh starts again.
    if (loadJob?.isActive == true) return
    // Overview refreshes twice at startup (init and the permission callback): a refresh must not
    // replace artworks already on screen with a spinner.
    _uiState.update { it.copy(isLoading = !isPullToRefresh && allArtworks.isEmpty()) }
    loadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              // A failed pull must not take away the artworks the user was looking at, and must be
              // reported even when it fails like the previous load did.
              if (isPullToRefresh) {
                _uiState.update { it.copy(refreshErrorMessageRes = error.toMessageRes()) }
              } else {
                _uiState.update {
                  it.copy(errorMessageRes = error.toMessageRes(), isLoading = false)
                }
              }
            },
        ) {
          val userLocation = locationProvider.getUserLocation()
          val radiusKm =
              _uiState.value.remoteArtworkSearchRadiusKm
                  ?: C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM
          val searchArea = SearchArea(userLocation.latitude, userLocation.longitude, radiusKm)

          val loadedArtworks =
              artworkRepository.getArtworksNearLocation(
                  searchArea,
                  limit = C.LocationBasedArtworkDefaults.SEARCH_LIMIT,
              )
          val loadedSavedArtworks =
              try {
                savedArtworksRepository.getSavedArtworks()
              } catch (exception: AppException) {
                _uiState.update { it.copy(saveErrorMessageRes = exception.toMessageRes()) }
                savedArtworks
              }
          allArtworks = loadedArtworks
          savedArtworks = loadedSavedArtworks
          val displayableArtworks = filterArtworksWithImages(loadedArtworks)
          _uiState.update { current ->
            val activeFilter = current.activeFilter
            val (artworks, closeSavedArtworks) =
                artworkSections(userLocation, activeFilter, current.savedArtistIds)
            current.copy(
                artworks = artworks,
                savedArtworkIds = savedArtworks.map { it.uid }.toSet(),
                userLocation = userLocation,
                closeSavedArtworks = closeSavedArtworks,
                artistOptions = artistOptions(displayableArtworks),
                museumOptions = museumOptions(displayableArtworks),
                locationOptions = locationOptions(displayableArtworks),
                errorMessageRes = null,
                isLoading = false,
            )
          }
        }
  }

  /**
   * Reloads saved artworks from the repository, updating bookmark state and both artwork sections.
   *
   * Overview can remain on the navigation back stack while another screen changes saved artworks.
   * Calling this when Overview resumes keeps its bookmark state synchronized with those changes.
   */
  fun refreshSavedArtworkIds() {
    viewModelScope.launchCatching(
        tag = TAG,
        onError = { error ->
          _uiState.update { it.copy(saveErrorMessageRes = error.toMessageRes()) }
        },
    ) {
      // Wait for a running load: it provides the location and the nearby artworks that the sections
      // are built from.
      loadJob?.join()
      savedArtworks = savedArtworksRepository.getSavedArtworks()
      _uiState.update { state ->
        val (artworks, closeSavedArtworks) =
            artworkSections(state.userLocation, state.activeFilter, state.savedArtistIds)
        state.copy(
            savedArtworkIds = savedArtworks.map { it.uid }.toSet(),
            artworks = artworks,
            closeSavedArtworks = closeSavedArtworks,
        )
      }
    }
  }

  /**
   * Saves or removes an artwork and updates its bookmark state shown in Overview.
   *
   * The update is optimistic and is rolled back if the repository write fails. The artwork stays in
   * its section until the next reload ([refreshUiState] or [refreshSavedArtworkIds]), so cards
   * never move under the user's finger.
   *
   * @param artwork artwork whose saved status should be toggled
   */
  fun toggleSavedArtwork(artwork: Artwork) {
    // Ignore repeated taps until the previous repository write for this artwork completes.
    if (!pendingSavedArtworkIds.add(artwork.uid)) return

    val wasSaved = artwork.uid in _uiState.value.savedArtworkIds

    fun updateSavedState(isSaved: Boolean, errorMessageRes: Int? = null) {
      _uiState.update { state ->
        state.copy(
            savedArtworkIds =
                if (isSaved) state.savedArtworkIds + artwork.uid
                else state.savedArtworkIds - artwork.uid,
            saveErrorMessageRes = errorMessageRes,
        )
      }
    }

    updateSavedState(isSaved = !wasSaved)

    val toggleJob: Job =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              updateSavedState(isSaved = wasSaved, errorMessageRes = error.toMessageRes())
            },
        ) {
          if (wasSaved) {
            savedArtworksRepository.removeArtworkFromSaved(artwork.uid)
          } else {
            savedArtworksRepository.saveArtwork(artwork)
          }
        }
    toggleJob.invokeOnCompletion { pendingSavedArtworkIds.remove(artwork.uid) }
  }

  /**
   * Clears the current Overview error message.
   *
   * @author patrickmcdan
   */
  fun clearErrorMessage() {
    _uiState.value = _uiState.value.copy(errorMessageRes = null)
  }

  /**
   * Clears the pull-to-refresh error after the UI has shown it.
   *
   * @author krfpn
   */
  fun clearRefreshErrorMessage() {
    _uiState.update { it.copy(refreshErrorMessageRes = null) }
  }

  /** Clears the current saved-artwork error message. */
  fun clearSaveErrorMessage() {
    _uiState.update { it.copy(saveErrorMessageRes = null) }
  }

  /**
   * Applies criteria to the artworks currently loaded by the Overview screen.
   *
   * @param filter criteria to apply
   * @author patrickmcdan
   */
  fun applyFilter(filter: ArtworkFilter) {
    _uiState.update { state ->
      val (artworks, closeSavedArtworks) =
          artworkSections(state.userLocation, filter, state.savedArtistIds)
      state.copy(
          activeFilter = filter,
          artworks = artworks,
          closeSavedArtworks = closeSavedArtworks,
      )
    }
  }

  /**
   * Removes every filter criterion so all loaded artworks are displayed again.
   *
   * @author hixeum
   */
  fun clearFilter() = applyFilter(ArtworkFilter())

  /**
   * Switches nearby artworks between the grid and the list layouts.
   *
   * @author hixeum
   */
  fun toggleDisplayMode() {
    _uiState.update { state ->
      state.copy(
          displayMode =
              when (state.displayMode) {
                OverviewDisplayMode.GRID -> OverviewDisplayMode.LIST
                OverviewDisplayMode.LIST -> OverviewDisplayMode.GRID
              }
      )
    }
  }

  /**
   * Selects the saved artworks close enough to [userLocation] to be highlighted, closest first.
   *
   * @param userLocation location of the user, or null when it is not known yet
   * @param filter criteria the highlighted artworks must also match
   * @return the matching saved artworks, or an empty list when [userLocation] is unknown
   * @author hixeum
   */
  private fun closeSavedArtworks(
      userLocation: UserLocation?,
      filter: ArtworkFilter,
  ): List<Artwork> {
    if (userLocation == null) return emptyList()
    val user = Coordinate(userLocation.latitude, userLocation.longitude)
    return savedArtworks
        .mapNotNull { artwork ->
          val location = artwork.location ?: return@mapNotNull null
          val distance = distanceMeters(user, Coordinate(location.latitude, location.longitude))
          if (distance <= CLOSE_SAVED_ARTWORK_RADIUS_METERS) artwork to distance else null
        }
        .sortedBy { (_, distance) -> distance }
        .map { (artwork, _) -> artwork }
        .applyFilter(filter)
  }

  /**
   * Builds the nearby list and the close saved row, leaving the row's artworks out of the list. The
   * nearby list shows artworks by saved artists first, then the nearest ones.
   */
  private fun artworkSections(
      userLocation: UserLocation?,
      filter: ArtworkFilter,
      savedArtistIds: Set<ArtistId>,
  ): Pair<List<Artwork>, List<Artwork>> {
    val closeSavedArtworks = closeSavedArtworks(userLocation, filter)
    val closeSavedArtworkIds = closeSavedArtworks.mapTo(mutableSetOf()) { it.uid }
    val nearbyArtworks =
        sortedArtworks(
            filterArtworksWithImages(allArtworks).applyFilter(filter).filterNot {
              it.uid in closeSavedArtworkIds
            },
            userLocation,
            savedArtistIds,
        )
    return nearbyArtworks to closeSavedArtworks
  }

  private fun filterArtworksWithImages(artworks: List<Artwork>): List<Artwork> = artworks.filter {
    !it.imageUrl.isNullOrBlank()
  }

  /**
   * Orders saved-artist matches before other artworks, then orders each group by distance.
   *
   * @param artworks artworks to order
   * @param userLocation location used to calculate distances, or null when it is unknown
   * @param artistIds artist IDs to prioritize; defaults to the current saved preferences
   * @return artworks with saved-artist matches first and nearest located artworks first
   * @author IJJA3141
   */
  private fun sortedArtworks(
      artworks: List<Artwork>,
      userLocation: UserLocation?,
      artistIds: Set<ArtistId> = _uiState.value.savedArtistIds,
  ): List<Artwork> {
    val user = userLocation?.let { Coordinate(latitude = it.latitude, longitude = it.longitude) }
    return artworks.sortedWith(
        compareBy<Artwork> { if (it.artist?.uid in artistIds) 0 else 1 }
            .thenBy { artwork ->
              val location = artwork.location ?: return@thenBy Double.POSITIVE_INFINITY
              val userCoordinate = user ?: return@thenBy Double.POSITIVE_INFINITY
              distanceMeters(
                  userCoordinate,
                  Coordinate(latitude = location.latitude, longitude = location.longitude),
              )
            }
    )
  }

  /**
   * Handles permission result callback from the UI layer. Call this when activity result returns to
   * update ViewModel state.
   *
   * @param granted whether the location permissions were granted by the user or not.
   * @author 5kyPhy
   */
  fun handleLocationPermissionResult(granted: Boolean) {
    viewModelScope.launchCatching(
        tag = TAG,
        onError = { error ->
          _uiState.update { it.copy(saveErrorMessageRes = error.toMessageRes()) }
        },
    ) {
      _uiState.update { it.copy(hasLocationPermission = granted) }
    }
  }

  companion object {
    private const val TAG = "OverviewViewModel"

    /** Maximum distance, in meters, for a saved artwork to count as close to the user. */
    const val CLOSE_SAVED_ARTWORK_RADIUS_METERS = 6_000.0

    /**
     * Creates a factory for an overview ViewModel with its repository dependency.
     *
     * @param repository repository used to load nearby artworks
     * @param savedArtworksRepository repository used to access saved artworks
     * @param locationClient provider used to obtain the user's location
     * @param authRepository repository used to observe the current user
     * @param savedArtistsRepository repository used to load saved artist preferences
     * @return factory that creates [OverviewViewModel] instances
     * @author patrickmcdan
     */
    fun provideFactory(
        repository: WikiDataRepository,
        savedArtworksRepository: SavedArtworksRepository,
        locationClient: LocationProvider,
        authRepository: AuthRepository,
        savedArtistsRepository: SavedArtistsRepository,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(OverviewViewModel::class.java)) {
              return OverviewViewModel(
                  repository,
                  savedArtworksRepository,
                  locationClient,
                  authRepository,
                  savedArtistsRepository,
              )
                  as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
