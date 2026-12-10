// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ApplicationProvider
import coil3.SingletonImageLoader
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.ArtworkType
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.user.FakeUserRepository
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/**
 * Tests that pulling the Overview screen down reloads it, in every state that can be pulled.
 *
 * @author krfpn
 */
@RunWith(RobolectricTestRunner::class)
class OverviewScreenRefreshTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Before
  fun setup() {
    grantLocationPermissions()
  }

  /** The artworks load their images, so the image loader they create must not leak into others. */
  @After
  fun resetImageLoader() {
    SingletonImageLoader.reset()
  }

  /**
   * Checks that pulling down the load error reloads the screen and shows the artworks.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownOnError_showsReloadedArtworks() {
    // Startup may load more than once (init and the permission callback): all of them must fail.
    var isNetworkDown = true
    val repository = CountingNearbyRepository {
      if (isNetworkDown) throw AppException.Network() else listOf(ARTWORK)
    }
    setOverview(overviewViewModel(repository))
    composeTestRule.onNodeWithTag(OverviewTestTags.ERROR_MESSAGE).assertIsDisplayed()

    isNetworkDown = false
    pullDown()

    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertIsDisplayed()
  }

  /**
   * Checks that a pull failing while artworks are shown keeps them on screen and shows the error in
   * a toast each time, even when it fails the same way twice.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownFailsWithArtworks_keepsArtworksAndToastsEachTime() {
    var isNetworkDown = false
    val repository = CountingNearbyRepository {
      if (isNetworkDown) throw AppException.Network() else listOf(ARTWORK)
    }
    setOverview(overviewViewModel(repository))
    isNetworkDown = true
    val networkError = context.getString(R.string.error_network)

    repeat(2) { pull ->
      pullDown()

      composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertIsDisplayed()
      assertEquals(networkError, ShadowToast.getTextOfLatestToast())
      assertEquals(pull + 1, ShadowToast.shownToastCount())
    }
  }

  /**
   * Checks that a pull failing on the load error screen keeps that screen and shows the error in a
   * toast each time, although the load error itself does not change.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownFailsOnError_keepsErrorAndToastsEachTime() {
    val repository = CountingNearbyRepository { throw AppException.Network() }
    setOverview(overviewViewModel(repository))
    composeTestRule.onNodeWithTag(OverviewTestTags.ERROR_MESSAGE).assertIsDisplayed()
    // The failed startup load already showed its own toast, so count from here.
    val toastsBeforePulls = ShadowToast.shownToastCount()
    val networkError = context.getString(R.string.error_network)

    repeat(2) { pull ->
      pullDown()

      composeTestRule.onNodeWithTag(OverviewTestTags.ERROR_MESSAGE).assertIsDisplayed()
      assertEquals(networkError, ShadowToast.getTextOfLatestToast())
      assertEquals(toastsBeforePulls + pull + 1, ShadowToast.shownToastCount())
    }
  }

  /**
   * Checks that pulling down the message shown when nothing is nearby reloads the artworks.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownWhenNothingNearby_reloads() {
    val repository = CountingNearbyRepository { emptyList() }
    setOverview(overviewViewModel(repository))
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertIsDisplayed()

    assertPullDownReloads(repository)
  }

  /**
   * Checks that pulling down the message shown when no artwork matches the filters reloads them.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownOnEmptyFilterResults_reloads() {
    val repository = CountingNearbyRepository { listOf(ARTWORK) }
    val viewModel = overviewViewModel(repository)
    setOverview(viewModel)
    viewModel.applyFilter(ArtworkFilter(artists = setOf("Nobody")))
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_FILTER_RESULTS).assertIsDisplayed()

    assertPullDownReloads(repository)
  }

  /**
   * Checks that pulling down the artworks reloads them.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_pullDownOnArtworks_reloads() {
    val repository = CountingNearbyRepository { listOf(ARTWORK) }
    setOverview(overviewViewModel(repository))
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).assertIsDisplayed()

    assertPullDownReloads(repository)
  }

  /**
   * Checks that the screen cannot be pulled, and shows no hint, while the first load shows its
   * spinner.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_whileFirstLoadRuns_cannotBePulled() {
    val pendingLoad = CompletableDeferred<List<Artwork>>()
    setOverview(overviewViewModel(CountingNearbyRepository { pendingLoad.await() }))

    composeTestRule.onNodeWithTag(OverviewTestTags.LOADING_INDICATOR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.PULL_TO_REFRESH).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.PULL_TO_REFRESH_HINT).assertDoesNotExist()
  }

  /**
   * Checks that the hint telling the user to pull down to refresh shows once the screen is loaded.
   *
   * @author krfpn
   */
  @Test
  fun overviewScreen_afterFirstLoad_showsPullToRefreshHint() {
    setOverview(overviewViewModel(CountingNearbyRepository { listOf(ARTWORK) }))

    composeTestRule.onNodeWithTag(OverviewTestTags.PULL_TO_REFRESH_HINT).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.overview_pull_to_refresh_hint))
        .assertIsDisplayed()
  }

  private fun setOverview(viewModel: OverviewViewModel) {
    composeTestRule.setContent { MaterialTheme { OverviewScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()
  }

  private fun pullDown() {
    composeTestRule.onNodeWithTag(OverviewTestTags.PULL_TO_REFRESH).performTouchInput {
      swipeDown()
    }
    composeTestRule.waitForIdle()
  }

  /** Pulls the screen down and checks that it asked the repository for the artworks once more. */
  private fun assertPullDownReloads(repository: CountingNearbyRepository) {
    // Startup may load more than once (init and the permission callback), so count from here.
    val requestsBeforePull = repository.requestCount
    pullDown()
    assertEquals(requestsBeforePull + 1, repository.requestCount)
  }

  /** Builds an Overview ViewModel loading its nearby artworks from [repository]. */
  private fun overviewViewModel(repository: WikiDataRepository) =
      OverviewViewModel(
          repository,
          ArtworkRepositoryLocal(),
          FakeLocationProvider(),
          FakeAuthRepository(),
          SavedArtistsRepository(FakeUserRepository()),
      )

  /**
   * Repository counting its nearby artwork requests and answering each one with [answer].
   *
   * @param answer gives the artworks of each request
   */
  private class CountingNearbyRepository(private val answer: suspend () -> List<Artwork>) :
      WikiDataRepository by ArtworkRepositoryLocal() {
    var requestCount = 0
      private set

    override suspend fun getArtworksNearLocation(
        searchArea: SearchArea,
        typeValues: List<ArtworkType>,
        limit: Int,
    ): List<Artwork> {
      requestCount++
      return answer()
    }
  }

  private companion object {
    val ARTWORK =
        Artwork(
            uid = "starry-night",
            name = "The Starry Night",
            artist = Artist(uid = "van-gogh", name = "Vincent van Gogh"),
            description = null,
            conceptionDate = null,
            museum = null,
            location = null,
            dimension = null,
            imageUrl = "https://example.com/image.jpg",
        )
  }
}
