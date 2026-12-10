// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.user.UserRepositoryLocal
import com.artista.artista.model.user.UserRepositoryProvider
import com.artista.artista.model.walking.WalkingRoute
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.resources.C
import com.artista.artista.ui.authentication.AuthViewModel
import com.artista.artista.ui.authentication.FakeGoogleCredentialProvider
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.ui.permission.LocationPermissionTestTags
import com.artista.artista.ui.profile.UserProfileTestTags
import com.artista.artista.ui.profile.UsernameOnboardingTestTags
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * Local (Robolectric) tests for the session gate of [ArtistaApp].
 *
 * Drives the gate through a [FakeAuthRepository] and a [FakeGoogleCredentialProvider], so each of
 * its layouts is observed without Firebase and without Credential Manager's account chooser:
 * nothing while the session is restored, the sign-in screen, a progress indicator while the profile
 * is read, the onboarding screen while the profile holds no username, and the graph of the
 * signed-in application. Elements are located exclusively by test tag.
 *
 * @author timo-by
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ArtistaAppSessionGateTest {

  @get:Rule val composeTestRule = createComposeRule()

  // The ViewModel launches on viewModelScope (Dispatchers.Main). Installing an unconfined test
  // dispatcher makes its coroutines run eagerly, so the assertions observe the resulting state
  // deterministically instead of relying on the real main looper being idled by waitForIdle().
  @get:Rule val mainDispatcherRule = MainDispatcherRule(UnconfinedTestDispatcher())

  private lateinit var repository: FakeAuthRepository
  private lateinit var credentialProvider: FakeGoogleCredentialProvider

  // One repository for both roles keeps the graph's dependencies trivial: the gate is what is
  // under test, not what the screens below it display.
  private val artworks = ArtworkRepositoryLocal()

  private val walkingRoutes =
      object : WalkingRouteRepository {
        override suspend fun getWalkingRoute(
            origin: Coordinate,
            destination: Coordinate,
        ): WalkingRoute =
            throw AppException.Unknown("Walking routes are not used in session gate tests")
      }

  private val addressRepository = FakeAddressRepository()

  @Before
  fun setUp() {
    repository = FakeAuthRepository()
    credentialProvider = FakeGoogleCredentialProvider(idToken = GOOGLE_ID_TOKEN)
    // The graph builds the profile screen's ViewModel from the providers rather than from its own
    // arguments, so both are pointed at fakes here rather than in the test that opens that screen.
    AuthRepositoryProvider.repository = repository
    UserRepositoryProvider.resetFakeRepository()
    // The graph starts on Overview only when location access is already granted; the explanation
    // shown otherwise is covered by the navigation tests.
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    USER_LOCATION_PERMISSIONS.forEach { permission ->
      instrumentation.uiAutomation.grantRuntimePermission(
          instrumentation.targetContext.packageName,
          permission,
      )
    }
  }

  /**
   * Puts the application's repositories back, so the fakes do not outlive this class.
   *
   * Both providers are process-wide: a fake left in place would decide the dependencies - and the
   * session - of whichever test runs next in the same process.
   *
   * @author timo-by
   */
  @After
  fun tearDown() {
    AuthRepositoryProvider.resetToApplicationRepository()
    UserRepositoryProvider.resetToApplicationRepository()
  }

  /**
   * Verifies that nothing is drawn while the repository has not reported the persisted session, so
   * a signed-in user is never offered a sign-in.
   */
  @Test
  fun restoringDrawsNeitherTheSignInScreenNorTheGraph() {
    repository.authStateIsPending = true
    showApp()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that a repository reporting no session displays the sign-in screen and nothing else.
   */
  @Test
  fun signedOutDisplaysTheSignInScreen() {
    showApp()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that signing in through the credential seam opens the graph on Overview, replacing the
   * sign-in screen instead of stacking on top of it.
   */
  @Test
  fun signInDisplaysTheOverview() {
    // The default showApp() repository holds a named profile for UID, so the signed-in user must be
    // that profile's owner for the gate to open the graph.
    repository.user = FakeAuthUser(uid = UID)
    showApp()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_google_sign_in_button).performClick()
    composeTestRule.waitForIdle()

    assertEquals(GOOGLE_ID_TOKEN, repository.lastIdToken)
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertDoesNotExist()
  }

  /**
   * Verifies that a profile creation failure is visible after sign-in and can be retried.
   *
   * @author hixeum
   */
  @Test
  fun profileInitializationFailureDisplaysRetryAndCanRecover() {
    val userRepository =
        FakeUserRepository().apply { writeFailure = AppException.Network("offline") }
    repository.user = FakeAuthUser(uid = UID)
    showApp(userRepository)

    composeTestRule.onNodeWithTag(C.Tag.auth_google_sign_in_button).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.profile_initialization_warning).assertIsDisplayed()

    userRepository.writeFailure = null
    composeTestRule
        .onNodeWithText(
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getString(R.string.profile_initialization_retry)
        )
        .performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.profile_initialization_warning).assertDoesNotExist()
    assertEquals(UID, userRepository.storedUser(UID)?.uid)
    // The retried initialization now finds a profile that has no name, so the gate asks for one.
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertIsDisplayed()
  }

  /**
   * Verifies that a session the repository drops behind the application's back - the way Firebase
   * reports a revoked or expired session - returns the user to the sign-in screen.
   */
  @Test
  fun revokedSessionReturnsToTheSignInScreen() {
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()

    repository.setAuthState(null)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that signing out clears the ViewModels of the screens the user had opened, instead of
   * leaving them alive in the activity.
   *
   * Dropping the graph pops nothing, and a back stack entry's ViewModel is only cleared when it is
   * popped, so the graph has to own its ViewModelStore for the sign-out to take the destinations'
   * ViewModels down with it. The number of collectors on the session is what makes that visible:
   * the profile screen's ViewModel collects it too, and would keep collecting - on the next user's
   * session - if it survived the sign-out.
   */
  @Test
  fun signOutClearsTheViewModelsOfTheGraph() {
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp()
    composeTestRule.waitForIdle()

    // The application root collects the session; opening the profile screen adds a second
    // collector, which is the one the sign-out has to stop.
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(UserProfileTestTags.SCREEN).assertIsDisplayed()
    assertEquals(3, repository.activeAuthStateCollectors)

    repository.setAuthState(null)

    // Only the application root's collector is left: the profile screen's died with its ViewModel.
    composeTestRule.waitUntil(timeoutMillis = TIMEOUT_MILLIS) {
      repository.activeAuthStateCollectors == 1
    }
    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
  }

  /**
   * Verifies that a session stream that fails shows the sign-in screen with the failure's message
   * rather than leaving the application on the restoring state forever.
   */
  @Test
  fun failingSessionStreamDisplaysTheSignInScreenWithItsMessage() {
    repository.authStateError = RuntimeException(STREAM_ERROR_MESSAGE)
    showApp()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
    composeTestRule.onNodeWithTag(C.Tag.auth_error_message).assertIsDisplayed()
  }

  /**
   * Verifies that a signed-in user whose profile has no username is asked for one instead of
   * reaching the graph.
   */
  @Test
  fun signedInWithoutAUsernameShowsUsernameOnboarding() {
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(UserRepositoryLocal())
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
  }

  /** Verifies that saving a username opens the graph without waiting for the write to settle. */
  @Test
  fun savingAUsernameOpensTheOverview() {
    val userRepository = FakeUserRepository()
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(userRepository)
    composeTestRule.waitForIdle()

    // The write never finishes while the test runs: the graph has to open before Firestore
    // acknowledges the name, not because the fake answered at once.
    userRepository.writeDelays[UID] = PENDING_DELAY_MILLIS
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet")
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that a profile that cannot be read lets the user into the app, so an offline launch is
   * not a lockout.
   */
  @Test
  fun unreadableProfileFailsOpenToTheOverview() {
    val userRepository =
        FakeUserRepository().apply { readFailure = AppException.Network("offline") }
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(userRepository)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that a progress indicator is shown while the profile read is still running: the gate
   * never guesses, so it cannot flash the screen for a user who has a name, and the read can take
   * seconds when the profile is not cached.
   */
  @Test
  fun pendingProfileReadShowsAProgressIndicator() {
    val pending = FakeUserRepository().apply { readDelays[UID] = PENDING_DELAY_MILLIS }
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(pending)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.username_onboarding_loading).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertDoesNotExist()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertDoesNotExist()
  }

  /** Verifies that the onboarding screen offers the same way out as the profile screen. */
  @Test
  fun logoutFromUsernameOnboardingShowsTheSignInScreen() {
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(UserRepositoryLocal())
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.LOGOUT).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
  }

  /**
   * Verifies that naming oneself before granting location opens the rationale, as for any other
   * signed-in user: the gate does not change the order of the existing onboarding steps.
   */
  @Test
  fun savingAUsernameWithoutLocationPermissionShowsTheRationale() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .denyPermissions(*USER_LOCATION_PERMISSIONS.toTypedArray())
    repository.setAuthState(FakeAuthUser(uid = UID))
    showApp(UserRepositoryLocal())
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet")
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertIsDisplayed()
  }

  /**
   * Composes [ArtistaApp] with the fakes and no Firebase.
   *
   * The default repository holds a named profile, so the gate opens the graph: a test about another
   * part of the root composes the application as an already onboarded user.
   */
  private fun showApp(userRepository: UserRepository = namedProfileRepository()) {
    // Built once the test has configured the repository: the ViewModel starts collecting the
    // session
    // at construction, so a repository configured afterwards would have reported already. It is
    // also
    // built outside the composition, a ViewModel belonging to a ViewModelStoreOwner rather than to
    // a
    // composable.
    val viewModel = AuthViewModel(repository, userRepository)
    composeTestRule.setContent {
      ArtistaApp(
          authViewModel = viewModel,
          credentialProvider = credentialProvider,
          wikiDataRepository = artworks,
          savedArtworksRepository = artworks,
          walkingRouteRepository = walkingRoutes,
          addressRepository = addressRepository,
      )
    }
  }

  /**
   * A local repository holding a profile that already has a username, so the gate opens the graph.
   *
   * @return the repository, seeded with a named profile for [UID]
   */
  private fun namedProfileRepository(): UserRepository =
      UserRepositoryLocal().apply {
        runBlocking {
          createUser(User(uid = UID, userName = "Test User", preference = UserPreference()))
        }
      }

  private companion object {
    const val UID = "user-1"
    const val GOOGLE_ID_TOKEN = "fake-id-token"
    const val STREAM_ERROR_MESSAGE = "the session stream failed"
    const val TIMEOUT_MILLIS = 5_000L

    /** Delay long enough that a read or a write is still running when the gate composes. */
    const val PENDING_DELAY_MILLIS = 60_000L
  }
}
