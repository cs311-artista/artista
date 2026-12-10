// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.user.FakeUserRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/**
 * Unit tests for the load error state rendered by [ArtworkScreen].
 *
 * @author krfpn
 */
@RunWith(RobolectricTestRunner::class)
class ArtworkScreenErrorTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val savedRepository = ArtworkRepositoryProvider.mockRepository

  private val sampleArtwork =
      Artwork(
          uid = "monaId",
          name = "Mona Lisa",
          artist = Artist("test-da-vinci", "Leonardo da Vinci"),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )

  @Before
  fun setUp() {
    savedRepository.clear()
  }

  @Test
  fun artworkScreen_whenLoadFails_displaysErrorStateWithoutSaveButton() {
    setScreenContent(FailingWikiDataRepository(sampleArtwork, failures = 1))
    val context = ApplicationProvider.getApplicationContext<Context>()

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.artwork_load_error))
    // The screen only says something went wrong: the toast is the one place giving the reason.
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_RETRY_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON).assertDoesNotExist()
  }

  @Test
  fun artworkScreen_whenLoadFails_centersErrorStateInScreen() {
    setScreenContent(FailingWikiDataRepository(sampleArtwork, failures = 1))

    val screen = composeTestRule.onRoot().getBoundsInRoot()
    val message =
        composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE).getBoundsInRoot()
    val button =
        composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_RETRY_BUTTON).getBoundsInRoot()

    val screenCenterX = (screen.left + screen.right) / 2
    assertEquals(screenCenterX.value, ((message.left + message.right) / 2).value, CENTER_TOLERANCE)
    assertEquals(screenCenterX.value, ((button.left + button.right) / 2).value, CENTER_TOLERANCE)

    // The top bar shifts the content area down, so the state sits in the middle third of the
    // screen rather than exactly on its center line.
    val stateCenterY = (message.top + button.bottom) / 2
    val screenHeight: Dp = screen.bottom - screen.top
    assertTrue(
        "Error state at $stateCenterY is not vertically centered in $screenHeight",
        stateCenterY > screen.top + screenHeight / 3 &&
            stateCenterY < screen.bottom - screenHeight / 3,
    )
  }

  @Test
  fun artworkScreen_whenRetryClickedAfterFailure_displaysArtworkAndSaveButton() {
    setScreenContent(FailingWikiDataRepository(sampleArtwork, failures = 1))

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_RETRY_BUTTON).performClick()
    composeTestRule.waitForIdle()

    // The top bar title is shown on the error screen too, so only the artwork name proves the load.
    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE)
        .assertTextEquals(sampleArtwork.name!!)
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON).assertIsDisplayed()
  }

  private fun setScreenContent(repository: WikiDataRepository) {
    val viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            repository,
            savedRepository,
            FakeAddressRepository(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    composeTestRule.setContent {
      MaterialTheme {
        ArtworkScreen(artworkScreenViewModel = viewModel, onBackClick = {}, onShowOnMapClick = {})
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Fails the first [failures] artwork lookups with a network error, then returns [artwork]. */
  private class FailingWikiDataRepository(
      private val artwork: Artwork,
      private var failures: Int,
  ) : WikiDataRepository by ArtworkRepositoryLocal() {
    override suspend fun getArtwork(uid: ArtworkId): Artwork {
      if (failures > 0) {
        failures--
        throw AppException.Network("network down")
      }
      return artwork
    }
  }

  private companion object {
    val CENTER_TOLERANCE = 1.dp.value
  }
}
