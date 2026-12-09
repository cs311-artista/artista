// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.navigation

import android.content.Context
import android.net.Uri
import androidx.navigation.NavHostController
import androidx.navigation.NavOptions
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navDeepLink
import com.artista.artista.model.error.AppException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
/**
 * Tests the navigation model and controller-independent navigation behavior.
 *
 * @author patrickmcdan, hixeum
 */
@RunWith(RobolectricTestRunner::class)
class NavigationActionsTest {

  /** Verifies the route and display metadata of every top-level screen. */
  @Test
  fun topLevelScreens_exposeExpectedMetadata() {
    assertEquals("overview", Screen.Overview.route)
    assertEquals("Overview", Screen.Overview.name)
    assertTrue(Screen.Overview.isTopLevelDestination)

    assertEquals("map", Screen.Map.route)
    assertEquals("Map", Screen.Map.name)
    assertTrue(Screen.Map.isTopLevelDestination)

    assertEquals("profile", Screen.Profile.route)
    assertEquals("Profile", Screen.Profile.name)
    assertTrue(Screen.Profile.isTopLevelDestination)
  }

  /** Verifies that the friend screen is a secondary screen whose route carries the friend's uid. */
  @Test
  fun friendScreen_createRouteFillsTheFriendUid() {
    assertEquals("friend/{${Screen.Friend.FRIEND_UID_ARGUMENT}}", Screen.Friend.route)
    assertEquals("friend/abc123", Screen.Friend.createRoute("abc123"))
    assertFalse(Screen.Friend.isTopLevelDestination)
  }

  /** Verifies that each bottom-navigation tab points to its matching screen. */
  @Test
  fun tabs_pointToExpectedScreens() {
    assertEquals(Screen.Overview, Tab.Overview.destination)
    assertEquals(Screen.Map, Tab.Map.destination)
    assertEquals(Screen.Profile, Tab.Profile.destination)
  }

  /** Verifies that navigation changes the controller to the requested route. */
  @Test
  fun navigateTo_changesCurrentRoute() {
    val controller = newControllerWithGraph()
    val actions = NavigationActions(controller)

    actions.navigateTo(Screen.Map)

    assertEquals(Screen.Map.route, actions.currentRoute())
  }

  /** Verifies that a matching artwork URI opens its destination with the artwork identifier. */
  @Test
  fun navigateToDeepLink_withMatchingArtworkUri_navigatesToArtwork() {
    val controller = newControllerWithGraph()
    val actions = NavigationActions(controller)
    val artworkId = "artwork-123"

    val navigated = actions.navigateToDeepLink(Screen.ArtworkDetails.createDeepLinkUri(artworkId))

    assertTrue(navigated)
    assertEquals(Screen.ArtworkDetails.route, actions.currentRoute())
    assertEquals(
        artworkId,
        controller.currentBackStackEntry?.arguments?.getString("artworkId"),
    )
  }

  /** Verifies that an unmatched URI is ignored without changing the current destination. */
  @Test
  fun navigateToDeepLink_withUnmatchedUri_returnsFalseWithoutNavigating() {
    val controller = newControllerWithGraph()
    val actions = NavigationActions(controller)

    val navigated = actions.navigateToDeepLink(Uri.parse("artista://unknown/artwork-123"))

    assertFalse(navigated)
    assertEquals(Screen.Overview.route, actions.currentRoute())
  }

  /** Verifies that navigation failures are wrapped as invalid deep-link data. */
  @Test
  fun navigateToDeepLink_whenNavigationThrows_wrapsFailureAsInvalidData() {
    val failure = IllegalArgumentException("Navigation failed")
    val controller =
        newControllerWithGraph(
            ThrowingNavHostController(RuntimeEnvironment.getApplication(), failure),
        )

    val exception =
        assertThrows(AppException.InvalidData::class.java) {
          NavigationActions(controller)
              .navigateToDeepLink(Screen.ArtworkDetails.createDeepLinkUri("artwork-123"))
        }

    assertEquals("Deeplink URI not valid", exception.message)
    assertSame(failure, exception.cause)
  }

  /** Verifies that navigating back returns from a secondary screen to its previous route. */
  @Test
  fun goBack_returnsToPreviousRoute() {
    val controller = newControllerWithGraph()
    val actions = NavigationActions(controller)

    actions.navigateTo(Screen.Search)
    actions.goBack()

    assertEquals(Screen.Overview.route, actions.currentRoute())
  }

  /** Verifies that a top-level destination has no app route to return to. */
  @Test
  fun goBack_fromTopLevelDestinationLeavesNoPreviousRoute() {
    val controller = newControllerWithGraph()
    val actions = NavigationActions(controller)

    actions.navigateTo(Screen.Map)

    assertNull(controller.previousBackStackEntry)

    actions.goBack()

    assertEquals("", actions.currentRoute())
  }

  /** Verifies that a controller without a graph reports no current route. */
  @Test
  fun currentRoute_withoutDestination_returnsEmptyString() {
    val actions = NavigationActions(newController())

    assertEquals("", actions.currentRoute())
  }

  /** Verifies that going back is safe when the controller has no back stack. */
  @Test
  fun goBack_withoutBackStack_doesNotThrow() {
    NavigationActions(newController()).goBack()
  }

  private fun newController(): NavHostController {
    return NavHostController(RuntimeEnvironment.getApplication())
  }

  private fun newControllerWithGraph(
      controller: NavHostController = newController(),
  ): NavHostController {
    controller.navigatorProvider.addNavigator(ComposeNavigator())
    controller.graph =
        controller.createGraph(startDestination = Screen.Overview.route) {
          composable(Screen.Overview.route) {}
          composable(Screen.Map.route) {}
          composable(Screen.Profile.route) {}
          composable(Screen.Search.route) {}
          composable(
              Screen.ArtworkDetails.route,
              deepLinks =
                  listOf(navDeepLink { uriPattern = Screen.ArtworkDetails.DEEP_LINK_URI_PATTERN }),
          ) {}
        }

    return controller
  }

  private class ThrowingNavHostController(
      context: Context,
      private val failure: IllegalArgumentException,
  ) : NavHostController(context) {
    override fun navigate(deepLink: Uri, navOptions: NavOptions?) {
      throw failure
    }
  }
}
