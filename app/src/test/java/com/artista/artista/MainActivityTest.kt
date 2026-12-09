// Co-authored-by: DeepSeek Flash
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista

import android.content.Intent
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.navigation.Screen
import com.google.firebase.FirebaseApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

/**
 * Local (Robolectric) tests for [MainActivity].
 *
 * Launches the real activity, so the root composition the application ships with is the one under
 * test: the image loader it installs for Coil, the theme and surface it wraps the application in,
 * and [ArtistaApp] wired to its production defaults rather than to the arguments the other tests
 * inject. The session, and therefore what is drawn, is driven through [AuthRepositoryProvider], the
 * seam the application itself reads, so no network, no Firestore and no account chooser is
 * involved.
 *
 * The new-intent handling is tested on the real activity too, because [ArtistaNavHost] only
 * registers its deep-link listener on a [MainActivity]. The graph is then composed from local
 * repositories into that activity, instead of going through [ArtistaApp], whose signed-in branch
 * would read the remote repositories of the application.
 *
 * @author timo-by
 */
@RunWith(AndroidJUnit4::class)
class MainActivityTest {

  // The activity is launched by the test rather than by the rule: the providers have to point at
  // the fake before onCreate reads them. An empty rule still gives the Compose assertions a clock
  // and an idling resource bound to the launched activity.
  @get:Rule val composeTestRule = createEmptyComposeRule()

  private var activityController: ActivityController<MainActivity>? = null
  private lateinit var navController: NavHostController
  private lateinit var repository: ArtworkRepositoryLocal

  /** Whether the graph is part of the content; turned off to take it out of the composition. */
  private var graphShown by mutableStateOf(true)

  /**
   * Points the application at a signed-out fake session.
   *
   * The Firebase app is created first because [ArtistaApp]'s default arguments read the
   * repositories of the application, and constructing those needs an initialised [FirebaseApp] -
   * which Robolectric does not provide on its own. Calling [FirebaseApp.initializeApp] again
   * returns the app created by a previous test instead of replacing it, so this is safe to repeat.
   *
   * The local repository is seeded with the artworks a deep link resolves its argument against.
   *
   * @author timo-by
   */
  @Before
  fun setUp() {
    FirebaseApp.initializeApp(InstrumentationRegistry.getInstrumentation().targetContext)
    AuthRepositoryProvider.repository = FakeAuthRepository()
    repository =
        ArtworkRepositoryLocal().also { local ->
          mockArtworks.forEach { local.putArtworkInRepositoryUnsavedSection(it) }
        }
    graphShown = true
  }

  /**
   * Puts the application's repository back: the provider is process-wide, and leaving the fake in
   * place would decide the session of whichever test runs next. Also destroys the activity a test
   * launched through a controller.
   *
   * @author timo-by
   */
  @After
  fun tearDown() {
    activityController?.pause()?.stop()?.destroy()
    AuthRepositoryProvider.resetToApplicationRepository()
  }

  /**
   * Verifies that creating the activity draws the session gate, here on the sign-in screen, so the
   * activity's own content - and not only the composables below it - is exercised.
   *
   * @author timo-by
   */
  @Test
  fun onCreateDisplaysTheSessionGate() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.onNodeWithTag(C.Tag.auth_screen_container).assertIsDisplayed()
    }
  }

  /**
   * Verifies that a new intent replaces the one the activity reports, so that [Intent] data read
   * later by [MainActivity.getIntent] is the latest one and not the one that launched the activity.
   *
   * @author timo-by
   */
  @Test
  fun onNewIntentReplacesTheActivityIntent() {
    val controller = launchActivity()
    val activity = controller.get()
    assertNull(activity.intent.data)
    val newIntent = deepLinkIntent("mock-001")

    controller.newIntent(newIntent)

    assertSame(newIntent, activity.intent)
    assertEquals(newIntent.data, activity.intent.data)
  }

  /**
   * Verifies that a new `artista://` intent opens the destination it matches, here the details of
   * an artwork, on top of the screen the graph was on.
   *
   * @author timo-by
   */
  @Test
  fun newDeepLinkIntentOpensTheMatchingDestination() {
    val controller = launchActivity()
    showGraph(controller)
    assertCurrentRoute(Screen.Overview.route)

    deliver(controller, deepLinkIntent("mock-002"))

    composeTestRule.runOnIdle {
      assertEquals(Screen.ArtworkDetails.route, navController.currentDestination?.route)
      assertEquals(
          "mock-002",
          navController.currentBackStackEntry?.arguments?.getString(ARTWORK_ID_ARGUMENT),
      )
    }
  }

  /**
   * Verifies that a link of another scheme is ignored, even when its path looks like an artwork:
   * only the application's own scheme may drive its navigation.
   *
   * @author timo-by
   */
  @Test
  fun newIntentWithAnotherSchemeIsIgnored() {
    val controller = launchActivity()
    showGraph(controller)

    deliver(
        controller,
        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://artwork/mock-001")),
    )

    assertCurrentRoute(Screen.Overview.route)
  }

  /**
   * Verifies that an intent carrying no data, as a plain relaunch from the launcher does, leaves
   * the navigation as it is.
   *
   * @author timo-by
   */
  @Test
  fun newIntentWithoutDataIsIgnored() {
    val controller = launchActivity()
    showGraph(controller)

    deliver(controller, Intent(Intent.ACTION_MAIN))

    assertCurrentRoute(Screen.Overview.route)
  }

  /**
   * Verifies that an `artista://` URI matching no destination is ignored instead of crashing the
   * activity or moving the user.
   *
   * @author timo-by
   */
  @Test
  fun newIntentWithAnUnknownArtistaUriIsIgnored() {
    val controller = launchActivity()
    showGraph(controller)

    deliver(
        controller,
        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("artista://unknown/mock-001")),
    )

    assertCurrentRoute(Screen.Overview.route)
  }

  /**
   * Verifies that the listener is removed when the graph leaves the composition, as it does on
   * sign-out: a link delivered afterwards must not navigate a graph that is gone.
   *
   * @author timo-by
   */
  @Test
  fun newDeepLinkIntentIsIgnoredOnceTheGraphLeavesTheComposition() {
    val controller = launchActivity()
    showGraph(controller)
    val departedNavController = navController

    composeTestRule.runOnUiThread { graphShown = false }
    composeTestRule.waitForIdle()
    deliver(controller, deepLinkIntent("mock-001"))

    composeTestRule.runOnIdle {
      assertEquals(Screen.Overview.route, departedNavController.currentDestination?.route)
    }
  }

  /**
   * Launches the real activity, driven by a controller so a new intent can be delivered through the
   * same dispatch the system uses, and returns it.
   */
  private fun launchActivity(): ActivityController<MainActivity> =
      Robolectric.buildActivity(MainActivity::class.java).setup().also { activityController = it }

  /**
   * Replaces the content of the launched activity with the signed-in graph over the local
   * repository, so that [ArtistaNavHost] runs with the real [MainActivity] as its
   * [androidx.activity.compose.LocalActivity] and without reading the application's repositories.
   * Location access is reported as granted so the graph starts on Overview.
   */
  private fun showGraph(controller: ActivityController<MainActivity>) {
    controller.get().setContent {
      if (graphShown) {
        navController = rememberNavController()
        ArtistaNavHost(
            onLogout = {},
            navController = navController,
            wikiDataRepository = repository,
            savedArtworksRepository = repository,
            walkingRouteRepository = WalkingRouteRepositoryRemote(),
            addressRepository = FakeAddressRepository(),
            authRepository = FakeAuthRepository(),
            friendRepository = { error("The friend list is not opened by these tests") },
            hasLocationPermissions = { true },
        )
      }
    }
    composeTestRule.waitForIdle()
  }

  /** Delivers [intent] to the activity as the system does for a running singleTop activity. */
  private fun deliver(controller: ActivityController<MainActivity>, intent: Intent) {
    composeTestRule.runOnUiThread { controller.newIntent(intent) }
    composeTestRule.waitForIdle()
  }

  private fun deepLinkIntent(artworkId: String) =
      Intent(Intent.ACTION_VIEW, Screen.ArtworkDetails.createDeepLinkUri(artworkId))

  private fun assertCurrentRoute(route: String) {
    composeTestRule.runOnIdle { assertEquals(route, navController.currentDestination?.route) }
  }

  private companion object {
    /** Name the details destination declares for the identifier of the artwork it displays. */
    const val ARTWORK_ID_ARGUMENT = "artworkId"
  }
}
