// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.e2e

import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.ArtistaApp
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.user.UserRepositoryProvider
import com.artista.artista.resources.C
import com.artista.artista.ui.authentication.AuthViewModel
import com.artista.artista.ui.authentication.FakeGoogleCredentialProvider
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.ui.preferences.ArtistPreferencesTestTags
import com.artista.artista.ui.profile.UserProfileTestTags
import com.artista.artista.ui.search.SearchScreenTestTags
import com.artista.artista.ui.search.SearchTab
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises saving and unsaving an artist from the Search screen, and checks that Artist
 * Preferences follows both changes.
 *
 * Unlike the Milestone 2 journey, no artist is seeded in the repository: the user starts with no
 * saved artist, so the artist reaches the preferences only through the Search UI.
 *
 * @author krfpn
 */
@RunWith(AndroidJUnit4::class)
class SaveArtistFromSearchJourneyTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val timeoutMillis = 15_000L
  private val credentialProvider = FakeGoogleCredentialProvider()
  private lateinit var authRepository: FakeAuthRepository
  private lateinit var userId: String

  private val monetCardInSearch = SearchScreenTestTags.artistCard(MONET_ID)
  private val monetCardInPreferences = ArtistPreferencesTestTags.getArtistCardTestTag(MONET_ID)

  /**
   * Signs a fresh fake user in the fake repositories, fills the mock WikiData repository and
   * composes the app.
   */
  @SuppressLint("ViewModelConstructorInComposable")
  @Before
  fun setUp() {
    userId = "save-artist-e2e-${System.nanoTime()}"
    authRepository = FakeAuthRepository().apply { user = FakeAuthUser(userId) }
    AuthRepositoryProvider.repository = authRepository
    UserRepositoryProvider.resetFakeRepository()

    val mockRepository = ArtworkRepositoryProvider.mockRepository
    mockRepository.clear()
    // A fake link keeps the test off the network: the artwork image falls back to its icon.
    ArtworkRepositoryProvider.populateAPI(
        mockArtworks.map { it.copy(imageUrl = "https://example.com/image.jpg") }
    )

    grantLocationPermissions()
    composeTestRule.setContent {
      ArtistaApp(
          authViewModel =
              AuthViewModel(authRepository, userRepository = UserRepositoryProvider.repository),
          credentialProvider = credentialProvider,
          wikiDataRepository = mockRepository,
          savedArtworksRepository = mockRepository,
          locationProvider = FakeLocationProvider(),
      )
    }
  }

  /** Restores the application repositories and drops the adopted shell permissions. */
  @After
  fun tearDown() {
    AuthRepositoryProvider.resetToApplicationRepository()
    UserRepositoryProvider.resetToApplicationRepository()
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  /** Verifies the complete save-then-unsave journey between Search and Artist Preferences. */
  @Test
  fun saveArtistFromSearch_isShownThenRemovedFromArtistPreferences() {
    signIn()

    searchForMonet()
    toggleMonetInSearch(expectSavedAfter = true)
    openArtistPreferences()
    waitForDisplayed(monetCardInPreferences)
    onDisplayed(monetCardInPreferences).assertIsOn()

    searchForMonet()
    waitUntil("Monet to be shown as saved in Search") {
      composeTestRule
          .onAllNodes(hasTestTag(monetCardInSearch) and isOn())
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    toggleMonetInSearch(expectSavedAfter = false)
    openArtistPreferences()
    verifyNoSavedArtist()

    signOutAndSignBackIn()
    openArtistPreferences()
    verifyNoSavedArtist()
  }

  /** Signs in through the fake Google credential seam shared with the other end-to-end tests. */
  private fun signIn() {
    waitForDisplayed(C.Tag.auth_screen_container)
    onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Opens Search from the Overview, selects the Artists tab and submits a search for Monet. */
  private fun searchForMonet() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Overview)).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
    onDisplayed(OverviewTestTags.SEARCH_BAR).performClick()
    waitForDisplayed(SearchScreenTestTags.SEARCH_INPUT)

    // The tab is picked before typing: with an empty query, switching tabs starts no search, so
    // the submitted search below is the only one and targets the artists.
    onDisplayed(SearchScreenTestTags.tab(SearchTab.ARTISTS)).performClick()
    // Sets the text directly instead of simulating keystrokes, which hangs on small screens.
    onDisplayed(SearchScreenTestTags.SEARCH_INPUT).performTextReplacement(MONET_QUERY)
    onDisplayed(SearchScreenTestTags.SEARCH_INPUT).performImeAction()

    waitUntil("Monet to appear in the artist results") {
      composeTestRule.onAllNodesWithTag(monetCardInSearch).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(SearchScreenTestTags.SEARCH_RESULT)
        .performScrollToNode(hasTestTag(monetCardInSearch))
  }

  /**
   * Toggles Monet's card in the Search results and waits until the backend holds the new state.
   *
   * @param expectSavedAfter true if the toggle saves Monet, false if it unsaves him
   */
  private fun toggleMonetInSearch(expectSavedAfter: Boolean) {
    // The cards stay disabled until the user's saved artists have loaded.
    waitUntil("Monet's card to be enabled") {
      composeTestRule
          .onAllNodes(hasTestTag(monetCardInSearch) and isEnabled())
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    val card = onDisplayed(monetCardInSearch).performClick()
    if (expectSavedAfter) card.assertIsOn() else card.assertIsOff()

    // The card switches before the write ends; waiting for the backend keeps the next screens
    // from reading a stale preference.
    waitUntil("Monet to be ${if (expectSavedAfter) "saved" else "removed"} in the backend") {
      runCatching {
        runBlocking {
          MONET_ID in UserRepositoryProvider.repository.getUser(userId).preference.artists
        }
      }
          .getOrNull() == expectSavedAfter
    }
  }

  /** Goes to the Profile tab and opens Artist Preferences. */
  private fun openArtistPreferences() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
  }

  /** Checks that Artist Preferences shows its empty state and no card for Monet. */
  private fun verifyNoSavedArtist() {
    waitForDisplayed(ArtistPreferencesTestTags.EMPTY_STATE)
    composeTestRule.onNodeWithTag(monetCardInPreferences).assertDoesNotExist()
  }

  /** Leaves Artist Preferences, signs out from the Profile and signs back in as the same user. */
  private fun signOutAndSignBackIn() {
    onDisplayed(ArtistPreferencesTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.LOGOUT_BUTTON, scrollTo = true).performClick()
    signIn()
  }

  /**
   * Returns the node with [tag] after checking that it is displayed.
   *
   * @param tag test tag of the node
   * @param scrollTo true to scroll to the node before checking it
   * @return the interaction on the node
   */
  private fun onDisplayed(tag: String, scrollTo: Boolean = false) =
      composeTestRule.onNodeWithTag(tag).apply {
        assertExists()
        if (scrollTo) performScrollTo()
        assertIsDisplayed()
      }

  /**
   * Waits until a node with [tag] exists, then checks that it is displayed.
   *
   * @param tag test tag of the node
   */
  private fun waitForDisplayed(tag: String) {
    waitUntil("$tag to be displayed") {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    onDisplayed(tag)
  }

  /**
   * Waits for an asynchronous condition; the description makes CI timeouts self-explanatory.
   *
   * @param description what is awaited, shown in the failure message
   * @param condition returns true once the awaited state is reached
   * @throws AssertionError if the condition is still false after the timeout
   */
  private fun waitUntil(description: String, condition: () -> Boolean) {
    try {
      composeTestRule.waitUntil(timeoutMillis) {
        try {
          condition()
        } catch (e: IllegalStateException) {
          // "No compose hierarchies found" while the root is not attached yet on a fresh emulator.
          false
        }
      }
    } catch (e: ComposeTimeoutException) {
      throw AssertionError("Timed out waiting for: $description", e)
    }
  }

  /** Grants location permissions so the location permission screen does not show after sign-in. */
  private fun grantLocationPermissions() {
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )
  }

  private companion object {
    /** Identifier of Claude Monet among the mock artists. */
    const val MONET_ID = "mock-artist-004"

    /** Query typed in Search; it matches only Claude Monet among the mock artists. */
    const val MONET_QUERY = "Monet"
  }
}
