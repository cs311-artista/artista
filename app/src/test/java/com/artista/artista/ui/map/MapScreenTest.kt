// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import android.Manifest
import androidx.compose.ui.graphics.toArgb
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.UserLocation
import com.artista.artista.resources.C
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.shared.MarkerType
import com.artista.artista.ui.theme.ArtistaColors
import com.google.android.gms.maps.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests camera positioning behavior used by the map screen.
 *
 * @author Felix Burchardt
 */
class MapScreenTest {

  private companion object {
    const val COORDINATE_TOLERANCE = 0.0001
  }

  /**
   * Verifies that the map starts centered on the configured default location.
   *
   * @author Felix Burchardt
   */
  @Test
  fun cameraPositionFor_withoutUserLocation_usesDefaultCenter() {
    val camera = cameraPositionFor(userLocation = null)

    assertEquals(C.Constants.DEFAULT_MAP_LAT, camera.target.latitude, COORDINATE_TOLERANCE)
    assertEquals(C.Constants.DEFAULT_MAP_LONG, camera.target.longitude, COORDINATE_TOLERANCE)
    assertEquals(C.Constants.DEFAULT_MAP_ZOOM, camera.zoom)
  }

  /**
   * Verifies that an available user location becomes the camera center.
   *
   * @author Felix Burchardt
   */
  @Test
  fun cameraPositionFor_withUserLocation_centersOnUser() {
    val userLocation = UserLocation(latitude = 46.5201, longitude = 6.6332)
    val camera = cameraPositionFor(userLocation)

    assertEquals(userLocation.latitude, camera.target.latitude, COORDINATE_TOLERANCE)
    assertEquals(userLocation.longitude, camera.target.longitude, COORDINATE_TOLERANCE)
    assertEquals(C.Constants.USER_LOCATION_ZOOM, camera.zoom)
  }

  /**
   * Verifies that kilometers are converted to meters for the map circle.
   *
   * @author IJJA3141
   */
  @Test
  fun searchRadiusMeters_convertsKilometersToMeters() {
    assertEquals(2500.0, searchRadiusMeters(2.5f), 0.0)
  }

  /**
   * Verifies that search-circle bounds contain its north, south, east and west edges.
   *
   * @author IJJA3141
   */
  @Test
  fun searchCircleBounds_containsCircleEdges() {
    val center = Coordinate(46.5, 6.6)
    val radiusKm = 25.0
    val bounds = searchCircleBounds(center, radiusKm)
    val angularRadius = radiusKm * 1000 / 6_371_008.8
    val latitudeDelta = Math.toDegrees(angularRadius)
    val longitudeDelta =
        Math.toDegrees(
            kotlin.math.asin(
                kotlin.math.sin(angularRadius) / kotlin.math.cos(Math.toRadians(center.latitude))
            )
        )

    assertTrue(bounds.contains(LatLng(center.latitude + latitudeDelta, center.longitude)))
    assertTrue(bounds.contains(LatLng(center.latitude - latitudeDelta, center.longitude)))
    assertTrue(bounds.contains(LatLng(center.latitude, center.longitude + longitudeDelta)))
    assertTrue(
        "Bounds $bounds do not contain the western edge.",
        bounds.contains(LatLng(center.latitude, center.longitude - longitudeDelta)),
    )
  }

  /**
   * Verifies that search-circle bounds correctly cross the international date line.
   *
   * @author IJJA3141
   */
  @Test
  fun searchCircleBounds_crossesDateLine() {
    val center = Coordinate(0.0, 179.9)
    val radiusKm = 25.0
    val bounds = searchCircleBounds(center, radiusKm)
    val longitudeDelta = Math.toDegrees(radiusKm * 1000 / 6_371_008.8)

    assertTrue(bounds.contains(LatLng(0.0, center.longitude + longitudeDelta)))
    assertTrue(
        "Bounds $bounds do not contain the western date-line edge.",
        bounds.contains(LatLng(0.0, center.longitude - longitudeDelta)),
    )
  }

  /** Verifies that an accepted long-press sets its coordinate and runs only the accepted action. */
  @Test
  fun handleMapLongClick_whenAccepted_passesCoordinateAndRunsAcceptedAction() {
    val pressed = LatLng(45.51, 7.62)
    var receivedCoordinate: Coordinate? = null
    var acceptedCount = 0
    var rejectedCount = 0

    handleMapLongClick(
        latLng = pressed,
        setSearchOrigin = {
          receivedCoordinate = it
          true
        },
        onAccepted = { acceptedCount++ },
        onRejected = { rejectedCount++ },
    )

    assertEquals(Coordinate(pressed.latitude, pressed.longitude), receivedCoordinate)
    assertEquals(1, acceptedCount)
    assertEquals(0, rejectedCount)
  }

  /** Verifies that a route-blocked long-press runs only the rejected action. */
  @Test
  fun handleMapLongClick_whenRejected_runsRejectedAction() {
    var acceptedCount = 0
    var rejectedCount = 0

    handleMapLongClick(
        latLng = LatLng(45.51, 7.62),
        setSearchOrigin = { false },
        onAccepted = { acceptedCount++ },
        onRejected = { rejectedCount++ },
    )

    assertEquals(0, acceptedCount)
    assertEquals(1, rejectedCount)
  }

  /** Verifies that permission requests include fine and coarse location access. */
  @Test
  fun requiredLocationPermissions_includeFineAndCoarseAccess() {
    assertEquals(2, USER_LOCATION_PERMISSIONS.size)
    assertTrue(USER_LOCATION_PERMISSIONS.contains(Manifest.permission.ACCESS_FINE_LOCATION))
    assertTrue(USER_LOCATION_PERMISSIONS.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
  }

  /** Verifies that saved artwork markers use the shared blue marker color. */
  @Test
  fun markerType_savedArtwork_usesSavedArtworkColor() {
    assertEquals(ArtistaColors.SavedArtworkMarker.toArgb(), MarkerType.SavedArtwork.color)
  }

  /** Verifies that remote artwork markers use the shared red marker color. */
  @Test
  fun markerType_remoteArtwork_usesRemoteArtworkColor() {
    assertEquals(ArtistaColors.RemoteArtworkMarker.toArgb(), MarkerType.RemoteArtwork.color)
  }

  @Test
  fun makerTag_remoteArtwork_providesCorrectTestTag() {
    assertEquals(
        "map_remote_artwork_marker_artworkId",
        MapScreenTestTags.getArtworkMarkerTestTag(MarkerType.RemoteArtwork, "artworkId"),
    )
  }

  @Test
  fun makerTag_savedArtwork_providesCorrectTestTag() {
    assertEquals(
        "map_saved_artwork_marker_artworkId",
        MapScreenTestTags.getArtworkMarkerTestTag(MarkerType.SavedArtwork, "artworkId"),
    )
  }
}
