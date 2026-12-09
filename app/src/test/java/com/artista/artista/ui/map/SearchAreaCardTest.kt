// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.ui.theme.ArtistaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Local Compose tests for the map search-area controls.
 *
 * @author IJJA3141
 */
@RunWith(AndroidJUnit4::class)
class SearchAreaCardTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Verifies that the current radius is displayed in kilometers.
   *
   * @author IJJA3141
   */
  @Test
  fun searchAreaCard_showsRadiusLabel() {
    setSearchAreaCard(radiusKm = 5f)

    composeTestRule
        .onNodeWithTag(MapScreenTestTags.SEARCH_RADIUS_LABEL)
        .assertIsDisplayed()
        .assertTextEquals("5 km")
  }

  /** Verifies that the radius slider has an accessible description. */
  @Test
  fun searchAreaCard_sliderHasContentDescription() {
    setSearchAreaCard()

    composeTestRule
        .onNodeWithTag(MapScreenTestTags.SEARCH_RADIUS_SLIDER)
        .assertContentDescriptionEquals("Search radius")
  }

  /**
   * Verifies that the reset action exists only for a custom origin.
   *
   * @author IJJA3141
   */
  @Test
  fun searchAreaCard_resetButtonRequiresCustomOrigin() {
    var hasCustomOrigin by mutableStateOf(false)
    composeTestRule.setContent {
      ArtistaTheme {
        SearchAreaCard(
            radiusKm = 5f,
            hasCustomOrigin = hasCustomOrigin,
            isLoading = false,
            onRadiusChange = {},
            onRadiusChangeFinished = {},
            onResetOrigin = {},
        )
      }
    }

    composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_ORIGIN_RESET_BUTTON).assertDoesNotExist()

    composeTestRule.runOnIdle { hasCustomOrigin = true }
    composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_ORIGIN_RESET_BUTTON).assertIsDisplayed()
  }

  /**
   * Verifies that dragging the slider calls change before its completion callback.
   *
   * @author IJJA3141
   */
  @Test
  fun searchAreaCard_sliderSwipeReportsChangeThenFinishesOnce() {
    val events = mutableListOf<String>()
    setSearchAreaCard(
        onRadiusChange = { events += "change" },
        onRadiusChangeFinished = { events += "finished" },
    )

    composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_RADIUS_SLIDER).performTouchInput {
      val width = right - left
      val start = Offset(width * 0.1f, center.y)
      val end = Offset(width * 0.9f, center.y)
      down(start)
      moveTo(end, delayMillis = 300)
      up()
    }
    composeTestRule.waitForIdle()

    assertTrue(events.isNotEmpty())
    assertEquals("change", events.first())
    assertEquals("finished", events.last())
    assertEquals(1, events.count { it == "change" })
    assertEquals(1, events.count { it == "finished" })
  }

  /**
   * Verifies that the loading indicator is shown only while artwork searches are running.
   *
   * @author IJJA3141
   */
  @Test
  fun searchAreaCard_showsProgressWhileLoading() {
    setSearchAreaCard(isLoading = true)

    composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_AREA_PROGRESS).assertIsDisplayed()
  }

  private fun setSearchAreaCard(
      radiusKm: Float = 5f,
      hasCustomOrigin: Boolean = false,
      isLoading: Boolean = false,
      onRadiusChange: (Float) -> Unit = {},
      onRadiusChangeFinished: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      ArtistaTheme {
        SearchAreaCard(
            radiusKm = radiusKm,
            hasCustomOrigin = hasCustomOrigin,
            isLoading = isLoading,
            onRadiusChange = onRadiusChange,
            onRadiusChangeFinished = onRadiusChangeFinished,
            onResetOrigin = {},
        )
      }
    }
  }
}
