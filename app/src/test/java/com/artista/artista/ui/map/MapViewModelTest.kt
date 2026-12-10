// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import com.artista.artista.MainDispatcherRule
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.ArtistCandidate
import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkCandidate
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.ArtworkType
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.SearchArea
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.Location as ArtworkLocation
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.OFF_ROUTE_UPDATES_REQUIRED
import com.artista.artista.model.walking.WalkingRoute
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.resources.C
import com.google.android.gms.maps.model.LatLng
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Tests state updates exposed by [MapViewModel].
 *
 * @author Felix Burchardt, patrickmcdan
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MapViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  /**
   * Verifies that a location update exposes the device coordinates.
   *
   * @author Felix Burchardt
   */
  @Test
  fun updateUserLocation_storesLocationAndClearsError() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.setLocationError(AppException.UserLocationError())

    val location = UserLocation(latitude = 46.5201, longitude = 6.6332)
    viewModel.updateUserLocation(location)

    assertEquals(location, viewModel.uiState.userLocation)
    assertNull(viewModel.uiState.errorMsg)
  }

  /**
   * Verifies that location errors are exposed without discarding a known location.
   *
   * @author Felix Burchardt
   */
  @Test
  fun setLocationError_storesMessageAndPreservesLocation() {
    val viewModel = createViewModel(FakeLocationProvider())
    val location = UserLocation(latitude = 46.5201, longitude = 6.6332)
    viewModel.updateUserLocation(location)

    viewModel.setLocationError(AppException.UserLocationError())

    assertEquals(location, viewModel.uiState.userLocation)
    assertEquals(R.string.error_user_location, viewModel.uiState.errorMsg)
  }

  /** Verifies that a successful location request stores the acquired coordinates. */
  @Test
  fun acquireLocation_withPermission_storesAcquiredLocation() = runTest {
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.acquireLocation()
    advanceUntilIdle()

    assertEquals(
        UserLocation(LOCATION.latitude, LOCATION.longitude),
        viewModel.uiState.userLocation,
    )
    assertNull(viewModel.uiState.errorMsg)
  }

  /** Verifies that a null location exposes the unavailable-location error. */
  @Test
  fun acquireLocation_withNoLocation_exposesUnavailableError() = runTest {
    val viewModel =
        createViewModel(FakeLocationProvider(errorType = AppException.UserLocationError()))

    viewModel.acquireLocation()
    advanceUntilIdle()

    assertEquals(R.string.error_user_location, viewModel.uiState.errorMsg)
  }

  /** Verifies that a failed location request exposes the acquisition error. */
  @Test
  fun acquireLocation_whenRequestFails_exposesAcquisitionError() = runTest {
    val viewModel =
        createViewModel(FakeLocationProvider(errorType = AppException.UserLocationError()))

    viewModel.acquireLocation()
    advanceUntilIdle()

    assertEquals(R.string.error_user_location, viewModel.uiState.errorMsg)
  }

  @Test
  fun updateUserLocation_loadsRemoteArtworksAroundTheUser() = runTest {
    val expected = listOf(sampleArtwork("remote"))
    val repository = FakeWikiDataRepository(expected)
    val viewModel =
        MapViewModel(
            repository,
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(),
            FakeLocationProvider(),
        )

    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    advanceUntilIdle()

    assertEquals(expected, viewModel.uiState.remoteArtworks)
    assertEquals(46.52, repository.searchArea!!.latitude, 0.0)
    assertEquals(6.63, repository.searchArea!!.longitude, 0.0)
  }

  @Test
  fun updateUserLocation_keepsPreviousArtworksWhileNewSearchIsLoading() = runTest {
    val oldArtwork = sampleArtwork("old")
    val newArtwork = sampleArtwork("new")
    val repository =
        FakeWikiDataRepository(emptyList()).apply {
          resultsForSearchArea = { area ->
            if (area.latitude == 46.52) listOf(oldArtwork) else listOf(newArtwork)
          }
        }
    val viewModel = createViewModel(repository)

    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    runCurrent()
    assertEquals(listOf(oldArtwork), viewModel.uiState.remoteArtworks)

    repository.blockCalls = true
    viewModel.updateUserLocation(UserLocation(45.52, 7.63))
    runCurrent()

    assertEquals(listOf(oldArtwork), viewModel.uiState.remoteArtworks)
    assertTrue(viewModel.uiState.isLoadingRemoteArtworks)

    repository.release(0)
    runCurrent()

    assertEquals(listOf(newArtwork), viewModel.uiState.remoteArtworks)
    assertFalse(viewModel.uiState.isLoadingRemoteArtworks)
  }

  @Test
  fun remoteArtworkFailure_exposesErrorAndClearsLoading() = runTest {
    val repository = FakeWikiDataRepository(emptyList(), shouldFail = true)
    val viewModel =
        MapViewModel(
            repository,
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(),
            FakeLocationProvider(),
        )

    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    advanceUntilIdle()

    assertEquals(R.string.error_network, viewModel.uiState.errorMsg)
    assertEquals(emptyList<Artwork>(), viewModel.uiState.remoteArtworks)
    assertFalse(viewModel.uiState.isLoadingRemoteArtworks)
  }

  @Test
  fun setSearchOrigin_queriesPressedCoordinateAndUpdatesState() = runTest {
    val expected = listOf(sampleArtwork("remote"))
    val repository = FakeWikiDataRepository(expected)
    val viewModel = createViewModel(repository)
    val userLocation = UserLocation(46.52, 6.63)
    val origin = Coordinate(45.51, 7.62)
    viewModel.updateUserLocation(userLocation)
    runCurrent()
    assertEquals(expected, viewModel.uiState.remoteArtworks)

    assertTrue(viewModel.setSearchOrigin(origin))

    assertEquals(origin, viewModel.uiState.searchOrigin)
    assertTrue(viewModel.uiState.remoteArtworks.isEmpty())
    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(
        SearchAreaFit(origin, C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM),
        viewModel.uiState.pendingSearchAreaFit,
    )
    runCurrent()
    assertEquals(
        SearchArea(
            origin.latitude,
            origin.longitude,
            C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM,
        ),
        repository.searchArea,
    )
  }

  @Test
  fun setSearchOrigin_routeLoadingRejectsAllSearchSettersWithoutChanges() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val viewModel = createViewModel(repository)
    val origin = Coordinate(45.51, 7.62)
    viewModel.setSearchOrigin(origin)
    runCurrent()
    val artwork = artworkWithLocation("destination")
    viewModel.loadRouteTo(artwork)
    val stateBefore = viewModel.uiState

    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    assertFalse(viewModel.setSearchOrigin(Coordinate(44.0, 7.0)))
    assertFalse(viewModel.resetSearchOrigin())
    assertFalse(viewModel.setSearchRadiusKm(C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM))

    assertEquals(stateBefore, viewModel.uiState)
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
  }

  @Test
  fun searchSetters_routeSuccessRejectsAllChangesUntilArrival() = runTest {
    val viewModel = createViewModel(FakeWikiDataRepository(emptyList()))
    viewModel.updateUserLocation(UserLocation(46.51, 6.63))
    runCurrent()
    viewModel.loadRouteTo(artworkWithLocation("destination"))
    runCurrent()
    val stateBefore = viewModel.uiState

    assertTrue(viewModel.routeUiState is RouteUiState.Success)
    assertFalse(viewModel.hasArrived.value)
    assertFalse(viewModel.setSearchOrigin(Coordinate(44.0, 7.0)))
    assertFalse(viewModel.resetSearchOrigin())
    assertFalse(viewModel.setSearchRadiusKm(C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM))

    assertEquals(stateBefore, viewModel.uiState)
    assertTrue(viewModel.routeUiState is RouteUiState.Success)
  }

  @Test
  fun searchSetters_routeSuccessAfterArrivalAllowAllChanges() = runTest {
    val newOrigin = Coordinate(45.0, 7.0)
    val originViewModel = createArrivedViewModel()
    assertTrue(originViewModel.setSearchOrigin(newOrigin))
    assertEquals(newOrigin, originViewModel.uiState.searchOrigin)

    val resetViewModel = createArrivedViewModel()
    assertTrue(resetViewModel.resetSearchOrigin())
    assertNull(resetViewModel.uiState.searchOrigin)

    val radiusViewModel = createArrivedViewModel()
    val newRadius = C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM + 1.0
    assertTrue(radiusViewModel.setSearchRadiusKm(newRadius))
    assertEquals(newRadius, radiusViewModel.uiState.remoteArtworkSearchRadiusKm, 0.0)
  }

  @Test
  fun setSearchOrigin_clearsStaleRouteStateAndSelection() = runTest {
    val exceptions =
        listOf(
            AppException.NotFound() to RouteUiState.NoRoute,
            AppException.Network() to
                RouteUiState.Error(RouteErrorKind.NETWORK, R.string.error_network),
        )

    exceptions.forEachIndexed { index, (exception, expectedRouteState) ->
      val viewModel =
          createViewModel(
              FakeWikiDataRepository(emptyList()),
              FakeWalkingRouteRepository(exception = exception),
          )
      val artwork = artworkWithLocation("failed-$index")
      viewModel.updateUserLocation(UserLocation(46.51, 6.63))
      runCurrent()
      viewModel.loadRouteTo(artwork)
      runCurrent()
      assertEquals(expectedRouteState, viewModel.routeUiState)
      assertEquals(artwork, viewModel.uiState.selectedArtwork)

      assertTrue(viewModel.setSearchOrigin(Coordinate(45.0, 7.0)))

      assertEquals(RouteUiState.Idle, viewModel.routeUiState)
      assertNull(viewModel.uiState.selectedArtwork)
    }
  }

  @Test
  fun updateUserLocationAndAcquireLocation_withCustomOriginDoNotSearchAgain() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val provider = FakeLocationProvider()
    val viewModel = createViewModel(repository, locationProvider = provider)
    val origin = Coordinate(45.51, 7.62)
    viewModel.setSearchOrigin(origin)
    runCurrent()

    val location = UserLocation(46.52, 6.63)
    viewModel.updateUserLocation(location)
    runCurrent()
    assertEquals(location, viewModel.uiState.userLocation)
    assertEquals(1, repository.searchAreas.size)

    viewModel.acquireLocation()
    runCurrent()
    assertEquals(
        UserLocation(LOCATION.latitude, LOCATION.longitude),
        viewModel.uiState.userLocation,
    )
    assertEquals(1, repository.searchAreas.size)
  }

  @Test
  fun resetSearchOrigin_searchesAroundUserAndFollowsAgain() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val viewModel = createViewModel(repository)
    val userLocation = UserLocation(46.52, 6.63)
    viewModel.updateUserLocation(userLocation)
    runCurrent()
    viewModel.setSearchOrigin(Coordinate(45.51, 7.62))
    runCurrent()

    assertTrue(viewModel.resetSearchOrigin())
    assertNull(viewModel.uiState.searchOrigin)
    assertTrue(viewModel.uiState.isFollowingUser)
    runCurrent()

    assertEquals(3, repository.searchAreas.size)
    assertEquals(userLocation.latitude, repository.searchArea!!.latitude, 0.0)
    assertEquals(userLocation.longitude, repository.searchArea!!.longitude, 0.0)
  }

  @Test
  fun resetSearchOrigin_withoutUserLocationEndsLoadingWithoutSearchingAgain() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val viewModel = createViewModel(repository)
    viewModel.setSearchOrigin(Coordinate(45.51, 7.62))
    runCurrent()

    assertTrue(viewModel.resetSearchOrigin())
    runCurrent()

    assertNull(viewModel.uiState.searchOrigin)
    assertTrue(viewModel.uiState.isFollowingUser)
    assertFalse(viewModel.uiState.isLoadingRemoteArtworks)
    assertEquals(1, repository.searchAreas.size)
  }

  @Test
  fun setSearchRadiusKm_clampsToBoundsAndUsesCustomOrigin() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val viewModel = createViewModel(repository)
    val origin = Coordinate(45.51, 7.62)
    viewModel.setSearchOrigin(origin)
    runCurrent()

    assertTrue(viewModel.setSearchRadiusKm(C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM - 1))
    runCurrent()
    assertEquals(
        C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM,
        viewModel.uiState.remoteArtworkSearchRadiusKm,
        0.0,
    )
    assertEquals(origin.latitude, repository.searchArea!!.latitude, 0.0)
    assertEquals(origin.longitude, repository.searchArea!!.longitude, 0.0)
    assertEquals(
        C.LocationBasedArtworkDefaults.MIN_SEARCH_RADIUS_KM,
        repository.searchArea!!.radiusKm,
        0.0,
    )

    assertTrue(viewModel.setSearchRadiusKm(C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM + 1))
    runCurrent()
    assertEquals(
        C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM,
        viewModel.uiState.remoteArtworkSearchRadiusKm,
        0.0,
    )
    assertEquals(
        C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM,
        repository.searchArea!!.radiusKm,
        0.0,
    )

    val requestCount = repository.searchAreas.size
    assertTrue(viewModel.setSearchRadiusKm(C.LocationBasedArtworkDefaults.MAX_SEARCH_RADIUS_KM))
    runCurrent()
    assertEquals(requestCount, repository.searchAreas.size)
  }

  @Test
  fun setSearchRadiusKm_withoutCustomOriginUsesUserLocation() = runTest {
    val repository = FakeWikiDataRepository(emptyList())
    val viewModel = createViewModel(repository)
    val userLocation = UserLocation(46.52, 6.63)
    viewModel.updateUserLocation(userLocation)
    runCurrent()
    val newRadius = C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM + 1.0

    assertTrue(viewModel.setSearchRadiusKm(newRadius))
    runCurrent()

    assertEquals(userLocation.latitude, repository.searchArea!!.latitude, 0.0)
    assertEquals(userLocation.longitude, repository.searchArea!!.longitude, 0.0)
    assertEquals(newRadius, repository.searchArea!!.radiusKm, 0.0)
  }

  @Test
  fun setSearchOrigin_latestRequestWinsAndLoadingTracksSuspension() = runTest {
    val firstArtwork = sampleArtwork("first")
    val secondArtwork = sampleArtwork("second")
    val repository =
        FakeWikiDataRepository(emptyList(), blockCalls = true).apply {
          resultsForSearchArea = { area ->
            if (area.latitude == 45.0) listOf(firstArtwork) else listOf(secondArtwork)
          }
        }
    val viewModel = createViewModel(repository)
    val firstOrigin = Coordinate(45.0, 7.0)
    val secondOrigin = Coordinate(44.0, 8.0)

    viewModel.setSearchOrigin(firstOrigin)
    runCurrent()
    assertTrue(viewModel.uiState.isLoadingRemoteArtworks)
    assertEquals(1, repository.searchAreas.size)

    viewModel.setSearchOrigin(secondOrigin)
    runCurrent()
    assertTrue(viewModel.uiState.isLoadingRemoteArtworks)
    assertEquals(2, repository.searchAreas.size)

    repository.release(1)
    runCurrent()

    assertEquals(listOf(secondArtwork), viewModel.uiState.remoteArtworks)
    assertFalse(viewModel.uiState.isLoadingRemoteArtworks)
    assertEquals(secondOrigin, viewModel.uiState.searchOrigin)

    val firstFit = SearchAreaFit(firstOrigin, C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM)
    val secondFit = SearchAreaFit(secondOrigin, C.LocationBasedArtworkDefaults.SEARCH_RADIUS_KM)
    viewModel.consumeSearchAreaFit(firstFit)
    assertEquals(secondFit, viewModel.uiState.pendingSearchAreaFit)
    viewModel.consumeSearchAreaFit(secondFit)
    assertNull(viewModel.uiState.pendingSearchAreaFit)
  }

  @Test
  fun setSearchOrigin_requestFailureKeepsOriginAndClearsLoading() = runTest {
    val repository = FakeWikiDataRepository(emptyList(), shouldFail = true)
    val viewModel = createViewModel(repository)
    val origin = Coordinate(45.51, 7.62)

    viewModel.setSearchOrigin(origin)
    runCurrent()

    assertEquals(origin, viewModel.uiState.searchOrigin)
    assertEquals(R.string.error_network, viewModel.uiState.errorMsg)
    assertFalse(viewModel.uiState.isLoadingRemoteArtworks)
    assertEquals(1, repository.searchAreas.size)
  }

  @Test
  fun unauthenticatedSavedArtworkRead_keepsMapUsable() = runTest {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.loadSavedArtworks()

    advanceUntilIdle()

    assertEquals(emptyList<Artwork>(), viewModel.uiState.savedArtworks)
    assertNull(viewModel.uiState.errorMsg)
  }

  @Test
  fun setLocationPermissionError_correctlyExposes_LocationPermissionError() = runTest {
    val viewModel = createViewModel(FakeLocationProvider())
    assertNull(viewModel.uiState.errorMsg)

    viewModel.setLocationPermissionError(AppException.UserLocationError())

    assertEquals(R.string.error_user_location, viewModel.uiState.errorMsg)
  }

  private fun createViewModel(fakeLocationProvider: FakeLocationProvider): MapViewModel =
      MapViewModel(
          ArtworkRepositoryProvider.mockRepository,
          ArtworkRepositoryProvider.mockRepository,
          FakeWalkingRouteRepository(),
          fakeLocationProvider,
      )

  private fun createViewModel(
      wikiDataRepository: WikiDataRepository,
      walkingRouteRepository: WalkingRouteRepository = FakeWalkingRouteRepository(),
      locationProvider: FakeLocationProvider = FakeLocationProvider(),
  ): MapViewModel =
      MapViewModel(
          wikiDataRepository,
          EmptySavedArtworksRepository(),
          walkingRouteRepository,
          locationProvider,
      )

  private suspend fun TestScope.createArrivedViewModel(): MapViewModel {
    val repository = FakeWikiDataRepository(emptyList())
    val artwork = artworkWithLocation("arrived")
    val destination = requireNotNull(artwork.location)
    val walkingRouteRepository =
        FakeWalkingRouteRepository(
            route =
                WalkingRoute(
                    listOf(
                        Coordinate(46.51, 6.63),
                        Coordinate(destination.latitude, destination.longitude),
                    ),
                    1.minutes,
                    1,
                )
        )
    val viewModel = createViewModel(repository, walkingRouteRepository)
    viewModel.updateUserLocation(UserLocation(46.51, 6.63))
    runCurrent()
    viewModel.setSearchOrigin(Coordinate(45.51, 7.62))
    runCurrent()
    viewModel.loadRouteTo(artwork)
    runCurrent()
    viewModel.updateUserLocation(UserLocation(destination.latitude, destination.longitude))
    runCurrent()
    assertTrue(viewModel.hasArrived.value)
    return viewModel
  }

  @Test
  fun loadRouteTo_success_exposesRouteAndArtwork() = runTest {
    val artwork = artworkWithLocation("destination")
    val route = WalkingRoute(listOf(Coordinate(46.52, 6.63)), 12.minutes, 850)
    val repository = FakeWalkingRouteRepository(route = route)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(RouteUiState.Success(route, artwork), viewModel.routeUiState)
    assertEquals(Coordinate(46.52, 6.63), repository.origin)
    assertEquals(Coordinate(46.52, 6.64), repository.destination)
  }

  @Test
  fun selectArtwork_whenNoArtworkSelected_thenStoresSelectionWithoutRoute() = runTest {
    val artwork = artworkWithLocation("selected")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )

    viewModel.selectArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(0, repository.callCount)
  }

  @Test
  fun selectArtwork_whenSameArtworkIsRouteDestination_thenKeepsSelectionAndRoute() = runTest {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    viewModel.selectArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertTrue(viewModel.routeUiState is RouteUiState.Success)
  }

  @Test
  fun selectArtwork_whenSameArtworkSelectedAgainWhileIdle_thenClearsSelection() = runTest {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artwork)

    viewModel.selectArtwork(artwork)

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun selectArtwork_whenRouteLoadingForSameArtwork_thenKeepsRequest() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository(blockCalls = true)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    runCurrent()
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)

    viewModel.selectArtwork(artwork)
    repository.release(0)
    advanceUntilIdle()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
    assertEquals(1, repository.callCount)
  }

  @Test
  fun selectArtwork_whenAnotherArtworkSelected_thenReplacesSelectionAndClearsRoute() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(first, second)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(first)
    advanceUntilIdle()

    viewModel.selectArtwork(second)

    assertEquals(second, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertNull(viewModel.routeProgressUiState)
    assertEquals(1, repository.callCount)
  }

  @Test
  fun selectArtwork_whenRouteLoadingForAnotherArtwork_thenCancelsRequest() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second")
    val repository = FakeWalkingRouteRepository(blockCalls = true)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(first, second)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(first)
    runCurrent()

    viewModel.selectArtwork(second)
    advanceUntilIdle()

    assertEquals(second, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(1, repository.callCount)

    // Release the parked first request. It must have been cancelled, otherwise it would land
    // after the selection changed and flip the card back to the first artwork.
    repository.release(0)
    advanceUntilIdle()

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(second, viewModel.uiState.selectedArtwork)
  }

  @Test
  fun selectArtwork_whenRouteErrorShown_thenClearsErrorAndSelects() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second")
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(first, second)),
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(exception = AppException.Network()),
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(first)
    advanceUntilIdle()
    assertTrue(viewModel.routeUiState is RouteUiState.Error)

    viewModel.selectArtwork(second)

    assertEquals(second, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun loadRouteTo_whenCalled_thenSelectsArtwork() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
  }

  @Test
  fun navigateToSelectedArtwork_whenSelectionExists_thenLoadsRoute() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.selectArtwork(artwork)

    viewModel.navigateToSelectedArtwork()
    advanceUntilIdle()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
    assertEquals(1, repository.callCount)
  }

  @Test
  fun navigateToSelectedArtwork_whenNoSelection_thenDoesNothing() = runTest {
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(emptyList()),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )

    viewModel.navigateToSelectedArtwork()
    advanceUntilIdle()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(0, repository.callCount)
  }

  @Test
  fun clearRoute_whenArtworkSelected_thenClearsSelection() = runTest {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artwork)

    viewModel.clearRoute()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun dismissSelectedArtwork_whenIdle_thenClearsOnlyTheSelection() = runTest {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artwork)

    viewModel.dismissSelectedArtwork()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun dismissSelectedArtwork_whenRouteActive_thenKeepsSelectionAndRoute() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    viewModel.dismissSelectedArtwork()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
  }

  @Test
  fun dismissSelectedArtwork_whenRouteLoading_thenKeepsSelectionAndRequest() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository(blockCalls = true)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    runCurrent()
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)

    viewModel.dismissSelectedArtwork()
    repository.release(0)
    advanceUntilIdle()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
    assertEquals(1, repository.callCount)
  }

  @Test
  fun dismissSelectedArtwork_whenRouteErrorShown_thenClearsSelectionAndError() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(exception = AppException.Network()),
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    viewModel.dismissSelectedArtwork()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun dismissSelectedArtwork_whenLocationUnavailable_thenClearsSelectionAndState() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.loadRouteTo(artwork)
    viewModel.setLocationError(AppException.UserLocationError())
    assertEquals(RouteUiState.LocationUnavailable, viewModel.routeUiState)

    viewModel.dismissSelectedArtwork()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun dismissGoogleMapsSuggestion_persistsUntilRouteCleared() {
    val viewModel = createViewModel(FakeLocationProvider())
    val destination = Coordinate(48.8584, 2.2945)

    viewModel.dismissGoogleMapsSuggestion(destination)
    assertEquals(setOf(destination), viewModel.dismissedGoogleMapsSuggestions)

    viewModel.clearRoute()
    assertEquals(emptySet<Coordinate>(), viewModel.dismissedGoogleMapsSuggestions)
  }

  @Test
  fun clearRoute_whenRouteActive_thenStopsUpdatesAndClearsProgressAndSelection() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    viewModel.startLocationUpdates()
    advanceUntilIdle()
    assertEquals(primaryRouteDestination, viewModel.uiState.selectedArtwork)
    assertNotNull(viewModel.routeProgressUiState)

    viewModel.clearRoute()
    advanceUntilIdle()

    assertNull(viewModel.uiState.selectedArtwork)
    assertNull(viewModel.routeProgressUiState)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(0, provider.activeCollectors)
  }

  @Test
  fun retryRoute_afterError_keepsSelectedArtwork() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository(exception = AppException.Network())
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertTrue(viewModel.routeUiState is RouteUiState.Error)

    viewModel.retryRoute()
    advanceUntilIdle()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(2, repository.callCount)
  }

  @Test
  fun loadRouteTo_withoutLocation_waitsForLocationThenLoadsRoute() = runTest {
    val artwork = artworkWithLocation("destination")
    val route = WalkingRoute(emptyList(), 12.minutes, 850)
    val repository = FakeWalkingRouteRepository(route = route)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(emptyList()),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )

    viewModel.loadRouteTo(artwork)
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)

    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    advanceUntilIdle()

    assertEquals(RouteUiState.Success(route, artwork), viewModel.routeUiState)
  }

  @Test
  fun loadRouteTo_withoutLocation_thenLocationFails_exposesLocationUnavailable() = runTest {
    val failures =
        listOf<Pair<String, (MapViewModel) -> Unit>>(
            "no location returned" to { vm -> vm.acquireLocation() },
            "permission denied" to
                { vm ->
                  vm.setLocationPermissionError(AppException.UserLocationError())
                },
        )

    failures.forEach { (name, fail) ->
      val viewModel =
          createViewModel(FakeLocationProvider(errorType = AppException.UserLocationError()))

      viewModel.loadRouteTo(artworkWithLocation("destination"))
      fail(viewModel)

      advanceUntilIdle()
      assertEquals(name, RouteUiState.LocationUnavailable, viewModel.routeUiState)
    }
  }

  @Test
  fun loadRouteTo_routeServiceNotFound_exposesNoRoute() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(exception = AppException.NotFound()),
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(RouteUiState.NoRoute, viewModel.routeUiState)
  }

  @Test
  fun loadRouteTo_artworkWithoutLocation_exposesNoRoute() = runTest {
    val artwork = sampleArtwork("destination")
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            FakeWalkingRouteRepository(),
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(RouteUiState.NoRoute, viewModel.routeUiState)
  }

  @Test
  fun loadRouteTo_mapsRepositoryExceptionsToRouteErrors() = runTest {
    val artwork = artworkWithLocation("destination")
    val cases =
        listOf(
            Triple(AppException.Network(), RouteErrorKind.NETWORK, R.string.error_network),
            Triple(
                AppException.RateLimited(true),
                RouteErrorKind.TEMPORARY_RATE_LIMIT,
                R.string.error_rate_limited_minute,
            ),
            Triple(
                AppException.RateLimited(false),
                RouteErrorKind.DAILY_RATE_LIMIT,
                R.string.error_rate_limited_daily,
            ),
            Triple(AppException.InvalidData(), RouteErrorKind.GENERIC, R.string.error_invalid_data),
            Triple(
                AppException.Unauthorized(),
                RouteErrorKind.GENERIC,
                R.string.error_unauthorized,
            ),
            Triple(AppException.Unknown(), RouteErrorKind.GENERIC, R.string.error_unknown),
        )

    cases.forEach { (exception, expectedKind, expectedMessage) ->
      val viewModel =
          MapViewModel(
              FakeWikiDataRepository(listOf(artwork)),
              EmptySavedArtworksRepository(),
              FakeWalkingRouteRepository(exception = exception),
              FakeLocationProvider(),
          )
      viewModel.updateUserLocation(UserLocation(46.52, 6.63))

      viewModel.loadRouteTo(artwork)
      advanceUntilIdle()

      assertEquals(RouteUiState.Error(expectedKind, expectedMessage), viewModel.routeUiState)
    }
  }

  @Test
  fun loadRouteTo_afterAcquisitionFailure_exposesLocationUnavailableImmediately() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.setLocationError(AppException.UserLocationError())

    viewModel.loadRouteTo(artwork)

    assertEquals(RouteUiState.LocationUnavailable, viewModel.routeUiState)

    // A location arriving later must not start a route nobody is waiting for.
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    advanceUntilIdle()

    assertEquals(RouteUiState.LocationUnavailable, viewModel.routeUiState)
    assertEquals(0, repository.callCount)
  }

  @Test
  fun loadRouteTo_sameArtworkWhileRouteShown_doesNotRequestAgain() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(1, repository.callCount)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
  }

  @Test
  fun loadRouteTo_duringRecalculation_discardsTheLateRecalculationResponse() = runTest {
    val provider = FakeLocationProvider()
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(provider, repository)
    startOffRoute(viewModel, provider)
    // Positions among the calls blocked from here on, in the order they are made.
    val recalculationCall = 0
    val newRouteCall = 1
    repository.blockCalls = true
    viewModel.recalculateRoute()
    runCurrent()

    viewModel.loadRouteTo(alternateRouteDestination)
    runCurrent()
    assertEquals(RouteRecalculationUiState(), viewModel.recalculationUiStateFlow.value)

    repository.release(newRouteCall)
    runCurrent()
    // The recalculation answers last, after the route that replaced it.
    repository.release(recalculationCall)
    runCurrent()

    assertEquals(
        RouteUiState.Success(repository.route, alternateRouteDestination),
        viewModel.routeUiState,
    )
  }

  @Test
  fun clearRoute_whenRouteLoading_thenCancelsRequestAndClearsSelection() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository(blockCalls = true)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)
    runCurrent()
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    assertEquals(artwork, viewModel.uiState.selectedArtwork)

    viewModel.clearRoute()
    repository.release(0)
    advanceUntilIdle()

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(1, repository.callCount)
  }

  @Test
  fun retryRoute_reloadsTheLastArtwork() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()
    viewModel.retryRoute()
    advanceUntilIdle()

    assertEquals(2, repository.callCount)
    assertEquals(RouteUiState.Success(repository.route, artwork), viewModel.routeUiState)
  }

  @Test
  fun retryRoute_withoutPreviousArtwork_doesNothing() = runTest {
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.retryRoute()

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun clearRoute_clearsTheArtworkUsedByRetry() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(artwork)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    viewModel.clearRoute()
    viewModel.retryRoute()
    advanceUntilIdle()

    assertEquals(1, repository.callCount)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun secondRouteRequest_replacesPendingFirstRequest() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second")
    val repository = FakeWalkingRouteRepository()
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(first, second)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )

    viewModel.loadRouteTo(first)
    viewModel.loadRouteTo(second)
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    advanceUntilIdle()

    assertEquals(RouteUiState.Success(repository.route, second), viewModel.routeUiState)
  }

  @Test
  fun routeBounds_containsPathUserAndDestination() {
    val destination = artworkWithLocation("destination", longitude = 6.65, latitude = 46.54)

    val bounds =
        routeBounds(
            path = listOf(Coordinate(46.53, 6.64)),
            userLocation = UserLocation(46.52, 6.63),
            destination = destination,
        )

    assertTrue(bounds!!.contains(LatLng(46.52, 6.63)))
    assertTrue(bounds.contains(LatLng(46.53, 6.64)))
    assertTrue(bounds.contains(LatLng(46.54, 6.65)))
  }

  @Test
  fun routeBounds_withoutAnyPoints_returnsNull() {
    val destination = sampleArtwork("destination")

    assertNull(routeBounds(emptyList(), null, destination))
  }

  @Test
  fun secondRouteRequest_cancelsFirstRequest() = runTest {
    val first = artworkWithLocation("first", longitude = 6.64, latitude = 46.52)
    val second = artworkWithLocation("second", longitude = 6.65, latitude = 46.53)
    val route = WalkingRoute(emptyList(), 5.minutes, 100)
    val repository = FakeWalkingRouteRepository(blockCalls = true, route = route)
    val viewModel =
        MapViewModel(
            FakeWikiDataRepository(listOf(first, second)),
            EmptySavedArtworksRepository(),
            repository,
            FakeLocationProvider(),
        )
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))

    viewModel.loadRouteTo(first)
    runCurrent()
    viewModel.loadRouteTo(second)
    runCurrent()
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    repository.release(0)
    runCurrent()
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    repository.release(1)
    advanceUntilIdle()

    assertEquals(RouteUiState.Success(route, second), viewModel.routeUiState)
  }

  @Test
  fun routeProgress_remainingShrinksAndDurationScales() = runTest {
    val viewModel = createRouteViewModel(walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    advanceUntilIdle()
    val atStart = viewModel.routeProgressUiState!!

    viewModel.updateUserLocation(UserLocation(46.0015, 6.0)) // halfway
    val halfway = viewModel.routeProgressUiState!!

    assertTrue(halfway.remainingDistanceMeters < atStart.remainingDistanceMeters)
    assertEquals(atStart.remainingDistanceMeters / 2, halfway.remainingDistanceMeters, 1.0)
    assertEquals(300.0, halfway.remainingDurationSeconds, 2.0) // half of 10 minutes
    assertEquals(46.0015, halfway.path.first().latitude, 1e-6)
  }

  @Test
  fun routeProgress_doesNotMoveBackwards() = runTest {
    val viewModel = createRouteViewModel(walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0025, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    advanceUntilIdle()
    val ahead = viewModel.routeProgressUiState!!

    viewModel.updateUserLocation(UserLocation(46.0005, 6.0))
    assertEquals(
        ahead.remainingDistanceMeters,
        viewModel.routeProgressUiState!!.remainingDistanceMeters,
        1.0,
    )
  }

  @Test
  fun routeProgress_makesNoExtraRoutingCalls() = runTest {
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(walkingRouteRepository = repository)
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    advanceUntilIdle()

    viewModel.updateUserLocation(UserLocation(46.001, 6.0))
    viewModel.updateUserLocation(UserLocation(46.002, 6.0))
    assertEquals(1, repository.callCount)
  }

  @Test
  fun routeProgress_resetsOnClearRoute() = runTest {
    val viewModel = createRouteViewModel(walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    advanceUntilIdle()
    assertNotNull(viewModel.routeProgressUiState)

    viewModel.clearRoute()
    assertNull(viewModel.routeProgressUiState)
  }

  @Test
  fun locationUpdates_areForwardedToUserLocation() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.startLocationUpdates()
    advanceUntilIdle()

    provider.updates.tryEmit(UserLocation(46.0015, 6.0))
    advanceUntilIdle()
    assertEquals(UserLocation(46.0015, 6.0), viewModel.uiState.userLocation)
  }

  @Test
  fun startLocationUpdates_twiceCreatesOneCollector() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.startLocationUpdates()
    viewModel.startLocationUpdates()
    advanceUntilIdle()
    assertEquals(1, provider.activeCollectors)
  }

  @Test
  fun stopLocationUpdates_cancelsCollectionAndIgnoresLaterLocations() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.startLocationUpdates()
    advanceUntilIdle()

    viewModel.stopLocationUpdates()
    advanceUntilIdle()
    assertEquals(0, provider.activeCollectors)

    provider.updates.tryEmit(UserLocation(46.0015, 6.0))
    advanceUntilIdle()
    assertNull(viewModel.uiState.userLocation)
  }

  @Test
  fun clearRoute_stopsLocationUpdates() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    viewModel.startLocationUpdates()
    advanceUntilIdle()
    assertEquals(1, provider.activeCollectors)

    viewModel.clearRoute()
    advanceUntilIdle()
    assertEquals(0, provider.activeCollectors)
  }

  @Test
  fun locationUpdates_trimTheActiveRoute() = runTest {
    val provider = FakeLocationProvider()
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    viewModel.loadRouteTo(primaryRouteDestination)
    viewModel.startLocationUpdates()
    advanceUntilIdle()
    val atStart = viewModel.routeProgressUiState!!

    provider.updates.tryEmit(UserLocation(46.0015, 6.0))
    advanceUntilIdle()
    assertEquals(
        atStart.remainingDistanceMeters / 2,
        viewModel.routeProgressUiState!!.remainingDistanceMeters,
        1.0,
    )
  }

  @Test
  fun locationUpdates_failureSetsErrorInsteadOfCrashing() = runTest {
    val provider = FakeLocationProvider(errorType = AppException.UserLocationError())
    val viewModel =
        createRouteViewModel(provider, walkingRouteRepository = primaryRouteRepository())
    viewModel.startLocationUpdates()
    advanceUntilIdle()
    assertNotNull(viewModel.uiState.errorMsg)
  }

  @Test
  fun offRouteDetection_afterConsecutiveOffRouteUpdates_offersRecalculationUntilBackOnRoute() =
      runTest {
        val provider = FakeLocationProvider()
        val repository = primaryRouteRepository()
        val viewModel = createRouteViewModel(provider, repository)
        startPrimaryRoute(viewModel, provider)
        val calls = repository.callCount

        emit(provider, offRouteLocationBeyondThreshold, OFF_ROUTE_UPDATES_REQUIRED - 1)
        assertFalse(viewModel.recalculationUiStateFlow.value.isAvailable)
        viewModel.recalculateRoute() // not available yet: ignored
        runCurrent()
        assertEquals(calls, repository.callCount)

        emit(provider, offRouteLocationBeyondThreshold)
        assertTrue(viewModel.recalculationUiStateFlow.value.isAvailable)

        emit(provider, backOnRouteLocation) // back on the route: hidden, and the count starts over
        assertFalse(viewModel.recalculationUiStateFlow.value.isAvailable)
        emit(provider, offRouteLocationBeyondThreshold, OFF_ROUTE_UPDATES_REQUIRED - 1)
        assertFalse(viewModel.recalculationUiStateFlow.value.isAvailable)
      }

  @Test
  fun recalculateRoute_whenRequested_keepsOldRouteWhileLoadingThenReplacesIt() = runTest {
    val provider = FakeLocationProvider()
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(provider, repository)
    startOffRoute(viewModel, provider)
    val oldRoute = repository.route
    repository.route = recalculatedRoute
    repository.blockCalls = true

    viewModel.recalculateRoute()
    runCurrent()

    assertTrue(viewModel.recalculationUiStateFlow.value.isLoading)
    assertEquals(RouteUiState.Success(oldRoute, primaryRouteDestination), viewModel.routeUiState)
    assertEquals(
        Coordinate(
            offRouteLocationBeyondThreshold.latitude,
            offRouteLocationBeyondThreshold.longitude,
        ),
        repository.origin,
    )

    repository.release(0)
    runCurrent()

    assertEquals(
        RouteUiState.Success(recalculatedRoute, primaryRouteDestination),
        viewModel.routeUiState,
    )
    assertEquals(
        RouteRecalculationUiState(isCoolingDown = true),
        viewModel.recalculationUiStateFlow.value,
    )
  }

  @Test
  fun recalculateRoute_whenRequestFails_keepsOldRouteAndIgnoresRequestsUntilCooldownEnds() =
      runTest {
        val provider = FakeLocationProvider()
        val repository = primaryRouteRepository()
        val viewModel = createRouteViewModel(provider, repository)
        startOffRoute(viewModel, provider)
        val calls = repository.callCount
        repository.exception =
            AppException.NotFound() // not an Error state: must fall back to GENERIC

        viewModel.recalculateRoute()
        runCurrent()
        assertEquals(
            RouteUiState.Success(repository.route, primaryRouteDestination),
            viewModel.routeUiState,
        )
        assertEquals(RouteErrorKind.GENERIC, viewModel.recalculationUiStateFlow.value.error?.kind)

        viewModel.recalculateRoute() // still cooling down: ignored
        runCurrent()
        assertEquals(calls + 1, repository.callCount)

        advanceTimeBy(RECALCULATE_COOLDOWN_MS.milliseconds)
        runCurrent()
        viewModel.recalculateRoute()
        runCurrent()
        assertEquals(calls + 2, repository.callCount)
      }

  @Test
  fun clearRoute_duringRecalculation_cancelsRequestAndResetsState() = runTest {
    val provider = FakeLocationProvider()
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(provider, repository)
    startOffRoute(viewModel, provider)
    repository.blockCalls = true
    viewModel.recalculateRoute()
    runCurrent()

    viewModel.clearRoute()
    repository.release(0) // a late response must not bring the route back
    runCurrent()

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(RouteRecalculationUiState(), viewModel.recalculationUiStateFlow.value)
  }

  @Test
  fun arrival_withinThresholdOfDestination_marksArrivedAndStopsTracking() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    startPrimaryRoute(viewModel, provider)

    emit(provider, locationOutsideArrivalThreshold)
    assertFalse(viewModel.hasArrived.value)
    assertEquals(1, provider.activeCollectors)

    emit(provider, locationWithinArrivalThreshold)
    assertTrue(viewModel.hasArrived.value)
    assertEquals(0, provider.activeCollectors)
  }

  @Test
  fun arrival_whenRouteLoadsWhileAlreadyAtDestination_marksArrived() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    viewModel.startLocationUpdates()
    runCurrent()
    viewModel.loadRouteTo(primaryRouteDestination)

    emit(provider, locationWithinArrivalThreshold)

    assertTrue(viewModel.hasArrived.value)
    assertEquals(0, provider.activeCollectors)
  }

  @Test
  fun startLocationUpdates_afterArrival_doesNotRestartTracking() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    startPrimaryRoute(viewModel, provider)
    emit(provider, locationWithinArrivalThreshold)

    viewModel.startLocationUpdates()
    runCurrent()

    assertEquals(0, provider.activeCollectors)
    assertTrue(viewModel.hasArrived.value)
  }

  @Test
  fun arrival_duringRecalculation_cancelsTheRequestAndHidesTheButton() = runTest {
    val provider = FakeLocationProvider()
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(provider, repository)
    startOffRoute(viewModel, provider)
    val oldRoute = repository.route
    repository.route = recalculatedRoute
    repository.blockCalls = true
    viewModel.recalculateRoute()
    runCurrent()

    emit(provider, locationWithinArrivalThreshold)
    repository.release(0) // the late response must not replace the route
    runCurrent()

    assertEquals(RouteRecalculationUiState(), viewModel.recalculationUiStateFlow.value)
    assertEquals(RouteUiState.Success(oldRoute, primaryRouteDestination), viewModel.routeUiState)
  }

  @Test
  fun arrival_whenReachedWhileOffRoute_doesNotOfferRecalculation() = runTest {
    val provider = FakeLocationProvider()
    // The route ends 100 m short of the artwork, so the artwork can be reached far from the route.
    val repository =
        FakeWalkingRouteRepository(route = WalkingRoute(primaryRoutePath.take(3), 10.minutes, 222))
    val viewModel = createRouteViewModel(provider, repository)
    startPrimaryRoute(viewModel, provider)
    emit(provider, offRouteLocationBeyondThreshold, OFF_ROUTE_UPDATES_REQUIRED - 1)

    emit(
        provider,
        offRouteLocationWithinArrivalThreshold,
    )

    assertTrue(viewModel.hasArrived.value)
    assertFalse(viewModel.recalculationUiStateFlow.value.isAvailable)
  }

  @Test
  fun loadRouteTo_afterArrival_resetsArrivalAndAllowsTrackingAgain() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    startPrimaryRoute(viewModel, provider)
    emit(provider, locationWithinArrivalThreshold)

    viewModel.loadRouteTo(alternateRouteDestination)
    runCurrent()
    assertFalse(viewModel.hasArrived.value)

    viewModel.startLocationUpdates()
    runCurrent()
    assertEquals(1, provider.activeCollectors)
  }

  @Test
  fun loadRouteTo_sameArtworkAfterArrival_waitsForAFreshLocationThenStartsANewRoute() = runTest {
    val provider = FakeLocationProvider()
    val repository = primaryRouteRepository()
    val viewModel = createRouteViewModel(provider, repository)
    startPrimaryRoute(viewModel, provider)
    emit(provider, locationWithinArrivalThreshold)
    val calls = repository.callCount

    viewModel.loadRouteTo(primaryRouteDestination)
    runCurrent()
    // The stored location is where the user arrived: no request until a fresh fix comes in.
    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    assertEquals(calls, repository.callCount)

    viewModel.startLocationUpdates() // what the lifecycle effect does once arrival is reset
    runCurrent()
    emit(provider, onRouteLocation) // the user has walked away
    assertFalse(viewModel.hasArrived.value)
    assertEquals(calls + 1, repository.callCount)
    assertEquals(
        RouteUiState.Success(repository.route, primaryRouteDestination),
        viewModel.routeUiState,
    )
  }

  @Test
  fun loadRouteTo_sameArtworkAfterArrival_arrivesAgainWhenStillAtDestination() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    startPrimaryRoute(viewModel, provider)
    emit(provider, locationWithinArrivalThreshold)

    viewModel.loadRouteTo(primaryRouteDestination)
    viewModel.startLocationUpdates()
    runCurrent()
    emit(provider, locationWithinArrivalThreshold) // the user is still there

    assertTrue(viewModel.hasArrived.value)
  }

  @Test
  fun clearRoute_afterArrival_resetsArrival() = runTest {
    val provider = FakeLocationProvider()
    val viewModel = createRouteViewModel(provider, primaryRouteRepository())
    startPrimaryRoute(viewModel, provider)
    emit(provider, locationWithinArrivalThreshold)

    viewModel.clearRoute()

    assertFalse(viewModel.hasArrived.value)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  // -------------------------------------------------------------------------------------------
  // Camera requests, following mode and artwork focus
  // -------------------------------------------------------------------------------------------

  @Test
  fun initialState_followsTheUserWithoutAnyCameraRequest() {
    val viewModel = createViewModel(FakeLocationProvider())

    assertTrue(viewModel.uiState.isFollowingUser)
    assertNull(viewModel.uiState.lastCamera)
    assertNull(viewModel.uiState.pendingCamera)
  }

  @Test
  fun selectArtwork_whenNoArtworkSelected_thenStopsFollowingAndRequestsCamera() {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.selectArtwork(artwork)

    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun selectArtwork_whenArtworkHasNoLocation_thenSelectsWithoutCameraRequest() {
    val artwork = sampleArtwork("nowhere")
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.selectArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertNull(viewModel.uiState.pendingCamera)
  }

  @Test
  fun selectArtwork_whenRoutingToSameArtwork_thenDoesNotMoveCamera() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()
    viewModel.consumePendingCamera()

    viewModel.selectArtwork(artwork)

    assertNull(viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenIdle_thenSelectsStopsFollowingAndRequestsCamera() {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.focusArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(artwork, viewModel.uiState.focusedArtwork)
    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
  }

  @Test
  fun unselectArtwork_keepsFocusedArtworkForMapMarker() {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artwork)

    viewModel.unselectArtwork()

    assertNull(viewModel.uiState.selectedArtwork)
    assertEquals(artwork, viewModel.uiState.focusedArtwork)
  }

  @Test
  fun focusArtwork_whenArtworkAlreadySelected_thenKeepsItSelectedAndMovesCameraAgain() {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artwork)
    viewModel.consumePendingCamera()

    // selectArtwork would toggle the selection off here; focusArtwork must not.
    viewModel.focusArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenArtworkHasNoLocation_thenSelectsWithoutCameraRequest() {
    val artwork = sampleArtwork("nowhere")
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.focusArtwork(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertNull(viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenRoutingToSameArtwork_thenKeepsRouteAndMovesCamera() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel = createRouteViewModel()
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()
    viewModel.consumePendingCamera()

    viewModel.focusArtwork(artwork)

    assertTrue(viewModel.routeUiState is RouteUiState.Success)
    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenRouteLoadingForSameArtwork_thenKeepsTheRequest() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository(blockCalls = true)
    val viewModel = createRouteViewModel(walkingRouteRepository = repository)
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    runCurrent()

    viewModel.focusArtwork(artwork)
    runCurrent()

    assertEquals(RouteUiState.Loading, viewModel.routeUiState)
    assertEquals(1, repository.callCount)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenRoutingToAnotherArtwork_thenClearsRouteAndFocusesTheNewOne() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second", longitude = 6.70, latitude = 46.60)
    val viewModel = createRouteViewModel()
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(first)
    advanceUntilIdle()

    viewModel.focusArtwork(second)

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(second, viewModel.uiState.selectedArtwork)
    assertEquals(cameraOn(second), viewModel.uiState.pendingCamera)
  }

  @Test
  fun focusArtwork_whenRouteErrorShown_thenClearsErrorAndFocuses() = runTest {
    val first = artworkWithLocation("first")
    val second = artworkWithLocation("second", longitude = 6.70, latitude = 46.60)
    val repository = FakeWalkingRouteRepository(exception = AppException.Network())
    val viewModel = createRouteViewModel(walkingRouteRepository = repository)
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(first)
    advanceUntilIdle()
    assertTrue(viewModel.routeUiState is RouteUiState.Error)

    viewModel.focusArtwork(second)

    assertEquals(RouteUiState.Idle, viewModel.routeUiState)
    assertEquals(second, viewModel.uiState.selectedArtwork)
  }

  @Test
  fun focusArtwork_thenLocationUpdate_thenStaysDetachedFromTheUser() = runTest {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artwork)

    viewModel.updateUserLocation(UserLocation(46.0, 6.0))
    advanceUntilIdle()

    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun loadRouteTo_thenStopsFollowingAndRequestsCameraOnTheArtwork() {
    val artwork = artworkWithLocation("destination")
    val viewModel = createViewModel(FakeLocationProvider())

    // No location yet: the route waits for a fix, but the camera must already move.
    viewModel.loadRouteTo(artwork)

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun loadRouteTo_whenAlreadyRoutingToArtwork_thenStillRefocusesCamera() = runTest {
    val artwork = artworkWithLocation("destination")
    val repository = FakeWalkingRouteRepository()
    val viewModel = createRouteViewModel(walkingRouteRepository = repository)
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()
    viewModel.consumePendingCamera()

    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    assertEquals(1, repository.callCount)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun unselectArtwork_whenSelected_thenClearsSelection() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artworkWithLocation("selected"))

    viewModel.unselectArtwork()

    assertNull(viewModel.uiState.selectedArtwork)
  }

  @Test
  fun unselectArtwork_whenRouteActive_thenKeepsSelectionAndRoute() = runTest {
    val artwork = artworkWithLocation("destination")
    val viewModel = createRouteViewModel()
    viewModel.updateUserLocation(UserLocation(46.52, 6.63))
    viewModel.loadRouteTo(artwork)
    advanceUntilIdle()

    // Leaving for the details screen must not end the navigation.
    viewModel.unselectArtwork()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertEquals(
        RouteUiState.Success(WalkingRoute(emptyList(), 1.minutes, 1), artwork),
        viewModel.routeUiState,
    )
  }

  @Test
  fun unselectArtwork_whenNothingSelected_thenStateIsUnchanged() = runTest {
    val viewModel = createViewModel(FakeLocationProvider())
    advanceUntilIdle()
    val before = viewModel.uiState

    viewModel.unselectArtwork()

    assertEquals(before, viewModel.uiState)
  }

  @Test
  fun onCameraSettled_storesTheLatestCameraOnly() {
    val viewModel = createViewModel(FakeLocationProvider())
    val latest = MapCamera(46.6, 6.7, 12f)

    viewModel.onCameraSettled(MapCamera(46.5, 6.6, 15f))
    viewModel.onCameraSettled(latest)

    assertEquals(latest, viewModel.uiState.lastCamera)
  }

  @Test
  fun onCameraSettled_doesNotTouchFollowingOrPendingCamera() {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artwork)

    viewModel.onCameraSettled(MapCamera(46.6, 6.7, 12f))

    assertFalse(viewModel.uiState.isFollowingUser)
    assertEquals(cameraOn(artwork), viewModel.uiState.pendingCamera)
  }

  @Test
  fun stopFollowingUser_whenFollowing_thenTurnsFollowingOff() {
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.stopFollowingUser()

    assertFalse(viewModel.uiState.isFollowingUser)
  }

  @Test
  fun stopFollowingUser_whenAlreadyStopped_thenStaysOff() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.stopFollowingUser()

    viewModel.stopFollowingUser()

    assertFalse(viewModel.uiState.isFollowingUser)
  }

  @Test
  fun stopFollowingUser_doesNotTouchTheRestOfTheState() {
    val artwork = artworkWithLocation("selected")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.selectArtwork(artwork)
    viewModel.onCameraSettled(MapCamera(46.6, 6.7, 12f))
    val before = viewModel.uiState

    viewModel.stopFollowingUser()

    assertEquals(before, viewModel.uiState)
  }

  @Test
  fun followUser_afterStopping_thenFollowsAgain() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.stopFollowingUser()

    viewModel.followUser()

    assertTrue(viewModel.uiState.isFollowingUser)
  }

  @Test
  fun followUser_afterFocusingAnArtwork_thenFollowsAgain() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artworkWithLocation("focused"))

    viewModel.followUser()

    assertTrue(viewModel.uiState.isFollowingUser)
  }

  @Test
  fun followUser_whenAlreadyFollowing_thenStateIsUnchanged() {
    val viewModel = createViewModel(FakeLocationProvider())
    val before = viewModel.uiState

    // The screen relies on the flag flipping to recenter, so this call is a no-op by design.
    viewModel.followUser()

    assertEquals(before, viewModel.uiState)
  }

  @Test
  fun consumePendingCamera_whenRequestPending_thenClearsIt() {
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artworkWithLocation("focused"))
    assertNotNull(viewModel.uiState.pendingCamera)

    viewModel.consumePendingCamera()

    assertNull(viewModel.uiState.pendingCamera)
  }

  @Test
  fun consumePendingCamera_keepsSelectionAndFollowingMode() {
    val artwork = artworkWithLocation("focused")
    val viewModel = createViewModel(FakeLocationProvider())
    viewModel.focusArtwork(artwork)

    viewModel.consumePendingCamera()

    assertEquals(artwork, viewModel.uiState.selectedArtwork)
    assertFalse(viewModel.uiState.isFollowingUser)
  }

  @Test
  fun consumePendingCamera_whenNothingPending_thenStaysNull() {
    val viewModel = createViewModel(FakeLocationProvider())

    viewModel.consumePendingCamera()

    assertNull(viewModel.uiState.pendingCamera)
  }

  /** The camera [MapViewModel] is expected to request when it focuses [artwork]. */
  private fun cameraOn(artwork: Artwork): MapCamera {
    val location = requireNotNull(artwork.location)
    return MapCamera(location.latitude, location.longitude, C.Constants.USER_LOCATION_ZOOM)
  }

  // Primary route fixture: a northbound route ending at the primary destination.
  private val primaryRoutePath =
      listOf(
          Coordinate(46.000, 6.0),
          Coordinate(46.001, 6.0),
          Coordinate(46.002, 6.0),
          Coordinate(46.003, 6.0),
      )
  private val primaryRouteDestination =
      artworkWithLocation("north", latitude = 46.003, longitude = 6.0)
  private val alternateRouteDestination =
      artworkWithLocation("south", latitude = 45.999, longitude = 6.0)
  private val recalculatedRoute =
      WalkingRoute(listOf(Coordinate(46.001, 6.001), Coordinate(46.003, 6.0)), 5.minutes, 250)

  // Location checkpoints used to simulate arrival and route deviation.
  private val locationWithinArrivalThreshold =
      UserLocation(46.0028, 6.0) // ~22 m from the artwork; marks arrival
  private val locationOutsideArrivalThreshold =
      UserLocation(46.0027, 6.0) // ~33 m from the artwork; does not mark arrival
  private val offRouteLocationWithinArrivalThreshold =
      UserLocation(46.0029, 6.0003) // ~26 m from artwork, ~100 m from shortened route
  private val onRouteLocation = UserLocation(46.001, 6.0)
  private val backOnRouteLocation =
      UserLocation(46.001, 6.0004) // ~31 m from route; resets off-route tracking
  private val offRouteLocationBeyondThreshold =
      UserLocation(46.001, 6.001) // ~77 m from route; counts as off-route

  private suspend fun TestScope.emit(
      provider: FakeLocationProvider,
      location: UserLocation,
      times: Int = 1,
  ) =
      repeat(times) {
        provider.updates.emit(location)
        runCurrent()
      }

  private suspend fun TestScope.startPrimaryRoute(
      viewModel: MapViewModel,
      provider: FakeLocationProvider,
  ) {
    viewModel.startLocationUpdates()
    runCurrent()
    viewModel.loadRouteTo(primaryRouteDestination) // waits for the first fix
    emit(provider, onRouteLocation)
  }

  private suspend fun TestScope.startOffRoute(
      viewModel: MapViewModel,
      provider: FakeLocationProvider,
  ) {
    startPrimaryRoute(viewModel, provider)
    emit(provider, offRouteLocationBeyondThreshold, OFF_ROUTE_UPDATES_REQUIRED)
  }

  private fun primaryRouteRepository() =
      FakeWalkingRouteRepository(route = WalkingRoute(primaryRoutePath, 10.minutes, 333))

  private fun createRouteViewModel(
      provider: FakeLocationProvider = FakeLocationProvider(),
      walkingRouteRepository: WalkingRouteRepository = FakeWalkingRouteRepository(),
  ) =
      MapViewModel(
          wikiDataRepository = FakeWikiDataRepository(listOf()),
          savedArtworksRepository = EmptySavedArtworksRepository(),
          walkingRouteRepository = walkingRouteRepository,
          locationProvider = provider,
      )

  private companion object {
    val LOCATION = UserLocation(C.Constants.DEFAULT_MAP_LAT, C.Constants.DEFAULT_MAP_LONG)

    fun sampleArtwork(uid: ArtworkId) =
        Artwork(uid, "Artwork $uid", Artist("artist", "Artist"), null, null, null, null, null)

    fun artworkWithLocation(
        uid: ArtworkId,
        longitude: Double = 6.64,
        latitude: Double = 46.52,
    ) = sampleArtwork(uid).copy(location = ArtworkLocation(longitude, latitude, null))
  }

  private open class EmptySavedArtworksRepository : SavedArtworksRepository {
    override suspend fun isArtworkSaved(uid: ArtworkId) = false

    override suspend fun saveArtwork(artwork: Artwork) = Unit

    override suspend fun removeArtworkFromSaved(uid: ArtworkId) = Unit

    override suspend fun getSavedArtworks() = emptyList<Artwork>()

    override suspend fun getSavedArtwork(uid: ArtworkId): Artwork? = null

    override suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork? = null

    override suspend fun getCachedSavedArtworks(): List<Artwork> = emptyList()

    override suspend fun getSavedArtworksOf(userId: String): List<Artwork> = emptyList()

    override suspend fun saveArtworkAddress(uid: ArtworkId, address: String) = Unit
  }

  private class FailingSavedArtworksRepository : EmptySavedArtworksRepository() {
    override suspend fun getSavedArtworks(): List<Artwork> = throw AppException.Unauthorized()
  }

  private class FakeWikiDataRepository(
      private val artworks: List<Artwork>,
      private val shouldFail: Boolean = false,
      var blockCalls: Boolean = false,
  ) : WikiDataRepository {
    val searchAreas = mutableListOf<SearchArea>()
    val searchArea: SearchArea?
      get() = searchAreas.lastOrNull()

    var resultsForSearchArea: (SearchArea) -> List<Artwork> = { artworks }
    private val releaseSignals = mutableListOf<CompletableDeferred<Unit>>()

    override suspend fun getArtworksNearLocation(
        searchArea: SearchArea,
        typeValues: List<ArtworkType>,
        limit: Int,
    ): List<Artwork> {
      searchAreas += searchArea
      if (blockCalls) {
        val releaseSignal = CompletableDeferred<Unit>()
        releaseSignals += releaseSignal
        releaseSignal.await()
      }
      if (shouldFail) throw AppException.Network()
      return resultsForSearchArea(searchArea)
    }

    fun release(index: Int) {
      releaseSignals[index].complete(Unit)
    }

    override suspend fun getArtworkCandidates(
        query: String,
        typeValues: List<ArtworkType>,
        limit: Int,
    ): List<ArtworkCandidate> {
      throw NotImplementedError("Should not be used")
    }

    override suspend fun getArtistCandidates(
        query: String,
        limit: Int,
    ): List<ArtistCandidate> {
      throw NotImplementedError("Should not be used")
    }

    override suspend fun getArtistsFromQuery(query: String, limit: Int): List<Artist> {
      throw NotImplementedError("Shouldn't be used in this test.")
    }

    override suspend fun getArtist(uid: ArtistId): Artist? {
      throw NotImplementedError("Shouldn't be used in this test.")
    }

    override suspend fun getArtwork(uid: ArtworkId): Artwork {
      return artworks.first { it.uid == uid }
    }

    override suspend fun getArtworksFromQuery(
        query: String,
        typeValues: List<ArtworkType>,
        limit: Int,
    ): List<Artwork> = emptyList()
  }

  /**
   * Controls route completion per invocation so tests can observe cancellation and ordering.
   *
   * Each blocked call waits on its own gate; recorded coordinates and configured failures let tests
   * verify the exact request sent by the ViewModel.
   */
  private class FakeWalkingRouteRepository(
      var route: WalkingRoute = WalkingRoute(emptyList(), 1.minutes, 1),
      var exception: AppException? = null,
      var blockCalls: Boolean = false,
  ) : WalkingRouteRepository {
    private val releaseSignals = mutableListOf<CompletableDeferred<Unit>>()
    var callCount = 0
    var origin: Coordinate? = null
    var destination: Coordinate? = null

    override suspend fun getWalkingRoute(
        origin: Coordinate,
        destination: Coordinate,
    ): WalkingRoute {
      callCount++
      this.origin = origin
      this.destination = destination
      if (blockCalls) {
        val releaseSignal = CompletableDeferred<Unit>()
        releaseSignals += releaseSignal
        releaseSignal.await()
      }
      exception?.let { throw it }
      return route
    }

    fun release(index: Int) {
      releaseSignals[index].complete(Unit)
    }
  }
}
