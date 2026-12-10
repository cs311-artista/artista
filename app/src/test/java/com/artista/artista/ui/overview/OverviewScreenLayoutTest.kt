// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.overview

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.ArtworkType
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.Location
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.ui.artwork.ArtworkListCardTestTags
import com.artista.artista.ui.artwork.ArtworkTileTestTags
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests the V2 layout of the Overview screen: grid and list modes, the row of saved artworks close
 * to the user and the empty filter result.
 *
 * @author hixeum, patrickmcdan
 */
@RunWith(RobolectricTestRunner::class)
class OverviewScreenLayoutTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val starryNight = artwork("starry", "The Starry Night", "Vincent van Gogh")
  private val pearlEarring = artwork("pearl", "Girl with a Pearl Earring", "Johannes Vermeer")

  @Before
  fun setup() {
    grantLocationPermissions()
  }

  /** Checks that nearby artworks are shown as tiles by default. */
  @Test
  fun overviewScreen_byDefault_showsArtworksAsGridTiles() {
    setOverviewContent(nearby = listOf(starryNight, pearlEarring))

    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(2)
    composeTestRule
        .onNodeWithTag(ArtworkTileTestTags.title(starryNight), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ArtworkListCardTestTags.title(starryNight), useUnmergedTree = true)
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE).assertIsDisplayed()
  }

  /** Checks that the Overview tile highlights an artist saved in the user's preferences. */
  @Test
  fun overviewScreen_savedArtistHighlightsArtistName() {
    val savedArtistId = starryNight.artist!!.uid
    setOverviewContent(nearby = listOf(starryNight), savedArtistIds = setOf(savedArtistId))

    val textLayouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(ArtworkTileTestTags.artist(starryNight), useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textLayouts) }

    assertEquals(ArtistaColors.InversePrimary, textLayouts.single().layoutInput.style.color)
  }

  /** Checks that the list layout also highlights an artist saved in the user's preferences. */
  @Test
  fun overviewScreen_listMode_savedArtistHighlightsArtistName() {
    val savedArtistId = starryNight.artist!!.uid
    setOverviewContent(nearby = listOf(starryNight), savedArtistIds = setOf(savedArtistId))
    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).performClick()

    val textLayouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(ArtworkListCardTestTags.artist(starryNight), useUnmergedTree = true)
        .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(textLayouts) }

    assertEquals(
        ArtistaColors.InversePrimary,
        textLayouts.single().layoutInput.style.color,
    )
  }

  /** Checks that the display mode button switches to list cards and back to tiles. */
  @Test
  fun overviewScreen_displayModeButton_switchesBetweenGridAndList() {
    val viewModel = setOverviewContent(nearby = listOf(starryNight))

    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).performClick()

    assertEquals(OverviewDisplayMode.LIST, viewModel.uiState.value.displayMode)
    composeTestRule
        .onNodeWithTag(ArtworkListCardTestTags.title(starryNight), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ArtworkTileTestTags.title(starryNight), useUnmergedTree = true)
        .assertDoesNotExist()
    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(1)

    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(ArtworkTileTestTags.title(starryNight), useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /** Checks that the bookmark of a list card saves the artwork. */
  @Test
  fun overviewScreen_inListMode_bookmarkSavesArtwork() {
    val viewModel = setOverviewContent(nearby = listOf(starryNight))

    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(ArtworkListCardTestTags.saveButton(starryNight)).performClick()
    composeTestRule.waitForIdle()

    assertTrue(starryNight.uid in viewModel.uiState.value.savedArtworkIds)
  }

  /** Checks that tapping a grid tile opens the tapped artwork. */
  @Test
  fun overviewScreen_inGridMode_tileClickOpensArtwork() {
    var openedArtwork: Artwork? = null
    setOverviewContent(nearby = listOf(starryNight), onArtworkClick = { openedArtwork = it })

    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_ITEM).performClick()

    assertEquals(starryNight, openedArtwork)
  }

  /** Checks that saved artworks close to the user are listed in a row above nearby artworks. */
  @Test
  fun overviewScreen_withCloseSavedArtwork_showsCloseSavedRow() {
    val closeSaved = artwork("close", "Fontaine Jo Siffert", "Jean Tinguely").locatedAt(USER)
    setOverviewContent(nearby = listOf(starryNight), saved = listOf(closeSaved))

    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
    composeTestRule
        .onAllNodesWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORK_ITEM)
        .assertCountEquals(1)
    composeTestRule
        .onNode(
            hasTestTag(ArtworkTileTestTags.title(closeSaved)) and
                hasAnyAncestor(hasTestTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  /**
   * Checks that the screen still starts at the close saved artworks when they arrive after the
   * nearby artworks are displayed.
   */
  @Test
  fun overviewScreen_whenCloseSavedArtworksLoadLast_staysScrolledToTop() {
    val closeSaved = artwork("close", "Fontaine Jo Siffert", "Jean Tinguely").locatedAt(USER)
    val viewModel = setOverviewContent(nearby = manyNearbyArtworks())
    composeTestRule.onNodeWithTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE).assertIsDisplayed()

    viewModel.toggleSavedArtwork(closeSaved)
    composeTestRule.waitForIdle()
    viewModel.refreshSavedArtworkIds()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
  }

  /** Checks that close saved artworks arriving late do not move a user who scrolled down. */
  @Test
  fun overviewScreen_whenCloseSavedArtworksLoadAfterScrolling_keepsScrollPosition() {
    val closeSaved = artwork("close", "Fontaine Jo Siffert", "Jean Tinguely").locatedAt(USER)
    val nearby = manyNearbyArtworks()
    val viewModel = setOverviewContent(nearby = nearby)
    composeTestRule
        .onNodeWithTag(OverviewTestTags.ARTWORK_LIST)
        .performScrollToNode(hasText(checkNotNull(nearby.last().name)))

    viewModel.toggleSavedArtwork(closeSaved)
    composeTestRule.waitForIdle()
    viewModel.refreshSavedArtworkIds()
    composeTestRule.waitForIdle()

    // Without it, the assertions below would also pass if the close saved artworks never loaded.
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isNotEmpty())
    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertDoesNotExist()
    composeTestRule.onNodeWithText(checkNotNull(nearby.last().name)).assertIsDisplayed()
  }

  /** Checks that saving a close artwork leaves it in the grid until the next reload. */
  @Test
  fun overviewScreen_savingCloseArtwork_keepsItInGridUntilReload() {
    val closeNearby = artwork("close", "Fontaine Jo Siffert", "Jean Tinguely").locatedAt(USER)
    val viewModel = setOverviewContent(nearby = listOf(closeNearby))
    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertDoesNotExist()

    composeTestRule.onNodeWithTag(ArtworkTileTestTags.saveButton(closeNearby)).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_ITEM).assertIsDisplayed()

    viewModel.refreshSavedArtworkIds()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(0)
    composeTestRule
        .onAllNodesWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORK_ITEM)
        .assertCountEquals(1)
  }

  /** Checks that saved artworks far from the user do not create the close row. */
  @Test
  fun overviewScreen_withOnlyFarSavedArtwork_hidesCloseSavedRow() {
    val farSaved =
        artwork("far", "Far away", "Somebody")
            .locatedAt(UserLocation(USER.latitude + FAR_LATITUDE_OFFSET, USER.longitude))
    setOverviewContent(nearby = listOf(starryNight), saved = listOf(farSaved))

    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertDoesNotExist()
  }

  /** Checks that an empty nearby list offers navigation to saved artworks. */
  @Test
  fun overviewScreen_whenNearbyArtworksAreEmpty_showsSavedArtworksAction() {
    var savedArtworksRequested = false
    setOverviewContent(
        nearby = emptyList(),
        onSavedArtworksClick = { savedArtworksRequested = true },
    )

    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertIsDisplayed()
    composeTestRule.onNodeWithText("No artworks around you yet.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SAVED_ARTWORKS_BUTTON).performClick()

    assertTrue(savedArtworksRequested)
    composeTestRule.onNodeWithTag(OverviewTestTags.FILTER_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).assertDoesNotExist()
  }

  /** Checks that the empty nearby message does not replace the close saved artworks row. */
  @Test
  fun overviewScreen_whenNearbyArtworksAreEmpty_keepsCloseSavedRow() {
    val closeSaved = artwork("close", "Fontaine Jo Siffert", "Jean Tinguely").locatedAt(USER)
    setOverviewContent(nearby = emptyList(), saved = listOf(closeSaved))

    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ArtworkTileTestTags.title(closeSaved), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithText("No artworks around you yet.").assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).assertDoesNotExist()
  }

  /**
   * Checks that an active filter with no nearby matches shows the filter message next to the close
   * saved row, and that clearing it restores the nearby list.
   */
  @Test
  fun overviewScreen_whenFilterLeavesNearbyListEmptyWithCloseSavedRow_showsFilteredEmptyMessage() {
    val closeSaved = artwork("close", "Fontaine Jo Siffert", "Johannes Vermeer").locatedAt(USER)
    val viewModel = setOverviewContent(nearby = listOf(starryNight), saved = listOf(closeSaved))

    composeTestRule.runOnIdle {
      viewModel.applyFilter(ArtworkFilter(artists = setOf("Johannes Vermeer")))
    }

    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    composeTestRule
        .onNodeWithText("No other nearby artworks match your filters.")
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.CLEAR_FILTERS_BUTTON).assertIsDisplayed()

    composeTestRule.onNodeWithTag(OverviewTestTags.CLEAR_FILTERS_BUTTON).performClick()

    assertFalse(viewModel.uiState.value.activeFilter.isActive())
    assertEquals(listOf(starryNight), viewModel.uiState.value.artworks)
    composeTestRule.onNodeWithTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.DISPLAY_MODE_BUTTON).assertIsDisplayed()
  }

  /** Checks that the clear button of the empty filter result restores the artworks. */
  @Test
  fun overviewScreen_emptyFilterResult_clearFiltersButtonRestoresArtworks() {
    val viewModel = setOverviewContent(nearby = listOf(starryNight, pearlEarring))

    composeTestRule.runOnIdle { viewModel.applyFilter(ArtworkFilter(fromYear = 3000)) }

    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_FILTER_RESULTS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertDoesNotExist()

    composeTestRule.onNodeWithTag(OverviewTestTags.CLEAR_FILTERS_BUTTON).performClick()

    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_FILTER_RESULTS).assertDoesNotExist()
    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(2)
    assertFalse(viewModel.uiState.value.activeFilter.isActive())
  }

  /**
   * Checks that a spinner replaces the artworks while the nearby artworks are loading.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewScreen_whileNearbyArtworksArePending_showsLoadingIndicator() {
    setOverviewContent(nearby = listOf(starryNight), nearbyGate = CompletableDeferred())

    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertDoesNotExist()
  }

  /**
   * Checks that the spinner gives way to the artworks once the nearby artworks are loaded.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewScreen_whenNearbyArtworksLoad_replacesLoadingIndicatorWithArtworks() {
    val nearbyGate = CompletableDeferred<Unit>()
    setOverviewContent(nearby = listOf(starryNight), nearbyGate = nearbyGate)
    // Without it, the assertions below would also pass if the spinner were never shown.
    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertIsDisplayed()

    nearbyGate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertIsDisplayed()
  }

  /**
   * Checks that the spinner gives way to the error message when loading the nearby artworks fails.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewScreen_whenNearbyArtworksFail_replacesLoadingIndicatorWithError() {
    val nearbyGate = CompletableDeferred<Unit>()
    setOverviewContent(nearby = listOf(starryNight), nearbyGate = nearbyGate)
    // Without it, the assertions below would also pass if the spinner were never shown.
    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertIsDisplayed()

    nearbyGate.completeExceptionally(AppException.Network())
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertDoesNotExist()
  }

  /**
   * Displays the Overview screen with a ViewModel backed by local repositories.
   *
   * @param nearby artworks returned as nearby artworks
   * @param saved artworks already saved by the user
   * @param onArtworkClick called when an artwork is opened
   * @param nearbyGate when given, nearby artworks are only returned once it completes, and the load
   *   fails if it completes exceptionally
   * @return the ViewModel driving the displayed screen
   */
  private fun setOverviewContent(
      nearby: List<Artwork>,
      saved: List<Artwork> = emptyList(),
      savedArtistIds: Set<String> = emptySet(),
      onArtworkClick: (Artwork) -> Unit = {},
      onSavedArtworksClick: () -> Unit = {},
      nearbyGate: CompletableDeferred<Unit>? = null,
  ): OverviewViewModel {
    val repository = ArtworkRepositoryLocal()
    nearby.forEach { repository.putArtworkInRepositoryUnsavedSection(it) }
    runBlocking { saved.forEach { repository.saveArtwork(it) } }
    val nearbyRepository =
        object : WikiDataRepository by repository {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> {
            nearbyGate?.await()
            return repository.getArtworksNearLocation(searchArea, typeValues, limit)
          }
        }
    val userId = "overview-layout-user"
    val authRepository =
        FakeAuthRepository(if (savedArtistIds.isNotEmpty()) FakeAuthUser(uid = userId) else null)
    val userRepository =
        FakeUserRepository().apply {
          if (savedArtistIds.isNotEmpty()) {
            store(
                User(
                    uid = userId,
                    preference = UserPreference(artists = savedArtistIds.toList()),
                )
            )
          }
        }
    val viewModel =
        OverviewViewModel(
            nearbyRepository,
            repository,
            FakeLocationProvider(providedLocation = USER),
            authRepository,
            SavedArtistsRepository(userRepository),
        )
    composeTestRule.setContent {
      ArtistaTheme(darkTheme = false) {
        OverviewScreen(
            viewModel = viewModel,
            onArtworkClick = onArtworkClick,
            onSavedArtworksClick = onSavedArtworksClick,
        )
      }
    }
    composeTestRule.waitForIdle()
    return viewModel
  }

  /** Enough nearby artworks for the grid to scroll. */
  private fun manyNearbyArtworks(): List<Artwork> =
      (1..20).map { artwork("nearby-$it", "Nearby artwork $it", "Artist $it") }

  private fun artwork(uid: String, name: String, artistName: String): Artwork =
      Artwork(
          uid = uid,
          name = name,
          artist = Artist(uid = "artist-$uid", name = artistName),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
          imageUrl = TEST_IMAGE_URL,
      )

  private fun Artwork.locatedAt(location: UserLocation): Artwork =
      copy(location = Location(location.longitude, location.latitude, name))

  private companion object {
    val USER = UserLocation(latitude = 46.5191, longitude = 6.5668)

    private const val TEST_IMAGE_URL = "https://example.com/image.jpg"

    private const val METERS_PER_DEGREE_OF_LATITUDE = 111_000.0

    /**
     * Latitude offset placing an artwork at twice the close radius, so it stays far whatever the
     * radius is set to.
     */
    val FAR_LATITUDE_OFFSET =
        2 * OverviewViewModel.CLOSE_SAVED_ARTWORK_RADIUS_METERS / METERS_PER_DEGREE_OF_LATITUDE
  }
}
