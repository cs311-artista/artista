// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.map.Coordinate
import com.artista.artista.ui.theme.Dimensions
import com.google.android.gms.maps.model.LatLngBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests the map's pending search-area camera-fit effect.
 *
 * @author IJJA3141
 */
@RunWith(AndroidJUnit4::class)
class SearchAreaFitEffectTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Verifies that a pending fit waits until the map is ready and then consumes that request. */
  @Test
  fun pendingFit_waitsForLoadedAndLaidOutMap_thenFitsAndConsumesRequest() {
    val request = SearchAreaFit(Coordinate(46.5, 6.6), 5.0)
    var mapLoaded by mutableStateOf(false)
    var mapSize by mutableStateOf(IntSize.Zero)
    val events = mutableListOf<String>()
    var fittedBounds: LatLngBounds? = null
    var fittedPadding = 0
    var consumedRequest: SearchAreaFit? = null

    composeTestRule.setContent {
      SearchAreaFitEffect(
          mapLoaded = mapLoaded,
          mapSize = mapSize,
          pendingSearchAreaFit = request,
          onFit = { bounds, padding ->
            fittedBounds = bounds
            fittedPadding = padding
            events += "fit"
          },
          onConsumed = {
            consumedRequest = it
            events += "consumed"
          },
      )
    }

    composeTestRule.waitForIdle()
    assertTrue(events.isEmpty())

    composeTestRule.runOnIdle { mapLoaded = true }
    composeTestRule.waitForIdle()
    assertTrue(events.isEmpty())

    composeTestRule.runOnIdle { mapSize = IntSize(800, 400) }
    composeTestRule.waitForIdle()

    assertEquals(searchCircleBounds(request.center, request.radiusKm), fittedBounds)
    assertEquals(minOf(Dimensions.MAP_ROUTE_CAMERA_PADDING, 100), fittedPadding)
    assertEquals(request, consumedRequest)
    assertEquals(listOf("fit", "consumed"), events)
  }
}
