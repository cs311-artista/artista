// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import androidx.lifecycle.ViewModel
import com.artista.artista.MainDispatcherRule
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artist.failingWikiDataRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.ArtworkType
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.Location
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Tests the state exposed by [OverviewViewModel].
 *
 * @author patrickmcdan, hixeum
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OverviewScreenViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  /**
   * Verifies that the ViewModel loads artworks from its replaceable data source.
   *
   * @author patrickmcdan
   */
  @Test
  fun overviewViewModel_loadsArtworksFromDataSource() = runTest {
    val expectedArtworks =
        listOf(
            artwork(name = "The Starry Night", artistName = "Vincent van Gogh"),
            artwork(name = "Girl with a Pearl Earring", artistName = "Johannes Vermeer"),
        )
    val repository =
        object : WikiDataRepository by ArtworkRepositoryLocal() {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> = expectedArtworks
        }
    val viewModel =
        OverviewViewModel(
            repository,
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that saved artist preferences load for the signed-in user and refresh on request.
   *
   * @author Copilot
   */
  @Test
  fun overviewViewModel_loadsAndRefreshesSavedArtistIds() = runTest {
    val uid = "saved-artist-user"
    val savedArtistId = "artist-1"
    val refreshedArtistId = "artist-2"
    val userRepository =
        FakeUserRepository().apply {
          store(
              User(
                  uid = uid,
                  preference = UserPreference(artists = listOf(savedArtistId)),
              )
          )
        }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(FakeAuthUser(uid)),
            SavedArtistsRepository(userRepository),
        )

    advanceUntilIdle()
    assertEquals(setOf(savedArtistId), viewModel.uiState.value.savedArtistIds)

    userRepository.store(
        User(uid = uid, preference = UserPreference(artists = listOf(refreshedArtistId)))
    )
    viewModel.refreshSavedArtistIds()
    advanceUntilIdle()

    assertEquals(setOf(refreshedArtistId), viewModel.uiState.value.savedArtistIds)
  }

  /** Verifies saved-artist matches lead the Overview list and both groups sort by distance. */
  @Test
  fun overviewViewModel_sortsArtworksBySavedArtistThenDistance() = runTest {
    val savedFar = artworkAt("Saved Far", latitudeOffset = 0.01, artistName = "Saved Artist")
    val otherNear = artworkAt("Other Near", latitudeOffset = 0.001, artistName = "Other Artist")
    val otherFar = artworkAt("Other Far", latitudeOffset = 0.02, artistName = "Other Artist")
    val savedNear = artworkAt("Saved Near", latitudeOffset = 0.002, artistName = "Saved Artist")
    val savedUnlocated = artwork(name = "Saved Unlocated", artistName = "Saved Artist")
    val inputArtworks = listOf(otherNear, savedFar, otherFar, savedUnlocated, savedNear)
    val uid = "saved-artist-sort-user"
    val userRepository =
        FakeUserRepository().apply {
          store(
              User(
                  uid = uid,
                  preference = UserPreference(artists = listOf(savedNear.artist!!.uid)),
              )
          )
        }
    val viewModel =
        OverviewViewModel(
            nearbyRepository(inputArtworks),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(FakeAuthUser(uid)),
            SavedArtistsRepository(userRepository),
        )

    advanceUntilIdle()

    assertEquals(
        listOf(savedNear, savedFar, savedUnlocated, otherNear, otherFar),
        viewModel.uiState.value.artworks,
    )

    viewModel.applyFilter(ArtworkFilter(artists = setOf("Other Artist")))

    assertEquals(listOf(otherNear, otherFar), viewModel.uiState.value.artworks)

    viewModel.clearFilter()
    userRepository.store(
        User(
            uid = uid,
            preference = UserPreference(artists = listOf(otherNear.artist!!.uid)),
        )
    )
    viewModel.refreshSavedArtistIds()
    advanceUntilIdle()

    assertEquals(
        listOf(otherNear, otherFar, savedNear, savedFar, savedUnlocated),
        viewModel.uiState.value.artworks,
    )
  }

  /**
   * Checks that an unexpected provider failure exposes the unknown error and no artworks.
   *
   * @author patrickmcdan
   */
  @Test
  fun overviewViewModel_whenLoadingFailsUnexpectedly_exposesUnknownError() = runTest {
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(IllegalStateException("Artwork provider failure")),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(R.string.error_unknown, viewModel.uiState.value.errorMessageRes)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /**
   * Checks that a network failure while loading exposes the network error and no artworks.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenLoadingFailsWithNetworkError_exposesNetworkError() = runTest {
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(AppException.Network()),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageRes)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /**
   * Checks that a cancelled load does not expose an error.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenLoadingIsCancelled_exposesNoError() = runTest {
    // Cancellation is how a coroutine stops (e.g. leaving the screen), so it is not a failure.
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(CancellationException("Load cancelled")),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(null, viewModel.uiState.value.errorMessageRes)
  }

  /**
   * Checks that a successful reload clears the error left by an earlier failed load.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenReloadSucceedsAfterFailure_clearsError() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    var loadCount = 0
    val repository =
        object : WikiDataRepository by ArtworkRepositoryLocal() {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> {
            loadCount++
            if (loadCount == 1) throw AppException.Network()
            return expectedArtworks
          }
        }
    val viewModel =
        OverviewViewModel(
            repository,
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageRes)

    viewModel.refreshUiState()
    advanceUntilIdle()

    assertEquals(null, viewModel.uiState.value.errorMessageRes)
    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that the state is loading while the nearby artworks are still being fetched.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whileNearbyArtworksArePending_isLoading() = runTest {
    val pendingLoad = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            pendingNearbyRepository(pendingLoad),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isLoading)
  }

  /**
   * Checks that the loading state ends once the nearby artworks are loaded.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_afterSuccessfulLoad_isNotLoading() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val pendingLoad = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            pendingNearbyRepository(pendingLoad),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    // Without it, the assertion below would also pass if the state never started loading.
    assertTrue(viewModel.uiState.value.isLoading)

    pendingLoad.complete(expectedArtworks)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that a successful load with only image-less artworks ends loading with empty sections.
   *
   * @author patrickmcdan
   */
  @Test
  fun overviewViewModel_whenLoadedArtworksHaveNoImages_finishesLoadingWithEmptyLists() = runTest {
    val imageLessArtworks =
        listOf(
            artwork(name = "Missing image", artistName = "Artist One").copy(imageUrl = null),
            artwork(name = "Blank image", artistName = "Artist Two").copy(imageUrl = " "),
        )
    val savedRepository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            nearbyRepository(imageLessArtworks),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
  }

  /**
   * Checks that nearby artworks and filter options only include artworks with non-blank image URLs.
   *
   * @author patrickmcdan
   */
  @Test
  fun overviewViewModel_loadsOnlyArtworksWithImagesAndDerivesFilterOptionsFromThem() = runTest {
    val withImage =
        artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
            .copy(
                museum = "Louvre",
                location = Location(2.3, 48.8, "Paris"),
            )
    val withoutImage =
        artwork(name = "Missing image", artistName = "Hidden Artist")
            .copy(
                imageUrl = null,
                museum = "Hidden Museum",
                location = Location(3.0, 49.0, "Hidden City"),
            )
    val withBlankImage =
        artwork(name = "Blank image", artistName = "Blank Artist")
            .copy(
                imageUrl = "  ",
                museum = "Blank Museum",
                location = Location(4.0, 50.0, "Blank City"),
            )
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(withImage, withoutImage, withBlankImage)),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(listOf(withImage), viewModel.uiState.value.artworks)
    assertEquals(listOf("Vincent van Gogh"), viewModel.uiState.value.artistOptions)
    assertEquals(listOf("Louvre"), viewModel.uiState.value.museumOptions)
    assertEquals(listOf("Paris"), viewModel.uiState.value.locationOptions)

    viewModel.applyFilter(ArtworkFilter(artists = setOf("Vincent van Gogh")))
    assertEquals(listOf(withImage), viewModel.uiState.value.artworks)

    viewModel.clearFilter()
    assertEquals(listOf(withImage), viewModel.uiState.value.artworks)
  }

  /**
   * Checks that the loading state ends when loading the nearby artworks fails.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_afterFailedLoad_isNotLoading() = runTest {
    val pendingLoad = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            pendingNearbyRepository(pendingLoad),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    // Without it, the assertion below would also pass if the state never started loading.
    assertTrue(viewModel.uiState.value.isLoading)

    pendingLoad.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageRes)
  }

  /**
   * Checks that refreshing while artworks are already loaded does not show the loading state.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenRefreshingWithLoadedArtworks_staysNotLoading() = runTest {
    val loadedArtworks = listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val pendingRefresh = CompletableDeferred<List<Artwork>>()
    var loadCount = 0
    val repository =
        object : WikiDataRepository by ArtworkRepositoryLocal() {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> {
            loadCount++
            return if (loadCount == 1) loadedArtworks else pendingRefresh.await()
          }
        }
    val viewModel =
        OverviewViewModel(
            repository,
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.refreshUiState()

    // The artworks already shown stay on screen during the refresh instead of a spinner.
    assertFalse(viewModel.uiState.value.isLoading)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(loadedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that a refresh while a load is still running does not ask the repository for the nearby
   * artworks a second time.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenRefreshedWhileLoading_requestsNearbyArtworksOnce() = runTest {
    val pendingLoad = CompletableDeferred<List<Artwork>>()
    var requestCount = 0
    val repository =
        object : WikiDataRepository by ArtworkRepositoryLocal() {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> {
            requestCount++
            return pendingLoad.await()
          }
        }
    val viewModel =
        OverviewViewModel(
            repository,
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    // The load from init must reach the repository first, otherwise a refresh replacing it before
    // it asked would also make a single request.
    advanceUntilIdle()

    viewModel.refreshUiState()
    advanceUntilIdle()

    assertEquals(1, requestCount)
  }

  /**
   * Checks that the artworks of the running load are shown when a refresh arrived while it was
   * running.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenRefreshedWhileLoading_showsRunningLoadArtworks() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val runningLoad = CompletableDeferred<List<Artwork>>()
    // A second request, if any, never answers: only the running load can bring the artworks.
    val unansweredLoad = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(runningLoad, unansweredLoad),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    // The load from init must reach the repository first, otherwise a refresh replacing it before
    // it asked would be the first request and wait on runningLoad itself.
    advanceUntilIdle()
    viewModel.refreshUiState()
    advanceUntilIdle()

    runningLoad.complete(expectedArtworks)
    advanceUntilIdle()

    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.errorMessageRes)
  }

  /**
   * Checks that a refresh after a load failed for a missing location permission loads the artworks
   * again, so a refresh ignored while loading cannot leave the screen stuck on that error.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewViewModel_whenRefreshedAfterPermissionFailure_loadsArtworks() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val viewModel =
        OverviewViewModel(
            nearbyRepository(expectedArtworks),
            ArtworkRepositoryLocal(),
            PermissionGrantedLaterLocationProvider(USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    assertEquals(R.string.error_permissions, viewModel.uiState.value.errorMessageRes)

    viewModel.refreshUiState()
    advanceUntilIdle()

    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
    assertEquals(null, viewModel.uiState.value.errorMessageRes)
  }

  /**
   * Checks that pulling to refresh reloads the nearby artworks and is refreshing only until the
   * reload ends.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_refresh_isRefreshingUntilNewArtworksLoad() = runTest {
    val initialArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val refreshedArtworks = listOf(artwork(name = "The Scream", artistName = "Edvard Munch"))
    val pendingRefresh = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(CompletableDeferred(initialArtworks), pendingRefresh),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isRefreshing)

    viewModel.refresh()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isRefreshing)
    assertEquals(initialArtworks, viewModel.uiState.value.artworks)

    pendingRefresh.complete(refreshedArtworks)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isRefreshing)
    assertEquals(refreshedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that pulling to refresh from the error state shows the pull indicator instead of the
   * loading spinner, and clears the error once the artworks load.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_refreshAfterFailure_isNotLoadingAndClearsError() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val failedLoad = CompletableDeferred<List<Artwork>>()
    failedLoad.completeExceptionally(AppException.Network())
    val pendingRefresh = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(failedLoad, pendingRefresh),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageRes)

    viewModel.refresh()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isRefreshing)
    assertFalse(viewModel.uiState.value.isLoading)

    pendingRefresh.complete(expectedArtworks)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isRefreshing)
    assertEquals(null, viewModel.uiState.value.errorMessageRes)
    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that a failed pull to refresh stops refreshing, keeps the artworks on screen and reports
   * the error as a refresh error instead of the load error that would replace them.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_whenRefreshFails_keepsArtworksAndReportsRefreshError() = runTest {
    val loadedArtworks = listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    val pendingRefresh = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(CompletableDeferred(loadedArtworks), pendingRefresh),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.refresh()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isRefreshing)

    pendingRefresh.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isRefreshing)
    assertEquals(loadedArtworks, viewModel.uiState.value.artworks)
    assertEquals(null, viewModel.uiState.value.errorMessageRes)
    assertEquals(R.string.error_network, viewModel.uiState.value.refreshErrorMessageRes)
  }

  /**
   * Checks that a second pull failing like the first one is reported again once the first error was
   * shown and cleared.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_whenRefreshFailsTwiceTheSameWay_reportsBothErrors() = runTest {
    val failedRefresh =
        CompletableDeferred<List<Artwork>>().apply { completeExceptionally(AppException.Network()) }
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(
                CompletableDeferred(emptyList()),
                failedRefresh,
                failedRefresh,
            ),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.refresh()
    advanceUntilIdle()
    assertEquals(R.string.error_network, viewModel.uiState.value.refreshErrorMessageRes)
    viewModel.clearRefreshErrorMessage()
    assertEquals(null, viewModel.uiState.value.refreshErrorMessageRes)

    viewModel.refresh()
    advanceUntilIdle()

    assertEquals(R.string.error_network, viewModel.uiState.value.refreshErrorMessageRes)
  }

  /**
   * Checks that pulling to refresh while a load is running follows that load: the indicator stops
   * when the running load ends, with its artworks.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_refreshWhileLoading_followsRunningLoad() = runTest {
    val expectedArtworks =
        listOf(artwork(name = "The Starry Night", artistName = "Vincent van Gogh"))
    // A second request, if any, never answers: only the running load can stop the indicator.
    val runningLoad = CompletableDeferred<List<Artwork>>()
    val viewModel =
        OverviewViewModel(
            sequentialNearbyRepository(runningLoad, CompletableDeferred()),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.refresh()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isRefreshing)

    runningLoad.complete(expectedArtworks)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isRefreshing)
    assertEquals(expectedArtworks, viewModel.uiState.value.artworks)
  }

  /**
   * Checks that pulling to refresh also reloads the saved artists, so preference changes appear.
   *
   * @author krfpn
   */
  @Test
  fun overviewViewModel_refresh_reloadsSavedArtistIds() = runTest {
    val uid = "refresh-user"
    val userRepository =
        FakeUserRepository().apply {
          store(User(uid = uid, preference = UserPreference(artists = listOf("artist-1"))))
        }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(FakeAuthUser(uid)),
            SavedArtistsRepository(userRepository),
        )
    advanceUntilIdle()

    userRepository.store(User(uid = uid, preference = UserPreference(artists = listOf("artist-2"))))
    viewModel.refresh()
    advanceUntilIdle()

    assertEquals(setOf("artist-2"), viewModel.uiState.value.savedArtistIds)
  }

  /** Verifies toggling an artwork saves and removes it while updating bookmark state. */
  @Test
  fun overviewViewModel_toggleSavedArtwork_persistsArtworkAndUpdatesState() = runTest {
    val artwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val repository = ArtworkRepositoryLocal()
    repository.putArtworkInRepositoryUnsavedSection(artwork)
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.toggleSavedArtwork(artwork)
    advanceUntilIdle()

    assertTrue(artwork.uid in viewModel.uiState.value.savedArtworkIds)
    assertEquals(listOf(artwork), repository.getSavedArtworks())

    viewModel.toggleSavedArtwork(artwork)
    advanceUntilIdle()

    assertTrue(artwork.uid !in viewModel.uiState.value.savedArtworkIds)
    assertTrue(repository.getSavedArtworks().isEmpty())
  }

  /** Verifies repeated taps do not queue conflicting writes for the same artwork. */
  @Test
  fun overviewViewModel_whenToggledAgainWhilePending_keepsFirstToggle() = runTest {
    val artwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.toggleSavedArtwork(artwork)
    viewModel.toggleSavedArtwork(artwork)
    advanceUntilIdle()

    assertTrue(artwork.uid in viewModel.uiState.value.savedArtworkIds)
    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  /** Verifies refreshing saved artworks picks up changes made outside Overview. */
  @Test
  fun overviewViewModel_refreshSavedArtworkIds_includesArtworkSavedElsewhere() = runTest {
    val artwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    repository.saveArtwork(artwork)
    viewModel.refreshSavedArtworkIds()
    advanceUntilIdle()

    assertTrue(artwork.uid in viewModel.uiState.value.savedArtworkIds)
  }

  /** Verifies that saved-artwork read failures do not block nearby artworks from loading. */
  @Test
  fun overviewViewModel_whenSavedArtworksCannotBeRead_exposesSaveErrorAndLoadsNearbyArtworks() =
      runTest {
        val nearbyArtwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
        val artworkRepository =
            object : WikiDataRepository by ArtworkRepositoryLocal() {
              override suspend fun getArtworksNearLocation(
                  searchArea: SearchArea,
                  typeValues: List<ArtworkType>,
                  limit: Int,
              ): List<Artwork> = listOf(nearbyArtwork)
            }
        val savedRepository =
            object : SavedArtworksRepository by ArtworkRepositoryLocal() {
              override suspend fun getSavedArtworks(): List<Artwork> = throw AppException.Network()
            }
        val viewModel =
            OverviewViewModel(
                artworkRepository,
                savedRepository,
                FakeLocationProvider(),
                FakeAuthRepository(),
                SavedArtistsRepository(FakeUserRepository()),
            )

        advanceUntilIdle()

        assertEquals(listOf(nearbyArtwork), viewModel.uiState.value.artworks)
        assertEquals(null, viewModel.uiState.value.errorMessageRes)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(R.string.error_network, viewModel.uiState.value.saveErrorMessageRes)
        assertTrue(viewModel.uiState.value.savedArtworkIds.isEmpty())
      }

  /** Verifies that a failed refresh of the saved artworks keeps the previously loaded ones. */
  @Test
  fun overviewViewModel_whenSavedArtworksReadFailsOnRefresh_keepsPreviousSavedArtworks() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val localRepository = ArtworkRepositoryLocal()
    localRepository.saveArtwork(close)
    var failReads = false
    val savedRepository =
        object : SavedArtworksRepository by localRepository {
          override suspend fun getSavedArtworks(): List<Artwork> =
              if (failReads) throw AppException.Network() else localRepository.getSavedArtworks()
        }
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()
    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)

    failReads = true
    viewModel.refreshUiState()
    advanceUntilIdle()

    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(close.uid in viewModel.uiState.value.savedArtworkIds)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    assertEquals(null, viewModel.uiState.value.errorMessageRes)
    assertEquals(R.string.error_network, viewModel.uiState.value.saveErrorMessageRes)
  }

  /**
   * Verifies repository failures while refreshing saved artworks are exposed and can be cleared.
   */
  @Test
  fun overviewViewModel_whenSavedArtworkRefreshFails_exposesAndClearsError() = runTest {
    val savedRepository =
        object : SavedArtworksRepository by ArtworkRepositoryLocal() {
          override suspend fun getSavedArtworks(): List<Artwork> = throw AppException.Network()
        }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            savedRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.refreshSavedArtworkIds()
    advanceUntilIdle()

    assertEquals(R.string.error_network, viewModel.uiState.value.saveErrorMessageRes)

    viewModel.clearSaveErrorMessage()

    assertEquals(null, viewModel.uiState.value.saveErrorMessageRes)
  }

  /** Verifies the local repository's invalid-ID error rolls back a failed save. */
  @Test
  fun overviewViewModel_whenSavingArtworkWithInvalidId_rollsBackAndExposesError() = runTest {
    val artwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh").copy(uid = "")
    val repository = ArtworkRepositoryLocal()
    repository.putArtworkInRepositoryUnsavedSection(artwork)
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.toggleSavedArtwork(artwork)
    advanceUntilIdle()

    assertTrue(artwork.uid !in viewModel.uiState.value.savedArtworkIds)
    assertEquals(R.string.error_invalid_input, viewModel.uiState.value.saveErrorMessageRes)

    viewModel.clearSaveErrorMessage()

    assertEquals(null, viewModel.uiState.value.saveErrorMessageRes)
  }

  /** Verifies the local repository's not-found error rolls back a failed removal. */
  @Test
  fun overviewViewModel_whenRemovingMissingArtwork_rollsBackAndExposesError() = runTest {
    val artwork = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val repository = ArtworkRepositoryLocal()
    repository.saveArtwork(artwork)
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    repository.removeArtworkFromSaved(artwork.uid)
    viewModel.toggleSavedArtwork(artwork)
    advanceUntilIdle()

    assertTrue(artwork.uid in viewModel.uiState.value.savedArtworkIds)
    assertEquals(R.string.error_not_found, viewModel.uiState.value.saveErrorMessageRes)
  }

  /**
   * Verifies that clearing the error removes it from the UI state.
   *
   * @author patrickmcdan
   */
  @Test
  fun clearErrorMessage_removesTheCurrentError() = runTest {
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.clearErrorMessage()

    assertEquals(null, viewModel.uiState.value.errorMessageRes)
  }

  @Test
  fun applyFilter_updatesDisplayedArtworks_andClearRestoresAll() = runTest {
    val first = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val second = artwork(name = "Girl with a Pearl Earring", artistName = "Johannes Vermeer")
    val repository =
        object : WikiDataRepository by ArtworkRepositoryLocal() {
          override suspend fun getArtworksNearLocation(
              searchArea: SearchArea,
              typeValues: List<ArtworkType>,
              limit: Int,
          ): List<Artwork> = listOf(first, second)
        }
    val viewModel =
        OverviewViewModel(
            repository,
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.applyFilter(ArtworkFilter(artists = setOf("Johannes Vermeer")))

    assertEquals(listOf(second), viewModel.uiState.value.artworks)
    assertEquals(
        ArtworkFilter(artists = setOf("Johannes Vermeer")),
        viewModel.uiState.value.activeFilter,
    )

    viewModel.applyFilter(ArtworkFilter())

    assertEquals(listOf(first, second), viewModel.uiState.value.artworks)
  }

  /** Verifies that clearing the filter restores every artwork and deactivates the filter. */
  @Test
  fun clearFilter_restoresAllArtworksAndDeactivatesFilter() = runTest {
    val first = artwork(name = "The Starry Night", artistName = "Vincent van Gogh")
    val second = artwork(name = "Girl with a Pearl Earring", artistName = "Johannes Vermeer")
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(first, second)),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.applyFilter(ArtworkFilter(fromYear = 3000))
    assertTrue(viewModel.uiState.value.artworks.isEmpty())

    viewModel.clearFilter()

    assertEquals(listOf(first, second), viewModel.uiState.value.artworks)
    assertFalse(viewModel.uiState.value.activeFilter.isActive())
  }

  /** Verifies that artworks start as a grid and that the toggle alternates grid and list. */
  @Test
  fun toggleDisplayMode_alternatesBetweenGridAndList() = runTest {
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    assertEquals(OverviewDisplayMode.GRID, viewModel.uiState.value.displayMode)

    viewModel.toggleDisplayMode()
    assertEquals(OverviewDisplayMode.LIST, viewModel.uiState.value.displayMode)

    viewModel.toggleDisplayMode()
    assertEquals(OverviewDisplayMode.GRID, viewModel.uiState.value.displayMode)
  }

  /** Verifies that the loaded user location is exposed in the state. */
  @Test
  fun overviewViewModel_afterLoading_exposesUserLocation() = runTest {
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(USER, viewModel.uiState.value.userLocation)
  }

  /** Verifies that only saved artworks within the close radius are highlighted, closest first. */
  @Test
  fun overviewViewModel_closeSavedArtworks_keepsOnlyCloseOnesSortedByDistance() = runTest {
    val near = artworkAt("Near", latitudeOffset = 0.001)
    val nearest = artworkAt("Nearest", latitudeOffset = 0.0001)
    val far = artworkAt("Far", latitudeOffset = FAR_LATITUDE_OFFSET)
    val unlocated = artwork(name = "Unlocated", artistName = "Nobody")
    val savedRepository = ArtworkRepositoryLocal()
    listOf(near, nearest, far, unlocated).forEach { savedRepository.saveArtwork(it) }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(listOf(nearest, near), viewModel.uiState.value.closeSavedArtworks)
  }

  /**
   * Checks that close saved artworks stay highlighted even when they have no image.
   *
   * @author patrickmcdan
   */
  @Test
  fun overviewViewModel_closeSavedArtworks_keepsArtworksWithoutImages() = runTest {
    val withoutImage = artworkAt("Without image", latitudeOffset = 0.001).copy(imageUrl = null)
    val withBlankImage = artworkAt("Blank image", latitudeOffset = 0.002).copy(imageUrl = " ")
    val savedRepository = ArtworkRepositoryLocal()
    listOf(withoutImage, withBlankImage).forEach { savedRepository.saveArtwork(it) }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(listOf(withoutImage, withBlankImage), viewModel.uiState.value.closeSavedArtworks)
  }

  /** Verifies that no saved artwork is highlighted while the user location is unknown. */
  @Test
  fun overviewViewModel_whenLocationFails_highlightsNoSavedArtwork() = runTest {
    val savedRepository = ArtworkRepositoryLocal()
    savedRepository.saveArtwork(artworkAt("Near", latitudeOffset = 0.001))
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            savedRepository,
            FakeLocationProvider(errorType = AppException.Network()),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
  }

  /** Verifies that the active filter also applies to the highlighted saved artworks. */
  @Test
  fun overviewViewModel_closeSavedArtworks_followActiveFilter() = runTest {
    val vanGogh = artworkAt("Starry", latitudeOffset = 0.001, artistName = "Vincent van Gogh")
    val vermeer = artworkAt("Pearl", latitudeOffset = 0.001, artistName = "Johannes Vermeer")
    val savedRepository = ArtworkRepositoryLocal()
    val nearbyRepository = nearbyRepository(listOf(vanGogh, vermeer))
    savedRepository.saveArtwork(vanGogh)
    savedRepository.saveArtwork(vermeer)
    val viewModel =
        OverviewViewModel(
            nearbyRepository,
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    viewModel.applyFilter(ArtworkFilter(artists = setOf("Johannes Vermeer")))

    assertEquals(listOf(vermeer), viewModel.uiState.value.closeSavedArtworks)

    viewModel.clearFilter()

    assertEquals(2, viewModel.uiState.value.closeSavedArtworks.size)
  }

  /** Verifies that a saved, nearby artwork appears only in the close saved row. */
  @Test
  fun overviewViewModel_loadsSavedNearbyArtwork_onlyInCloseRow() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val savedRepository = ArtworkRepositoryLocal()
    savedRepository.saveArtwork(close)
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Verifies that an artwork saved elsewhere appears among the close ones after a refresh. */
  @Test
  fun overviewViewModel_refreshSavedArtworkIds_updatesCloseSavedArtworks() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val savedRepository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
    assertEquals(listOf(close), viewModel.uiState.value.artworks)

    savedRepository.saveArtwork(close)
    viewModel.refreshSavedArtworkIds()
    advanceUntilIdle()

    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Verifies that saving a nearby artwork leaves it in place until the next refresh. */
  @Test
  fun overviewViewModel_savingNearbyArtwork_keepsItNearbyUntilReload() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val savedRepository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    assertEquals(listOf(close), viewModel.uiState.value.artworks)

    viewModel.toggleSavedArtwork(close)
    advanceUntilIdle()

    assertTrue(close.uid in viewModel.uiState.value.savedArtworkIds)
    assertEquals(listOf(close), viewModel.uiState.value.artworks)
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())

    viewModel.refreshUiState()
    advanceUntilIdle()

    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Verifies filtering does not move a newly saved nearby artwork before a refresh. */
  @Test
  fun overviewViewModel_savingNearbyArtwork_applyFilterAndClearKeepItNearbyUntilReload() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001, artistName = "Vincent van Gogh")
    val savedRepository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.toggleSavedArtwork(close)
    advanceUntilIdle()
    viewModel.applyFilter(ArtworkFilter(artists = setOf("Vincent van Gogh")))
    assertEquals(listOf(close), viewModel.uiState.value.artworks)
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())

    viewModel.clearFilter()

    assertEquals(listOf(close), viewModel.uiState.value.artworks)
    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
  }

  /** Verifies a saved artwork outside the close radius remains in nearby artworks. */
  @Test
  fun overviewViewModel_savedNearbyArtworkOutsideCloseRadius_staysInNearbyList() = runTest {
    val far = artworkAt("Far", latitudeOffset = FAR_LATITUDE_OFFSET)
    val savedRepository = ArtworkRepositoryLocal()
    savedRepository.saveArtwork(far)
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(far)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
    assertEquals(listOf(far), viewModel.uiState.value.artworks)
  }

  /** Verifies that unsaving a close artwork leaves it in the row until the next refresh. */
  @Test
  fun overviewViewModel_unsavingCloseArtwork_keepsItInRowUntilReload() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val savedRepository = ArtworkRepositoryLocal()
    savedRepository.saveArtwork(close)
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()
    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())

    viewModel.toggleSavedArtwork(close)
    advanceUntilIdle()

    assertTrue(close.uid !in viewModel.uiState.value.savedArtworkIds)
    assertEquals(listOf(close), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())

    viewModel.refreshUiState()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
    assertEquals(listOf(close), viewModel.uiState.value.artworks)
  }

  /** Verifies that all nearby artworks are removed when they are in the close saved row. */
  @Test
  fun overviewViewModel_allNearbyArtworksSaved_leavesNearbyListEmpty() = runTest {
    val nearest = artworkAt("Nearest", latitudeOffset = 0.0001)
    val near = artworkAt("Near", latitudeOffset = 0.001)
    val savedRepository = ArtworkRepositoryLocal()
    listOf(nearest, near).forEach { savedRepository.saveArtwork(it) }
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(nearest, near)),
            savedRepository,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    advanceUntilIdle()

    assertEquals(listOf(nearest, near), viewModel.uiState.value.closeSavedArtworks)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Verifies that a failed save restores the icon without changing either section. */
  @Test
  fun toggleSavedArtwork_whenSavingFails_rollsBackIconAndKeepsSections() = runTest {
    val close = artworkAt("Near", latitudeOffset = 0.001)
    val repository = ArtworkRepositoryLocal()
    val failingSaves =
        object : SavedArtworksRepository by repository {
          override suspend fun saveArtwork(artwork: Artwork) = throw AppException.Network()
        }
    val viewModel =
        OverviewViewModel(
            nearbyRepository(listOf(close)),
            failingSaves,
            FakeLocationProvider(providedLocation = USER),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    viewModel.toggleSavedArtwork(close)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.closeSavedArtworks.isEmpty())
    assertEquals(listOf(close), viewModel.uiState.value.artworks)
    assertTrue(close.uid !in viewModel.uiState.value.savedArtworkIds)
    assertEquals(R.string.error_network, viewModel.uiState.value.saveErrorMessageRes)
  }

  /** Verifies that the factory refuses to create a ViewModel of another class. */
  @Test
  fun provideFactory_forUnknownViewModelClass_throws() {
    val repository = ArtworkRepositoryLocal()
    val savedRepository = ArtworkRepositoryLocal()
    val factory =
        OverviewViewModel.provideFactory(
            repository,
            savedRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    assertThrows(IllegalArgumentException::class.java) {
      factory.create(OtherViewModel::class.java)
    }
  }

  /** ViewModel unrelated to the overview screen, used to trigger the factory's error. */
  private class OtherViewModel : ViewModel()

  private fun nearbyRepository(artworks: List<Artwork>): WikiDataRepository =
      object : WikiDataRepository by ArtworkRepositoryLocal() {
        override suspend fun getArtworksNearLocation(
            searchArea: SearchArea,
            typeValues: List<ArtworkType>,
            limit: Int,
        ): List<Artwork> = artworks
      }

  /** Returns a repository whose nearby artworks are only answered once [pendingLoad] completes. */
  private fun pendingNearbyRepository(
      pendingLoad: CompletableDeferred<List<Artwork>>
  ): WikiDataRepository =
      object : WikiDataRepository by ArtworkRepositoryLocal() {
        override suspend fun getArtworksNearLocation(
            searchArea: SearchArea,
            typeValues: List<ArtworkType>,
            limit: Int,
        ): List<Artwork> = pendingLoad.await()
      }

  /**
   * Returns a repository answering its successive nearby artwork requests with [pendingLoads], in
   * order: the first request waits on the first one, the second request on the second one, and so
   * on.
   *
   * @param pendingLoads results of the successive requests
   * @return a repository whose nearby artwork requests wait on [pendingLoads]
   * @author Timz3rr
   */
  private fun sequentialNearbyRepository(
      vararg pendingLoads: CompletableDeferred<List<Artwork>>
  ): WikiDataRepository {
    var requestCount = 0
    return object : WikiDataRepository by ArtworkRepositoryLocal() {
      override suspend fun getArtworksNearLocation(
          searchArea: SearchArea,
          typeValues: List<ArtworkType>,
          limit: Int,
      ): List<Artwork> = pendingLoads[requestCount++].await()
    }
  }

  /**
   * Location provider failing with [AppException.PermissionsError] on its first read, like the real
   * provider before the user grants the permission, and answering [location] afterwards.
   *
   * @param location location answered once the permission is granted
   * @author Timz3rr
   */
  private class PermissionGrantedLaterLocationProvider(private val location: UserLocation) :
      LocationProvider by FakeLocationProvider() {
    private var requestCount = 0

    override suspend fun getUserLocation(): UserLocation {
      requestCount++
      if (requestCount == 1) throw AppException.PermissionsError()
      return location
    }
  }

  /** Builds an artwork located north of [USER]; 0.001 degree of latitude is about 111 meters. */
  private fun artworkAt(
      name: String,
      latitudeOffset: Double,
      artistName: String = "Artist",
  ): Artwork =
      artwork(name = name, artistName = artistName)
          .copy(
              location =
                  Location(
                      longitude = USER.longitude,
                      latitude = USER.latitude + latitudeOffset,
                      name = name,
                  )
          )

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

  private fun artwork(name: String, artistName: String): Artwork =
      Artwork(
          uid = "$name-$artistName",
          name = name,
          artist = Artist(uid = "test-$artistName", name = artistName),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
          imageUrl = TEST_IMAGE_URL,
      )
}
