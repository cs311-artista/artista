// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.distanceMeters
import com.artista.artista.resources.C
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
 * @property isLoading whether the nearby artworks are being loaded while none is loaded yet
 * @author patrickmcdan, hixeum, Timz3rr
 */
data class OverviewUiState(
    val artworks: List<Artwork> = emptyList(),
    val savedArtworkIds: Set<ArtworkId> = emptySet(),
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
    val isLoading: Boolean = false,
)

/**
 * Provides the artwork entries displayed by the Overview screen.
 *
 * The repository is injected so data access remains outside the UI layer.
 *
 * @param artworkRepository repository used to load the artwork entries
 * @param savedArtworksRepository repository used to load and update saved artworks
 * @author patrickmcdan, hixeum
 */
class OverviewViewModel(
    private val artworkRepository: WikiDataRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
    private val locationProvider: LocationProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(OverviewUiState())
  private var allArtworks: List<Artwork> = emptyList()
  private var savedArtworks: List<Artwork> = emptyList()

  val uiState: StateFlow<OverviewUiState> = _uiState.asStateFlow()

  private val pendingSavedArtworkIds = mutableSetOf<ArtworkId>()

  private var loadJob: Job? = null

  init {
    refreshUiState()
  }

  /**
   * Refreshes the Overview state by loading the nearby and the saved artworks from the
   * repositories.
   *
   * Both sections are built from the saved artworks read by this load, in a single state update, so
   * an artwork is never shown in both. The state is loading until the load succeeds or fails, but
   * only when no artworks are loaded yet. A call while a load is still running is ignored, so only
   * one load updates the state at a time. A failure to read the saved artworks fails the load.
   *
   * @author patrickmcdan, Timz3rr
   */
  fun refreshUiState() {
    // Refreshes from init, the permission callback and resumes would otherwise start an identical
    // load: ignoring them keeps the running load's progress and a single load at a time, so an
    // older result can never overwrite a newer one. A failed load (e.g. quickly, without
    // permission) is no longer active, so the next refresh starts again.
    if (loadJob?.isActive == true) return
    // Overview refreshes twice at startup (init and the permission callback): a refresh must not
    // replace artworks already on screen with a spinner.
    _uiState.update { it.copy(isLoading = allArtworks.isEmpty()) }
    loadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              _uiState.update { it.copy(errorMessageRes = error.toMessageRes(), isLoading = false) }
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
          val loadedSavedArtworks = savedArtworksRepository.getSavedArtworks()
          allArtworks = loadedArtworks
          savedArtworks = loadedSavedArtworks
          val displayableArtworks = filterArtworksWithImages(loadedArtworks)
          _uiState.update { current ->
            val activeFilter = current.activeFilter
            val (artworks, closeSavedArtworks) = artworkSections(userLocation, activeFilter)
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
        val (artworks, closeSavedArtworks) = artworkSections(state.userLocation, state.activeFilter)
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
      val (artworks, closeSavedArtworks) = artworkSections(state.userLocation, filter)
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

  /** Builds the nearby list and the close saved row, leaving the row's artworks out of the list. */
  private fun artworkSections(
      userLocation: UserLocation?,
      filter: ArtworkFilter,
  ): Pair<List<Artwork>, List<Artwork>> {
    val closeSavedArtworks = closeSavedArtworks(userLocation, filter)
    val closeSavedArtworkIds = closeSavedArtworks.mapTo(mutableSetOf()) { it.uid }
    val nearbyArtworks =
        filterArtworksWithImages(allArtworks).applyFilter(filter).filterNot {
          it.uid in closeSavedArtworkIds
        }
    return nearbyArtworks to closeSavedArtworks
  }

  private fun filterArtworksWithImages(artworks: List<Artwork>): List<Artwork> = artworks.filter {
    !it.imageUrl.isNullOrBlank()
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
     * @return factory that creates [OverviewViewModel] instances
     * @author patrickmcdan
     */
    fun provideFactory(
        repository: WikiDataRepository,
        savedArtworksRepository: SavedArtworksRepository,
        locationClient: LocationProvider,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(OverviewViewModel::class.java)) {
              return OverviewViewModel(repository, savedArtworksRepository, locationClient) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
