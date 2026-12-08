// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.UserLocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.Location
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.ArtworkImage
import com.artista.artista.ui.error.toMessageRes
import com.artista.artista.ui.location.UserLocationPermission
import com.artista.artista.ui.location.hasUserLocationPermissions
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.shared.ArtworkMarker
import com.artista.artista.ui.shared.MarkerType
import com.artista.artista.ui.shared.animateOrMoveTo
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraMoveStartedReason
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.seconds

/**
 * Contains test tags used by the map screen.
 *
 * @author 5kyPhy, patrickmcdan
 */
object MapScreenTestTags {
  /** Tag identifying the Google Map surface. */
  const val MAP = "map_surface"

  /** Tag identifying the walking route summary card. */
  const val ROUTE_SUMMARY_CARD = "map_route_summary_card"

  /** Tag identifying the walking route summary text. */
  const val ROUTE_SUMMARY = "map_route_summary"

  /** Tag identifying the walking route close button. */
  const val ROUTE_CLOSE_BUTTON = "map_route_close_button"

  /** Tag identifying the walking route loading state. */
  const val ROUTE_LOADING = "map_route_loading"

  /** Tag identifying the no-route informational state. */
  const val ROUTE_NO_ROUTE = "map_route_no_route"
  /** Tag identifying the recalculate route button. */
  const val ROUTE_RECALCULATE_BUTTON = "map_route_recalculate_button"
  /** Tag identifying the recalculate route error state. */
  const val ROUTE_RECALCULATE_ERROR = "map_route_recalculate_error"

  /** Tag identifying the unavailable-location state. */
  const val ROUTE_LOCATION_UNAVAILABLE = "map_route_location_unavailable"

  /** Tag identifying the walking route error state. */
  const val ROUTE_ERROR = "map_route_error"

  /** Tag identifying the long-walk Google Maps suggestion. */
  const val ROUTE_GOOGLE_MAPS_CARD = "map_route_google_maps_card"

  /** Tag identifying the Google Maps directions action. */
  const val ROUTE_GOOGLE_MAPS_BUTTON = "map_route_google_maps_button"

  /** Tag identifying the button that dismisses the long-walk suggestion. */
  const val ROUTE_GOOGLE_MAPS_DISMISS_BUTTON = "map_route_google_maps_dismiss_button"

  /** Tag identifying the walking route retry button. */
  const val ROUTE_RETRY_BUTTON = "map_route_retry_button"

  /** Tag identifying the selected-artwork card. */
  const val ARTWORK_CARD = "map_artwork_card"

  /** Tag identifying the selected artwork's name in the card. */
  const val ARTWORK_CARD_NAME = "map_artwork_card_name"

  /** Tag identifying the selected artwork's image in the card. */
  const val ARTWORK_CARD_IMAGE = "map_artwork_card_image"

  /** Tag identifying the clickable card wrapping the image. */
  const val ARTWORK_CARD_IMAGE_WRAPPER = "map_artwork_card_image_wrapper"

  /** Tag identifying the fallback shown while an artwork image loads or fails. */
  const val ARTWORK_CARD_IMAGE_FALLBACK = "map_artwork_card_image_fallback"

  /** Tag identifying the compact placeholder shown when an artwork has no image URL. */
  const val ARTWORK_CARD_IMAGE_PLACEHOLDER = "map_artwork_card_image_placeholder"

  /** Tag identifying the clickable card wrapping the placeholder image. */
  const val ARTWORK_CARD_IMAGE_PLACEHOLDER_WRAPPER = "map_artwork_card_image_placeholder_wrapper"

  /** Tag identifying the send action on the selected-artwork card. */
  const val ARTWORK_CARD_SEND = "map_artwork_card_send"

  /** Tag identifying the dismiss action on the selected-artwork card. */
  const val ARTWORK_CARD_DISMISS = "map_artwork_card_dismiss"

  /** Tag identifying the map's recenter action. */
  const val RECENTER_BUTTON = "map_recenter_button"

  /** Tag identifying the go to details action on the selected-artwork card. */
  const val ARTWORK_CARD_DETAILS = "map_artwork_details_button"

  /** Tag identifying the search area card. */
  const val SEARCH_AREA_CARD = "map_search_area_card"

  /** Tag identifying the search radius slider. */
  const val SEARCH_RADIUS_SLIDER = "map_search_radius_slider"

  /** Tag identifying the search radius label. */
  const val SEARCH_RADIUS_LABEL = "map_search_radius_label"

  /** Tag identifying the reset search origin button. */
  const val SEARCH_ORIGIN_RESET_BUTTON = "map_search_origin_reset_button"

  /** Tag identifying the search area loading indicator. */
  const val SEARCH_AREA_PROGRESS = "map_search_area_progress"

  /** Tag identifying the custom search origin marker. */
  const val SEARCH_ORIGIN_MARKER = "map_search_origin_marker"

  /**
   * Returns the tag identifying the artworkMarker of a specific artwork.
   *
   * @param markerType [MarkerType] source represented by the marker.
   * @param artworkId the UID of the associated artwork
   */
  fun getArtworkMarkerTestTag(markerType: MarkerType, artworkId: ArtworkId): String {
    return when (markerType) {
      MarkerType.SavedArtwork -> "map_saved_artwork_marker_$artworkId"
      MarkerType.RemoteArtwork -> "map_remote_artwork_marker_$artworkId"
    }
  }
}

/**
 * Removes remote artworks that are already represented by saved markers.
 *
 * @param savedArtworks artworks that must use the saved marker style
 * @param remoteArtworks artworks returned by the remote repository
 * @return remote artworks that do not have a saved counterpart
 * @author Copilot
 */
internal fun remoteArtworksNotSaved(
    savedArtworks: List<Artwork>,
    remoteArtworks: List<Artwork>,
): List<Artwork> {
  val savedArtworkIds = savedArtworks.map { it.uid }.toSet()
  return remoteArtworks.filterNot { it.uid in savedArtworkIds }
}

/**
 * Returns the focused artwork only when it is not already represented by another marker.
 *
 * @param focusedArtwork artwork requested from another screen
 * @param savedArtworks artworks already displayed with the saved marker style
 * @param remoteArtworks artworks already displayed with the remote marker style
 * @return the artwork to display as a fallback marker, or null when already displayed
 * @author 5kyPhy
 */
internal fun focusedArtworkNotDisplayed(
    focusedArtwork: Artwork?,
    savedArtworks: List<Artwork>,
    remoteArtworks: List<Artwork>,
): Artwork? {
  val displayedArtworkIds = (savedArtworks + remoteArtworks).map { it.uid }.toSet()
  return focusedArtwork?.takeUnless { it.uid in displayedArtworkIds }
}

/**
 * Displays a map centered on the user's current position.
 *
 * @param mapViewModel ViewModel containing the latest user location.
 * @param onNavigationBarTabSelected called when a navigation bar tab is selected
 * @param onDetailsButtonClicked called when the selected artwork's details button, the displayed
 *   image, it's fallback or the image placeholder is pressed
 * @param hasLocationPermissions returns true when the user has granted location permissions. Made
 *   injectable for testing and should not be changed for production.
 * @author 5kyPhy, patrickmcdan
 */
@Composable
fun MapScreen(
    mapViewModel: MapViewModel,
    onNavigationBarTabSelected: (Tab) -> Unit = {},
    onDetailsButtonClicked: (Artwork) -> Unit = {},
    hasLocationPermissions: (Context) -> Boolean = ::hasUserLocationPermissions,
) {
  val uiState by mapViewModel.uiStateFlow.collectAsStateWithLifecycle()
  val routeUiState by mapViewModel.routeUiStateFlow.collectAsStateWithLifecycle()
  val routeProgressUiState by mapViewModel.routeProgressUiStateFlow.collectAsStateWithLifecycle()
  val recalculationUiState by mapViewModel.recalculationUiStateFlow.collectAsStateWithLifecycle()
  val dismissedGoogleMapsSuggestions by
      mapViewModel.dismissedGoogleMapsSuggestionsFlow.collectAsStateWithLifecycle()
  val hasArrived by mapViewModel.hasArrived.collectAsStateWithLifecycle()
  val isRouteActive = routeUiState is RouteUiState.Success && !hasArrived

  val haptic = LocalHapticFeedback.current
  val searchLockedMessage = stringResource(R.string.map_search_locked_by_route)
  val originMarkerDescription = stringResource(R.string.map_search_origin_marker)
  val circleStrokePx = with(LocalDensity.current) { Dimensions.mapSearchCircleStrokeWidth.toPx() }
  // Dragging only moves the circle; the ViewModel (and Wikidata) is hit on release.
  var draftRadiusKm by
      remember(uiState.remoteArtworkSearchRadiusKm) {
        mutableFloatStateOf(uiState.remoteArtworkSearchRadiusKm.toFloat())
      }
  val circleCenter = searchCircleCenter(uiState.searchOrigin, uiState.userLocation)
  var searchAreaFitSequence by remember { mutableIntStateOf(0) }
  var pendingSearchAreaFit by remember { mutableStateOf<SearchAreaFitRequest?>(null) }
  fun requestSearchAreaFit(center: Coordinate, radiusKm: Double) {
    searchAreaFitSequence++
    pendingSearchAreaFit =
        SearchAreaFitRequest(searchAreaFitSequence, searchCircleBounds(center, radiusKm))
  }

  val context = LocalContext.current
  val userLocation = uiState.userLocation
  val mapStyle = remember { MapStyleOptions(MAP_STYLE_JSON) }
  val cameraPositionState = rememberCameraPositionState {
    position =
        uiState.lastCamera?.let {
          CameraPosition.fromLatLngZoom(LatLng(it.latitude, it.longitude), it.zoom)
        } ?: cameraPositionFor(userLocation)
  }

  var locationAcquisitionRequested by remember { mutableStateOf(false) }

  // Show location errors after permission or acquisition failures.
  val errorMessageResId = mapViewModel.uiState.errorMsg
  val errorMessage = errorMessageResId?.let { stringResource(it) }

  UserLocationPermission(
      onPermissionResult = { granted ->
        mapViewModel.handleLocationPermissionResult(granted)
        if (
            granted && (!locationAcquisitionRequested || mapViewModel.uiState.userLocation == null)
        ) {
          locationAcquisitionRequested = true
          mapViewModel.acquireLocation()
        } else if (!granted) {
          mapViewModel.setLocationPermissionError(AppException.PermissionsError())
        }
      },
      hasPermissions = hasLocationPermissions,
      requestOnStart = false,
  )

  LifecycleStartEffect(mapViewModel) {
    mapViewModel.loadSavedArtworks()
    onStopOrDispose {}
  }

  // Keyed on route and permission, so tracking runs only while a route is shown and the screen is
  // started, and is stopped on route close, backgrounding or leaving composition.
  LifecycleStartEffect(isRouteActive, hasLocationPermissions) {
    if (isRouteActive && hasLocationPermissions(context)) mapViewModel.startLocationUpdates()
    onStopOrDispose { mapViewModel.stopLocationUpdates() }
  }

  LaunchedEffect(errorMessage) {
    errorMessage?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
  }

  // Follow the device while following is on. On first launch this also covers the case where the
  // location arrives after the map is already shown.
  LaunchedEffect(userLocation, uiState.isFollowingUser) {
    if (uiState.isFollowingUser && userLocation != null) {
      cameraPositionState.animateOrMoveTo(cameraPositionFor(userLocation))
    }
  }

  // One-shot camera requests (pin tap, "show on map", route start, recenter).
  LaunchedEffect(uiState.pendingCamera) {
    val request = uiState.pendingCamera ?: return@LaunchedEffect
    try {
      cameraPositionState.animateOrMoveTo(
          CameraPosition.fromLatLngZoom(LatLng(request.latitude, request.longitude), request.zoom)
      )
    } finally {
      // Consumed only after the animation, because consuming resets this effect's key and would
      // cancel the animation. In `finally` so a user gesture that cancels the animation doesn't
      // leave a stale request that jumps the camera when you return to the map. The equality
      // check keeps a newer request, which is what cancelled this one, from being consumed.
      if (uiState.pendingCamera == request) mapViewModel.consumePendingCamera()
    }
  }

  // A user gesture turns following off; a settled camera is remembered for the next visit.
  LaunchedEffect(cameraPositionState) {
    snapshotFlow { cameraPositionState.isMoving }
        .collect { moving ->
          if (moving) {
            if (cameraPositionState.cameraMoveStartedReason == CameraMoveStartedReason.GESTURE) {
              mapViewModel.stopFollowingUser()
            }
          } else {
            mapViewModel.onCameraSettled(cameraPositionState.position.toMapCamera())
          }
        }
  }
  DisposableEffect(cameraPositionState) {
    onDispose { mapViewModel.onCameraSettled(cameraPositionState.position.toMapCamera()) }
  }

  var mapSize by remember { mutableStateOf(IntSize.Zero) }

  Box(modifier = Modifier.fillMaxSize().onSizeChanged { mapSize = it }) {
    var mapLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(mapLoaded, mapSize, routeUiState) {
      val success = routeUiState as? RouteUiState.Success
      // Google Maps throws if the view is smaller than twice the padding, which happens
      // when the route arrives before the map has been laid out.
      if (!mapLoaded || success == null || mapSize.width <= 0 || mapSize.height <= 0) {
        return@LaunchedEffect
      }
      val bounds =
          routeBounds(success.route.path, uiState.userLocation, success.destination)
              ?: return@LaunchedEffect
      val padding =
          minOf(Dimensions.MAP_ROUTE_CAMERA_PADDING, minOf(mapSize.width, mapSize.height) / 4)
      cameraPositionState.animate(CameraUpdateFactory.newLatLngBounds(bounds, padding))
    }

    LaunchedEffect(mapLoaded, mapSize, pendingSearchAreaFit) {
      val request = pendingSearchAreaFit ?: return@LaunchedEffect
      if (!mapLoaded || mapSize.width <= 0 || mapSize.height <= 0) return@LaunchedEffect
      val padding =
          minOf(Dimensions.MAP_ROUTE_CAMERA_PADDING, minOf(mapSize.width, mapSize.height) / 4)
      try {
        cameraPositionState.animate(
            CameraUpdateFactory.newLatLngBounds(request.bounds, padding),
        )
      } finally {
        if (pendingSearchAreaFit == request) pendingSearchAreaFit = null
      }
    }

    GoogleMap(
        modifier = Modifier.fillMaxSize().testTag(MapScreenTestTags.MAP),
        cameraPositionState = cameraPositionState,
        onMapLoaded = { mapLoaded = true },
        onMapClick = { mapViewModel.dismissSelectedArtwork() },
        onMapLongClick = { latLng ->
          val origin = Coordinate(latLng.latitude, latLng.longitude)
          val accepted = mapViewModel.setSearchOrigin(origin)
          if (accepted) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            requestSearchAreaFit(origin, uiState.remoteArtworkSearchRadiusKm)
          } else {
            Toast.makeText(context, searchLockedMessage, Toast.LENGTH_SHORT).show()
          }
        },
        properties =
            MapProperties(
                isMyLocationEnabled = uiState.hasLocationPermission,
                mapStyleOptions = mapStyle,
            ),
        uiSettings =
            MapUiSettings(
                mapToolbarEnabled = false,
                // The app draws its own recenter control; Google's sits under the artwork card.
                myLocationButtonEnabled = false,
                zoomControlsEnabled = false,
            ),
        contentPadding =
            PaddingValues(
                bottom =
                    Dimensions.bottomMapToolBarPadding +
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                top = Dimensions.topMapToolBarPadding,
            ),
    ) {
      circleCenter?.let { center ->
        Circle(
            center = LatLng(center.latitude, center.longitude),
            radius = searchRadiusMeters(draftRadiusKm),
            fillColor = ArtistaColors.Primary.copy(alpha = 0.08f),
            strokeColor = ArtistaColors.Primary.copy(alpha = 0.45f),
            strokeWidth = circleStrokePx,
            clickable = false, // taps and long-presses fall through to the map
        )
      }
      uiState.searchOrigin?.let { origin ->
        val originState =
            remember(origin) { MarkerState(LatLng(origin.latitude, origin.longitude)) }
        val originIcon = remember {
          BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
        }
        Marker(
            tag = MapScreenTestTags.SEARCH_ORIGIN_MARKER,
            state = originState,
            icon = originIcon,
            contentDescription = originMarkerDescription,
            onClick = { true }, // no info window, and a tap doesn't select anything
        )
      }
      uiState.savedArtworks.forEach { artwork ->
        DisplayArtworkMarker(artwork, mapViewModel::selectArtwork, MarkerType.SavedArtwork)
      }
      val remoteArtworks = remoteArtworksNotSaved(uiState.savedArtworks, uiState.remoteArtworks)
      remoteArtworks.forEach { artwork ->
        DisplayArtworkMarker(artwork, mapViewModel::selectArtwork, MarkerType.RemoteArtwork)
      }
      val focusedArtwork =
          focusedArtworkNotDisplayed(
              uiState.focusedArtwork,
              uiState.savedArtworks,
              remoteArtworks,
          )
      focusedArtwork?.let {
        DisplayArtworkMarker(it, mapViewModel::selectArtwork, MarkerType.RemoteArtwork)
      }

      val success = routeUiState as? RouteUiState.Success
      success?.let { routeState ->
        // Fall back to the full path until the first progress is computed.
        val path = routeProgressUiState?.path ?: routeState.route.path
        if (path.isNotEmpty() && !hasArrived) {
          Polyline(
              points = path.map { LatLng(it.latitude, it.longitude) },
              color = ArtistaColors.Primary,
              width = Dimensions.POLY_LINE_WIDTH,
          )
        }
        // Ensure the destination artwork is displayed if it's not already shown
        val displayedArtworkIds =
            (uiState.savedArtworks + remoteArtworks + listOfNotNull(focusedArtwork))
                .map { it.uid }
                .toSet()
        if (
            routeState.destination.uid !in displayedArtworkIds &&
                routeState.destination.location != null
        ) {
          DisplayArtworkMarker(
              routeState.destination,
              mapViewModel::selectArtwork,
              MarkerType.RemoteArtwork,
          )
        }
      }
    }

    if (userLocation != null) {
      MapRecenterButton(
          onClick = mapViewModel::followUser,
          modifier =
              Modifier.align(Alignment.BottomEnd)
                  .padding(
                      end = Dimensions.mapRecenterButtonEndPadding,
                      bottom =
                          Dimensions.mapRecenterButtonBottomPadding +
                              WindowInsets.navigationBars
                                  .asPaddingValues()
                                  .calculateBottomPadding(),
                  ),
      )
    }

    RouteOverlay(
        routeUiState = routeUiState,
        routeProgressUiState = routeProgressUiState,
        selectedArtwork = uiState.selectedArtwork,
        onNavigate = mapViewModel::navigateToSelectedArtwork,
        onOpenGoogleMaps = { destination -> openGoogleMaps(context, destination) },
        dismissedGoogleMapsSuggestions = dismissedGoogleMapsSuggestions,
        onDismissGoogleMapsSuggestion = mapViewModel::dismissGoogleMapsSuggestion,
        recalculationUiState = recalculationUiState,
        onClearRoute = mapViewModel::clearRoute,
        onRetryRoute = mapViewModel::retryRoute,
        onRecalculateRoute = mapViewModel::recalculateRoute,
        hasArrived = hasArrived,
        onDetailsButtonClicked = { artwork ->
          // Before moving to the ArtworkScreen, the selected Artwork must be set to null in the
          // uiState, as otherwise the uiState keeps the artwork as selected.
          mapViewModel.unselectArtwork()
          onDetailsButtonClicked(artwork)
        },
        searchArea = { cardModifier ->
          SearchAreaCard(
              modifier = cardModifier,
              radiusKm = draftRadiusKm,
              hasCustomOrigin = uiState.searchOrigin != null,
              isLoading = uiState.isLoadingRemoteArtworks,
              onRadiusChange = { draftRadiusKm = it },
              onRadiusChangeFinished = {
                val radiusKm =
                    draftRadiusKm
                        .toDouble()
                        .coerceIn(
                            C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM,
                            C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM,
                        )
                val radiusChanged = radiusKm != uiState.remoteArtworkSearchRadiusKm
                mapViewModel.setSearchRadiusKm(radiusKm)
                if (radiusChanged) {
                  circleCenter?.let { center -> requestSearchAreaFit(center, radiusKm) }
                }
              },
              onResetOrigin = mapViewModel::resetSearchOrigin,
          )
        },
        modifier =
            Modifier.align(Alignment.TopCenter)
                .padding(
                    horizontal = Dimensions.mapRouteOverlayHorizontalPadding,
                    vertical = Dimensions.mapRouteOverlayTopPadding,
                ),
    )

    BottomNavigationMenu(
        modifier = Modifier.align(Alignment.BottomCenter),
        selectedTab = Tab.Map,
        onTabSelected = { tab -> onNavigationBarTabSelected(tab) },
    )
  }
}

/**
 * Chooses the center of the search circle: the custom origin when set, otherwise the user.
 *
 * @param searchOrigin custom center selected by the user, if any
 * @param userLocation latest known user location, if available
 * @return the center, or null when neither is known yet
 * @author IJJA3141
 */
internal fun searchCircleCenter(
    searchOrigin: Coordinate?,
    userLocation: UserLocation?,
): Coordinate? = searchOrigin ?: userLocation?.let { Coordinate(it.latitude, it.longitude) }

/**
 * Converts a search radius from kilometers to meters for the map circle.
 *
 * @param radiusKm search radius in kilometers
 * @return search radius in meters
 * @author IJJA3141
 */
internal fun searchRadiusMeters(radiusKm: Float): Double = radiusKm * 1000.0

private data class SearchAreaFitRequest(val sequence: Int, val bounds: LatLngBounds)

/**
 * Computes the smallest geographic bounds containing the search circle.
 *
 * @param center center of the search circle
 * @param radiusKm search radius in kilometers
 * @return geographic bounds containing the full circle
 * @author IJJA3141
 */
internal fun searchCircleBounds(center: Coordinate, radiusKm: Double): LatLngBounds {
  val angularRadius = radiusKm * 1000.0 / EARTH_RADIUS_METERS
  val latitudeRadians = Math.toRadians(center.latitude)
  val latitudeDeltaDegrees = Math.toDegrees(angularRadius) + BOUNDS_EPSILON_DEGREES
  val south = (center.latitude - latitudeDeltaDegrees).coerceAtLeast(-90.0)
  val north = (center.latitude + latitudeDeltaDegrees).coerceAtMost(90.0)
  val reachesPole = south <= -90.0 || north >= 90.0
  val longitudeDeltaDegrees =
      if (reachesPole) {
        180.0
      } else {
        Math.toDegrees(asin(sin(angularRadius) / cos(latitudeRadians))) + BOUNDS_EPSILON_DEGREES
      }
  val west =
      if (reachesPole) -180.0 else normalizeLongitude(center.longitude - longitudeDeltaDegrees)
  val east =
      if (reachesPole) 180.0 else normalizeLongitude(center.longitude + longitudeDeltaDegrees)
  return LatLngBounds(LatLng(south, west), LatLng(north, east))
}

private fun normalizeLongitude(longitude: Double): Double =
    ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

private const val EARTH_RADIUS_METERS = 6_371_008.8
private const val BOUNDS_EPSILON_DEGREES = 1e-9

/**
 * Displays the search radius and custom search origin controls.
 *
 * @param radiusKm current search radius in kilometres
 * @param hasCustomOrigin whether a custom search origin is active
 * @param isLoading whether remote artworks are currently loading
 * @param onRadiusChange called while the radius slider is dragged
 * @param onRadiusChangeFinished called when the slider interaction ends
 * @param onResetOrigin called when the user resets the search origin
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchAreaCard(
    radiusKm: Float,
    hasCustomOrigin: Boolean,
    isLoading: Boolean,
    onRadiusChange: (Float) -> Unit,
    onRadiusChangeFinished: () -> Unit,
    onResetOrigin: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val min = C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM.toFloat()
  val max = C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM.toFloat()
  val interactionSource = remember { MutableInteractionSource() }

  Card(
      modifier = modifier.fillMaxWidth().testTag(MapScreenTestTags.SEARCH_AREA_CARD),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surface,
          ),
  ) {
    Row(
        modifier =
            Modifier.padding(
                horizontal = Dimensions.mapRouteOverlayContentPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Outlined.TravelExplore,
          contentDescription = null,
      )

      Slider(
          value = radiusKm.coerceIn(min, max),
          onValueChange = onRadiusChange,
          onValueChangeFinished = onRadiusChangeFinished,
          valueRange = min..max,
          interactionSource = interactionSource,
          thumb = {
            SliderDefaults.Thumb(
                interactionSource = interactionSource,
                thumbSize = Dimensions.mapSearchRadiusSliderThumbSize,
            )
          },
          modifier =
              Modifier.weight(1f)
                  .padding(
                      horizontal = Dimensions.mapRouteOverlaySpacing,
                  )
                  .testTag(MapScreenTestTags.SEARCH_RADIUS_SLIDER),
      )

      Text(
          modifier =
              Modifier.testTag(
                  MapScreenTestTags.SEARCH_RADIUS_LABEL,
              ),
          text =
              stringResource(
                  R.string.map_search_radius_km,
                  radiusKm.roundToInt(),
              ),
          style = MaterialTheme.typography.bodyMedium,
      )

      if (hasCustomOrigin) {
        IconButton(
            modifier =
                Modifier.testTag(
                    MapScreenTestTags.SEARCH_ORIGIN_RESET_BUTTON,
                ),
            onClick = onResetOrigin,
        ) {
          Icon(
              imageVector = Icons.Default.Close,
              contentDescription =
                  stringResource(
                      R.string.map_search_origin_reset,
                  ),
          )
        }
      }
    }
    Box(
        modifier = Modifier.fillMaxWidth().height(Dimensions.mapSearchAreaProgressHeight),
    ) {
      if (isLoading) {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().testTag(MapScreenTestTags.SEARCH_AREA_PROGRESS),
        )
      }
    }
  }
}

/**
 * Computes bounds containing the route, current user location and destination.
 *
 * @param path route coordinates
 * @param userLocation current user location, when available
 * @param destination route destination artwork
 * @return bounds containing all available points, or null when no points exist
 * @author patrickmcdan
 */
internal fun routeBounds(
    path: List<Coordinate>,
    userLocation: UserLocation?,
    destination: Artwork,
): LatLngBounds? {
  val points = buildList {
    addAll(path.map { LatLng(it.latitude, it.longitude) })
    userLocation?.let { add(LatLng(it.latitude, it.longitude)) }
    destination.location?.let { add(LatLng(it.latitude, it.longitude)) }
  }
  if (points.isEmpty()) return null
  return LatLngBounds.builder().apply { points.forEach(::include) }.build()
}

/**
 * Displays the selected artwork card or the current route request state.
 *
 * @param modifier modifier applied to the overlay
 * @param routeUiState current walking route state
 * @param routeProgressUiState remaining part of the route; when null the full route values are
 *   shown
 * @param selectedArtwork artwork whose card is shown while no route is active, and whose name is
 *   shown while a route is loading
 * @param onNavigate called when the selected artwork's send action is pressed
 * @param onOpenGoogleMaps called with the destination when Google Maps directions are requested
 * @param onClearRoute called when the card or route is dismissed
 * @param onRetryRoute called when a retry is requested
 * @param onRecalculateRoute called when a new route from the user's location is requested, from the
 *   "Recalculate route" button or the retry action of a failed recalculation
 * @param dismissedGoogleMapsSuggestions coordinates of destinations whose long-walk Google Maps
 *   suggestion has been dismissed
 * @param onDismissGoogleMapsSuggestion called with the destination when the long-walk Google Maps
 *   suggestion is dismissed
 * @param recalculationUiState state of the route recalculation: whether the button is offered, its
 *   loading and cooldown states, and the error of a failed request
 * @param hasArrived whether the user is within the arrival threshold of the destination
 * @param onDetailsButtonClicked called when the selected artwork's details button, the displayed
 *   image, its fallback or the image placeholder is pressed
 * @param searchArea content shown while no route is active and no artwork is selected
 * @author patrickmcdan
 */
@Composable
internal fun RouteOverlay(
    modifier: Modifier = Modifier,
    routeUiState: RouteUiState,
    routeProgressUiState: RouteProgressUiState? = null,
    selectedArtwork: Artwork? = null,
    onNavigate: () -> Unit = {},
    onOpenGoogleMaps: (Coordinate) -> Unit = {},
    onClearRoute: () -> Unit,
    onRetryRoute: () -> Unit,
    onRecalculateRoute: () -> Unit,
    dismissedGoogleMapsSuggestions: Set<Coordinate> = emptySet(),
    onDismissGoogleMapsSuggestion: (Coordinate) -> Unit = {},
    recalculationUiState: RouteRecalculationUiState,
    hasArrived: Boolean,
    onDetailsButtonClicked: (Artwork) -> Unit,
    searchArea: (@Composable (Modifier) -> Unit)? = null,
) {
  when (routeUiState) {
    RouteUiState.Idle -> {
      if (selectedArtwork != null) {
        ArtworkCard(
            name = selectedArtwork.name ?: stringResource(R.string.artwork_unknown_title),
            imageUrl = selectedArtwork.imageUrl,
            showImage = true,
            showSend = true,
            showDetails = true,
            onNavigate = onNavigate,
            onDismiss = onClearRoute,
            onDetails = { onDetailsButtonClicked(selectedArtwork) },
            cardTestTag = MapScreenTestTags.ARTWORK_CARD,
            modifier = modifier,
        )
      } else {
        searchArea?.invoke(modifier)
      }
    }
    RouteUiState.Loading -> {
      ArtworkCard(
          name = selectedArtwork?.let { it.name ?: stringResource(R.string.artwork_unknown_title) },
          imageUrl = null,
          showImage = false,
          showSend = false,
          showDetails = selectedArtwork?.let { true } ?: false,
          onNavigate = onNavigate,
          onDismiss = onClearRoute,
          onDetails = { selectedArtwork?.let { onDetailsButtonClicked(it) } },
          cardTestTag = MapScreenTestTags.ARTWORK_CARD,
          modifier = modifier,
          secondLine = { ArtworkCardLoadingLine() },
      )
    }
    is RouteUiState.Success -> {
      Column(
          modifier = modifier,
          verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
      ) {
        ArtworkCard(
            name = routeUiState.destination.name ?: stringResource(R.string.artwork_unknown_title),
            imageUrl = null,
            showImage = false,
            showSend = false,
            showDismiss = !hasArrived,
            showDetails = selectedArtwork?.let { true } ?: false,
            onNavigate = onNavigate,
            onDismiss = onClearRoute,
            onDetails = { selectedArtwork?.let { onDetailsButtonClicked(it) } },
            cardTestTag = MapScreenTestTags.ROUTE_SUMMARY_CARD,
            secondLine = {
              Text(
                  modifier = Modifier.testTag(MapScreenTestTags.ROUTE_SUMMARY),
                  text =
                      when {
                        hasArrived -> stringResource(R.string.map_route_arrived)
                        routeProgressUiState != null ->
                            formatWalkingRouteSummary(
                                routeProgressUiState.remainingDurationSeconds.seconds,
                                routeProgressUiState.remainingDistanceMeters.roundToInt(),
                            )
                        else ->
                            formatWalkingRouteSummary(
                                routeUiState.route.duration,
                                routeUiState.route.distanceMeters,
                            )
                      },
                  style = MaterialTheme.typography.bodyMedium,
                  textAlign = TextAlign.Center,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
              )
            },
        )
        if (hasArrived) {
          Button(
              modifier = Modifier.fillMaxWidth().testTag(MapScreenTestTags.ROUTE_CLOSE_BUTTON),
              onClick = onClearRoute,
          ) {
            Text(text = stringResource(R.string.map_route_arrived_close))
          }
        }
        if (!hasArrived && shouldSuggestGoogleMaps(routeUiState.route)) {
          routeUiState.destination.location?.toCoordinate()?.let { destination ->
            if (destination !in dismissedGoogleMapsSuggestions) {
              GoogleMapsRouteCard(
                  title = stringResource(R.string.map_route_long_walk_title),
                  message = stringResource(R.string.map_route_google_maps_message),
                  onOpenGoogleMaps = { onOpenGoogleMaps(destination) },
                  onDismiss = { onDismissGoogleMapsSuggestion(destination) },
              )
            }
          }
        }
        if (recalculationUiState.isAvailable && recalculationUiState.error == null) {
          Button(
              modifier =
                  Modifier.fillMaxWidth().testTag(MapScreenTestTags.ROUTE_RECALCULATE_BUTTON),
              enabled = recalculationUiState.canRequest,
              onClick = onRecalculateRoute,
          ) {
            if (recalculationUiState.isLoading) {
              CircularProgressIndicator(
                  modifier = Modifier.size(Dimensions.iconSizeMedium),
                  color = LocalContentColor.current,
              )
              Spacer(modifier = Modifier.size(Dimensions.mapRouteOverlaySpacing))
            }
            Text(text = stringResource(R.string.map_route_recalculate))
          }
        }
        recalculationUiState.error?.let { error ->
          RouteMessageCard(
              modifier = Modifier.testTag(MapScreenTestTags.ROUTE_RECALCULATE_ERROR),
              message = stringResource(error.messageRes),
              onRetry = if (error.kind.canRetry) onRecalculateRoute else null,
              retryEnabled = recalculationUiState.canRequest,
          )
        }
      }
    }
    RouteUiState.NoRoute -> {
      Column(
          modifier = modifier,
          verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
      ) {
        RouteMessageCard(
            modifier = Modifier.testTag(MapScreenTestTags.ROUTE_NO_ROUTE),
            message = stringResource(R.string.map_route_no_route),
            onDismiss = onClearRoute,
            informational = true,
        )
        GoogleMapsFallbackCard(selectedArtwork, onOpenGoogleMaps)
      }
    }
    RouteUiState.LocationUnavailable -> {
      Column(
          modifier = modifier,
          verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
      ) {
        RouteMessageCard(
            modifier = Modifier.testTag(MapScreenTestTags.ROUTE_LOCATION_UNAVAILABLE),
            message = stringResource(AppException.UserLocationError().toMessageRes()),
            onDismiss = onClearRoute,
        )
        GoogleMapsFallbackCard(selectedArtwork, onOpenGoogleMaps)
      }
    }
    is RouteUiState.Error -> {
      Column(
          modifier = modifier,
          verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
      ) {
        RouteMessageCard(
            modifier = Modifier.testTag(MapScreenTestTags.ROUTE_ERROR),
            message = stringResource(routeUiState.messageRes),
            onDismiss = onClearRoute,
            onRetry = if (routeUiState.kind.canRetry) onRetryRoute else null,
        )
        if (routeUiState.kind != RouteErrorKind.NETWORK)
            GoogleMapsFallbackCard(selectedArtwork, onOpenGoogleMaps)
      }
    }
  }
}

private fun Location.toCoordinate() = Coordinate(latitude, longitude)

/** Card offering Google Maps directions to [artwork] when the in-app route is unavailable. */
@Composable
private fun GoogleMapsFallbackCard(artwork: Artwork?, onOpenGoogleMaps: (Coordinate) -> Unit) {
  val destination = artwork?.location?.toCoordinate() ?: return
  GoogleMapsRouteCard(
      title = stringResource(R.string.map_route_google_maps_fallback_title),
      message = stringResource(R.string.map_route_google_maps_message),
      onOpenGoogleMaps = { onOpenGoogleMaps(destination) },
  )
}

@Composable
private fun GoogleMapsRouteCard(
    title: String,
    message: String,
    onOpenGoogleMaps: () -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
  Card(
      modifier = Modifier.fillMaxWidth().testTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_CARD),
      colors =
          CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Dimensions.mapRouteOverlayContentPadding),
        verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing),
      ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimensions.mapRouteOverlaySpacing / 2),
        ) {
          Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
          Text(
              text = message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
        onDismiss?.let {
          IconButton(
              modifier = Modifier.testTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_DISMISS_BUTTON),
              onClick = it,
          ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.map_route_google_maps_dismiss),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
          }
        }
      }
      Button(
          modifier = Modifier.fillMaxWidth().testTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_BUTTON),
          onClick = onOpenGoogleMaps,
      ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(text = stringResource(R.string.map_route_google_maps_action))
      }
    }
  }
}

/**
 * Displays the selected artwork, its route state and the actions that operate on it.
 *
 * The header and the image are two rounded surfaces with a small gap, so they read as one card
 * without sharing a border. The header is compact until a second line appears, which keeps the
 * selected state as thin as the search bar; routing makes it taller. Equal-width slots on both
 * sides of the name keep the text centred whether the send action is present or not.
 *
 * @param modifier modifier applied to the column containing both surfaces
 * @param name artwork name, or null while a route is loading without a selected artwork
 * @param imageUrl artwork image, or null when the artwork has no image
 * @param showImage whether the image surface is shown below the header
 * @param showSend whether the send action is part of the header
 * @param showDismiss whether the close action is part of the header; the arrival state hides it
 *   because it offers an explicit close button under the card instead
 * @param showDetails whether the details action is part of the header
 * @param onNavigate called when the send action is pressed
 * @param onDismiss called when the close action is pressed
 * @param onDetails called when the details action, artwork image, it's fallback or the image
 *   placeholder is tapped
 * @param cardTestTag stable tag identifying the header in this state
 * @param secondLine optional line under the name, such as the loading indicator or the ETA
 * @author timo-by, 5kyPhy
 */
@Composable
private fun ArtworkCard(
    modifier: Modifier = Modifier,
    name: String?,
    imageUrl: String?,
    showImage: Boolean,
    showSend: Boolean,
    showDismiss: Boolean = true,
    showDetails: Boolean,
    onNavigate: () -> Unit,
    onDismiss: () -> Unit,
    onDetails: () -> Unit,
    cardTestTag: String,
    secondLine: (@Composable () -> Unit)? = null,
) {
  val displayName = name ?: stringResource(R.string.artwork_unknown_title)
  val verticalPadding =
      if (secondLine == null) Dimensions.mapArtworkCardCompactVerticalPadding
      else Dimensions.mapRouteOverlayContentPadding
  Column(modifier = modifier.fillMaxWidth()) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag(cardTestTag),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Row(
          modifier =
              Modifier.padding(
                  horizontal = Dimensions.mapRouteOverlayContentPadding,
                  vertical = verticalPadding,
              ),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (showSend) {
          IconButton(
              modifier = Modifier.testTag(MapScreenTestTags.ARTWORK_CARD_SEND),
              onClick = onNavigate,
          ) {
            Icon(
                imageVector = Icons.Outlined.NearMe,
                contentDescription = stringResource(R.string.map_artwork_navigate),
            )
          }
        }
        if (showDetails) {
          IconButton(
              modifier = Modifier.testTag(MapScreenTestTags.ARTWORK_CARD_DETAILS),
              onClick = onDetails,
          ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = stringResource(R.string.map_artwork_details),
            )
          }
        }
        if (!(showSend || showImage)) {
          Spacer(modifier = Modifier.size(Dimensions.standardTouchTargetSize))
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (name != null) {
            Text(
                modifier = Modifier.testTag(MapScreenTestTags.ARTWORK_CARD_NAME),
                text = name,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondLine != null) {
              Spacer(modifier = Modifier.height(Dimensions.mapRouteOverlaySpacing))
            }
          }
          secondLine?.invoke()
        }
        if (showDismiss) {
          IconButton(
              modifier = Modifier.testTag(MapScreenTestTags.ARTWORK_CARD_DISMISS),
              onClick = onDismiss,
          ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.map_artwork_dismiss),
            )
          }
        }
      }
    }
    if (showImage) {
      Spacer(modifier = Modifier.height(Dimensions.mapArtworkCardImageSpacing))
      if (imageUrl == null) {
        Card(
            modifier = Modifier.testTag(MapScreenTestTags.ARTWORK_CARD_IMAGE_PLACEHOLDER_WRAPPER),
            onClick = onDetails,
        ) {
          ArtworkCardEmptyImage()
        }
      } else {
        Card(
            modifier =
                Modifier.fillMaxWidth()
                    .height(Dimensions.mapArtworkCardImageHeight)
                    .testTag(MapScreenTestTags.ARTWORK_CARD_IMAGE_WRAPPER),
            onClick = onDetails,
            colors =
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
          ArtworkImage(
              modifier = Modifier.fillMaxSize(),
              imageUrl = imageUrl,
              contentDescription =
                  stringResource(R.string.artwork_card_image_description, displayName),
              contentScale = ContentScale.Crop,
              imageTestTag = MapScreenTestTags.ARTWORK_CARD_IMAGE,
              fallbackTestTag = MapScreenTestTags.ARTWORK_CARD_IMAGE_FALLBACK,
          )
        }
      }
    }
  }
}

/**
 * Displays the compact placeholder shown when an artwork has no image URL.
 *
 * A missing image must not take the 160 dp banner's space, but an empty card would read as a
 * failure. The icon and label make the empty state deliberate.
 */
@Composable
private fun ArtworkCardEmptyImage() {
  Card(
      modifier =
          Modifier.fillMaxWidth()
              .height(Dimensions.mapArtworkCardEmptyImageHeight)
              .testTag(MapScreenTestTags.ARTWORK_CARD_IMAGE_PLACEHOLDER),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
  ) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Outlined.Image,
          contentDescription = null,
          modifier = Modifier.size(Dimensions.iconSizeMedium),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.width(Dimensions.mapRouteOverlaySpacing))
      Text(
          text = stringResource(R.string.map_artwork_no_image),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Displays the small progress indicator and text shown while a walking route is requested. */
@Composable
private fun ArtworkCardLoadingLine() {
  Row(
      modifier = Modifier.testTag(MapScreenTestTags.ROUTE_LOADING),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    CircularProgressIndicator(modifier = Modifier.size(Dimensions.iconSizeMedium))
    Spacer(modifier = Modifier.size(Dimensions.mapRouteOverlaySpacing))
    Text(
        text = stringResource(R.string.map_route_loading),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun RouteMessageCard(
    modifier: Modifier = Modifier,
    message: String,
    onDismiss: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    informational: Boolean = false,
    retryEnabled: Boolean = true,
) {
  Card(
      modifier = modifier.fillMaxWidth(),
      colors =
          CardDefaults.cardColors(
              containerColor =
                  if (informational) MaterialTheme.colorScheme.secondaryContainer
                  else MaterialTheme.colorScheme.errorContainer
          ),
  ) {
    Row(
        modifier = Modifier.padding(Dimensions.mapRouteOverlayContentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
          modifier = Modifier.weight(1f),
          text = message,
          color =
              if (informational) MaterialTheme.colorScheme.onSecondaryContainer
              else MaterialTheme.colorScheme.onErrorContainer,
          style = MaterialTheme.typography.bodyLarge,
      )
      onRetry?.let {
        Button(
            modifier = Modifier.testTag(MapScreenTestTags.ROUTE_RETRY_BUTTON),
            onClick = it,
            enabled = retryEnabled,
        ) {
          Text(text = stringResource(R.string.try_again))
        }
      }
      onDismiss?.let {
        IconButton(
            modifier = Modifier.testTag(MapScreenTestTags.ROUTE_CLOSE_BUTTON),
            onClick = it,
        ) {
          Icon(
              imageVector = Icons.Default.Close,
              contentDescription = stringResource(R.string.map_artwork_dismiss),
          )
        }
      }
    }
  }
}

/**
 * Draws the map control that recenters the camera on the user's location.
 *
 * The control is only drawn once a location is known; the caller positions it above Google's zoom
 * controls so the two never overlap.
 *
 * @param modifier modifier applied to the control, including its placement on the map
 * @param onClick called when the user taps the control
 * @author timo-by
 */
@Composable
internal fun MapRecenterButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
  SmallFloatingActionButton(
      onClick = onClick,
      modifier = modifier.testTag(MapScreenTestTags.RECENTER_BUTTON),
  ) {
    Icon(
        imageVector = Icons.Outlined.MyLocation,
        contentDescription = stringResource(R.string.map_recenter),
    )
  }
}

/**
 * Displays a map marker for an artwork.
 *
 * Tapping the marker selects the artwork; the app card replaces the Google Maps info window.
 *
 * @param artwork artwork represented by the marker.
 * @param onArtworkSelected called when the marker is tapped.
 * @param markerType source represented by the marker.
 * @author 5kyPhy
 */
@Composable
private fun DisplayArtworkMarker(
    artwork: Artwork,
    onArtworkSelected: (Artwork) -> Unit,
    markerType: MarkerType,
) {
  artwork.location?.let {
    val artworkMarkerState =
        remember(key1 = artwork.uid) {
          MarkerState(position = LatLng(artwork.location.latitude, artwork.location.longitude))
        }
    val icon = remember(markerType) { ArtworkMarker.artworkMarkerIcon(markerType) }
    Marker(
        tag = MapScreenTestTags.getArtworkMarkerTestTag(markerType, artwork.uid),
        state = artworkMarkerState,
        onClick = { _ ->
          onArtworkSelected(artwork)
          true
        },
        icon = icon,
    )
  }
}

/**
 * Builds the initial or user-centered camera position.
 *
 * @param userLocation Current user location, or null before location is available.
 * @return Camera position centered on the user or the default map location.
 * @author Felix Burchardt
 */
internal fun cameraPositionFor(userLocation: UserLocation?): CameraPosition {
  val target =
      userLocation?.let { LatLng(it.latitude, it.longitude) }
          ?: LatLng(C.Constants.DEFAULT_MAP_LAT, C.Constants.DEFAULT_MAP_LONG)
  val zoom =
      if (userLocation == null) C.Constants.DEFAULT_MAP_ZOOM else C.Constants.USER_LOCATION_ZOOM
  return CameraPosition.fromLatLngZoom(target, zoom)
}

private fun CameraPosition.toMapCamera() = MapCamera(target.latitude, target.longitude, zoom)

/**
 * Previews the map screen layout.
 *
 * @author Felix Burchardt
 */
@Preview(widthDp = 1080, heightDp = 2424)
@Composable
internal fun MapScreenPreview() {
  val locationClient = LocationServices.getFusedLocationProviderClient(LocalContext.current)
  ArtistaTheme {
    MapScreen(
        mapViewModel =
            viewModel(
                factory =
                    MapViewModel.provideFactory(
                        wikiDataRepository = ArtworkRepositoryProvider.mockRepository,
                        savedArtworksRepository = ArtworkRepositoryProvider.mockRepository,
                        walkingRouteRepository = WalkingRouteRepositoryRemote(),
                        locationProvider = UserLocationProvider(locationClient),
                    )
            ),
    )
  }
}
