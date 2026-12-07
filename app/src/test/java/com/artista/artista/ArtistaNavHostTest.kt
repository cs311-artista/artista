// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista

import android.Manifest
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.friends.FriendRepository
import com.artista.artista.model.friends.FriendRepositoryLocal
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.ArtworkTestTags
import com.artista.artista.ui.friend.FriendScreenTestTags
import com.artista.artista.ui.friends.FriendCardTestTags
import com.artista.artista.ui.friends.FriendListTestTags
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Screen
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.ui.permission.LocationPermissionTestTags
import com.artista.artista.ui.search.SearchScreenTestTags
import com.artista.artista.utils.FakeActivityResultRegistryOwner
import com.artista.artista.utils.RecordingActivityResultRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Local (Robolectric) tests for [ArtistaNavHost].
 *
 * Covers the wiring the graph itself contributes: which repositories its destinations are built
 * with, and which destination each artwork selection opens. The screens below the graph are tested
 * on their own, so the assertions here stop at the destination that is reached and the argument it
 * received.
 *
 * @author timo-by
 */
@RunWith(AndroidJUnit4::class)
class ArtistaNavHostTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var repository: ArtworkRepositoryLocal
  private lateinit var navController: NavHostController
  private val registry = RecordingActivityResultRegistry()

  /**
   * Gives each test its own repository, seeded with the artworks the graph's destinations resolve
   * their arguments against, and with the first of them saved so that the search screen has a
   * recommendation to offer.
   *
   * Every test passes the repositories explicitly, so nothing here reads the application's default
   * repositories and no test needs a Firebase app.
   *
   * @author timo-by
   */
  @Before
  fun setUp() {
    repository =
        ArtworkRepositoryLocal().also { localRepository ->
          mockArtworks.forEach { localRepository.putArtworkInRepositoryUnsavedSection(it) }
          runBlocking { localRepository.saveArtwork(mockArtworks.first()) }
        }
  }

  /**
   * Verifies that selecting a search recommendation opens the details of the recommended artwork.
   *
   * @author timo-by
   */
  @Test
  fun searchRecommendationClickOpensThatArtworksDetails() {
    val artwork = mockArtworks.first()
    showNavHost()

    composeTestRule.onNodeWithTag(OverviewTestTags.SEARCH_BAR).performClick()
    composeTestRule
        .onNodeWithTag(SearchScreenTestTags.SEARCH_INPUT)
        .performTextInput(checkNotNull(artwork.name))
    composeTestRule.onNodeWithTag(SearchScreenTestTags.SEARCH_ARTWORK_RECOMMENDATION).performClick()

    assertArtworkDetailsOf(artwork.uid)
  }

  /**
   * Verifies that selecting an artwork among the search results opens the details of that artwork.
   *
   * @author timo-by
   */
  @Test
  fun searchResultClickOpensThatArtworksDetails() {
    val artwork = mockArtworks.first()
    showNavHost()

    composeTestRule.onNodeWithTag(OverviewTestTags.SEARCH_BAR).performClick()
    val searchInput = composeTestRule.onNodeWithTag(SearchScreenTestTags.SEARCH_INPUT)
    searchInput.performTextInput(checkNotNull(artwork.name))
    searchInput.performImeAction()
    // Selected through the card's click semantics rather than by tapping it: once the keyboard
    // submission has collapsed the search bar, Robolectric lays the result list out below the
    // window, where a synthetic touch would land outside the screen and be dropped.

    composeTestRule.waitUntil(5_000) {
      composeTestRule
          .onAllNodesWithTag(SearchScreenTestTags.ARTWORK_TILE)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule
        .onAllNodesWithTag(SearchScreenTestTags.ARTWORK_TILE)
        .onFirst()
        .performSemanticsAction(SemanticsActions.OnClick)

    assertArtworkDetailsOf(artwork.uid)
  }

  /**
   * Verifies that tapping a friend's card opens the friend screen for that friend's uid, with the
   * Profile tab still selected.
   *
   * @author krfpn
   */
  @Test
  fun friendCardClick_opensThatFriendsScreen() {
    showFriendList()

    composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).performClick()

    composeTestRule.onNodeWithTag(FriendScreenTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile)).assertIsSelected()
    composeTestRule.runOnIdle {
      assertEquals(Screen.Friend.route, navController.currentDestination?.route)
      assertEquals(
          FRIEND.uid,
          navController.currentBackStackEntry
              ?.arguments
              ?.getString(Screen.Friend.FRIEND_UID_ARGUMENT),
      )
    }
  }

  /**
   * Verifies that tapping one of the friend's saved artworks opens the details of that artwork.
   *
   * @author krfpn
   */
  @Test
  fun friendScreenArtworkClick_opensThatArtworksDetails() {
    val artwork = mockArtworks.first()
    showFriendList()
    composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).performClick()

    val tileTag = FriendScreenTestTags.artworkTile(artwork.uid)
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(tileTag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag(tileTag).performSemanticsAction(SemanticsActions.OnClick)

    assertArtworkDetailsOf(artwork.uid)
  }

  /**
   * Verifies that the back arrow of the friend screen returns to the friend list.
   *
   * @author krfpn
   */
  @Test
  fun friendScreenBack_returnsToFriendList() {
    showFriendList()
    composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).performClick()

    composeTestRule.onNodeWithTag(FriendScreenTestTags.BACK_BUTTON).performClick()

    composeTestRule.onNodeWithTag(FriendListTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(Screen.FriendList.route, navController.currentDestination?.route)
    }
  }

  /**
   * Verifies that the graph opens on the explanation instead of Overview while location access is
   * missing, so the system dialog is never shown without context.
   */
  @Test
  fun navHost_whenPermissionMissing_startsOnTheExplanation() {
    showNavHost(hasLocationPermissions = { false })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertDoesNotExist()
    assertNull(registry.launchedRequestCode)
  }

  /** Verifies that an existing grant skips the explanation and opens Overview directly. */
  @Test
  fun navHost_whenPermissionGranted_startsOnOverview() {
    showNavHost(hasLocationPermissions = { true })

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertDoesNotExist()
  }

  /**
   * Verifies that Not now shows the consequence, without launching, and that Continue from there
   * opens Overview and pops the explanation.
   */
  @Test
  fun navHost_whenNotNowClicked_showsRefusedStateBeforeContinuing() {
    showNavHost(hasLocationPermissions = { false })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.NOT_NOW_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(Screen.LocationPermission.route, navController.currentDestination?.route)
    }
    assertNull(registry.launchedRequestCode)

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(Screen.Overview.route, navController.currentDestination?.route)
    }
    assertExplanationPopped()
  }

  /** Verifies that Continue without location opens Overview and pops the explanation. */
  @Test
  fun navHost_whenContinueClicked_opensOverview() {
    showNavHost(hasLocationPermissions = { false })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    deliverPermissions(granted = false)
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).performClick()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(Screen.Overview.route, navController.currentDestination?.route)
    }
    assertExplanationPopped()
  }

  /** Verifies that a grant in the system dialog opens Overview and pops the explanation. */
  @Test
  fun navHost_whenDialogGrants_opensOverview() {
    var permissionGranted = false
    showNavHost(hasLocationPermissions = { permissionGranted })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    permissionGranted = true
    deliverPermissions(granted = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertDoesNotExist()
    composeTestRule.runOnIdle {
      assertEquals(Screen.Overview.route, navController.currentDestination?.route)
    }
    assertExplanationPopped()
  }

  private fun deliverPermissions(granted: Boolean) {
    composeTestRule.runOnUiThread {
      registry.deliver(
          mapOf(
              Manifest.permission.ACCESS_FINE_LOCATION to granted,
              Manifest.permission.ACCESS_COARSE_LOCATION to granted,
          )
      )
    }
  }

  /** Asserts that the explanation destination is no longer anywhere on the back stack. */
  private fun assertExplanationPopped() {
    composeTestRule.runOnIdle {
      assertTrue(
          navController.currentBackStack.value.none {
            it.destination.route == Screen.LocationPermission.route
          }
      )
    }
  }

  /**
   * Composes the graph over the seeded repository, ignoring the logout intent: the graph reports it
   * to [ArtistaApp], which is not part of these tests.
   *
   * @param hasLocationPermissions decides whether the graph skips the location explanation; it
   *   defaults to granted so the tests about artwork navigation start on Overview
   * @param authRepository source of the signed-in user
   * @param userRepository storage of the user profiles
   * @param friendRepository storage of the signed-in user's friends
   * @param startDestination route of the graph the host opens on
   * @author timo-by, krfpn
   */
  private fun showNavHost(
      hasLocationPermissions: (Context) -> Boolean = { true },
      authRepository: AuthRepository = FakeAuthRepository(),
      userRepository: UserRepository = FakeUserRepository(),
      friendRepository: FriendRepository = FriendRepositoryLocal { null },
      startDestination: String = C.Constants.OVERVIEW_GRAPH_ROUTE,
  ) {
    val registryOwner = FakeActivityResultRegistryOwner(registry)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
        navController = rememberNavController()
        ArtistaNavHost(
            onLogout = {},
            navController = navController,
            wikiDataRepository = repository,
            savedArtworksRepository = repository,
            walkingRouteRepository = WalkingRouteRepositoryRemote(),
            addressRepository = FakeAddressRepository(),
            authRepository = authRepository,
            userRepository = userRepository,
            friendRepository = { friendRepository },
            startDestination = startDestination,
            hasLocationPermissions = hasLocationPermissions,
        )
      }
    }
  }

  /**
   * Helper to show the graph on the friend list of a signed-in user whose only friend is [FRIEND],
   * who has saved the first mock artwork, and waits until the friend's card is displayed.
   *
   * @author krfpn
   */
  private fun showFriendList() {
    val friends = FriendRepositoryLocal { OWN_UID }
    runBlocking { friends.addFriend(FRIEND.uid) }
    repository.putSavedArtworksOfUser(FRIEND.uid, listOf(mockArtworks.first()))
    showNavHost(
        authRepository = FakeAuthRepository(FakeAuthUser(uid = OWN_UID)),
        userRepository = FakeUserRepository().apply { store(FRIEND) },
        friendRepository = friends,
        startDestination = C.Constants.PROFILE_GRAPH_ROUTE,
    )
    composeTestRule.runOnIdle { navController.navigate(Screen.FriendList.route) }
    composeTestRule.waitUntil(5_000) {
      composeTestRule.onAllNodesWithTag(FriendCardTestTags.CARD).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /**
   * Checks that the graph is on the details of the artwork identified by [artworkId].
   *
   * @param artworkId identifier the details destination should have received
   * @author timo-by
   */
  private fun assertArtworkDetailsOf(artworkId: String) {
    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_SCREEN).assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(Screen.ArtworkDetails.route, navController.currentDestination?.route)
      assertEquals(
          artworkId,
          navController.currentBackStackEntry?.arguments?.getString(ARTWORK_ID_ARGUMENT),
      )
    }
  }

  private companion object {
    /** Name the details destination declares for the identifier of the artwork it displays. */
    const val ARTWORK_ID_ARGUMENT = "artworkId"

    /** Uid of the signed-in user whose friend list is shown. */
    const val OWN_UID = "own-uid"

    /** The signed-in user's only friend. */
    val FRIEND =
        User(uid = "friend-uid", userName = "Berthe Morisot", preference = UserPreference())
  }
}
