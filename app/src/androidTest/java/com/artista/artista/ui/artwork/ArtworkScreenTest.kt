// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <gemini@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import com.artista.artista.ui.theme.ArtistaTheme
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for [ArtworkScreen].
 *
 * @author hixeum
 */
@RunWith(AndroidJUnit4::class)
class ArtworkScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val savedRepository = ArtworkRepositoryLocal()
  private val wikiDataRepository = ArtworkRepositoryLocal()
  private lateinit var viewModel: ArtworkScreenViewModel
  private val milliseconds = 3000L

  private val sampleArtwork =
      Artwork(
          uid = "monaId",
          name = "Mona Lisa",
          artist = Artist("test-da-vinci", "Leonardo da Vinci"),
          description = "A portrait of Lisa Gherardini, wife of Francesco del Giocondo.",
          conceptionDate = null,
          museum = "Musée du Louvre",
          location = null,
          dimension = null,
      )

  private val sampleArtworkWithLocation =
      sampleArtwork.copy(
          location =
              Location(
                  25.0,
                  25.0,
                  "testLocation",
              )
      )

  @Before
  fun setUp() {
    InstrumentationRegistry.getInstrumentation().targetContext.let {
      MapsInitializer.initialize(it)
    }
    savedRepository.clear()
    wikiDataRepository.clear()
    wikiDataRepository.putArtworkInRepositoryUnsavedSection(sampleArtwork)
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            wikiDataRepository,
            savedRepository,
            FakeAddressRepository(),
        )
  }

  @Test
  fun artworkScreen_whenNotSaved_clickingSaveButtonSavesArtworkInRepository() {
    setScreenContent()

    composeTestRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON).performClick()

    composeTestRule.waitUntil(timeoutMillis = milliseconds) {
      runBlocking { savedRepository.isArtworkSaved(sampleArtwork.uid) }
    }

    runBlocking { assertTrue(savedRepository.isArtworkSaved(sampleArtwork.uid)) }
  }

  @Test
  fun artworkScreen_whenAlreadySaved_clickingSaveButtonRemovesArtworkFromRepository() {
    runBlocking { savedRepository.saveArtwork(sampleArtwork) }

    setScreenContent()

    composeTestRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON).performClick()

    composeTestRule.waitUntil(timeoutMillis = milliseconds) {
      runBlocking { !savedRepository.isArtworkSaved(sampleArtwork.uid) }
    }

    runBlocking { assertFalse(savedRepository.isArtworkSaved(sampleArtwork.uid)) }
  }

  @Test
  fun artworkScreen_whenLocationIsProvided_mapTileIsDisplayed() {
    setScreenContent(artwork = sampleArtworkWithLocation)

    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE).assertExists()

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE).performScrollTo()

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE).assertIsDisplayed()
  }

  @Test
  fun artworkScreen_whenMapIsPressed_disablesDetailsColumnScrolling() {
    setScreenContent(artwork = sampleArtworkWithLocation)

    val map = composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE)
    map.performScrollTo()
    assertTrue(detailsColumnHasScrollAction())

    map.performTouchInput { down(center) }
    composeTestRule.waitForIdle()

    assertFalse(detailsColumnHasScrollAction())

    map.performTouchInput { up() }
  }

  @Test
  fun artworkScreen_whenMapIsReleased_reenablesDetailsColumnScrolling() {
    setScreenContent(artwork = sampleArtworkWithLocation)

    val map = composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE)
    map.performScrollTo()
    map.performTouchInput { down(center) }
    composeTestRule.waitForIdle()
    assertFalse(detailsColumnHasScrollAction())

    map.performTouchInput { up() }
    composeTestRule.waitForIdle()

    assertTrue(detailsColumnHasScrollAction())
  }

  @Test
  fun artworkScreen_whenLocationIsNotProvided_mapTileIsNotDisplayed() {
    setScreenContent()

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_TILE).assertDoesNotExist()
  }

  @Test
  fun artworkScreen_whenNameIsUnknown_displaysFallbackTitle() {
    setScreenContent(artwork = sampleArtwork.copy(name = null))

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE)
        .assertTextEquals(composeTestRule.activity.getString(R.string.artwork_unknown_title))
  }

  @Test
  fun artworkScreen_whenArtworkLookupFails_displaysFallbackErrorAndClearsTransientError() {
    val invalidArtwork = sampleArtwork.copy(uid = "")

    setScreenContent(artwork = invalidArtwork)

    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle {
      assertTrue(viewModel.uiState.value.errorMessageResId == null)
      assertTrue(viewModel.uiState.value.artwork == null)
    }
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun artworkScreen_whenArtworkIsNull_displaysErrorMessage() {
    setScreenContent(artwork = null)

    composeTestRule.waitUntil(timeoutMillis = milliseconds) {
      composeTestRule
          .onAllNodesWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE).assertExists()
  }

  @Test
  fun artworkScreen_whenArtworkIsNull_saveButtonIsDisabled() {
    setScreenContent(artwork = null)

    composeTestRule.waitUntil(timeoutMillis = milliseconds) {
      composeTestRule
          .onAllNodesWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun recenterCamera_movesCameraToArtworkLocation() {
    val expectedLocation = LatLng(46.5197, 6.6323)

    var actualLocation: LatLng? = null
    var animationFinished = false

    composeTestRule.setContent {
      val cameraState = rememberCameraPositionState {
        position =
            CameraPosition.fromLatLngZoom(
                LatLng(40.0, 30.0),
                2f,
            )
      }

      GoogleMap(cameraPositionState = cameraState)

      LaunchedEffect(Unit) {
        recenterCamera(cameraState, expectedLocation) {}
        actualLocation = cameraState.position.target
        animationFinished = true
      }
    }

    composeTestRule.waitUntil(15_000) { animationFinished }

    assertTrue(actualLocation != null)
    assertEquals(expectedLocation.latitude, actualLocation!!.latitude, 0.01)
    assertEquals(expectedLocation.longitude, actualLocation!!.longitude, 0.01)
  }

  private fun setScreenContent(
      artwork: Artwork? = sampleArtwork,
      onBackClick: () -> Unit = {},
  ) {
    wikiDataRepository.clear()
    artwork?.let { wikiDataRepository.putArtworkInRepositoryUnsavedSection(it) }
    viewModel =
        ArtworkScreenViewModel(
            artwork?.uid ?: "",
            wikiDataRepository,
            savedRepository,
            FakeAddressRepository(),
        )
    composeTestRule.setContent {
      ArtistaTheme {
        ArtworkScreen(
            artworkScreenViewModel = viewModel,
            onBackClick = onBackClick,
            onShowOnMapClick = {},
        )
      }
    }
  }

  private fun detailsColumnHasScrollAction(): Boolean =
      composeTestRule
          .onNodeWithTag(ArtworkTestTags.ARTWORK_DETAILS_COLUMN)
          .fetchSemanticsNode()
          .config
          .contains(SemanticsActions.ScrollBy)

  @Test
  fun testArtworkPreview() {
    composeTestRule.setContent { ArtworkPreview() }

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE).assertIsDisplayed()
  }
}
