// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.e2e

import android.annotation.SuppressLint
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.ArtistaApp
import com.artista.artista.R
import com.artista.artista.model.artist.failingWikiDataRepository
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.user.UserRepositoryProvider
import com.artista.artista.model.walking.WalkingRoute
import com.artista.artista.model.walking.WalkingRouteRepository
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.ArtworkFilterTestTags
import com.artista.artista.ui.artwork.ArtworkTestTags
import com.artista.artista.ui.artwork.ArtworkTileTestTags
import com.artista.artista.ui.artwork.SavedArtworksTestTags
import com.artista.artista.ui.authentication.AuthViewModel
import com.artista.artista.ui.authentication.FakeGoogleCredentialProvider
import com.artista.artista.ui.hasTestTagStartingWith
import com.artista.artista.ui.map.MapScreenTestTags
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.ui.preferences.ArtistPreferencesTestTags
import com.artista.artista.ui.profile.UserProfileTestTags
import com.artista.artista.ui.search.SearchScreenTestTags
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the Milestone 2 journey without repeating the saved-artwork journey.
 *
 * @author patrickmcdan
 */
@RunWith(AndroidJUnit4::class)
class MilestoneTwoUserJourneyTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val timeoutMillis = 15_000L
  private lateinit var authRepository: FakeAuthRepository
  private lateinit var userId: String

  private val credentialProvider = FakeGoogleCredentialProvider()
  /** Title of the artwork saved before going offline, so it can be looked up afterwards. */
  private val savedArtworkTitles = mutableListOf<String>()
  private val firstArtworkTitle = "The Thinker"
  private val secondArtworkTitle = "Nighthawks"
  private val walkingRouteRepository =
      object : WalkingRouteRepository {
        override suspend fun getWalkingRoute(
            origin: Coordinate,
            destination: Coordinate,
        ): WalkingRoute =
            WalkingRoute(
                path = listOf(origin, destination),
                duration = 8.minutes,
                distanceMeters = 600,
            )
      }

  @Before
  fun setUp() {
    userId = "m2-e2e-${System.nanoTime()}"
    authRepository = FakeAuthRepository().apply { user = FakeAuthUser(userId) }
    AuthRepositoryProvider.repository = authRepository
    UserRepositoryProvider.resetFakeRepository()

    val mockRepository = ArtworkRepositoryProvider.mockRepository
    mockRepository.clear()
    ArtworkRepositoryProvider.populateAPI()

    grantLocationPermissions()
    composeTestRule.setContent { AppContent(offline = false) }
  }

  /**
   * Builds the app with mock repositories, as online or offline.
   *
   * Offline only swaps the WikiData repository for a failing one, so the Overview shows its offline
   * state while saved artworks are still served by the mock, standing in for a local cache.
   *
   * @param offline true to make the WikiData repository fail
   * @author patrickmcdan
   */
  @SuppressLint("ViewModelConstructorInComposable")
  @Composable
  private fun AppContent(offline: Boolean) {
    val mockRepository = ArtworkRepositoryProvider.mockRepository
    ArtistaApp(
        authViewModel =
            AuthViewModel(authRepository, userRepository = UserRepositoryProvider.repository),
        credentialProvider = credentialProvider,
        wikiDataRepository = if (offline) failingWikiDataRepository() else mockRepository,
        savedArtworksRepository = mockRepository,
        walkingRouteRepository = walkingRouteRepository,
        locationProvider = FakeLocationProvider(),
    )
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.resetToApplicationRepository()
    UserRepositoryProvider.resetToApplicationRepository()
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  /** Verifies the complete Milestone 2 user journey. */
  @Test
  fun milestoneTwoJourney_persistsProfileAndArtistPreference() {
    signIn()
    searchForArtwork()
    openArtworkSaveThenGoBackAndAssertSaved()
    openArtworkAndVerifyDetails(firstArtworkTitle)
    openArtworkAndVerifyDetails(secondArtworkTitle)
    saveArtwork(firstArtworkTitle)
    saveArtwork(secondArtworkTitle)
    applyOverviewFilter()
    startWalkingRoute()
    editUsername()
    seedArtistPreferences()
    removeArtistPreference()
    verifyArtistPreferenceAfterReopening()
    signOutAndSignBackIn()
    verifyPersistedProfileAndArtistPreference()
    // "Offline" phase
    reopenActivityOffline()
    verifySavedArtworksListed()
  }

  /** Recreates the activity with failing network-backed repositories. */
  private fun reopenActivityOffline() {
    val scenario = composeTestRule.activityRule.scenario
    scenario.recreate()
    scenario.onActivity { activity -> activity.setContent { AppContent(offline = true) } }
    composeTestRule.waitForIdle()
  }

  /** Signs in through the same fake Google credential seam as the existing end-to-end test. */
  private fun signIn() {
    onDisplayed(C.Tag.auth_screen_container)
    onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Applies a real Overview filter and verifies that the list is reduced to one artwork. */
  private fun applyOverviewFilter() {
    onDisplayed(OverviewTestTags.FILTER_BUTTON).performClick()
    onDisplayed(ArtworkFilterTestTags.DIALOG)

    onDisplayed("${ArtworkFilterTestTags.ARTIST}-input").performTextInput("Auguste Rodin")
    waitForDisplayed("${ArtworkFilterTestTags.ARTIST}-option-Auguste Rodin")
    onDisplayed("${ArtworkFilterTestTags.ARTIST}-option-Auguste Rodin").performClick()
    onDisplayed(ArtworkFilterTestTags.APPLY_BUTTON).performClick()

    waitUntil("Filtered artwork to be displayed") {
      composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).fetchSemanticsNodes().size ==
          1
    }
    onDisplayed(OverviewTestTags.FILTER_ACTIVE, useUnmergedTree = true)
    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(1)
  }

  /**
   * Opens the artwork titled [title] from the Overview and verifies its map tile and image state.
   */
  private fun openArtworkAndVerifyDetails(title: String) {
    goToOverview()
    val card = hasTestTag(OverviewTestTags.ARTWORK_ITEM) and hasText(title, ignoreCase = true)
    onDisplayed(OverviewTestTags.ARTWORK_LIST).performScrollToNode(card)
    composeTestRule.onNode(card).performClick()
    waitForDisplayed(ArtworkTestTags.ARTWORK_SCREEN)
    composeTestRule.waitForIdle()
    waitForDisplayed(ArtworkTestTags.ARTWORK_MAP_TILE, scrollTo = true)
    composeTestRule.waitForIdle()
    waitUntil("Artwork image to be displayed") {
      composeTestRule
          .onAllNodesWithTag(ArtworkTestTags.ARTWORK_IMAGE)
          .fetchSemanticsNodes()
          .isNotEmpty() ||
          composeTestRule
              .onAllNodesWithTag(ArtworkTestTags.ARTWORK_IMAGE_FALLBACK)
              .fetchSemanticsNodes()
              .isNotEmpty()
    }
    composeTestRule.waitForIdle()
    if (
        composeTestRule
            .onAllNodesWithTag(ArtworkTestTags.ARTWORK_IMAGE)
            .fetchSemanticsNodes()
            .isNotEmpty()
    ) {
      onDisplayed(ArtworkTestTags.ARTWORK_IMAGE, scrollTo = true)
    } else {
      onDisplayed(ArtworkTestTags.ARTWORK_IMAGE_FALLBACK, scrollTo = true)
    }
    onDisplayed(ArtworkTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Goes to the Overview tab and waits for it, whatever screen the test is on. */
  private fun goToOverview() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Overview)).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Searches for `firstArtworkTitle` and checks it appears in the results. */
  private fun searchForArtwork() {
    goToOverview()
    waitForDisplayed(OverviewTestTags.SCREEN)
    composeTestRule.onNodeWithTag(OverviewTestTags.SEARCH_BAR).performClick()
    waitForDisplayed("search_input")

    val title = firstArtworkTitle
    onDisplayed("search_input").performTextReplacement(title)
    onDisplayed("search_input").performImeAction()
    // Ignore the search field itself, which also contains the title.
    waitUntil("search result '$title' to be displayed") {
      composeTestRule
          .onAllNodes(
              hasText(title, ignoreCase = true) and !hasSetTextAction(),
              useUnmergedTree = true,
          )
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }

  /** Matches only the clickable artwork tile, not its inner save/map/title/artist/image nodes. */
  private val isArtworkTile =
      SemanticsMatcher("is an artwork tile") { node ->
        val tag =
            node.config.getOrNull(SemanticsProperties.TestTag) ?: return@SemanticsMatcher false
        val innerPrefixes = listOf("save_button_", "map_button_", "title_", "artist_", "image_")
        tag.startsWith("artwork_tile_") &&
            innerPrefixes.none { tag.removePrefix("artwork_tile_").startsWith(it) }
      }

  /**
   * Opens the first search result, saves it from the artwork screen, then returns and verifies its
   * bookmark shows it as saved. Assumes [searchForArtwork] has been called.
   */
  private fun openArtworkSaveThenGoBackAndAssertSaved() {
    waitUntil("search results to contain an artwork tile") {
      composeTestRule
          .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))[0]
        .performScrollTo()
        .performClick()

    waitForDisplayed(ArtworkTestTags.ARTWORK_SCREEN)

    onDisplayed(ArtworkTestTags.SAVE_BUTTON).performClick()
    val artwork = mockArtworks.first { it.name == firstArtworkTitle }
    waitUntil("The Thinker to be saved from the artwork screen") {
      runCatching {
            runBlocking { ArtworkRepositoryProvider.mockRepository.isArtworkSaved(artwork.uid) }
          }
          .getOrDefault(false)
    }

    onDisplayed(ArtworkTestTags.BACK_BUTTON).performClick()

    waitUntil("artworks to be displayed again after going back") {
      composeTestRule
          .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))[0].assertIsDisplayed()
    onDisplayed(ArtworkTileTestTags.saveButton(artwork))
        .assert(
            hasContentDescription(
                instrumentation.targetContext.getString(
                    R.string.artwork_unsave,
                    firstArtworkTitle,
                )
            )
        )

    onDisplayed(ArtworkTileTestTags.saveButton(artwork)).performClick()
  }

  /** Saves the artwork titled [title] from the Overview and remembers it for later checks. */
  private fun saveArtwork(title: String) {
    goToOverview()
    // val artwork = mockArtworks.first { it.name == title }
    val card = hasTestTag(OverviewTestTags.ARTWORK_ITEM) and hasText(title, ignoreCase = true)
    onDisplayed(OverviewTestTags.ARTWORK_LIST).performScrollToNode(card)
    composeTestRule
        .onNode(
            hasTestTagStartingWith(ArtworkTileTestTags.SAVE_BUTTON_PREFIX) and hasAnyAncestor(card)
        )
        .performScrollTo()
        .performClick()

    //   val isAlreadySaved = runCatching {
    //       runBlocking { ArtworkRepositoryProvider.mockRepository.isArtworkSaved(artwork.uid) }
    //   }
    //       .getOrDefault(false)
    //   if (!isAlreadySaved) {
    //       composeTestRule
    //           .onNode(
    //               hasTestTagStartingWith(ArtworkTileTestTags.SAVE_BUTTON_PREFIX) and
    //                       hasAnyAncestor(card)
    //           )
    //           .performScrollTo()
    //           .performClick()
    //       waitUntil("'$title' to be saved") {
    //           runCatching {
    //               runBlocking {
    // ArtworkRepositoryProvider.mockRepository.isArtworkSaved(artwork.uid) }
    //           }
    //               .getOrDefault(false)
    //       }
    //   }

    savedArtworkTitles += title
  }

  /** Verifies both saved artworks are listed in Saved Artworks */
  private fun verifySavedArtworksListed() {
    goToOverview()
    onDisplayed(OverviewTestTags.SAVED_ARTWORKS_BUTTON).performClick()
    waitForDisplayed(SavedArtworksTestTags.SCREEN)
    savedArtworkTitles.forEach { title ->
      waitUntil("saved artwork '$title' to be listed") {
        composeTestRule
            .onAllNodes(hasText(title), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .isNotEmpty()
      }
    }
  }

  /** Starts a route from the filtered artwork card and verifies the started route state. */
  private fun startWalkingRoute() {
    scrollOverviewToArtwork()
    composeTestRule
        .onAllNodes(hasTestTagStartingWith(ArtworkTileTestTags.MAP_BUTTON_PREFIX))[0]
        .performScrollTo()
        .performClick()
    waitUntil("Map to be displayed") {
      composeTestRule.onAllNodesWithTag(MapScreenTestTags.MAP).fetchSemanticsNodes().isNotEmpty()
    }
    waitUntil("Route to be displayed") {
      composeTestRule
          .onAllNodesWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    onDisplayed(MapScreenTestTags.MAP)
    onDisplayed(MapScreenTestTags.ROUTE_SUMMARY_CARD)
    onDisplayed(MapScreenTestTags.ROUTE_SUMMARY)
  }

  /** Edits the username in Profile and verifies the saved value reaches the backend. */
  private fun editUsername() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.USERNAME, scrollTo = true).performClick()
    onDisplayed(UserProfileTestTags.USERNAME_FIELD).performTextInput("MilestoneTwo")
    onDisplayed(UserProfileTestTags.USERNAME_SAVE).performClick()
    // The UI takes the new username before the Firestore write completes. Wait until the backend
    // really holds it, otherwise signing out right after could race with (or cancel) the save and
    // make the persistence check flaky.
    waitUntil("Username to be persisted in the backend") {
      runCatching {
            runBlocking {
              UserRepositoryProvider.repository.getUser(userId).userName == "MilestoneTwo"
            }
          }
          .getOrDefault(false)
    }
  }

  /**
   * Saves Monet and Klimt as favorite artists directly in the profile, since the preferences screen
   * only shows and removes artists the user saved from the search screen.
   */
  private fun seedArtistPreferences() {
    runBlocking {
      val repository = UserRepositoryProvider.repository
      val user = repository.getUser(userId)
      repository.updateUser(
          userId,
          user.copy(preference = user.preference.copy(artists = listOf(MONET_ID, KLIMT_ID))),
      )
    }
  }

  /** Opens the preferences, searches for Monet, untoggles his card and saves. */
  private fun removeArtistPreference() {
    onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    // The search bar is disabled until the saved artists have loaded, which the grid shows.
    waitForDisplayed(ArtistPreferencesTestTags.ARTISTS_GRID)
    // Sets the text directly instead of simulating keystrokes, which hangs on small screens.
    onDisplayed(ArtistPreferencesTestTags.SEARCH_BAR).performTextReplacement("Monet")

    val monetTag = ArtistPreferencesTestTags.getArtistCardTestTag(MONET_ID)
    waitUntil("Monet card to appear in the results") {
      composeTestRule.onAllNodesWithTag(monetTag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(ArtistPreferencesTestTags.ARTISTS_GRID)
        .assertExists()
        .performScrollToNode(hasTestTag(monetTag))
    onDisplayed(monetTag).performClick().assertIsOff()
    onDisplayed(ArtistPreferencesTestTags.SAVE_BUTTON).assertIsEnabled().performClick()

    waitUntil("Monet card to disappear after saving") {
      composeTestRule.onAllNodesWithTag(monetTag).fetchSemanticsNodes().isEmpty()
    }
    // The card is hidden before the write ends; wait until the backend really dropped Monet, so
    // the checks that follow are about the stored preference.
    waitUntil("Monet to be removed from the backend") {
      runCatching {
            runBlocking {
              UserRepositoryProvider.repository.getUser(userId).preference.artists ==
                  listOf(KLIMT_ID)
            }
          }
          .getOrDefault(false)
    }
  }

  /** Reopens preferences and verifies that Monet is gone while Klimt is still there. */
  private fun verifyArtistPreferenceAfterReopening() {
    onDisplayed(ArtistPreferencesTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    verifyOnlyKlimtIsShown()
  }

  /** Signs out and signs back in through the same authentication state. */
  private fun signOutAndSignBackIn() {
    onDisplayed(ArtistPreferencesTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.LOGOUT_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(C.Tag.auth_screen_container)
    onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Verifies that both profile values survived the authentication cycle. */
  private fun verifyPersistedProfileAndArtistPreference() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    // The profile screen no longer shows the username: the edit dialog prefills it instead.
    onDisplayed(UserProfileTestTags.USERNAME, scrollTo = true).performClick()
    onDisplayed(UserProfileTestTags.USERNAME_FIELD).assertTextContains("MilestoneTwo")
    onDisplayed(UserProfileTestTags.USERNAME_CANCEL).performClick()
    onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    verifyOnlyKlimtIsShown()
  }

  /** Waits for the saved artists to load and checks that Klimt is shown and Monet is not. */
  private fun verifyOnlyKlimtIsShown() {
    waitForDisplayed(ArtistPreferencesTestTags.getArtistCardTestTag(KLIMT_ID))
    composeTestRule
        .onNodeWithTag(ArtistPreferencesTestTags.getArtistCardTestTag(MONET_ID))
        .assertDoesNotExist()
  }

  /** Scrolls the Overview list until its single filtered artwork is displayed. */
  private fun scrollOverviewToArtwork() {
    onDisplayed(OverviewTestTags.ARTWORK_LIST)
        .performScrollToNode(hasTestTag(OverviewTestTags.ARTWORK_ITEM))
    onDisplayed(OverviewTestTags.ARTWORK_ITEM)
  }

  /** Returns a displayed node after checking that it exists. */
  private fun onDisplayed(
      tag: String,
      useUnmergedTree: Boolean = false,
      scrollTo: Boolean = false,
  ) =
      composeTestRule.onNodeWithTag(tag, useUnmergedTree).apply {
        assertExists()
        if (scrollTo) performScrollTo()
        assertIsDisplayed()
      }

  /** Waits for an asynchronous UI state to expose the requested tag. */
  private fun waitForDisplayed(tag: String, scrollTo: Boolean = false) {
    waitUntil("$tag to be displayed") {
      composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    onDisplayed(tag, scrollTo = scrollTo)
  }

  /** Waits for an asynchronous condition; the description makes CI timeouts self-explanatory. */
  private fun waitUntil(description: String, condition: () -> Boolean) {
    try {
      composeTestRule.waitUntil(timeoutMillis) {
        try {
          condition()
        } catch (e: IllegalStateException) {
          // "No compose hierarchies found" while the root is not attached yet (fresh emulator,
          // activity recreation).
          false
        }
      }
    } catch (e: ComposeTimeoutException) {
      throw AssertionError("Timed out waiting for: $description", e)
    }
  }

  private companion object {
    /** Identifier of Claude Monet among the mock artists. */
    const val MONET_ID = "mock-artist-004"

    /** Identifier of Gustav Klimt among the mock artists. */
    const val KLIMT_ID = "mock-artist-005"
  }

  /** Grants location permissions before the map destination is composed. */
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
}
