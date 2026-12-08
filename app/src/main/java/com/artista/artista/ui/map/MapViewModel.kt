// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.ARRIVAL_THRESHOLD_METERS
import com.artista.artista.model.walking.OFF_ROUTE_THRESHOLD_METERS
import com.artista.artista.model.walking.OFF_ROUTE_UPDATES_REQUIRED
import com.artista.artista.model.walking.RouteProgress
import com.artista.artista.model.walking.WalkingRoute
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.model.walking.advanceProgress
import com.artista.artista.model.walking.distanceMeters
import com.artista.artista.model.walking.pathLengthMeters
import com.artista.artista.model.walking.trimPath
import com.artista.artista.resources.C
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import com.artista.artista.ui.map.MapViewModel.Companion.toCoordinate
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Minimum time between two route recalculation requests. */
const val RECALCULATE_COOLDOWN_MS = 15_000L

/**
 * Stores the camera position of the map.
 *
 * @property latitude Latitude of the camera position.
 * @property longitude Longitude of the camera position.
 * @property zoom Zoom level of the camera position.
 * @author 5kyPhy
 */
data class MapCamera(val latitude: Double, val longitude: Double, val zoom: Float)

/**
 * Asks the map to fit the search circle on screen.
 *
 * @property center center of the search circle
 * @property radiusKm radius of the search circle in kilometers
 */
data class SearchAreaFit(val center: Coordinate, val radiusKm: Double)

/**
 * Stores the location state displayed by the map.
 *
 * @property userLocation Latest known user location, or null while location is unavailable.
 * @property savedArtworks List of artworks saved by the user.
 * @property remoteArtworks List of artworks fetched from remote sources.
 * @property hasLocationPermission Indicates whether the app has location permissions.
 * @property errorMsg Resource ID for the error message, or null when no error exists.
 * @property selectedArtwork Artwork whose card is currently shown, or null when no pin is selected.
 * @property focusedArtwork Last artwork requested from another screen, retained as a map marker.
 * @property isFollowingUser Indicates whether the map is following the user's location.
 * @property lastCamera The last camera position, or null if not available.
 * @property pendingCamera The pending camera position, or null if not available.
 * @property searchOrigin Custom point artworks are searched around, or null to search around the
 *   user
 * @property isLoadingRemoteArtworks Covers the remote artwork request
 * @property searchCircleCenter Chooses the center of the search circle: the custom origin when set,
 *   otherwise the user.
 * @author Felix Burchardt
 */
data class MapViewUiState(
    val userLocation: UserLocation? = null,
    val savedArtworks: List<Artwork> = listOf(),
    val remoteArtworks: List<Artwork> = listOf(),
    val remoteArtworkSearchRadiusKm: Double = C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM,
    val hasLocationPermission: Boolean = false,
    @param:StringRes val errorMsg: Int? = null,
    val selectedArtwork: Artwork? = null,
    val focusedArtwork: Artwork? = null,
    val isFollowingUser: Boolean = true,
    val lastCamera: MapCamera? = null,
    val pendingCamera: MapCamera? = null,
    val searchOrigin: Coordinate? = null,
    val isLoadingRemoteArtworks: Boolean = false,
    val pendingSearchAreaFit: SearchAreaFit? = null,
) {
  val searchCircleCenter: Coordinate?
    get() = searchOrigin ?: userLocation?.toCoordinate()
}

/**
 * Describes the outcome of a walking route request.
 *
 * @author patrickmcdan
 */
sealed interface RouteUiState {
  /** No route request is currently active. */
  data object Idle : RouteUiState

  /** A route request is in progress. */
  data object Loading : RouteUiState

  /**
   * A walking route was loaded successfully.
   *
   * @property route route geometry and travel metrics
   * @property destination artwork reached by the route
   * @author patrickmcdan
   */
  data class Success(val route: WalkingRoute, val destination: Artwork) : RouteUiState

  /** No route could be found to the requested artwork. */
  data object NoRoute : RouteUiState

  /** The user's current location is unavailable. */
  data object LocationUnavailable : RouteUiState

  /**
   * A route request failed.
   *
   * @property kind category of failure exposed to the UI
   * @property messageRes resource ID for the error message to display
   * @author patrickmcdan
   */
  data class Error(val kind: RouteErrorKind, @StringRes val messageRes: Int) : RouteUiState
}

/**
 * The part of the active walking route that is still ahead of the user.
 *
 * @property path remaining route geometry, starting at the user's projected position
 * @property remainingDistanceMeters length of path
 * @property remainingDurationSeconds walking time left, proportional to the remaining distance
 * @author patrickmcdan
 */
data class RouteProgressUiState(
    val path: List<Coordinate>,
    val remainingDistanceMeters: Double,
    val remainingDurationSeconds: Double,
)

/**
 * Categories of route failures that have different UI and retry behavior.
 *
 * @author patrickmcdan
 */
enum class RouteErrorKind(
    /**
     * Whether retrying the route request is useful for this error.
     *
     * @author patrickmcdan
     */
    val canRetry: Boolean
) {
  /** The route service could not be reached. */
  NETWORK(canRetry = true),

  /** The route service's short-lived rate limit was reached. */
  TEMPORARY_RATE_LIMIT(canRetry = true),

  /** The route service's daily rate limit was reached. */
  DAILY_RATE_LIMIT(canRetry = false),

  /** An unexpected route failure occurred. */
  GENERIC(canRetry = true),
}

/**
 * State of the "Recalculate route" action for the active route.
 *
 * @property isAvailable whether the user is off-route, so the button is shown
 * @property isLoading whether a recalculation request is in progress
 * @property isCoolingDown whether the minimum delay since the last request has not elapsed yet
 * @property error failure of the last recalculation, shown next to the still-visible route
 * @author patrickmcdan
 */
data class RouteRecalculationUiState(
    val isAvailable: Boolean = false,
    val isLoading: Boolean = false,
    val isCoolingDown: Boolean = false,
    val error: RouteUiState.Error? = null,
) {
  /** Whether a new recalculation may be started now. */
  val canRequest: Boolean
    get() = isAvailable && !isLoading && !isCoolingDown
}

internal fun isRouteInProgress(routeUiState: RouteUiState, hasArrived: Boolean): Boolean =
    when (routeUiState) {
      RouteUiState.Loading -> true
      is RouteUiState.Success -> !hasArrived
      else -> false
    }

/**
 * Provides the user location to the map screen.
 *
 * @param wikiDataRepository repository used to load nearby artworks
 * @param savedArtworksRepository repository used to load saved artworks
 * @param locationProvider optional test seam; when null, the production fused-location client is
 *   used
 * @author Felix Burchardt, patrickmcdan
 */
class MapViewModel(
    private val wikiDataRepository: WikiDataRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
    private val walkingRouteRepository: WalkingRouteRepository,
    private val locationProvider: LocationProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(MapViewUiState())
  private val _routeUiState = MutableStateFlow<RouteUiState>(RouteUiState.Idle)
  private val _dismissedGoogleMapsSuggestionsFlow = MutableStateFlow<Set<Coordinate>>(emptySet())
  private var routeRequestJob: Job? = null
  private var lastRouteArtwork: Artwork? = null
  private var pendingRouteArtwork: Artwork? = null
  private var locationFailed = false
  private var remoteArtworkLoadJob: Job? = null
  private var savedArtworkLoadJob: Job? = null
  private val _hasArrived = MutableStateFlow(false)

  private val isRouteActive: Boolean
    get() = isRouteInProgress(_routeUiState.value, _hasArrived.value)

  /** Exposes the latest map state for reactive UI rendering. */
  val uiStateFlow: StateFlow<MapViewUiState> = _uiState.asStateFlow()

  /** Exposes the current walking route request state. */
  val routeUiStateFlow: StateFlow<RouteUiState> = _routeUiState.asStateFlow()

  /**
   * Whether the user has reached the destination of the active route. Once true it stays true, so
   * GPS jitter cannot flip it back, until the route is closed or a new one is requested.
   */
  val hasArrived: StateFlow<Boolean> = _hasArrived.asStateFlow()

  /** Destinations whose long-walk Google Maps suggestion was dismissed for the current route. */
  val dismissedGoogleMapsSuggestionsFlow: StateFlow<Set<Coordinate>> =
      _dismissedGoogleMapsSuggestionsFlow.asStateFlow()

  /** Returns the current map state for synchronous consumers such as tests. */
  val uiState: MapViewUiState
    get() = _uiState.value

  /** Returns the current walking route state for synchronous consumers such as tests. */
  val routeUiState: RouteUiState
    get() = _routeUiState.value

  /**
   * Returns the current dismissed Google Maps suggestions state for synchronous consumers such as
   * tests.
   */
  val dismissedGoogleMapsSuggestions: Set<Coordinate>
    get() = _dismissedGoogleMapsSuggestionsFlow.value

  private val _routeProgressUiState = MutableStateFlow<RouteProgressUiState?>(null)
  private var routeProgress: RouteProgress? = null
  private var locationUpdatesJob: Job? = null

  private var offRouteUpdates = 0
  private var recalculationJob: Job? = null
  private var cooldownJob: Job? = null
  private val _recalculationUiState = MutableStateFlow(RouteRecalculationUiState())

  /** Exposes the remaining part of the active route, or null when no route is shown. */
  val routeProgressUiStateFlow: StateFlow<RouteProgressUiState?> =
      _routeProgressUiState.asStateFlow()

  /** State of the "Recalculate route" action. */
  val recalculationUiStateFlow: StateFlow<RouteRecalculationUiState> =
      _recalculationUiState.asStateFlow()

  /** Returns the remaining route for synchronous consumers such as tests. */
  val routeProgressUiState: RouteProgressUiState?
    get() = _routeProgressUiState.value

  /**
   * Trims the active route to the user's location, without calling the routing API again.
   *
   * @param location the user's latest location
   */
  private fun updateRouteProgress(location: UserLocation) {
    if (_hasArrived.value) return
    val success = _routeUiState.value as? RouteUiState.Success ?: return
    val route = success.route
    val path = route.path
    val progress =
        advanceProgress(path, Coordinate(location.latitude, location.longitude), routeProgress)
            ?: return
    routeProgress = progress
    val trimmed = trimPath(path, progress)
    val remaining = pathLengthMeters(trimmed)
    // Scale against the polyline length so distance and duration stay consistent with each other.
    val total = pathLengthMeters(path)
    val ratio = if (total > 0.0) (remaining / total).coerceIn(0.0, 1.0) else 0.0
    _routeProgressUiState.value =
        RouteProgressUiState(
            trimmed,
            remaining,
            route.duration.toDouble(DurationUnit.SECONDS) * ratio,
        )
    if (isAtDestination(success.destination, location)) markArrived()
  }

  /**
   * Hides the long-walk Google Maps suggestion for [destination] until the route is cleared.
   *
   * @param destination coordinate of the destination whose suggestion was dismissed
   * @author patrickmcdan
   */
  fun dismissGoogleMapsSuggestion(destination: Coordinate) {
    _dismissedGoogleMapsSuggestionsFlow.update { it + destination }
  }

  private fun isAtDestination(destination: Artwork, location: UserLocation): Boolean {
    val target = destination.location ?: return false
    // Straight line to the artwork: the route end can be snapped to a path some meters away.
    return distanceMeters(
        Coordinate(location.latitude, location.longitude),
        Coordinate(target.latitude, target.longitude),
    ) < ARRIVAL_THRESHOLD_METERS
  }

  private fun markArrived() {
    _hasArrived.value = true
    resetRecalculation()
    stopLocationUpdates()
  }

  private fun resetRouteProgress() {
    routeProgress = null
    _routeProgressUiState.value = null
    resetOffRoute()
  }

  /**
   * Starts continuous location updates, forwarding each one to [applyLocation].
   *
   * Calling it while updates are already running does nothing, so repeated lifecycle events cannot
   * create several collectors.
   *
   * @author patrickmcdan
   */
  fun startLocationUpdates() {
    if (_hasArrived.value) return
    if (locationUpdatesJob?.isActive == true) return
    locationUpdatesJob =
        viewModelScope.launchCatching(tag = TAG, onError = ::setLocationError) {
          locationProvider.locationUpdates().collect { applyLocation(it) }
        }
  }

  /**
   * Stops continuous location updates.
   *
   * @author patrickmcdan
   */
  fun stopLocationUpdates() {
    locationUpdatesJob?.cancel()
    locationUpdatesJob = null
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
        onError = ::setLocationPermissionError,
    ) {
      _uiState.update { it.copy(hasLocationPermission = granted) }
    }
  }

  /**
   * Updates the location shown on the map and searches for nearby artworks only when no custom
   * search origin is set.
   *
   * @param location Latest location reported by the device.
   * @author Felix Burchardt, patrickmcdan
   */
  fun updateUserLocation(location: UserLocation) {
    applyLocation(location)
    if (_uiState.value.searchOrigin == null) loadRemoteArtworks(location.toCoordinate())
  }

  /**
   * Stores [location] and refreshes what depends on it (route progress, pending route), without
   * searching for artworks. Live updates use it directly: the artworks around the start of the
   * route are already loaded, and one Wikidata request per fix hits the rate limit.
   */
  private fun applyLocation(location: UserLocation) {
    _uiState.update { it.copy(userLocation = location, errorMsg = null) }
    locationFailed = false
    updateRouteProgress(location)
    trackOffRoute()
    pendingRouteArtwork?.let { artwork ->
      pendingRouteArtwork = null
      startRouteRequest(artwork, location)
    }
  }

  /** Counts consecutive off-route fixes; a single fix back on the route starts over. */
  private fun trackOffRoute() {
    if (_hasArrived.value) return
    val offRouteMeters = routeProgress?.offRouteMeters
    if (offRouteMeters == null || offRouteMeters <= OFF_ROUTE_THRESHOLD_METERS) {
      resetOffRoute()
      return
    }
    offRouteUpdates++
    if (offRouteUpdates >= OFF_ROUTE_UPDATES_REQUIRED) {
      _recalculationUiState.update { it.copy(isAvailable = true) }
    }
  }

  /**
   * Hides the button and drops a stale failure. An in-flight recalculation is not cancelled: its
   * request is already sent, so its response still replaces the route, and the cooldown keeps
   * running. Closing the route or requesting another one cancels it, see [resetRecalculation].
   */
  private fun resetOffRoute() {
    offRouteUpdates = 0
    _recalculationUiState.update { it.copy(isAvailable = false, error = null) }
  }

  /** Cancels any recalculation and forgets its cooldown, for when the route itself goes away. */
  private fun resetRecalculation() {
    recalculationJob?.cancel()
    recalculationJob = null
    cooldownJob?.cancel()
    cooldownJob = null
    offRouteUpdates = 0
    _recalculationUiState.value = RouteRecalculationUiState()
  }

  /**
   * Requests a new walking route from the user's current location to the active route's
   * destination. The current route stays displayed until the new one arrives, and a failure leaves
   * it untouched. Does nothing unless the user is off-route and no request or cooldown is running.
   *
   * @author patrickmcdan
   */
  fun recalculateRoute() {
    if (!_recalculationUiState.value.canRequest) return
    val success = _routeUiState.value as? RouteUiState.Success ?: return
    val origin = uiState.userLocation ?: return
    val target = success.destination.location ?: return
    startRecalculationCooldown()
    _recalculationUiState.update { it.copy(isLoading = true, isCoolingDown = true, error = null) }
    recalculationJob =
        viewModelScope.launchCatching(tag = TAG, onError = ::setRecalculationError) {
          val route =
              walkingRouteRepository.getWalkingRoute(
                  origin = Coordinate(origin.latitude, origin.longitude),
                  destination = Coordinate(target.latitude, target.longitude),
              )
          _routeUiState.value = RouteUiState.Success(route, success.destination)
          // Progress belongs to the old path: start over on the new one.
          resetRouteProgress()
          _recalculationUiState.update { it.copy(isLoading = false) }
          uiState.userLocation?.let { updateRouteProgress(it) }
        }
  }

  private fun startRecalculationCooldown() {
    cooldownJob?.cancel()
    cooldownJob =
        viewModelScope.launchCatching(
            tag = TAG,
            // Fail open: a broken timer must not leave the button disabled for good.
            onError = { _recalculationUiState.update { it.copy(isCoolingDown = false) } },
        ) {
          delay(RECALCULATE_COOLDOWN_MS.milliseconds)
          _recalculationUiState.update { it.copy(isCoolingDown = false) }
        }
  }

  private fun setRecalculationError(error: AppException) {
    // "No route" is not a RouteUiState.Error, but here it must still be shown as one.
    val routeError =
        routeStateFor(error) as? RouteUiState.Error
            ?: RouteUiState.Error(RouteErrorKind.GENERIC, error.toMessageRes())
    // If the user is back on the route meanwhile, the failure is no longer relevant.
    _recalculationUiState.update {
      it.copy(isLoading = false, error = if (it.isAvailable) routeError else null)
    }
  }

  /**
   * Loads artworks located near [center].
   *
   * @param center center of the geographic artwork search
   * @author Felix Burchardt
   */
  private fun loadRemoteArtworks(center: Coordinate) {
    remoteArtworkLoadJob?.cancel()

    val radiusKm = _uiState.value.remoteArtworkSearchRadiusKm

    _uiState.update { it.copy(isLoadingRemoteArtworks = true) }

    remoteArtworkLoadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = ::setRemoteArtworksError,
        ) {
          val artworks =
              wikiDataRepository.getArtworksNearLocation(
                  searchArea =
                      SearchArea(
                          latitude = center.latitude,
                          longitude = center.longitude,
                          radiusKm = radiusKm,
                      ),
                  limit = C.LocationBasedArtworkDefaults.SEARCH_LIMIT,
              )

          _uiState.update {
            it.copy(
                remoteArtworks = artworks,
                isLoadingRemoteArtworks = false,
            )
          }
        }
  }

  private fun setRemoteArtworksError(error: AppException) {
    _uiState.update { it.copy(isLoadingRemoteArtworks = false) }
    setRepositoryError(error)
  }

  private fun reloadRemoteArtworks() {
    val origin = _uiState.value.searchOrigin ?: _uiState.value.userLocation?.toCoordinate()

    if (origin == null) {
      remoteArtworkLoadJob?.cancel()
      _uiState.update { it.copy(isLoadingRemoteArtworks = false) }
      return
    }

    loadRemoteArtworks(origin)
  }

  /**
   * Sets [origin] as the center for nearby artwork searches, stops following the user, and reloads
   * remote artworks. Does nothing while a route is active.
   *
   * @param origin coordinate around which artworks should be searched
   * @return true if the origin was set, or false if a route is active
   * @author IJJA3141
   */
  fun setSearchOrigin(origin: Coordinate): Boolean {
    if (isRouteActive) return false

    clearRoute()

    _uiState.update {
      it.copy(
          searchOrigin = origin,
          remoteArtworks = emptyList(),
          isFollowingUser = false,
          pendingSearchAreaFit = SearchAreaFit(origin, it.remoteArtworkSearchRadiusKm),
      )
    }

    loadRemoteArtworks(origin)
    return true
  }

  /**
   * Clears the custom search origin and resumes searching around the user. If no custom origin is
   * set, the current state is left unchanged. Does nothing while a route is active.
   *
   * @return true if the origin was reset or already clear, or false if a route is active
   * @author IJJA3141
   */
  fun resetSearchOrigin(): Boolean {
    if (isRouteActive) return false
    if (_uiState.value.searchOrigin == null) return true

    _uiState.update {
      it.copy(
          searchOrigin = null,
          remoteArtworks = emptyList(),
          remoteArtworkSearchRadiusKm = C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM,
      )
    }

    followUser()
    reloadRemoteArtworks()
    return true
  }

  /**
   * Sets the nearby artwork search radius, clamped to the allowed range, and reloads remote
   * artworks if the effective value changes. Does nothing while a route is active.
   *
   * @param km requested search radius in kilometers
   * @return true if the radius was accepted, including when unchanged, or false if a route is
   *   active
   * @author IJJA3141
   */
  fun setSearchRadiusKm(km: Double): Boolean {
    if (isRouteActive) return false

    val clamped =
        km.coerceIn(
            C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM,
            C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM,
        )

    if (clamped == _uiState.value.remoteArtworkSearchRadiusKm) return true

    _uiState.update { state ->
      state.copy(
          remoteArtworkSearchRadiusKm = clamped,
          remoteArtworks = emptyList(),
          pendingSearchAreaFit =
              state.searchCircleCenter?.let { SearchAreaFit(it, clamped) }
                  ?: state.pendingSearchAreaFit,
      )
    }

    reloadRemoteArtworks()
    return true
  }

  /**
   * Loads the artworks saved by the user and updates the map state.
   *
   * @author 5kyPhy
   */
  fun loadSavedArtworks() {
    savedArtworkLoadJob?.cancel()
    savedArtworkLoadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = ::setSavedArtworksError,
        ) {
          val savedArtworks = savedArtworksRepository.getSavedArtworks()
          _uiState.update { state ->
            state.copy(
                savedArtworks = savedArtworks,
            )
          }
        }
  }

  private fun setRepositoryError(error: AppException) {
    _uiState.update { it.copy(errorMsg = error.toMessageRes()) }
  }

  private fun setSavedArtworksError(error: AppException) {
    if (error is AppException.Unauthorized) {
      _uiState.update { it.copy(savedArtworks = emptyList()) }
    } else {
      setRepositoryError(error)
    }
  }

  /**
   * Records an error encountered while reading the device location.
   *
   * @param error location failure classified by the AppException framework.
   * @author 5kyPhy, patrickmcdan
   */
  fun setLocationError(error: AppException) {
    locationFailed = true
    _uiState.update { it.copy(errorMsg = error.toMessageRes()) }
    if (pendingRouteArtwork != null) {
      pendingRouteArtwork = null
      _routeUiState.value = RouteUiState.LocationUnavailable
    }
  }

  /**
   * Records that location permission is unavailable.
   *
   * @author 5kyPhy, patrickmcdan
   */
  fun setLocationPermissionError(error: AppException) {
    setLocationError(error)
  }

  /**
   * Selects [artwork] on the map without starting a route.
   *
   * The artwork the user is already routed to is a no-op: tapping a pin must not end the navigation
   * the route card is describing. A selected artwork that is not being routed to clears on a second
   * tap. Selecting a different artwork clears the route that belonged to the previous selection, so
   * the card and the drawn route always describe the same artwork.
   *
   * @param artwork artwork whose card should be shown
   * @author timo-by
   */
  fun selectArtwork(artwork: Artwork) {
    if (isRoutingTo(artwork)) return
    if (_uiState.value.selectedArtwork?.uid == artwork.uid) {
      clearRoute()
      return
    }
    if (_routeUiState.value != RouteUiState.Idle) {
      clearRoute()
    }
    selectAndFocus(artwork)
  }

  /**
   * Focuses [artwork] on the map without toggling: unlike [selectArtwork], asking for the artwork
   * that is already selected keeps it selected, and moves the camera to it.
   *
   * @param artwork artwork whose card should be shown
   * @author 5kyPhy
   */
  fun focusArtwork(artwork: Artwork) {
    if (isRoutingTo(artwork)) {
      // Keep the route; just bring the artwork into view.
      selectAndFocus(artwork, retainAsMapMarker = true)
      return
    }
    if (_routeUiState.value != RouteUiState.Idle) clearRoute()
    selectAndFocus(artwork, retainAsMapMarker = true)
  }

  /**
   * Clears the selected artwork, if any, without affecting the route.
   *
   * @author 5kyPhy
   */
  fun unselectArtwork() {
    if (_routeUiState.value != RouteUiState.Idle) return
    _uiState.update { it.copy(selectedArtwork = null) }
  }

  /**
   * Starts a route to the currently selected artwork, when one is selected.
   *
   * @author timo-by
   */
  fun navigateToSelectedArtwork() {
    _uiState.value.selectedArtwork?.let(::loadRouteTo)
  }

  /**
   * Clears the selected artwork when the map background is tapped.
   *
   * A plain selection is cleared on its own. In the no-route, location-unavailable and error states
   * the tap behaves like X and clears the selection with the message card, because nothing is being
   * navigated to. A route that is loading or shown keeps its card: a stray tap must not end the
   * navigation.
   *
   * @author timo-by
   */
  fun dismissSelectedArtwork() {
    when (_routeUiState.value) {
      RouteUiState.Idle -> _uiState.update { it.copy(selectedArtwork = null) }
      RouteUiState.Loading,
      is RouteUiState.Success -> return
      else -> clearRoute()
    }
  }

  /**
   * Loads a walking route from the user's current location to an artwork.
   *
   * @param artwork destination artwork
   * @author patrickmcdan
   */
  fun loadRouteTo(artwork: Artwork) {
    selectAndFocus(artwork)
    if (isRoutingTo(artwork)) return
    requestRoute(artwork)
  }

  private fun isRoutingTo(artwork: Artwork): Boolean =
      when (val state = _routeUiState.value) {
        // After arrival the card is stale: asking for the same artwork again starts a new route.
        is RouteUiState.Success -> state.destination.uid == artwork.uid && !_hasArrived.value
        RouteUiState.Loading -> lastRouteArtwork?.uid == artwork.uid
        else -> false
      }

  private fun requestRoute(artwork: Artwork) {
    // Tracking stops on arrival, so the stored location is where the user arrived, not where they
    // are now: wait for a fresh fix instead of requesting a route from it.
    val wasArrived = _hasArrived.value
    lastRouteArtwork = artwork
    routeRequestJob?.cancel()
    resetRouteProgress()
    resetRecalculation()
    _hasArrived.value = false
    pendingRouteArtwork = null
    _routeUiState.value = RouteUiState.Loading
    val userLocation = uiState.userLocation.takeUnless { wasArrived }
    when {
      userLocation != null -> startRouteRequest(artwork, userLocation)
      locationFailed -> _routeUiState.value = RouteUiState.LocationUnavailable
      else -> pendingRouteArtwork = artwork
    }
  }

  /**
   * Re-requests the last artwork passed to [requestRoute], when one exists.
   *
   * @author patrickmcdan
   */
  fun retryRoute() {
    lastRouteArtwork?.let(::requestRoute)
  }

  /**
   * Cancels any active walking route request, clears its state and clears the selected artwork.
   *
   * @author patrickmcdan
   */
  fun clearRoute() {
    routeRequestJob?.cancel()
    routeRequestJob = null
    pendingRouteArtwork = null
    lastRouteArtwork = null
    resetRouteProgress()
    resetRecalculation()
    _hasArrived.value = false
    stopLocationUpdates()
    _routeUiState.value = RouteUiState.Idle
    _dismissedGoogleMapsSuggestionsFlow.value = emptySet()
    _uiState.update { it.copy(selectedArtwork = null) }
  }

  private fun startRouteRequest(artwork: Artwork, userLocation: UserLocation) {
    routeRequestJob =
        viewModelScope.launchCatching(
            tag = MapViewModel::class.java.simpleName,
            onError = ::setRouteError,
        ) {
          // Safety net only: entry points should never pass an artwork without a
          // location. If it happens anyway, "no route" is accurate and there is
          // nothing for the user to retry.
          val destination =
              artwork.location
                  ?: run {
                    _routeUiState.value = RouteUiState.NoRoute
                    return@launchCatching
                  }
          val route =
              walkingRouteRepository.getWalkingRoute(
                  origin = Coordinate(userLocation.latitude, userLocation.longitude),
                  destination = Coordinate(destination.latitude, destination.longitude),
              )
          _routeUiState.value = RouteUiState.Success(route, artwork)
          uiState.userLocation?.let { updateRouteProgress(it) }
        }
  }

  private fun routeStateFor(error: AppException): RouteUiState =
      when (error) {
        is AppException.NotFound -> RouteUiState.NoRoute
        is AppException.Network ->
            RouteUiState.Error(RouteErrorKind.NETWORK, messageRes = error.toMessageRes())
        is AppException.RateLimited ->
            RouteUiState.Error(
                if (error.isTransient) RouteErrorKind.TEMPORARY_RATE_LIMIT
                else RouteErrorKind.DAILY_RATE_LIMIT,
                messageRes = error.toMessageRes(),
            )
        else -> RouteUiState.Error(RouteErrorKind.GENERIC, messageRes = error.toMessageRes())
      }

  private fun setRouteError(error: AppException) {
    _routeUiState.value = routeStateFor(error)
  }

  /**
   * Acquires the current device location and updates the map state.
   *
   * @author 5kyPhy
   */
  fun acquireLocation() {
    locationFailed = false
    viewModelScope.launchCatching(
        tag = TAG,
        onError = ::setLocationError,
    ) {
      val location = locationProvider.getUserLocation()
      updateUserLocation(UserLocation(location.latitude, location.longitude))
    }
  }

  /**
   * Remembers where the camera was, so returning to the map doesn't reset it.
   *
   * @param camera the camera position after the user moved it
   * @author 5kyPhy
   */
  fun onCameraSettled(camera: MapCamera) {
    _uiState.update { it.copy(lastCamera = camera) }
  }

  /**
   * Stops the camera from following the device location (the user moved the map).
   *
   * @author 5kyPhy
   */
  fun stopFollowingUser() {
    _uiState.update { if (it.isFollowingUser) it.copy(isFollowingUser = false) else it }
  }

  /**
   * Follows the device location again and moves the camera to it right away.
   *
   * @author 5kyPhy
   */
  fun followUser() {
    _uiState.update { state ->
      state.copy(
          isFollowingUser = true,
      )
    }
  }

  /**
   * Consumes the pending camera, removing it from the UI state.
   *
   * @author 5kyPhy
   */
  fun consumePendingCamera() {
    _uiState.update { it.copy(pendingCamera = null) }
  }

  /**
   * Consumes [request] only if it is still the pending search-area fit.
   *
   * @param request fit request that has completed
   * @author IJJA3141
   */
  fun consumeSearchAreaFit(request: SearchAreaFit) {
    _uiState.update {
      if (it.pendingSearchAreaFit == request) it.copy(pendingSearchAreaFit = null) else it
    }
  }

  /**
   * Selects [artwork], stops following the user and asks the camera to move to it.
   *
   * @param artwork artwork whose card should be shown
   * @author 5kyPhy
   */
  private fun selectAndFocus(artwork: Artwork, retainAsMapMarker: Boolean = false) {
    _uiState.update {
      it.copy(
          selectedArtwork = artwork,
          focusedArtwork = if (retainAsMapMarker) artwork else it.focusedArtwork,
          isFollowingUser = false,
          pendingCamera =
              artwork.location?.let { l ->
                MapCamera(l.latitude, l.longitude, C.Constants.USER_LOCATION_ZOOM)
              },
      )
    }
  }

  companion object {
    private var TAG = MapViewModel::class.java.simpleName

    internal fun UserLocation.toCoordinate() = Coordinate(latitude, longitude)

    /**
     * Creates a factory for a map ViewModel with its repository dependencies.
     *
     * @param wikiDataRepository repository used for artwork data
     * @param savedArtworksRepository repository used for saved artworks
     * @return factory that creates [MapViewModel] instances
     * @author 5kyPhy
     */
    fun provideFactory(
        wikiDataRepository: WikiDataRepository,
        savedArtworksRepository: SavedArtworksRepository,
        walkingRouteRepository: WalkingRouteRepository,
        locationProvider: LocationProvider,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(MapViewModel::class.java)) {
              return MapViewModel(
                  wikiDataRepository,
                  savedArtworksRepository,
                  walkingRouteRepository,
                  locationProvider,
              )
                  as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
