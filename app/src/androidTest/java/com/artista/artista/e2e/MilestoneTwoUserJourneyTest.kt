// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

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
import com.artista.artista.utils.userNamed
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
  private lateinit var authRepository: FakeAuthRepository
  private lateinit var userId: String
  private val imageBackedMockArtworks = mockArtworks.map {
    it.copy(imageUrl = "https://example.com/image.jpg")
  }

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
    // The gate opens the graph for a user who already has a name. The journey then renames it from
    // the profile card, so it starts from a different one.
    runBlocking {
      UserRepositoryProvider.repository.createUser(userNamed(MILESTONE_START_NAME, uid = userId))
    }

    val mockRepository = ArtworkRepositoryProvider.mockRepository
    mockRepository.clear()
    ArtworkRepositoryProvider.populateAPI(imageBackedMockArtworks)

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
    composeTestRule.onDisplayed(C.Tag.auth_screen_container)
    composeTestRule.onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    composeTestRule.waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Applies a real Overview filter and verifies that the list is reduced to one artwork. */
  private fun applyOverviewFilter() {
    composeTestRule.onDisplayed(OverviewTestTags.FILTER_BUTTON).performClick()
    composeTestRule.onDisplayed(ArtworkFilterTestTags.DIALOG)

    composeTestRule
        .onDisplayed("${ArtworkFilterTestTags.ARTIST}-input")
        .performTextInput("Auguste Rodin")
    composeTestRule.waitForDisplayed("${ArtworkFilterTestTags.ARTIST}-option-Auguste Rodin")
    composeTestRule
        .onDisplayed("${ArtworkFilterTestTags.ARTIST}-option-Auguste Rodin")
        .performClick()
    composeTestRule.onDisplayed(ArtworkFilterTestTags.APPLY_BUTTON).performClick()

    composeTestRule.waitForCondition("Filtered artwork to be displayed") {
      composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).fetchSemanticsNodes().size ==
          1
    }
    composeTestRule.onDisplayed(OverviewTestTags.FILTER_ACTIVE, useUnmergedTree = true)
    composeTestRule.onAllNodesWithTag(OverviewTestTags.ARTWORK_ITEM).assertCountEquals(1)
  }

  /**
   * Opens the artwork titled [title] from the Overview and verifies its map tile and image state.
   */
  private fun openArtworkAndVerifyDetails(title: String) {
    goToOverview()
    openArtworkFromOverview(title)
    composeTestRule.waitForIdle()
    composeTestRule.waitForDisplayed(ArtworkTestTags.ARTWORK_MAP_TILE, scrollTo = true)
    composeTestRule.waitForIdle()
    composeTestRule.waitForCondition("Artwork image to be displayed") {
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
      composeTestRule.onDisplayed(ArtworkTestTags.ARTWORK_IMAGE, scrollTo = true)
    } else {
      composeTestRule.onDisplayed(ArtworkTestTags.ARTWORK_IMAGE_FALLBACK, scrollTo = true)
    }
    composeTestRule.onDisplayed(ArtworkTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Goes to the Overview tab and waits for it, whatever screen the test is on. */
  private fun goToOverview() {
    composeTestRule.onDisplayed(NavigationTestTags.getTabTestTag(Tab.Overview)).performClick()
    composeTestRule.waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Searches for `firstArtworkTitle` and checks it appears in the results. */
  private fun searchForArtwork() {
    goToOverview()
    composeTestRule.waitForDisplayed(OverviewTestTags.SCREEN)
    composeTestRule.onNodeWithTag(OverviewTestTags.SEARCH_BAR).performClick()
    composeTestRule.waitForDisplayed("search_input")

    val title = firstArtworkTitle
    composeTestRule.onDisplayed("search_input").performTextReplacement(title)
    composeTestRule.onDisplayed("search_input").performImeAction()
    // Ignore the search field itself, which also contains the title.
    composeTestRule.waitForCondition("search result '$title' to be displayed") {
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
    composeTestRule.waitForCondition("search results to contain an artwork tile") {
      composeTestRule
          .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule
        .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))[0]
        .performScrollTo()
        .performClick()

    composeTestRule.waitForDisplayed(ArtworkTestTags.ARTWORK_SCREEN)

    composeTestRule.onDisplayed(ArtworkTestTags.SAVE_BUTTON).performClick()
    val artwork = mockArtworks.first { it.name == firstArtworkTitle }
    composeTestRule.waitForCondition("The Thinker to be saved from the artwork screen") {
      runCatching {
            runBlocking { ArtworkRepositoryProvider.mockRepository.isArtworkSaved(artwork.uid) }
          }
          .getOrDefault(false)
    }

    composeTestRule.onDisplayed(ArtworkTestTags.BACK_BUTTON).performClick()

    composeTestRule.waitForCondition("artworks to be displayed again after going back") {
      composeTestRule
          .onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    composeTestRule.onAllNodes(hasTestTag(SearchScreenTestTags.ARTWORK_TILE))[0].assertIsDisplayed()
    composeTestRule
        .onDisplayed(ArtworkTileTestTags.saveButton(artwork))
        .assert(
            hasContentDescription(
                instrumentation.targetContext.getString(
                    R.string.artwork_unsave,
                    firstArtworkTitle,
                )
            )
        )

    composeTestRule.onDisplayed(ArtworkTileTestTags.saveButton(artwork)).performClick()
  }

  /** Saves the artwork titled [title] from the Overview and remembers it for later checks. */
  private fun saveArtwork(title: String) {
    goToOverview()
    val card = hasTestTag(OverviewTestTags.ARTWORK_ITEM) and hasText(title, ignoreCase = true)
    composeTestRule.onDisplayed(OverviewTestTags.ARTWORK_LIST).performScrollToNode(card)
    composeTestRule
        .onNode(
            hasTestTagStartingWith(ArtworkTileTestTags.SAVE_BUTTON_PREFIX) and hasAnyAncestor(card)
        )
        .performScrollTo()
        .performClick()

    savedArtworkTitles += title
  }

  /** Verifies both saved artworks are listed in Saved Artworks */
  private fun verifySavedArtworksListed() {
    goToOverview()
    composeTestRule.onDisplayed(OverviewTestTags.SAVED_ARTWORKS_BUTTON).performClick()
    composeTestRule.waitForDisplayed(SavedArtworksTestTags.SCREEN)
    savedArtworkTitles.forEach { title ->
      composeTestRule.waitForCondition("saved artwork '$title' to be listed") {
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
    openArtworkFromOverview(firstArtworkTitle)
    composeTestRule
        .onAllNodes(hasTestTagStartingWith(ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON))[0]
        .performScrollTo()
        .performClick()
    composeTestRule.waitForCondition("Map to be displayed") {
      composeTestRule.onAllNodesWithTag(MapScreenTestTags.MAP).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.waitForCondition("Map Artwork Card to be displayed") {
      composeTestRule
          .onAllNodesWithTag(MapScreenTestTags.ARTWORK_CARD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onNodeWithTag(MapScreenTestTags.ARTWORK_CARD_SEND).performClick()
    composeTestRule.waitForCondition("Route to be displayed") {
      composeTestRule
          .onAllNodesWithTag(MapScreenTestTags.ROUTE_SUMMARY_CARD)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    composeTestRule.onDisplayed(MapScreenTestTags.MAP)
    composeTestRule.onDisplayed(MapScreenTestTags.ROUTE_SUMMARY_CARD)
    composeTestRule.onDisplayed(MapScreenTestTags.ROUTE_SUMMARY)
  }

  private fun openArtworkFromOverview(title: String) {
    goToOverview()
    val card = hasTestTag(OverviewTestTags.ARTWORK_ITEM) and hasText(title, ignoreCase = true)
    composeTestRule.onDisplayed(OverviewTestTags.ARTWORK_LIST).performScrollToNode(card)
    composeTestRule.onNode(card).performClick()
    composeTestRule.waitForDisplayed(ArtworkTestTags.ARTWORK_SCREEN)
  }

  /** Edits the username in Profile and verifies the saved value reaches the backend. */
  private fun editUsername() {
    composeTestRule.onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    composeTestRule.waitForDisplayed(UserProfileTestTags.SCREEN)
    composeTestRule.onDisplayed(UserProfileTestTags.USERNAME, scrollTo = true).performClick()
    // The field is prefilled with the seeded name, so the new one replaces it instead of appending.
    composeTestRule
        .onDisplayed(UserProfileTestTags.USERNAME_FIELD)
        .performTextReplacement("MilestoneTwo")
    composeTestRule.onDisplayed(UserProfileTestTags.USERNAME_SAVE).performClick()
    // The UI takes the new username before the Firestore write completes. Wait until the backend
    // really holds it, otherwise signing out right after could race with (or cancel) the save and
    // make the persistence check flaky.
    composeTestRule.waitForCondition("Username to be persisted in the backend") {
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
    composeTestRule
        .onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true)
        .performClick()
    composeTestRule.waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    // The search bar is disabled until the saved artists have loaded, which the grid shows.
    composeTestRule.waitForDisplayed(ArtistPreferencesTestTags.ARTISTS_GRID)
    // Sets the text directly instead of simulating keystrokes, which hangs on small screens.
    composeTestRule
        .onDisplayed(ArtistPreferencesTestTags.SEARCH_BAR)
        .performTextReplacement("Monet")

    val monetTag = ArtistPreferencesTestTags.getArtistCardTestTag(MONET_ID)
    composeTestRule.waitForCondition("Monet card to appear in the results") {
      composeTestRule.onAllNodesWithTag(monetTag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(ArtistPreferencesTestTags.ARTISTS_GRID)
        .assertExists()
        .performScrollToNode(hasTestTag(monetTag))
    composeTestRule.onDisplayed(monetTag).performClick().assertIsOff()
    composeTestRule
        .onDisplayed(ArtistPreferencesTestTags.SAVE_BUTTON)
        .assertIsEnabled()
        .performClick()

    composeTestRule.waitForCondition("Monet card to disappear after saving") {
      composeTestRule.onAllNodesWithTag(monetTag).fetchSemanticsNodes().isEmpty()
    }
    // The card is hidden before the write ends; wait until the backend really dropped Monet, so
    // the checks that follow are about the stored preference.
    composeTestRule.waitForCondition("Monet to be removed from the backend") {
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
    composeTestRule.onDisplayed(ArtistPreferencesTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForDisplayed(UserProfileTestTags.SCREEN)
    composeTestRule
        .onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true)
        .performClick()
    composeTestRule.waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    verifyOnlyKlimtIsShown()
  }

  /** Signs out and signs back in through the same authentication state. */
  private fun signOutAndSignBackIn() {
    composeTestRule.onDisplayed(ArtistPreferencesTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForDisplayed(UserProfileTestTags.SCREEN)
    composeTestRule.onDisplayed(UserProfileTestTags.LOGOUT_BUTTON, scrollTo = true).performClick()
    composeTestRule.waitForDisplayed(C.Tag.auth_screen_container)
    composeTestRule.onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    composeTestRule.waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Verifies that both profile values survived the authentication cycle. */
  private fun verifyPersistedProfileAndArtistPreference() {
    composeTestRule.onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    composeTestRule.waitForDisplayed(UserProfileTestTags.SCREEN)
    // The profile screen no longer shows the username: the edit dialog prefills it instead.
    composeTestRule.onDisplayed(UserProfileTestTags.USERNAME, scrollTo = true).performClick()
    composeTestRule
        .onDisplayed(UserProfileTestTags.USERNAME_FIELD)
        .assertTextContains("MilestoneTwo")
    composeTestRule.onDisplayed(UserProfileTestTags.USERNAME_CANCEL).performClick()
    composeTestRule
        .onDisplayed(UserProfileTestTags.PREFERENCES_BUTTON, scrollTo = true)
        .performClick()
    composeTestRule.waitForDisplayed(ArtistPreferencesTestTags.SCREEN)
    verifyOnlyKlimtIsShown()
  }

  /** Waits for the saved artists to load and checks that Klimt is shown and Monet is not. */
  private fun verifyOnlyKlimtIsShown() {
    composeTestRule.waitForDisplayed(ArtistPreferencesTestTags.getArtistCardTestTag(KLIMT_ID))
    composeTestRule
        .onNodeWithTag(ArtistPreferencesTestTags.getArtistCardTestTag(MONET_ID))
        .assertDoesNotExist()
  }

  /** Scrolls the Overview list until its single filtered artwork is displayed. */
  private fun scrollOverviewToArtwork() {
    composeTestRule
        .onDisplayed(OverviewTestTags.ARTWORK_LIST)
        .performScrollToNode(hasTestTag(OverviewTestTags.ARTWORK_ITEM))
    composeTestRule.onDisplayed(OverviewTestTags.ARTWORK_ITEM)
  }

  private companion object {
    /** Identifier of Claude Monet among the mock artists. */
    const val MONET_ID = "mock-artist-004"

    /** Identifier of Gustav Klimt among the mock artists. */
    const val KLIMT_ID = "mock-artist-005"

    /** Name the profile starts with, before the journey renames it to "MilestoneTwo". */
    const val MILESTONE_START_NAME = "MilestoneTwoBefore"
  }
}
