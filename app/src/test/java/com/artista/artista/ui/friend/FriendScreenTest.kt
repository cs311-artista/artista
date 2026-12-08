// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friend

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.ui.friend.FriendTestData.ARTWORK
import com.artista.artista.ui.friend.FriendTestData.FRIEND_NAME
import com.artista.artista.ui.friend.FriendTestData.FRIEND_UID
import com.artista.artista.ui.friend.FriendTestData.PICASSO
import com.artista.artista.ui.friend.FriendTestData.friend
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests the friend screen on Robolectric, from fixed states and with its ViewModel.
 *
 * @author krfpn
 */
@RunWith(RobolectricTestRunner::class)
class FriendScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private var backClicks = 0
  private var retries = 0
  private var selectedTab: Tab? = null
  private var clickedArtwork: Artwork? = null

  /** Checks the frame while loading: friend's name, back arrow, placeholder and Profile tab. */
  @Test
  fun loading_showsTheFrameAndTheSpinner() {
    setContent(FriendScreenUiState(userName = FRIEND_NAME, isLoading = true))

    composeTestRule.onNodeWithTag(FriendScreenTestTags.TITLE).assertTextEquals("5kyPhy's")
    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.PROFILE_PICTURE_PLACEHOLDER, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.LOADING_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile)).assertIsSelected()
  }

  /** Checks that a friend whose name is not known yet is still named in the title. */
  @Test
  fun unknownName_usesTheFallbackName() {
    setContent(FriendScreenUiState(isLoading = true))

    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.TITLE)
        .assertTextEquals(
            context.getString(
                R.string.friend_screen_title,
                context.getString(R.string.friend_screen_unknown_name),
            )
        )
  }

  /** Checks that a failed load shows the generic message and that Try again retries. */
  @Test
  fun loadError_showsTheMessageAndRetries() {
    setContent(FriendScreenUiState(isLoading = false, errorMessageResId = R.string.error_network))

    composeTestRule.onNodeWithTag(FriendScreenTestTags.LOAD_ERROR_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithText("Oops… Something went wrong.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.LOADING_STATE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.RETRY_BUTTON).performClick()

    assertEquals(1, retries)
  }

  /** Checks that the back arrow and the bottom navigation are reported to the caller. */
  @Test
  fun backArrowAndTabs_areReported() {
    setContent(FriendScreenUiState(isLoading = true))

    composeTestRule.onNodeWithTag(FriendScreenTestTags.BACK_BUTTON).performClick()
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Map)).performClick()

    assertEquals(1, backClicks)
    assertEquals(Tab.Map, selectedTab)
  }

  /**
   * Checks the screen with its ViewModel: a failed load shows the error, then Try again recovers.
   */
  @Test
  fun withViewModel_retryAfterFailureLoadsTheFriend() {
    val userRepository = FakeUserRepository()
    userRepository.readFailure = AppException.Network()
    userRepository.store(friend())
    val viewModel =
        FriendScreenViewModel(
            FRIEND_UID,
            userRepository,
            ArtworkRepositoryLocal(),
            ArtworkRepositoryLocal(),
        )
    composeTestRule.setContent {
      MaterialTheme {
        FriendScreen(
            viewModel = viewModel,
            onBackClick = {},
            onArtworkClick = {},
            onTabSelected = {},
        )
      }
    }
    composeTestRule.onNodeWithTag(FriendScreenTestTags.LOAD_ERROR_STATE).assertIsDisplayed()

    userRepository.readFailure = null
    composeTestRule.onNodeWithTag(FriendScreenTestTags.RETRY_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(FriendScreenTestTags.LOAD_ERROR_STATE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.TITLE).assertTextEquals("5kyPhy's")
    composeTestRule.onNodeWithTag(FriendScreenTestTags.SECTIONS).assertIsDisplayed()
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks the texts of both kinds of tiles, and that only artworks can be opened. */
  @Test
  fun loaded_showsArtistsAndSavedArtworks() {
    setContent(
        FriendScreenUiState(
            artists = listOf(PICASSO),
            savedArtworks = listOf(ARTWORK, ARTWORK_BY_PICASSO),
            isLoading = false,
        )
    )
    val artistTile = FriendScreenTestTags.artistTile(PICASSO.uid)
    val artworkTile = FriendScreenTestTags.artworkTile(ARTWORK.uid)
    val knownArtistTile = FriendScreenTestTags.artworkTile(ARTWORK_BY_PICASSO.uid)

    assertTileTexts(artistTile, "Pablo Picasso", "Artist")
    assertTileTexts(artworkTile, "Le cri", context.getString(R.string.artwork_unknown_artist))
    assertTileTexts(knownArtistTile, "Guernica", "Pablo Picasso")
    composeTestRule.onNodeWithTag(artistTile).assertHasNoClickAction()
    composeTestRule.onNodeWithTag(artworkTile).performClick()

    assertEquals(ARTWORK, clickedArtwork)
    composeTestRule.onNodeWithTag(FriendScreenTestTags.NO_ARTISTS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.NO_SAVED_ARTWORKS).assertDoesNotExist()
  }

  /** Checks that a friend with saved artworks but no artists only gets the artists message. */
  @Test
  fun loaded_noArtistsOnly_showsOnlyTheArtistsMessage() {
    setContent(
        FriendScreenUiState(
            userName = FRIEND_NAME,
            savedArtworks = listOf(ARTWORK),
            isLoading = false,
        )
    )

    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.NO_ARTISTS)
        .assertTextEquals("5kyPhy has no preferred artists yet.")
    composeTestRule.onNodeWithTag(FriendScreenTestTags.NO_SAVED_ARTWORKS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.artworkTile(ARTWORK.uid)).assertIsDisplayed()
  }

  /** Checks that a friend with artists but no saved artworks only gets the artworks message. */
  @Test
  fun loaded_noSavedArtworksOnly_showsOnlyTheArtworksMessage() {
    setContent(
        FriendScreenUiState(
            userName = FRIEND_NAME,
            artists = listOf(PICASSO),
            isLoading = false,
        )
    )

    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.NO_SAVED_ARTWORKS)
        .assertTextEquals("5kyPhy hasn't saved any artworks yet.")
    composeTestRule.onNodeWithTag(FriendScreenTestTags.NO_ARTISTS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.artistTile(PICASSO.uid)).assertIsDisplayed()
  }

  /** Checks that empty sections name the friend instead of showing tiles. */
  @Test
  fun loaded_emptySections_showTheirMessages() {
    setContent(FriendScreenUiState(userName = FRIEND_NAME, isLoading = false))

    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.NO_ARTISTS)
        .assertTextEquals("5kyPhy has no preferred artists yet.")
    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.NO_SAVED_ARTWORKS)
        .assertTextEquals("5kyPhy hasn't saved any artworks yet.")
  }

  /** Checks that the preview renders the filled sections, so it keeps compiling and running. */
  @Test
  fun preview_showsTheSections() {
    composeTestRule.setContent { FriendScreenPreview() }

    composeTestRule.onNodeWithTag(FriendScreenTestTags.SECTIONS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendScreenTestTags.NO_ARTISTS).assertDoesNotExist()
  }

  /**
   * Asserts the two lines of a tile.
   *
   * @param tileTag tag of the tile, from [FriendScreenTestTags.artistTile] or
   *   [FriendScreenTestTags.artworkTile]
   * @param title expected first line
   * @param subtitle expected second line
   */
  private fun assertTileTexts(tileTag: String, title: String, subtitle: String) {
    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.tileTitle(tileTag), useUnmergedTree = true)
        .assertTextEquals(title)
    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.tileSubtitle(tileTag), useUnmergedTree = true)
        .assertTextEquals(subtitle)
  }

  /**
   * Displays [FriendScreenContent] for [uiState], with callbacks recording what they receive.
   *
   * @param uiState state to display
   */
  private fun setContent(uiState: FriendScreenUiState) {
    composeTestRule.setContent {
      MaterialTheme {
        FriendScreenContent(
            uiState = uiState,
            onBackClick = { backClicks++ },
            onRetry = { retries++ },
            onArtworkClick = { clickedArtwork = it },
            onTabSelected = { selectedTab = it },
        )
      }
    }
  }

  private companion object {
    /** A saved artwork whose artist is known, unlike [ARTWORK]. */
    val ARTWORK_BY_PICASSO = ARTWORK.copy(uid = "artwork-2", name = "Guernica", artist = PICASSO)
  }
}
