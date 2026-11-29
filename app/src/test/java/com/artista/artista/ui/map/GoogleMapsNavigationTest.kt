// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.walking.WalkingRoute
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests long-walk detection and Google Maps directions URL creation.
 *
 * @author patrickmcdan
 */
class GoogleMapsNavigationTest {
  @Test
  fun shouldSuggestGoogleMaps_durationAtThreshold_returnsTrue() {
    assertTrue(shouldSuggestGoogleMaps(route(duration = 2.hours, distanceMeters = 1_000)))
  }

  @Test
  fun shouldSuggestGoogleMaps_distanceAtThreshold_returnsTrue() {
    assertTrue(shouldSuggestGoogleMaps(route(duration = 10.minutes, distanceMeters = 10_000)))
  }

  @Test
  fun shouldSuggestGoogleMaps_bothMetricsBelowThreshold_returnsFalse() {
    assertFalse(
        shouldSuggestGoogleMaps(route(duration = 2.hours - 1.seconds, distanceMeters = 9_999))
    )
  }

  @Test
  fun googleMapsDirectionsUrl_usesDestinationCoordinatesAndLeavesTravelModeUnspecified() {
    assertEquals(
        "https://www.google.com/maps/dir/?api=1&destination=48.8584,2.2945",
        googleMapsDirectionsUrl(Coordinate(48.8584, 2.2945)),
    )
  }

  private fun route(duration: Duration, distanceMeters: Int) =
      WalkingRoute(emptyList(), duration, distanceMeters)
}
