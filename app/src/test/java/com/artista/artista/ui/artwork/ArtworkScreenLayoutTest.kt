// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for the layout of [ArtworkScreen]: top bar, title under the image and map section.
 *
 * @author Timz3rr
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ArtworkScreenLayoutTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val sampleArtwork =
      Artwork(
          uid = "monaLisa",
          name = "Mona Lisa",
          artist = Artist("test-da-vinci", "Leonardo da Vinci"),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )

  private val sampleArtworkWithLocation =
      sampleArtwork.copy(location = Location(48.86, 2.34, "Paris"))

  /** Checks that the top bar shows the fixed screen title instead of the artwork name. */
  @Test
  fun artworkScreen_topBar_displaysFixedTitle() {
    setScreenContent(sampleArtwork)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TOP_BAR_TITLE, useUnmergedTree = true)
        .assertTextEquals("Artwork")
  }

  /** Checks that the header under the image shows the artwork name. */
  @Test
  fun artworkScreen_header_displaysArtworkName() {
    setScreenContent(sampleArtwork)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE, useUnmergedTree = true)
        .assertTextEquals("Mona Lisa")
  }

  /** Checks that the map shows a recenter button that reacts to clicks. */
  @Test
  fun artworkScreen_withLocation_displaysClickableRecenterButton() {
    setScreenContent(sampleArtworkWithLocation)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON)
        .assertExists()
        .assertHasClickAction()
  }

  /** Checks that the map shows a clickable button that opens the artwork on the Map screen. */
  @Test
  fun artworkScreen_withLocation_displaysClickableShowOnMapButton() {
    setScreenContent(sampleArtworkWithLocation)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON)
        .assertExists()
        .assertHasClickAction()
  }

  /** Checks that both map buttons are laid out together in the actions column of the map tile. */
  @Test
  fun artworkScreen_withLocation_groupsBothMapButtonsInTheActionsColumn() {
    setScreenContent(sampleArtworkWithLocation)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_ACTIONS_COLUMN).assertExists()
    val inColumn = hasAnyAncestor(hasTestTag(ArtworkTestTags.ARTWORK_MAP_ACTIONS_COLUMN))
    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON)
        .assert(inColumn)
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON).assert(inColumn)
  }

  /** Checks that each map button is announced with its own description for accessibility. */
  @Test
  fun artworkScreen_withLocation_mapButtonsHaveTheirOwnContentDescription() {
    setScreenContent(sampleArtworkWithLocation)
    val context = ApplicationProvider.getApplicationContext<Context>()
    val showOnMap = context.getString(R.string.artwork_map_show_on_mapscreen)
    val recenter = context.getString(R.string.artwork_map_recenter)

    composeTestRule
        .onNode(
            hasTestTag(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON) and
                hasContentDescription(showOnMap)
        )
        .assertExists()
    composeTestRule
        .onNode(
            hasTestTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON) and
                hasContentDescription(recenter)
        )
        .assertExists()
  }

  /** Checks that clicking "show on map" hands the loaded artwork to the caller exactly once. */
  @Test
  fun artworkScreen_clickingShowOnMap_invokesCallbackWithTheArtwork() {
    val received = mutableListOf<Artwork>()
    setScreenContent(sampleArtworkWithLocation, onShowOnMapClick = { received += it })

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON)
        .performScrollTo()
        .performClick()

    composeTestRule.runOnIdle {
      assertEquals(listOf(sampleArtworkWithLocation.uid), received.map { it.uid })
    }
  }

  /** Checks that the callback is not invoked before the user clicks anything. */
  @Test
  fun artworkScreen_withoutClick_doesNotInvokeShowOnMapCallback() {
    val received = mutableListOf<Artwork>()
    setScreenContent(sampleArtworkWithLocation, onShowOnMapClick = { received += it })

    composeTestRule.runOnIdle { assertTrue(received.isEmpty()) }
  }

  /** Checks that no recenter button exists when the artwork has no location, hence no map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoRecenterButton() {
    setScreenContent(sampleArtwork)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON).assertDoesNotExist()
  }

  /** Checks that no "show on map" button exists when the artwork has no location, hence no map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoShowOnMapButton() {
    setScreenContent(sampleArtwork)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON)
        .assertDoesNotExist()
  }

  /** Checks that the actions column is only part of the map tile, so absent without a map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoMapActionsColumn() {
    setScreenContent(sampleArtwork)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_ACTIONS_COLUMN).assertDoesNotExist()
  }

  /** Checks that a "Map" section title is shown above the map when the artwork has a location. */
  @Test
  fun artworkScreen_withLocation_displaysMapHeader() {
    setScreenContent(sampleArtworkWithLocation)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_HEADER, useUnmergedTree = true)
        .assertTextEquals("Map")
  }

  /** Checks that no map section title exists when the artwork has no location, hence no map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoMapHeader() {
    setScreenContent(sampleArtwork)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_HEADER).assertDoesNotExist()
  }

  private fun setScreenContent(
      artwork: Artwork,
      onShowOnMapClick: (Artwork) -> Unit = {},
  ) {
    val wikiDataRepository =
        ArtworkRepositoryLocal().apply { putArtworkInRepositoryUnsavedSection(artwork) }
    val viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            wikiDataRepository,
            ArtworkRepositoryLocal(),
            FakeAddressRepository(),
        )
    composeTestRule.setContent {
      MaterialTheme {
        ArtworkScreen(
            artworkScreenViewModel = viewModel,
            onBackClick = {},
            onShowOnMapClick = onShowOnMapClick,
        )
      }
    }
    // Before the artwork is loaded, the loading indicator replaces the whole content.
    composeTestRule.waitUntilDoesNotExist(
        hasTestTag(ArtworkTestTags.ARTWORK_LOADING_INDICATOR),
        IMAGE_TIMEOUT_MS,
    )
  }
}
