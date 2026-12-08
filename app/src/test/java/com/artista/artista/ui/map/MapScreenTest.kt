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
   * Verifies that a custom search origin takes precedence over the user location.
   *
   * @author IJJA3141
   */
  @Test
  fun searchCircleCenter_withCustomOrigin_prefersOrigin() {
    val origin = Coordinate(45.5, 7.6)
    val userLocation = UserLocation(46.5, 6.6)

    assertEquals(origin, searchCircleCenter(origin, userLocation))
  }

  /**
   * Verifies that the user location centers the search circle when no origin is set.
   *
   * @author IJJA3141
   */
  @Test
  fun searchCircleCenter_withoutCustomOrigin_usesUserLocation() {
    val userLocation = UserLocation(46.5, 6.6)

    assertEquals(
        Coordinate(userLocation.latitude, userLocation.longitude),
        searchCircleCenter(searchOrigin = null, userLocation = userLocation),
    )
  }

  /**
   * Verifies that the search circle has no center until a location is known.
   *
   * @author IJJA3141
   */
  @Test
  fun searchCircleCenter_withoutOriginOrUserLocation_returnsNull() {
    assertEquals(null, searchCircleCenter(searchOrigin = null, userLocation = null))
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
