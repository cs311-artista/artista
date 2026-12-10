// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import android.app.Instrumentation
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.ColorImage
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.test.FakeImageLoaderEngine
import com.artista.artista.ArtistaNavHost
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.SavedArtworksTestTags
import com.artista.artista.ui.artwork.installFakeImageLoader
import com.artista.artista.ui.friend.FriendListTestTags
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Screen
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.utils.TEST_PICTURE_URL
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies navigation actions originating from the profile screen.
 *
 * @author hixeum
 */
@OptIn(DelicateCoilApi::class, ExperimentalCoilApi::class)
@RunWith(AndroidJUnit4::class)
class UserProfileScreenNavigationTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // The image loader is a process-wide singleton, so each test that replaces it must restore it.
  @After
  fun resetImageLoader() {
    SingletonImageLoader.reset()
  }

  // Owned by the test rather than read from the application: the graph now takes its repositories
  // as arguments, so nothing here touches the providers the application configures.
  private val artworkRepository = ArtworkRepositoryLocal()

  private final val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()

  @Before
  fun setup() {
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  /**
   * Verifies that tapping the profile logout button reports the logout intent to the caller.
   *
   * The graph has no sign-in destination to navigate to: signing out replaces the whole graph from
   * the session gate of the application root, so the button reports the intent and the graph stays
   * where it is. What the gate then displays is covered by the local session-gate test and by the
   * end-to-end journey test.
   *
   * @author hixeum
   */
  @Test
  fun logout_invokesTheLogoutCallback() {
    var logoutCount = 0
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = { logoutCount++ },
          wikiDataRepository = artworkRepository,
          savedArtworksRepository = artworkRepository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          navController = navController,
          startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
      )
    }

    composeTestRule.onNodeWithTag(UserProfileTestTags.SCREEN).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UserProfileTestTags.LOGOUT_BUTTON)
        .performScrollTo()
        .performClick()

    composeTestRule.runOnIdle {
      assertEquals(1, logoutCount)
      assertEquals(Screen.Profile.route, navController.currentDestination?.route)
    }
  }

  /**
   * Verifies that tapping saved artworks displays its destination and updates the current route.
   *
   * @author hixeum
   */
  @Test
  fun savedArtworksButton_navigatesToSavedArtworksScreen() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = {},
          wikiDataRepository = artworkRepository,
          savedArtworksRepository = artworkRepository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          navController = navController,
          startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
      )
    }

    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(UserProfileTestTags.SAVED_ARTWORK_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnUiThread { navController.currentDestination?.route } ==
          Screen.SavedArtworks.route
    }

    composeTestRule.onNodeWithTag(SavedArtworksTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(Screen.SavedArtworks.route, navController.currentDestination?.route)
    }
  }

  /**
   * Verifies that tapping the friends card opens the friend list, and that its back arrow returns
   * to the profile.
   *
   * @author hixeum
   */
  @Test
  fun friendsButton_opensFriendList_andBackReturnsToProfile() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = {},
          wikiDataRepository = artworkRepository,
          savedArtworksRepository = artworkRepository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          navController = navController,
          startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
      )
    }

    composeTestRule
        .onNodeWithTag(UserProfileTestTags.FRIENDS_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnUiThread { navController.currentDestination?.route } ==
          Screen.FriendList.route
    }
    composeTestRule.onNodeWithTag(FriendListTestTags.SCREEN).assertIsDisplayed()

    composeTestRule.onNodeWithTag(FriendListTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnUiThread { navController.currentDestination?.route } ==
          Screen.Profile.route
    }
    composeTestRule.onNodeWithTag(UserProfileTestTags.SCREEN).assertIsDisplayed()
  }

  /**
   * Verifies that the change-photo sheet's Saved Artwork card opens the picker, and that its back
   * arrow returns to the profile.
   *
   * This is the only place the picker destination is exercised: the screen's own tests compose it
   * directly, so nothing else runs the route that registers it.
   */
  @Test
  fun savedArtworkCard_opensThePicker_andBackReturnsToProfile() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = {},
          wikiDataRepository = artworkRepository,
          savedArtworksRepository = artworkRepository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          navController = navController,
          startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
      )
    }

    composeTestRule
        .onNodeWithTag(UserProfileTestTags.EDIT_PHOTO_BUTTON)
        .performScrollTo()
        .performClick()
    // The sheet animates in before its cards can be clicked.
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(UserProfileTestTags.CHANGE_PHOTO_SAVED_ARTWORK_OPTION)
        .performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnUiThread { navController.currentDestination?.route } ==
          Screen.ProfilePicturePicker.route
    }
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.SCREEN).assertIsDisplayed()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.runOnUiThread { navController.currentDestination?.route } ==
          Screen.Profile.route
    }
    composeTestRule.onNodeWithTag(UserProfileTestTags.SCREEN).assertIsDisplayed()
  }

  /**
   * Verifies that a picture picked in the picker shows on the banner on the way back.
   *
   * The picker writes behind the profile ViewModel's back, so this is the round trip that proves
   * the profile reads the new picture: the banner asks for the picture that was picked.
   */
  @Test
  fun pickedArtwork_showsOnTheBanner_whenBackFromThePicker() {
    val requested = mutableListOf<Any?>()
    installRecordingImageLoader(requested)
    val picked = anArtworkWithAPicture()
    setSignedInProfileGraph(savedArtworks = listOf(picked))
    openPickerAndWaitForTheGrid()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(picked)).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ProfilePicturePickerTestTags.currentMarker(picked))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.waitForIdle()

    // Cleared once the picker has drawn its tile, so only the profile can ask for the picture now.
    requested.clear()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) { TEST_PICTURE_URL in requested }
    // The banner holds the picture once it has been downloaded, so the user sees the pick.
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(UserProfileTestTags.PROFILE_PICTURE_IMAGE, useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /**
   * Verifies that a round trip to the picker that wrote nothing costs no profile read.
   *
   * Only a written picture changes the profile, which is what lets the screen read it once per
   * write instead of on every visit to the tab.
   */
  @Test
  fun returningFromThePickerWithoutAPick_doesNotReadTheProfile() {
    val userRepository = setSignedInProfileGraph(savedArtworks = listOf(anArtworkWithAPicture()))
    openPickerAndWaitForTheGrid()
    // The picker reads the profile to know which picture is current; that read is expected.
    val readsAfterThePickerOpened = userRepository.readCount

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(UserProfileTestTags.SCREEN)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.waitForIdle()

    assertEquals(readsAfterThePickerOpened, userRepository.readCount)
  }

  /**
   * Displays the profile graph signed in as one user with the given saved artworks.
   *
   * @param savedArtworks the artworks the picker can offer as a picture
   * @return the profile repository the graph was given, whose read count tells whether the profile
   *   was read again
   */
  private fun setSignedInProfileGraph(savedArtworks: List<Artwork>): FakeUserRepository {
    val user = User(uid = USER_ID, userName = "Alice", preference = UserPreference())
    val userRepository = FakeUserRepository().apply { store(user) }
    val savedArtworksRepository = ArtworkRepositoryLocal()
    runBlocking { savedArtworks.forEach { savedArtworksRepository.saveArtwork(it) } }
    composeTestRule.setContent {
      ArtistaNavHost(
          onLogout = {},
          wikiDataRepository = savedArtworksRepository,
          savedArtworksRepository = savedArtworksRepository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          authRepository = FakeAuthRepository(FakeAuthUser(user.uid)),
          userRepository = userRepository,
          startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
      )
    }
    composeTestRule.waitForIdle()
    return userRepository
  }

  /** Opens the change photo sheet and the picker, and waits for the picker's grid. */
  private fun openPickerAndWaitForTheGrid() {
    composeTestRule
        .onNodeWithTag(UserProfileTestTags.EDIT_PHOTO_BUTTON)
        .performScrollTo()
        .performClick()
    // The sheet animates in before its cards can be clicked.
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(UserProfileTestTags.CHANGE_PHOTO_SAVED_ARTWORK_OPTION)
        .performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithTag(ProfilePicturePickerTestTags.GRID)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** Builds an artwork holding a picture, so the picker offers it as a profile picture. */
  private fun anArtworkWithAPicture(): Artwork =
      mockArtworks.first().copy(imageUrl = TEST_PICTURE_URL)

  /**
   * Replaces Coil's loader with one answering every request and recording what it was asked for.
   *
   * @param requested collects the data of each request
   */
  private fun installRecordingImageLoader(requested: MutableList<Any?>) {
    installFakeImageLoader(
        FakeImageLoaderEngine.Builder()
            .intercept(
                predicate = { data ->
                  requested += data
                  true
                },
                image = ColorImage(Color.Red.toArgb()),
            )
            .build()
    )
  }

  /**
   * Checks that a username just saved is still shown on the Name card and prefilled in the edit
   * dialog after a round trip through Overview.
   *
   * Instrumented rather than on Robolectric, where Compose never becomes idle once the username
   * dialog is open.
   */
  @Test
  fun renamedUsername_isKeptAfterSwitchingTabs() {
    // Signed out, so the profile ViewModel has no stored name to read back: the name only lives in
    // the ViewModel, and is lost as soon as the ViewModel is.
    AuthRepositoryProvider.repository = FakeAuthRepository()
    try {
      val artworkRepository = ArtworkRepositoryLocal()
      composeTestRule.setContent {
        // The graph rather than the application root: the root gates on a signed-out session, so it
        // would show the sign-in screen instead of the profile this test drives.
        ArtistaNavHost(
            onLogout = {},
            startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
            wikiDataRepository = artworkRepository,
            savedArtworksRepository = artworkRepository,
            walkingRouteRepository = WalkingRouteRepositoryRemote(),
            addressRepository = FakeAddressRepository(),
        )
      }

      composeTestRule.onNodeWithTag(UserProfileTestTags.USERNAME).performScrollTo().performClick()
      composeTestRule
          .onNodeWithTag(UserProfileTestTags.USERNAME_FIELD)
          .performTextReplacement(NEW_USERNAME)
      composeTestRule.onNodeWithTag(UserProfileTestTags.USERNAME_SAVE).performClick()

      composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Overview)).performClick()
      composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
      composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()

      val nameCard = composeTestRule.onNodeWithTag(UserProfileTestTags.USERNAME).performScrollTo()
      nameCard.assertTextContains(NEW_USERNAME)
      nameCard.performClick()
      composeTestRule
          .onNodeWithTag(UserProfileTestTags.USERNAME_FIELD)
          .assertTextContains(NEW_USERNAME)
    } finally {
      AuthRepositoryProvider.resetToApplicationRepository()
    }
  }

  private companion object {
    /** Identifier of the user the picture tests sign in, distinct from the one the app stores. */
    const val USER_ID = "uid-1"

    /** Name entered in the edit dialog, different from any name the user starts with. */
    const val NEW_USERNAME = "Claude Monet"
  }
}
