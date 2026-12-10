// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista

import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.util.Consumer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import androidx.navigation.navigation
import coil3.compose.setSingletonImageLoaderFactory
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.artwork.createArtworkImageLoader
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.friend.FriendRepository
import com.artista.artista.model.friend.FriendRepositoryProvider
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.location.UserLocationProvider
import com.artista.artista.model.map.AddressRepository
import com.artista.artista.model.map.AddressRepositoryGeocoder
import com.artista.artista.model.notifications.ArtworkNotificationManager
import com.artista.artista.model.notifications.ArtworkNotificationManagerProvider
import com.artista.artista.model.notifications.NotificationAwareSavedArtworksRepository
import com.artista.artista.model.notifications.NotificationChannels
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.user.UserRepositoryProvider
import com.artista.artista.model.user.UsernameCacheDataStore
import com.artista.artista.model.user.usernameDataStore
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.model.walking.WalkingRouteRepositoryProvider
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.ArtworkScreen
import com.artista.artista.ui.artwork.ArtworkScreenViewModel
import com.artista.artista.ui.artwork.SavedArtworksScreen
import com.artista.artista.ui.artwork.SavedArtworksViewModel
import com.artista.artista.ui.authentication.AuthScreen
import com.artista.artista.ui.authentication.AuthSession
import com.artista.artista.ui.authentication.AuthViewModel
import com.artista.artista.ui.authentication.GoogleCredentialProvider
import com.artista.artista.ui.authentication.UsernameOnboarding
import com.artista.artista.ui.authentication.rememberGoogleCredentialProvider
import com.artista.artista.ui.friend.FriendListScreen
import com.artista.artista.ui.friend.FriendListViewModel
import com.artista.artista.ui.friend.FriendScreen
import com.artista.artista.ui.friend.FriendScreenViewModel
import com.artista.artista.ui.location.hasUserLocationPermissions
import com.artista.artista.ui.map.MapScreen
import com.artista.artista.ui.map.MapViewModel
import com.artista.artista.ui.navigation.NavigationActions
import com.artista.artista.ui.navigation.Screen
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewScreen
import com.artista.artista.ui.overview.OverviewViewModel
import com.artista.artista.ui.permission.LocationPermissionRoute
import com.artista.artista.ui.preferences.ArtistPreferencesScreen
import com.artista.artista.ui.preferences.ArtistPreferencesViewModel
import com.artista.artista.ui.profile.ProfilePicturePickerScreen
import com.artista.artista.ui.profile.ProfilePicturePickerViewModel
import com.artista.artista.ui.profile.UserProfileScreen
import com.artista.artista.ui.profile.UserProfileViewModel
import com.artista.artista.ui.profile.UsernameOnboardingScreen
import com.artista.artista.ui.search.SearchScreen
import com.artista.artista.ui.search.SearchScreenViewModel
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Key of the flag the picture picker sets on the profile entry once it has written a picture.
 *
 * The flag is what lets the profile read its picture exactly once per write instead of on every
 * visit: the profile clears it as it reads.
 */
private const val PICTURE_SAVED_KEY = "profile_picture_saved"

/**
 * Hosts the Artista app's root composition, and through it the navigation graph.
 *
 * @author hixeum, patrickmcdan
 */
class MainActivity : ComponentActivity() {
  /**
   * Creates the activity and displays the root navigation host.
   *
   * @param savedInstanceState Previously saved activity state, or null on first creation.
   * @author hixeum
   */
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    NotificationChannels.createNearbyNotificationChannel(this)

    setContent {
      // Makes our image loader the app-wide default, so every AsyncImage uses it without being
      // given it. Its Artista user agent is what lets Wikimedia accept the image requests.
      setSingletonImageLoaderFactory { context -> createArtworkImageLoader(context) }
      ArtistaTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
          ArtistaApp()
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
  }
}

/**
 * Root of the application: gates the navigation graph on the authentication session.
 *
 * The session, not a destination of the graph, decides what is displayed, so the states it can be
 * in map to one composition each instead of entries in a back stack:
 *
 * - [AuthSession.Restoring]: the repository has not reported the persisted session yet, so nothing
 *   is drawn. The [Surface] of [MainActivity] already paints the app background, so the handover
 *   from the system splash screen stays invisible, and a user who is signed in already is never
 *   offered a sign-in.
 * - [AuthSession.SignedOut]: the sign-in screen. It reports nothing when a sign-in succeeds; the
 *   session turning [AuthSession.SignedIn] replaces the composition.
 * - [AuthSession.SignedIn] with [UsernameOnboarding.NeedsName]: the onboarding screen, because the
 *   profile holds no username. Nothing of the graph is composed behind it, so a user who has not
 *   named themselves cannot reach a screen that shows them as "Unnamed user" to their friends.
 * - [AuthSession.SignedIn] with [UsernameOnboarding.Ready]: the navigation graph.
 * - [AuthSession.SignedIn] with [UsernameOnboarding.Unknown]: a progress indicator, while the
 *   profile is read. Drawing either screen would guess the answer, and the onboarding screen would
 *   then flash for a user who already has a name.
 *
 * Because the graph is only composed while a user is signed in, signing out - from the profile
 * screen, or because Firebase revoked the session - removes it along with its back stack. The next
 * sign-in therefore starts from Overview instead of restoring whichever screen the previous user
 * had left open.
 *
 * Removing the graph is not enough to remove what it holds: [NavHost] keeps the destinations'
 * ViewModels in a store owned by the nearest [LocalViewModelStoreOwner], which is the activity
 * here. Dropping the graph pops nothing, and a back stack entry's ViewModel is only cleared when it
 * is popped, so those ViewModels - and the collectors they run - would outlive the sign-out that
 * made them useless, and would keep reacting to the next user's session. The graph is therefore
 * given a store of its own, scoped to this branch, which is cleared with it.
 *
 * @param authViewModel the authentication ViewModel holding the session; injectable so a test can
 *   drive the gate with a fake repository. Should not be set outside tests: in production, the
 *   activity handles creation from it's context and [ArtworkNotificationManager].
 * @param credentialProvider the seam used to obtain a Google ID token; injectable so a test never
 *   reaches the real account chooser
 * @param wikiDataRepository source of the artworks
 * @param savedArtworksRepository storage of the saved artworks
 * @param walkingRouteRepository source of the walking routes between artworks
 * @param addressRepository source of the readable addresses of the artwork coordinates
 * @param locationProvider source of the user's current location; injectable so a test never reaches
 *   the real location
 * @param notificationManager coordinates notification preferences and geofences; injectable for
 *   testing purposes. Should not be set outside tests: in production, the activity handles creation
 *   from it's context.
 * @author hixeum, Timz3rr
 */
@Composable
fun ArtistaApp(
    authViewModel: AuthViewModel? = null,
    credentialProvider: GoogleCredentialProvider = rememberGoogleCredentialProvider(),
    wikiDataRepository: WikiDataRepository = ArtworkRepositoryProvider.wikiDataRepository,
    savedArtworksRepository: SavedArtworksRepository =
        ArtworkRepositoryProvider.savedArtworksRepository,
    walkingRouteRepository: WalkingRouteRepository =
        WalkingRouteRepositoryProvider.walkingRouteRepository,
    addressRepository: AddressRepository =
        AddressRepositoryGeocoder(Geocoder(LocalContext.current)),
    locationProvider: LocationProvider =
        UserLocationProvider(LocationServices.getFusedLocationProviderClient(LocalContext.current)),
    notificationManager: ArtworkNotificationManager? = null,
) {
  val context = LocalContext.current
  val configuredNotificationManager =
      notificationManager
          ?: if (authViewModel == null) ArtworkNotificationManagerProvider.get(context) else null

  val resolvedAuthViewModel =
      authViewModel
          ?: viewModel(
              factory =
                  AuthViewModel.provideFactory(
                      AuthRepositoryProvider.repository,
                      UserRepositoryProvider.repository,
                      configuredNotificationManager,
                      UsernameCacheDataStore(context.applicationContext.usernameDataStore),
                  )
          )
  val screenSavedArtworksRepository =
      if (configuredNotificationManager == null) {
        savedArtworksRepository
      } else {
        remember(savedArtworksRepository, configuredNotificationManager) {
          NotificationAwareSavedArtworksRepository(
              savedArtworksRepository,
              configuredNotificationManager,
          )
        }
      }

  val state by resolvedAuthViewModel.uiState.collectAsStateWithLifecycle()
  val profileInitializationFailedMessage = stringResource(R.string.profile_initialization_failed)
  val profileInitializationRetryLabel = stringResource(R.string.profile_initialization_retry)
  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(state.profileInitializationFailed) {
    if (state.profileInitializationFailed) {
      val result =
          snackbarHostState.showSnackbar(
              message = profileInitializationFailedMessage,
              actionLabel = profileInitializationRetryLabel,
              duration = SnackbarDuration.Long,
          )
      if (result == SnackbarResult.ActionPerformed) {
        resolvedAuthViewModel.retryProfileInitialization()
      }
    }
  }

  when (state.session) {
    // Nothing yet: the background of the activity is all this state should show.
    AuthSession.Restoring -> Unit
    AuthSession.SignedOut ->
        AuthScreen(viewModel = resolvedAuthViewModel, credentialProvider = credentialProvider)
    is AuthSession.SignedIn ->
        when (state.usernameOnboarding) {
          // Nothing is decided yet: a progress indicator, because the read can take seconds offline
          // and the sign-in screen's spinner is gone by the time the session turns signed in.
          UsernameOnboarding.Unknown ->
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.testTag(C.Tag.username_onboarding_loading)
                )
              }
          UsernameOnboarding.NeedsName ->
              UsernameOnboardingScreen(
                  onContinue = resolvedAuthViewModel::saveUsername,
                  onLogout = resolvedAuthViewModel::signOut,
              )
          UsernameOnboarding.Ready -> {
            // Scoping the graph's ViewModelStore to this composition is what makes dropping the
            // graph clear it: it is cleared when the owner leaves, whereas the activity's store
            // would keep the destinations' ViewModels (and their running collectors) until the
            // activity dies.
            val graphViewModelStoreOwner = rememberViewModelStoreOwner()
            Box(Modifier.fillMaxSize()) {
              CompositionLocalProvider(LocalViewModelStoreOwner provides graphViewModelStoreOwner) {
                ArtistaNavHost(
                    onLogout = resolvedAuthViewModel::signOut,
                    wikiDataRepository = wikiDataRepository,
                    savedArtworksRepository = screenSavedArtworksRepository,
                    walkingRouteRepository = walkingRouteRepository,
                    addressRepository = addressRepository,
                    locationProvider = locationProvider,
                    notificationManager = configuredNotificationManager,
                )
              }
              SnackbarHost(
                  hostState = snackbarHostState,
                  modifier =
                      Modifier.align(Alignment.TopCenter)
                          .padding(Dimensions.profileInitializationWarningPadding),
              ) { snackbarData ->
                Snackbar(
                    snackbarData = snackbarData,
                    modifier = Modifier.testTag(C.Tag.profile_initialization_warning),
                )
              }
            }
          }
        }
  }
}

/**
 * Displays the navigation graph of the signed-in application.
 *
 * Composed only by [ArtistaApp], once a user is signed in: it holds no authentication logic of its
 * own, and reports the logout intent through [onLogout] instead of navigating to a sign-in
 * destination, because there is no such destination to return to.
 *
 * The repositories are required rather than defaulted, unlike those of [ArtistaApp]: the graph is
 * then a function of its arguments only, so a test composes it without reading - or having to
 * initialise - the repositories of the application. The root keeps the defaults, because it is the
 * single place that chooses the application's implementations.
 *
 * Every destination takes its ViewModel from the owner of its own back stack entry, which is
 * cleared when it is popped, with one exception: the profile screen's ViewModel is taken from the
 * store [ArtistaApp] scopes to this composition. It is read once per session rather than on every
 * return to its tab, so it does not reload the profile nor blank the name it displays; and it must
 * not outlive the session either, so it cannot be held by the activity, which is what it was while
 * nothing could sign out.
 *
 * @param onLogout invoked when the user asks to sign out
 * @param wikiDataRepository source of the artworks
 * @param savedArtworksRepository storage of the saved artworks
 * @param walkingRouteRepository source of the walking routes between artworks
 * @param addressRepository source of the readable addresses of the artwork coordinates
 * @param authRepository source of the signed-in user
 * @param userRepository storage of user profiles and preferences
 * @param friendRepository supplies the storage of the signed-in user's friends; a function, unlike
 *   the other repositories, so the Firestore repository is only built once the friend list opens. A
 *   plain default would build it as soon as the graph is shown, and fail wherever Firebase is not
 *   initialised, as in `ArtistaAppSessionGateTest`.
 * @param navController Controller used to manage destinations in the root graph.
 * @param startDestination Route displayed when the graph is first opened.
 * @param hasLocationPermissions checks whether location access is already granted; injectable so a
 *   test can decide whether the location permission screen is shown
 * @param notificationManager coordinates notification preferences and geofences
 * @author hixeum, Timz3rr
 */
@Composable
fun ArtistaNavHost(
    onLogout: () -> Unit,
    wikiDataRepository: WikiDataRepository,
    savedArtworksRepository: SavedArtworksRepository,
    walkingRouteRepository: WalkingRouteRepository,
    addressRepository: AddressRepository,
    authRepository: AuthRepository = AuthRepositoryProvider.repository,
    userRepository: UserRepository = UserRepositoryProvider.repository,
    savedArtistsRepository: SavedArtistsRepository = SavedArtistsRepository(userRepository),
    friendRepository: () -> FriendRepository = { FriendRepositoryProvider.repository },
    navController: NavHostController = rememberNavController(),
    locationProvider: LocationProvider =
        UserLocationProvider(LocationServices.getFusedLocationProviderClient(LocalContext.current)),
    // The start destination has to be a direct child of the root graph, and Overview lives in the
    // nested graph of its tab, so the graph route is used rather than Screen.Overview.route.
    startDestination: String = C.Constants.OVERVIEW_GRAPH_ROUTE,
    hasLocationPermissions: (Context) -> Boolean = ::hasUserLocationPermissions,
    notificationManager: ArtworkNotificationManager? = null,
) {
  val navigationActions = remember { NavigationActions(navController) }
  val context = LocalContext.current
  // Resolved once: the graph must not be rebuilt when the permission state changes underneath it,
  // because that would discard the destination that is about to hand over to Overview.
  val overviewStartDestination = remember {
    if (hasLocationPermissions(context)) Screen.Overview.route else Screen.LocationPermission.route
  }
  val activity = LocalActivity.current as? MainActivity
  DisposableEffect(activity, navigationActions) {
    val listener =
        Consumer<Intent> { intent ->
          val uri = intent.data
          if (uri?.scheme == "artista") navigationActions.navigateToDeepLink(uri)
        }
    activity?.addOnNewIntentListener(listener)
    onDispose { activity?.removeOnNewIntentListener(listener) }
  }
  // Read here, outside the NavHost, where the owner is the store [ArtistaApp] scopes to the graph:
  // inside a destination it is the navigation entry, which the bottom bar discards on every tab
  // change.
  val graphViewModelStoreOwner =
      checkNotNull(LocalViewModelStoreOwner.current) {
        "ArtistaNavHost needs a ViewModelStoreOwner"
      }
  val mapViewModel =
      viewModel<MapViewModel>(
          viewModelStoreOwner = graphViewModelStoreOwner,
          factory =
              MapViewModel.provideFactory(
                  wikiDataRepository,
                  savedArtworksRepository,
                  walkingRouteRepository,
                  locationProvider,
              ),
      )
  val showArtworkOnMap: (Artwork) -> Unit = { artwork ->
    mapViewModel.focusArtwork(artwork)
    navigationActions.navigateTo(Tab.Map.destination)
  }
  // The explanation is only useful until the decision is made: popping it keeps back from Overview
  // from returning to it, and keeps it out of the tab's saved state.
  val openOverview: () -> Unit = {
    navController.navigate(Screen.Overview.route) {
      popUpTo(Screen.LocationPermission.route) { inclusive = true }
      launchSingleTop = true
    }
  }

  NavHost(navController = navController, startDestination = startDestination) {

    // 1. Overview Tab Flow
    navigation(
        startDestination = overviewStartDestination,
        route = C.Constants.OVERVIEW_GRAPH_ROUTE,
    ) {
      composable(Screen.LocationPermission.route) {
        LocationPermissionRoute(
            onPermissionGranted = openOverview,
            onContinueWithoutLocation = openOverview,
            hasPermissions = hasLocationPermissions,
        )
      }
      composable(Screen.Overview.route) {
        OverviewScreen(
            viewModel =
                viewModel(
                    factory =
                        OverviewViewModel.provideFactory(
                            wikiDataRepository,
                            savedArtworksRepository,
                            locationProvider,
                            authRepository,
                            savedArtistsRepository,
                        )
                ),
            onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
            onArtworkClick = { artwork ->
              navController.navigate(Screen.ArtworkDetails.createRoute(artwork.uid))
            },
            onSavedArtworksClick = { navController.navigate(Screen.SavedArtworks.route) },
            onSearchClick = { navController.navigate(Screen.Search.route) },
            onMapClick = showArtworkOnMap,
            hasLocationPermissions = hasLocationPermissions,
        )
      }
      composable(Screen.Search.route) {
        SearchScreen(
            viewModel =
                viewModel(
                    factory =
                        SearchScreenViewModel.provideFactory(
                            savedArtworksRepository,
                            wikiDataRepository,
                            locationProvider,
                            authRepository,
                            savedArtistsRepository,
                        )
                ),
            onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
            onArtworkClick = { artwork ->
              navController.navigate(Screen.ArtworkDetails.createRoute(artwork.uid))
            },
            onMapClick = showArtworkOnMap,
            onArtworkRecommendationSelected = { recommendation ->
              navController.navigate(Screen.ArtworkDetails.createRoute(recommendation.qid))
            },
        )
      }
    }

    // 3. Map Tab Flow
    navigation(
        startDestination = Screen.Map.route,
        route = C.Constants.MAP_GRAPH_ROUTE,
    ) {
      composable(Screen.Map.route) {
        MapScreen(
            mapViewModel = mapViewModel,
            onNavigationBarTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
            // The actual behaviour of onDetailsButtonClicked CANNOT be properly tested. Any change
            // to this callback requires extensive manual testing.
            onDetailsButtonClicked = { artwork ->
              navController.navigate(Screen.ArtworkDetails.createRoute(artwork.uid))
            },
        )
      }
    }

    // 4. Profile Tab Flow
    navigation(
        startDestination = Screen.Profile.route,
        route = C.Constants.PROFILE_GRAPH_ROUTE,
    ) {
      composable(Screen.Profile.route) { backStackEntry ->
        val userProfileViewModel =
            viewModel<UserProfileViewModel>(
                // Read once per session: returning to the tab reuses this ViewModel, and the
                // picture is only read again when the picker reports that it wrote one. Scoped to
                // the graph rather than to the activity: signing out has to take it with it.
                viewModelStoreOwner = graphViewModelStoreOwner,
                factory =
                    UserProfileViewModel.provideFactory(
                        authRepository = authRepository,
                        userRepository = userRepository,
                        usernameCache =
                            UsernameCacheDataStore(
                                LocalContext.current.applicationContext.usernameDataStore
                            ),
                    ),
            )
        // The picker cannot reach this ViewModel, so it leaves a flag on this entry instead: the
        // picture is read once, on the way back from a write, and not on every other return.
        LaunchedEffect(Unit) {
          if (backStackEntry.savedStateHandle.get<Boolean>(PICTURE_SAVED_KEY) == true) {
            userProfileViewModel.refreshPicture()
            backStackEntry.savedStateHandle[PICTURE_SAVED_KEY] = false
          }
        }
        UserProfileScreen(
            userProfileViewModel = userProfileViewModel,
            onLogoutClick = onLogout,
            onPreferencesClick = { navController.navigate(Screen.ArtistPreferences.route) },
            onSavedArtworkClick = { navController.navigate(Screen.SavedArtworks.route) },
            onPicturePickerClick = { navController.navigate(Screen.ProfilePicturePicker.route) },
            onFriendsClick = { navController.navigate(Screen.FriendList.route) },
            onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
        )
      }
      composable(Screen.ProfilePicturePicker.route) {
        val pickerViewModel =
            viewModel<ProfilePicturePickerViewModel>(
                factory =
                    ProfilePicturePickerViewModel.provideFactory(
                        authRepository = authRepository,
                        userRepository = userRepository,
                        savedArtworksRepository = savedArtworksRepository,
                    )
            )
        // Reports a written picture to the profile entry underneath, so it reads the new one when
        // the user comes back instead of on every visit to the tab. The count is read rather than
        // an event collected: a write that lands while this screen is being recreated would send an
        // event nobody is listening to, and the banner would keep the old picture.
        val reportSavedPicture: () -> Unit = {
          navController.previousBackStackEntry?.savedStateHandle?.set(PICTURE_SAVED_KEY, true)
        }
        LaunchedEffect(pickerViewModel) {
          pickerViewModel.uiState
              .map { it.savedPictureCount }
              .distinctUntilChanged()
              .collect { saved -> if (saved > 0) reportSavedPicture() }
        }
        ProfilePicturePickerScreen(
            viewModel = pickerViewModel,
            onBackClick = { navigationActions.goBack() },
            onTabSelected = { tab ->
              // A write still running, or already written, changes the picture after this screen is
              // gone: the profile is told now, so the next visit shows it. A failed write costs one
              // harmless read.
              if (
                  pickerViewModel.uiState.value.isSaving ||
                      pickerViewModel.uiState.value.savedPictureCount > 0
              ) {
                reportSavedPicture()
              }
              navigationActions.navigateTo(tab.destination)
            },
        )
      }
      composable(Screen.FriendList.route) {
        FriendListScreen(
            onBackClick = { navigationActions.goBack() },
            friendListViewModel =
                viewModel(
                    factory =
                        FriendListViewModel.provideFactory(
                            authRepository = authRepository,
                            userRepository = userRepository,
                            friendRepository = friendRepository(),
                        )
                ),
            onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
            onFriendClick = { friend ->
              navController.navigate(Screen.Friend.createRoute(friend.uid))
            },
        )
      }
      // Grouped with the other screens opened from the profile.
      composable(
          route = Screen.Friend.route,
          arguments =
              listOf(navArgument(Screen.Friend.FRIEND_UID_ARGUMENT) { type = NavType.StringType }),
      ) { backStackEntry ->
        val friendUid = backStackEntry.arguments?.getString(Screen.Friend.FRIEND_UID_ARGUMENT)

        if (friendUid != null) {
          FriendScreen(
              viewModel =
                  viewModel(
                      factory =
                          FriendScreenViewModel.provideFactory(
                              friendUid = friendUid,
                              userRepository = userRepository,
                              savedArtworksRepository = savedArtworksRepository,
                              artistRepository = wikiDataRepository,
                          )
                  ),
              onBackClick = { navigationActions.goBack() },
              onArtworkClick = { artwork ->
                navController.navigate(Screen.ArtworkDetails.createRoute(artwork.uid))
              },
              onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
          )
        }
      }
      composable(Screen.ArtistPreferences.route) {
        ArtistPreferencesScreen(
            artistPreferencesViewModel =
                viewModel(
                    factory =
                        ArtistPreferencesViewModel.provideFactory(
                            wikiDataRepository = wikiDataRepository,
                            authRepository = authRepository,
                            savedArtistsRepository = savedArtistsRepository,
                        )
                ),
            onBackClick = { navigationActions.goBack() },
            onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
        )
      }
    }

    // Shared Screens
    composable(Screen.SavedArtworks.route) {
      SavedArtworksScreen(
          viewModel =
              viewModel(factory = SavedArtworksViewModel.provideFactory(savedArtworksRepository)),
          onBackClick = { navigationActions.goBack() },
          onArtworkDetailsClick = { artwork ->
            navController.navigate(Screen.ArtworkDetails.createRoute(artwork.uid))
          },
          onTabSelected = { tab -> navigationActions.navigateTo(tab.destination) },
          onMapClick = showArtworkOnMap,
      )
    }

    composable(
        route = Screen.ArtworkDetails.route,
        arguments = listOf(navArgument("artworkId") { type = NavType.StringType }),
        deepLinks =
            listOf(navDeepLink { uriPattern = Screen.ArtworkDetails.DEEP_LINK_URI_PATTERN }),
    ) { backStackEntry ->
      val artworkId = backStackEntry.arguments?.getString("artworkId")

      if (artworkId != null) {
        ArtworkScreen(
            artworkScreenViewModel =
                viewModel(
                    factory =
                        ArtworkScreenViewModel.provideFactory(
                            artworkId,
                            wikiDataRepository,
                            savedArtworksRepository,
                            addressRepository,
                            locationProvider,
                            authRepository,
                            savedArtistsRepository,
                            notificationManager,
                        )
                ),
            onBackClick = { navController.popBackStack() },
            onShowOnMapClick = showArtworkOnMap,
        )
      }
    }
  }
}
