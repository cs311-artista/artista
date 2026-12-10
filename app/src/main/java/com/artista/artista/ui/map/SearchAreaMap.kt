// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.IntSize
import com.artista.artista.model.map.Coordinate
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.theme.Dimensions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

private const val EARTH_RADIUS_METERS = 6_371_008.8
private const val BOUNDS_EPSILON_DEGREES = 1e-9
private const val EAST_LONGITUDE_BELOW_DATE_LINE = 179.999999

/**
 * Asks the map to fit the search circle on screen.
 *
 * @property center center of the search circle
 * @property radiusKm radius of the search circle in kilometers
 * @author IJJA3141
 */
data class SearchAreaFit(val center: Coordinate, val radiusKm: Double)

/**
 * Converts a search radius from kilometers to meters for the map circle.
 *
 * @param radiusKm search radius in kilometers
 * @return search radius in meters
 * @author IJJA3141
 */
internal fun searchRadiusMeters(radiusKm: Float): Double = radiusKm * 1000.0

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
      if (reachesPole) EAST_LONGITUDE_BELOW_DATE_LINE
      else normalizeLongitude(center.longitude + longitudeDeltaDegrees)
  return LatLngBounds(LatLng(south, west), LatLng(north, east))
}

/**
 * Fits a pending search circle once the map is laid out and loaded, then consumes that request.
 *
 * @param mapLoaded whether Google Maps has finished loading
 * @param mapSize current map dimensions
 * @param pendingSearchAreaFit search-circle fit request, if one is pending
 * @param onFit animates the camera to the provided bounds and padding
 * @param onConsumed consumes the completed request
 * @author IJJA3141
 */
@Composable
internal fun SearchAreaFitEffect(
    mapLoaded: Boolean,
    mapSize: IntSize,
    pendingSearchAreaFit: SearchAreaFit?,
    onFit: suspend (LatLngBounds, Int) -> Unit,
    onConsumed: (SearchAreaFit) -> Unit,
) {
  LaunchedEffect(mapLoaded, mapSize, pendingSearchAreaFit) {
    val request = pendingSearchAreaFit ?: return@LaunchedEffect
    if (!mapLoaded || mapSize.width <= 0 || mapSize.height <= 0) return@LaunchedEffect

    val padding =
        minOf(Dimensions.MAP_ROUTE_CAMERA_PADDING, minOf(mapSize.width, mapSize.height) / 4)

    launchCatching(
            tag = TAG,
            onError = {
              // As for [CameraAnimation.kt]'s [CameraPositionState.animateOrMoveTo]
              // The animation was interrupted (typically the user grabbed the map) or is
              // unavailable.
              // Or the camera movement is illegal
              // Nothing to do about it.
            },
        ) {
          onFit(searchCircleBounds(request.center, request.radiusKm), padding)
        }
        .invokeOnCompletion { onConsumed(request) }
  }
}

/**
 * Creates a camera update for [bounds] and passes it to the camera animation.
 *
 * @param bounds bounds to show in the camera viewport
 * @param padding pixel padding around the bounds
 * @param createCameraUpdate creates the camera update from bounds and padding
 * @param animate animates the camera using the created update
 * @author IJJA3141
 */
internal suspend fun <CameraUpdate> animateCameraToBounds(
    bounds: LatLngBounds,
    padding: Int,
    createCameraUpdate: (LatLngBounds, Int) -> CameraUpdate,
    animate: suspend (CameraUpdate) -> Unit,
) {
  animate(createCameraUpdate(bounds, padding))
}

private fun normalizeLongitude(longitude: Double): Double =
    ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

private const val TAG = "MapScreenSearchAreaCircle"
