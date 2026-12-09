// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.navigation

import android.net.Uri
import android.util.Log
import androidx.navigation.NavHostController

/**
 * Represents a screen route used by the application's navigation layer.
 *
 * Authentication is deliberately not one of them: the sign-in screen is not reachable from the
 * graph, because [com.artista.artista.ArtistaApp] gates the whole graph on the authentication
 * session instead of routing to a sign-in destination and popping the back stack on sign-out.
 *
 * @param route Stable route identifier used when connecting the screen to a navigation host.
 * @param name Human-readable screen name.
 * @param isTopLevelDestination Whether the screen is represented in bottom navigation.
 * @author patrickmcdan, hixeum
 */
sealed class Screen(
    val route: String,
    val name: String,
    val isTopLevelDestination: Boolean = false,
) {

  /**
   * The screen explaining why location access is needed, shown before the first request.
   *
   * It is not a top-level destination: it belongs to the Overview flow and is popped once the user
   * grants access or chooses to continue without it.
   *
   * @author timo-by
   */
  data object LocationPermission : Screen("location_permission", "Location Permission")

  /** The overview screen. */
  data object Overview : Screen("overview", "Overview", true)

  /** The map screen. */
  data object Map : Screen("map", "Map", true)

  /** The profile screen. */
  data object Profile : Screen("profile", "Profile", true)

  /**
   * The screen picking the artwork used as the profile picture.
   *
   * @author timo-by
   */
  data object ProfilePicturePicker : Screen("profile_picture_picker", "Profile Picture")

  /** The screen listing artworks saved by the user. */
  data object SavedArtworks : Screen("saved_artworks", "Saved Artworks")

  /** The artwork search screen. */
  data object Search : Screen("search", "Search")

  /** The screen listing the friends of the user. */
  data object FriendList : Screen("friend_list", "Friends")

  /**
   * The read-only profile of one friend, opened from the friend list.
   *
   * @author krfpn
   */
  data object Friend : Screen("friend/{friendUid}", "Friend") {

    /** Name of the route argument carrying the uid of the friend to display. */
    const val FRIEND_UID_ARGUMENT = "friendUid"

    /**
     * Builds the route used to open the profile of a specific friend.
     *
     * @param friendUid identifier of the friend to display
     * @return route containing the friend's identifier
     * @author krfpn
     */
    fun createRoute(friendUid: String): String = "friend/$friendUid"
  }

  /** The artist preferences screen. */
  data object ArtistPreferences : Screen("artist_preferences", "Artist Preferences")

  /** The artwork details screen. */
  data object ArtworkDetails : Screen("artwork_details/{artworkId}", "Artwork Details") {
    const val DEEP_LINK_URI_PATTERN = "artista://artwork/{artworkId}"

    /**
     * Builds the route used to open a specific artwork.
     *
     * @param artworkId identifier of the artwork to display
     * @return route containing the artwork identifier
     */
    fun createRoute(artworkId: String): String = "artwork_details/$artworkId"

    /**
     * Builds the URI that opens a specific artwork from a notification.
     *
     * @param artworkId identifier of the artwork to display
     * @return encoded deep-link URI containing the artwork identifier
     * @author 5kyPhy
     */
    fun createDeepLinkUri(artworkId: String): Uri =
        Uri.Builder().scheme("artista").authority("artwork").appendPath(artworkId).build()
  }
}

/**
 * Provides navigation operations for the application's navigation host.
 *
 * @param navController Controller used to execute navigation operations.
 * @author patrickmcdan
 */
open class NavigationActions(private val navController: NavHostController) {

  /**
   * Navigates to the specified screen.
   *
   * @param screen Destination to navigate to.
   */
  open fun navigateTo(screen: Screen) {
    if (screen.isTopLevelDestination && currentRoute() == screen.route) {
      return
    }

    navController.navigate(screen.route) {
      if (screen.isTopLevelDestination) {
        popUpTo(navController.graph.id) {
          inclusive = true
          saveState = true
        }
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  /** Navigates back to the previous destination. */
  open fun goBack() {
    navController.popBackStack()
  }

  /**
   * Opens the destination matching [uri] on top of the current back stack.
   *
   * Unlike [NavHostController.handleDeepLink], this never restarts the activity or rebuilds the
   * task, so the user's back stack and the session survive. A URI that matches no destination is
   * ignored instead of throwing.
   *
   * @param uri deep-link URI, such as the one built by [Screen.ArtworkDetails.createDeepLinkUri]
   * @return true if a destination matched and was opened, false otherwise
   */
  open fun navigateToDeepLink(uri: Uri): Boolean {
    if (!navController.graph.hasDeepLink(uri)) return false
    try {
      navController.navigate(uri)
    } catch (e: IllegalArgumentException) {
      Log.e("NavigationActions", "Failed to navigate to deep link: $uri", e)
    }
    return true
  }

  /**
   * Returns the route currently displayed by the navigation host.
   *
   * @return Current route, or an empty string when no destination is available.
   */
  open fun currentRoute(): String {
    return navController.currentDestination?.route ?: ""
  }
}
