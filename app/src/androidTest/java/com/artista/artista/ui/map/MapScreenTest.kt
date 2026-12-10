// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import android.location.Location
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.Location as ArtworkLocation
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.WalkingRoute
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.theme.ArtistaTheme
import com.google.android.gms.maps.model.LatLng
import java.lang.reflect.Proxy
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies the map screen's connected user interface.
 *
 * @author Felix Burchardt, patrickmcdan
 */
@RunWith(AndroidJUnit4::class)
class MapScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private var recalculationState by mutableStateOf(RouteRecalculationUiState())
  private var recalculateCalls = 0
  private var arrived by mutableStateOf(false)

  /** Updates the recalculation state of an overlay already on screen. */
  private fun showRecalculation(newState: RouteRecalculationUiState) = composeTestRule.runOnIdle {
    recalculationState = newState
  }

  private fun recalculationRoute() =
      RouteUiState.Success(
          WalkingRoute(listOf(Coordinate(46.0, 6.0), Coordinate(46.003, 6.0)), 10.minutes, 333),
          routeArtwork().copy(location = ArtworkLocation(46.003, 6.0, "Museum")),
      )

  @Test
  fun recalculateButton_followsRecalculationState_andCallsBackOnClick() {
    setRouteOverlay(recalculationRoute(), onRecalculateRoute = { recalculateCalls++ })
    val button = composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RECALCULATE_BUTTON)
    button.assertDoesNotExist()

    showRecalculation(RouteRecalculationUiState(isAvailable = true))
    button.assertIsDisplayed().assertIsEnabled().performClick()
    assertEquals(1, recalculateCalls)

    showRecalculation(RouteRecalculationUiState(isAvailable = true, isLoading = true))
    button.assertIsNotEnabled()
    showRecalculation(RouteRecalculationUiState(isAvailable = true, isCoolingDown = true))
    button.assertIsNotEnabled()
  }

  @Test
  fun recalculationError_whenRequestFailed_isShownWithRouteAndRetryFollowsCooldownAndErrorKind() {
    setRouteOverlay(recalculationRoute(), onRecalculateRoute = { recalculateCalls++ })
    val retry = composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON)
    val networkError = RouteUiState.Error(RouteErrorKind.NETWORK, R.string.map_route_no_route)

    showRecalculation(
        RouteRecalculationUiState(isAvailable = true, isCoolingDown = true, error = networkError)
    )
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RECALCULATE_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RECALCULATE_ERROR).assertIsDisplayed()
    retry.assertIsNotEnabled()

    showRecalculation(RouteRecalculationUiState(isAvailable = true, error = networkError))
    retry.assertIsEnabled().performClick()
    assertEquals(1, recalculateCalls)

    showRecalculation(
        RouteRecalculationUiState(
            isAvailable = true,
            error =
                RouteUiState.Error(RouteErrorKind.DAILY_RATE_LIMIT, R.string.map_route_no_route),
        )
    )
    retry.assertDoesNotExist()
  }

  /** Grants location permissions before the screen starts its location request. */
  @Before
  fun grantLocationPermissions() {
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    USER_LOCATION_PERMISSIONS.forEach { permission ->
      instrumentation.uiAutomation.grantRuntimePermission(
          instrumentation.targetContext.packageName,
          permission,
      )
    }
  }

  /** Releases shell permissions after each test. */
  @After
  fun releaseShellPermissions() {
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  /** Verifies that the real Google Map surface is displayed. */
  @Test
  fun mapScreen_displaysMap() {
    setMapScreenContent()

    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_AREA_CARD).assertIsDisplayed()
  }

  /**
   * Verifies that setting and resetting a custom origin toggles its reset-button proxy.
   *
   * The origin marker is rendered by Google Maps and is not exposed as a Compose semantics node.
   */
  @Test
  fun mapScreen_customOrigin_showsAndHidesResetButtonProxy() {
    val mapViewModel =
        MapViewModel(
            ArtworkRepositoryProvider.mockRepository,
            ArtworkRepositoryProvider.mockRepository,
            WalkingRouteRepositoryRemote(),
            FakeLocationProvider(),
        )
    setMapScreenContent(mapViewModel)

    val resetButton = composeTestRule.onNodeWithTag(MapScreenTestTags.SEARCH_ORIGIN_RESET_BUTTON)
    resetButton.assertDoesNotExist()

    composeTestRule.runOnIdle { assertTrue(mapViewModel.setSearchOrigin(Coordinate(45.51, 7.62))) }
    resetButton.assertIsDisplayed()

    resetButton.performClick()
    resetButton.assertDoesNotExist()
    assertNull(mapViewModel.uiState.searchOrigin)
  }

  /** Verifies that the map screen displays its bottom navigation bar. */
  @Test
  fun mapScreen_displaysBottomNavigationBar() {
    setMapScreenContent()

    composeTestRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()
  }

  /** Verifies that the map preview renders its map and navigation. */
  @Test
  fun mapScreenPreview_displaysMapAndNavigation() {
    composeTestRule.setContent { MapScreenPreview() }

    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()
  }

  /** Verifies that the map get the device's current location properly from the ViewModel. */
  @Test
  fun mapScreen_getsLocationProperlyFromViewModel() {
    val mapViewModel =
        MapViewModel(
            ArtworkRepositoryProvider.mockRepository,
            ArtworkRepositoryProvider.mockRepository,
            WalkingRouteRepositoryRemote(),
            FakeLocationProvider(),
        )
    composeTestRule.setContent { ArtistaTheme { MapScreen(mapViewModel = mapViewModel) } }

    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
    assertEquals(
        UserLocation(MOCK_LATITUDE, MOCK_LONGITUDE),
        mapViewModel.uiState.userLocation,
    )
  }

  /** Verifies that the marker is not positioned when the mocked device has no location. */
  @Test
  fun mapScreen_doesNotDisplayMarkerWhenDeviceLocationIsUnavailable() {
    val mapViewModel =
        MapViewModel(
            ArtworkRepositoryProvider.mockRepository,
            ArtworkRepositoryProvider.mockRepository,
            WalkingRouteRepositoryRemote(),
            FakeLocationProvider(AppException.UserLocationError()),
        )
    composeTestRule.setContent { ArtistaTheme { MapScreen(mapViewModel = mapViewModel) } }

    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
    assertEquals(null, mapViewModel.uiState.userLocation)
  }

  @Test
  fun routeBounds_includesPathUserLocationAndDestination() {
    val path = listOf(Coordinate(46.0, 6.0), Coordinate(46.5, 6.5))
    val user = UserLocation(45.5, 5.5) // beyond the path's south-west corner
    val destination =
        routeArtwork()
            .copy(
                location = ArtworkLocation(longitude = 7.0, latitude = 47.0, null)
            ) // beyond the path's north-east corner

    val bounds = routeBounds(path, user, destination)

    assertEquals(LatLng(45.5, 5.5), bounds?.southwest)
    assertEquals(LatLng(47.0, 7.0), bounds?.northeast)
  }

  @Test
  fun routeBounds_returnsNull_whenNoPointsAvailable() {
    // This is the case where the LaunchedEffect returns early instead of animating the camera.
    assertNull(routeBounds(emptyList(), userLocation = null, destination = routeArtwork()))
  }

  @Test
  fun routeOverlay_success_displaysSummaryAndCloseCallsCallback() {
    var cleared = false
    val artwork = routeArtwork()
    val route = WalkingRoute(listOf(Coordinate(MOCK_LATITUDE, MOCK_LONGITUDE)), 12.minutes, 850)

    setRouteOverlay(RouteUiState.Success(route, artwork), onClearRoute = { cleared = true })

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD).assertIsDisplayed()
    composeTestRule.onNodeWithText("Artwork destination").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY)
        .assertTextEquals("12 min · 850 m")
    composeTestRule.onNodeWithTag(MapScreenTestTags.ARTWORK_CARD_DISMISS).performClick()
    assertEquals(true, cleared)
  }

  private val museum = ArtworkLocation(latitude = 48.8584, longitude = 2.2945, name = "Museum")
  private val museumCoordinate = Coordinate(48.8584, 2.2945)

  private fun museumArtwork() = routeArtwork().copy(location = museum)

  private fun longWalkState(location: ArtworkLocation? = museum) =
      RouteUiState.Success(
          WalkingRoute(
              listOf(Coordinate(MOCK_LATITUDE, MOCK_LONGITUDE), museumCoordinate),
              100.hours,
              1_000_000,
          ),
          routeArtwork().copy(location = location),
      )

  private fun googleMapsButton() =
      composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_BUTTON)

  /** Shows [state] with a known destination and checks the fallback button opens it. */
  private fun assertGoogleMapsFallbackOpens(state: RouteUiState) {
    var opened: Coordinate? = null
    setRouteOverlay(state, selectedArtwork = museumArtwork(), onOpenGoogleMaps = { opened = it })

    googleMapsButton().assertIsDisplayed().performClick()
    assertEquals(museumCoordinate, opened)
  }

  /** Shows [state] and checks no Google Maps action exists, even when a destination is known. */
  private fun assertNoGoogleMapsAction(
      state: RouteUiState,
      selectedArtwork: Artwork? = museumArtwork(),
  ) {
    setRouteOverlay(state, selectedArtwork = selectedArtwork)

    googleMapsButton().assertDoesNotExist()
  }

  @Test
  fun routeOverlay_longWalk_displaysGoogleMapsOptionAndCallsCallback() {
    var opened: Coordinate? = null
    setRouteOverlay(longWalkState(), onOpenGoogleMaps = { opened = it })

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_CARD).assertIsDisplayed()
    composeTestRule.onNodeWithText("This is a long walk").assertIsDisplayed()
    googleMapsButton().performClick()
    assertEquals(museumCoordinate, opened)
  }

  @Test
  fun routeOverlay_longWalkDismissClick_reportsDestination() {
    var dismissed: Coordinate? = null
    setRouteOverlay(longWalkState(), onDismissGoogleMapsSuggestion = { dismissed = it })

    // Invoke the click action directly so the test doesn't depend on screen size or touch
    // hit-testing.
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_DISMISS_BUTTON)
        .performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(museumCoordinate, dismissed)
  }

  @Test
  fun routeOverlay_longWalkDismissedDestination_hidesSuggestionButKeepsRoute() {
    setRouteOverlay(longWalkState(), dismissedGoogleMapsSuggestions = setOf(museumCoordinate))

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_CARD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD).assertIsDisplayed()
  }

  @Test
  fun routeOverlay_longWalkWithoutDestinationLocation_hidesSuggestion() {
    setRouteOverlay(longWalkState(location = null))

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_CARD).assertDoesNotExist()
  }

  @Test
  fun routeOverlay_longWalkArrived_hidesSuggestion() {
    arrived = true
    setRouteOverlay(longWalkState())

    composeTestRule.onNodeWithText("You've arrived").assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_GOOGLE_MAPS_CARD).assertDoesNotExist()
  }

  @Test
  fun routeOverlay_loadingWithDestination_hidesGoogleMapsAction() {
    assertNoGoogleMapsAction(RouteUiState.Loading)
  }

  @Test
  fun routeOverlay_noRouteWithDestination_offersGoogleMapsFallback() {
    assertGoogleMapsFallbackOpens(RouteUiState.NoRoute)
  }

  @Test
  fun routeOverlay_locationUnavailableWithDestination_offersGoogleMapsFallback() {
    assertGoogleMapsFallbackOpens(RouteUiState.LocationUnavailable)
  }

  @Test
  fun routeOverlay_genericErrorWithDestination_offersFallbackAndKeepsRetry() {
    assertGoogleMapsFallbackOpens(
        RouteUiState.Error(RouteErrorKind.GENERIC, R.string.error_unknown)
    )
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun routeOverlay_networkErrorWithDestination_hidesFallbackAndKeepsRetry() {
    assertNoGoogleMapsAction(RouteUiState.Error(RouteErrorKind.NETWORK, R.string.error_network))

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun routeOverlay_noRouteWithoutDestination_hidesGoogleMapsFallback() {
    assertNoGoogleMapsAction(RouteUiState.NoRoute, selectedArtwork = null)
  }

  @Test
  fun routeOverlay_locationUnavailableWithoutDestination_hidesGoogleMapsFallback() {
    assertNoGoogleMapsAction(RouteUiState.LocationUnavailable, selectedArtwork = null)
  }

  @Test
  fun routeOverlay_errorWithoutDestination_hidesGoogleMapsFallback() {
    assertNoGoogleMapsAction(
        RouteUiState.Error(RouteErrorKind.GENERIC, R.string.error_unknown),
        selectedArtwork = null,
    )
  }

  @Test
  fun routeOverlay_loading_displaysProgressMessage() {
    setRouteOverlay(RouteUiState.Loading)

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithText("Finding a walking route…").assertIsDisplayed()
  }

  @Test
  fun routeOverlay_noRoute_displaysInformationalMessage() {
    setRouteOverlay(RouteUiState.NoRoute)

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_NO_ROUTE).assertIsDisplayed()
    composeTestRule.onNodeWithText("No route found.").assertIsDisplayed()
  }

  @Test
  fun routeOverlay_noRoute_closeCallsCallback() {
    var cleared = false

    setRouteOverlay(RouteUiState.NoRoute, onClearRoute = { cleared = true })

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_CLOSE_BUTTON).performClick()
    assertEquals(true, cleared)
  }

  @Test
  fun routeOverlay_locationUnavailable_displaysMessage() {
    setRouteOverlay(RouteUiState.LocationUnavailable)

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_LOCATION_UNAVAILABLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            "We're unable to acquire your location. Please make sure device location is turned on."
        )
        .assertIsDisplayed()
  }

  @Test
  fun routeOverlay_error_withRetry_callsRetryCallback() {
    var retried = false

    setRouteOverlay(
        RouteUiState.Error(RouteErrorKind.NETWORK, R.string.error_network),
        onRetryRoute = { retried = true },
    )

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON).performClick()
    assertEquals(true, retried)
  }

  @Test
  fun routeOverlay_error_withoutRetry_hidesRetryButton() {
    setRouteOverlay(
        RouteUiState.Error(RouteErrorKind.DAILY_RATE_LIMIT, R.string.error_rate_limited_daily)
    )

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON).assertDoesNotExist()
  }

  @Test
  fun routeOverlay_error_temporaryRateLimit_showsRetryButton() {
    setRouteOverlay(
        RouteUiState.Error(RouteErrorKind.TEMPORARY_RATE_LIMIT, R.string.error_rate_limited_minute)
    )

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun routeOverlay_idle_displaysNothing() {
    setRouteOverlay(RouteUiState.Idle)

    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_LOADING).assertDoesNotExist()
  }

  /**
   * Verifies that [MapScreen] composes the route polyline and destination marker without crashing.
   * The polyline itself can't be asserted because map content isn't in the semantics tree.
   */
  @Test
  fun mapScreen_withSuccessfulRoute_composesPolylineWithoutCrashing() {
    val route = WalkingRoute(listOf(Coordinate(MOCK_LATITUDE, MOCK_LONGITUDE)), 12.minutes, 850)
    val destination = routeArtwork().copy(location = ArtworkLocation(46.523, 6.636, "Museum"))
    val walkingRepository =
        Proxy.newProxyInstance(
            WalkingRouteRepository::class.java.classLoader,
            arrayOf(WalkingRouteRepository::class.java),
        ) { _, _, _ ->
          route
        } as WalkingRouteRepository
    lateinit var viewModel: MapViewModel
    composeTestRule.runOnUiThread {
      viewModel =
          MapViewModel(
              ArtworkRepositoryProvider.mockRepository,
              ArtworkRepositoryProvider.mockRepository,
              walkingRepository,
              FakeLocationProvider(),
          )
      viewModel.updateUserLocation(UserLocation(MOCK_LATITUDE, MOCK_LONGITUDE))
      viewModel.loadRouteTo(destination)
    }
    composeTestRule.waitUntil(10_000) { viewModel.routeUiState is RouteUiState.Success }

    composeTestRule.setContent { ArtistaTheme { MapScreen(mapViewModel = viewModel) } }

    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.ROUTE_SUMMARY)
        .assertTextEquals("12 min · 850 m")
  }

  @Test
  fun arrivedCard_whenArrived_showsArrivalMessageAndCloseButton() {
    var closeCalls = 0
    setRouteOverlay(recalculationRoute(), onClearRoute = { closeCalls++ })
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val arrivedMessage = context.getString(R.string.map_route_arrived)
    composeTestRule.onNodeWithText(arrivedMessage).assertDoesNotExist()

    composeTestRule.runOnIdle { arrived = true }

    composeTestRule.onNodeWithText(arrivedMessage).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.map_route_arrived_close))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.ROUTE_CLOSE_BUTTON).performClick()
    assertEquals(1, closeCalls)
  }

  private fun setMapScreenContent(
      mapViewModel: MapViewModel =
          MapViewModel(
              ArtworkRepositoryProvider.mockRepository,
              ArtworkRepositoryProvider.mockRepository,
              WalkingRouteRepositoryRemote(),
              FakeLocationProvider(),
          )
  ) {
    composeTestRule.setContent { ArtistaTheme { MapScreen(mapViewModel = mapViewModel) } }
  }

  @Test
  fun panningMapScreen_deactivates_userPositionFollowing() {
    val mapViewModel =
        MapViewModel(
            ArtworkRepositoryProvider.mockRepository,
            ArtworkRepositoryProvider.mockRepository,
            WalkingRouteRepositoryRemote(),
            FakeLocationProvider(),
        )
    composeTestRule.setContent { ArtistaTheme { MapScreen(mapViewModel = mapViewModel) } }

    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).isDisplayed()
    }

    assertTrue(mapViewModel.uiState.isFollowingUser)
    composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).performTouchInput {
      swipeUp(centerY, centerY - 100f)
    }
    composeTestRule.waitForIdle()
    assertFalse(mapViewModel.uiState.isFollowingUser)
  }

  private fun setRouteOverlay(
      routeUiState: RouteUiState,
      selectedArtwork: Artwork? = null,
      onClearRoute: () -> Unit = {},
      onRetryRoute: () -> Unit = {},
      onRecalculateRoute: () -> Unit = {},
      onOpenGoogleMaps: (Coordinate) -> Unit = {},
      dismissedGoogleMapsSuggestions: Set<Coordinate> = emptySet(),
      onDismissGoogleMapsSuggestion: (Coordinate) -> Unit = {},
      onDetailsClicked: (Artwork) -> Unit = {},
  ) {
    composeTestRule.setContent {
      ArtistaTheme {
        RouteOverlay(
            routeUiState = routeUiState,
            selectedArtwork = selectedArtwork,
            onOpenGoogleMaps = onOpenGoogleMaps,
            recalculationUiState = recalculationState,
            onClearRoute = onClearRoute,
            onRetryRoute = onRetryRoute,
            onRecalculateRoute = onRecalculateRoute,
            dismissedGoogleMapsSuggestions = dismissedGoogleMapsSuggestions,
            onDismissGoogleMapsSuggestion = onDismissGoogleMapsSuggestion,
            hasArrived = arrived,
            onDetailsButtonClicked = onDetailsClicked,
        )
      }
    }
  }

  private fun routeArtwork(): Artwork =
      Artwork(
          uid = "destination",
          name = "Artwork destination",
          artist = Artist("artist", "Artist"),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )

  private companion object {
    const val MOCK_LATITUDE = C.Constants.DEFAULT_MAP_LAT
    const val MOCK_LONGITUDE = C.Constants.DEFAULT_MAP_LONG
    const val TIMEOUT_MILLIS = 5_000L
  }

  private fun mockDeviceLocation(): Location =
      Location("mock").apply {
        latitude = MOCK_LATITUDE
        longitude = MOCK_LONGITUDE
      }

  /** A fake implementation of [ActivityResultRegistryOwner] for testing purposes. */
  private class FakeActivityResultRegistryOwner(
      private val permissionResult: Map<String, Boolean>
  ) : ActivityResultRegistryOwner {
    override val activityResultRegistry: ActivityResultRegistry =
        object : ActivityResultRegistry() {
          @Suppress("UNCHECKED_CAST")
          override fun <I, O> onLaunch(
              requestCode: Int,
              contract: ActivityResultContract<I, O>,
              input: I,
              options: ActivityOptionsCompat?,
          ) {
            dispatchResult(requestCode, permissionResult as O)
          }
        }
  }
}
