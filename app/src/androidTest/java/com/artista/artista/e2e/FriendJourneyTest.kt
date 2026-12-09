// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.e2e

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.ArtistaApp
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.friends.FriendRepositoryLocal
import com.artista.artista.model.friends.FriendRepositoryProvider
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepositoryProvider
import com.artista.artista.resources.C
import com.artista.artista.ui.authentication.AuthViewModel
import com.artista.artista.ui.authentication.FakeGoogleCredentialProvider
import com.artista.artista.ui.friend.FriendScreenTestTags
import com.artista.artista.ui.friends.FriendCardTestTags
import com.artista.artista.ui.friends.FriendListTestTags
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.overview.OverviewTestTags
import com.artista.artista.ui.profile.UserProfileTestTags
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the friends feature end to end: the signed-in user adds a friend by their code, opens
 * the friend's profile, removes them, and finds them still absent after reopening the friend list.
 *
 * @author Timz3rr
 */
@RunWith(AndroidJUnit4::class)
class FriendJourneyTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val timeoutMillis = 15_000L
  private lateinit var authRepository: FakeAuthRepository
  private lateinit var friendRepository: FriendRepositoryLocal
  private lateinit var userId: String
  private lateinit var friendId: String
  private val imageBackedMockArtworks = mockArtworks.map {
    it.copy(imageUrl = "https://example.com/image.jpg")
  }

  /** The friend's card in the result of the submitted code. */
  private val friendResultCard: SemanticsMatcher
    get() =
        hasTestTag(FriendCardTestTags.CARD) and
            hasText(FRIEND_NAME) and
            hasAnyAncestor(hasTestTag(FriendListTestTags.CODE_RESULT_CARD))

  /** The friend's card in the friend list, as opposed to the one in a code result. */
  private val friendListCard: SemanticsMatcher
    get() =
        hasTestTag(FriendCardTestTags.CARD) and
            hasText(FRIEND_NAME) and
            hasAnyAncestor(hasTestTag(FriendListTestTags.FRIENDS_LIST))

  @Before
  fun setUp() {
    userId = "friend-journey-${System.nanoTime()}"
    friendId = "friend-e2e-${System.nanoTime()}"
    authRepository = FakeAuthRepository().apply { user = FakeAuthUser(userId) }
    AuthRepositoryProvider.repository = authRepository
    UserRepositoryProvider.resetFakeRepository()
    runBlocking {
      UserRepositoryProvider.repository.createUser(
          User(
              uid = friendId,
              userName = FRIEND_NAME,
              preference = UserPreference(artists = listOf(MONET_ID, KLIMT_ID)),
          )
      )
    }
    // The friend list reads its repository from the provider, and the Firestore one would not know
    // the fake signed-in user, so an in-memory one reading the same user is installed instead.
    friendRepository = FriendRepositoryLocal { userId }
    FriendRepositoryProvider.repository = friendRepository

    val mockRepository = ArtworkRepositoryProvider.mockRepository
    mockRepository.clear()
    ArtworkRepositoryProvider.populateAPI(imageBackedMockArtworks)

    // Built outside the composition, where a recomposition would build it again; lint forbids it.
    val authViewModel = AuthViewModel(authRepository, UserRepositoryProvider.repository)

    grantLocationPermissions()
    composeTestRule.setContent {
      ArtistaApp(
          authViewModel = authViewModel,
          credentialProvider = FakeGoogleCredentialProvider(),
          wikiDataRepository = mockRepository,
          savedArtworksRepository = mockRepository,
          locationProvider = FakeLocationProvider(),
      )
    }
  }

  @After
  fun tearDown() {
    AuthRepositoryProvider.resetToApplicationRepository()
    UserRepositoryProvider.resetToApplicationRepository()
    FriendRepositoryProvider.resetToApplicationRepository()
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  /** Checks that a friend can be added by code, opened, removed, and stays removed. */
  @Test
  fun friendJourney_addsOpensAndRemovesAFriend() {
    signIn()
    openFriends()
    addFriendByCode()
    seeFriendInList()
    openFriendProfile()
    backToFriendList()
    removeFriend()
    leaveAndReopenFriends()
  }

  /** Signs in through the fake Google credential seam and waits for the Overview. */
  private fun signIn() {
    onDisplayed(C.Tag.auth_screen_container)
    onDisplayed(C.Tag.auth_google_sign_in_button).performClick()
    waitForDisplayed(OverviewTestTags.SCREEN)
  }

  /** Opens Profile, then Friends, and checks the empty state of a user without friends. */
  private fun openFriends() {
    onDisplayed(NavigationTestTags.getTabTestTag(Tab.Profile)).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    onDisplayed(UserProfileTestTags.FRIENDS_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(FriendListTestTags.SCREEN)
    // The friends load asynchronously, so the empty state only shows once they are read.
    waitForDisplayed(FriendListTestTags.EMPTY_MESSAGE)
  }

  /** Submits the friend's code, checks the result shows their name, and adds them. */
  private fun addFriendByCode() {
    // Sets the text directly instead of simulating keystrokes, which hangs on small screens.
    onDisplayed(FriendListTestTags.SEARCH_FIELD).performTextReplacement(friendId)
    onDisplayed(FriendListTestTags.SEARCH_FIELD).performImeAction()
    waitForDisplayed(FriendListTestTags.CODE_RESULT_CARD)
    waitUntil("the code result to show $FRIEND_NAME") {
      composeTestRule.onAllNodes(friendResultCard).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNode(friendResultCard).assertIsDisplayed()

    composeTestRule
        .onNode(
            hasTestTag(FriendCardTestTags.ACTION) and
                hasAnyAncestor(hasTestTag(FriendListTestTags.CODE_RESULT_CARD))
        )
        .performClick()
    waitUntil("$FRIEND_NAME to be stored as a friend") {
      runBlocking { friendRepository.isFriend(friendId) }
    }
  }

  /** Clears the code so the friend list comes back, and checks the friend is listed. */
  private fun seeFriendInList() {
    // The list only shows while there is no code result, and emptying the field forgets it.
    onDisplayed(FriendListTestTags.SEARCH_CLEAR_BUTTON).performClick()
    waitForDisplayed(FriendListTestTags.FRIENDS_LIST)
    // The result and the list crossfade, so both exist for a moment; waiting for the result to go
    // keeps the next taps from reaching a card about to disappear.
    waitUntil("the code result to disappear") {
      composeTestRule
          .onAllNodesWithTag(FriendListTestTags.CODE_RESULT_CARD)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    waitUntil("$FRIEND_NAME to be listed") {
      composeTestRule.onAllNodes(friendListCard).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNode(friendListCard).assertIsDisplayed()
  }

  /** Opens the friend's profile and checks it shows their name and their artists. */
  private fun openFriendProfile() {
    composeTestRule.onNode(friendListCard).performClick()
    waitForDisplayed(FriendScreenTestTags.SCREEN)
    // The name is read asynchronously, so the title starts with a placeholder.
    waitUntil("the friend screen title to show $FRIEND_NAME") {
      composeTestRule
          .onAllNodes(
              hasTestTag(FriendScreenTestTags.TITLE) and hasText(FRIEND_NAME, substring = true)
          )
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
    onDisplayed(FriendScreenTestTags.TITLE).assertTextContains(FRIEND_NAME, substring = true)
    assertArtistShown(MONET_ID, MONET_NAME)
    assertArtistShown(KLIMT_ID, KLIMT_NAME)
  }

  /** Waits for the tile of the artist [artistId] and checks it is titled [artistName]. */
  private fun assertArtistShown(artistId: String, artistName: String) {
    val tileTag = FriendScreenTestTags.artistTile(artistId)
    waitUntil("the tile of $artistName to be shown") {
      composeTestRule.onAllNodesWithTag(tileTag).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
        .onNodeWithTag(FriendScreenTestTags.tileTitle(tileTag), useUnmergedTree = true)
        .assertTextContains(artistName)
  }

  /** Goes back from the friend's profile to the friend list. */
  private fun backToFriendList() {
    onDisplayed(FriendScreenTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(FriendListTestTags.SCREEN)
    waitForDisplayed(FriendListTestTags.FRIENDS_LIST)
  }

  /** Removes the friend through edit mode and its confirmation, and checks the empty state. */
  private fun removeFriend() {
    // The edit button fades in with the list, so it is waited for rather than expected at once.
    waitForDisplayed(FriendListTestTags.EDIT_BUTTON)
    onDisplayed(FriendListTestTags.EDIT_BUTTON).performClick()
    val removeAction =
        hasTestTag(FriendCardTestTags.ACTION) and
            hasAnyAncestor(hasTestTag(FriendListTestTags.FRIENDS_LIST))
    waitUntil("the remove button to be shown") {
      composeTestRule.onAllNodes(removeAction).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNode(removeAction).performClick()
    waitForDisplayed(FriendListTestTags.REMOVE_DIALOG)
    onDisplayed(FriendListTestTags.REMOVE_CONFIRM).performClick()

    waitForDisplayed(FriendListTestTags.EMPTY_MESSAGE)
    waitUntil("$FRIEND_NAME to be removed from the stored friends") {
      !runBlocking { friendRepository.isFriend(friendId) }
    }
  }

  /** Leaves Friends for Profile, opens it again, and checks the friend is still absent. */
  private fun leaveAndReopenFriends() {
    onDisplayed(FriendListTestTags.BACK_BUTTON).performClick()
    waitForDisplayed(UserProfileTestTags.SCREEN)
    // Reopening builds a new FriendListViewModel that reads the repository again, so this checks
    // that the removal was stored, not only hidden by the screen that made it.
    onDisplayed(UserProfileTestTags.FRIENDS_BUTTON, scrollTo = true).performClick()
    waitForDisplayed(FriendListTestTags.SCREEN)
    waitForDisplayed(FriendListTestTags.EMPTY_MESSAGE)
    composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).assertDoesNotExist()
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
          // "No compose hierarchies found" while the root is not attached yet (fresh emulator).
          false
        }
      }
    } catch (e: ComposeTimeoutException) {
      throw AssertionError("Timed out waiting for: $description", e)
    }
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

  private companion object {
    /** Name of the seeded friend, distinctive enough not to match any other text on screen. */
    const val FRIEND_NAME = "Berthe Morisot"

    /** Identifier of Claude Monet among the mock artists. */
    const val MONET_ID = "mock-artist-004"

    /** Name of Claude Monet among the mock artists. */
    const val MONET_NAME = "Claude Monet"

    /** Identifier of Gustav Klimt among the mock artists. */
    const val KLIMT_ID = "mock-artist-005"

    /** Name of Gustav Klimt among the mock artists. */
    const val KLIMT_NAME = "Gustav Klimt"
  }
}
