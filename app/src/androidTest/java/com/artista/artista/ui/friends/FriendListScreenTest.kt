// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.R
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.friends.FriendRepositoryLocal
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepositoryLocal
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for [FriendListScreen].
 *
 * @author hixeum
 */
@RunWith(AndroidJUnit4::class)
class FriendListScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /** Verifies that the screen shows its top bar, message and bottom navigation. */
  @Test
  fun friendListScreen_displaysAllElements() {
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.SCREEN).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NavigationTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(FriendListTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.friends_title))
    composeTestRule
        .onNodeWithTag(FriendListTestTags.EMPTY_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.friends_empty_message))
  }

  /** Verifies that tapping the back arrow invokes the back callback. */
  @Test
  fun backButton_click_invokesOnBackClick() {
    var backClicked = false
    setContent(onBackClick = { backClicked = true })

    composeTestRule.onNodeWithTag(FriendListTestTags.BACK_BUTTON).performClick()

    composeTestRule.runOnIdle { assertTrue(backClicked) }
  }

  /** Verifies that the Profile tab is the one selected, since friends belong to the profile. */
  @Test
  fun friendListScreen_selectsProfileTab() {
    setContent()

    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile)).assertIsSelected()
    composeTestRule
        .onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Overview))
        .assertIsNotSelected()
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Map)).assertIsNotSelected()
  }

  /** Verifies that selecting a tab forwards it to the tab callback. */
  @Test
  fun bottomNavigation_click_invokesOnTabSelected() {
    var selectedTab: Tab? = null
    setContent(onTabSelected = { selectedTab = it })

    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Map)).performClick()

    composeTestRule.runOnIdle { assertEquals(Tab.Map, selectedTab) }
  }

  /**
   * Verifies that the back arrow leaves in one tap while the search is focused, after dropping the
   * focus so that the keyboard closes on this screen.
   */
  @Test
  fun backButton_withSearchFocused_dropsFocusAndLeavesOnce() {
    var backClicks = 0
    setContent(onBackClick = { backClicks++ })
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performClick().assertIsFocused()

    // Tapped twice, as an impatient user would while the keyboard closes.
    composeTestRule.onNodeWithTag(FriendListTestTags.BACK_BUTTON).performClick().performClick()

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).assertIsNotFocused()
    composeTestRule.waitUntil(timeoutMillis = 2_000) { backClicks > 0 }
    composeTestRule.runOnIdle { assertEquals(1, backClicks) }
  }

  /** Verifies that the cross is hidden while there is no code to clear. */
  @Test
  fun clearButton_withoutCode_isHidden() {
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_CLEAR_BUTTON).assertDoesNotExist()
  }

  /** Verifies that the cross clears the code and brings the placeholder back. */
  @Test
  fun clearButton_withCode_clearsCode() {
    setContent()
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performTextInput("abc123")

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_CLEAR_BUTTON).performClick()

    composeTestRule.onNodeWithText("abc123").assertDoesNotExist()
    composeTestRule
        .onNodeWithText(string(R.string.friends_search_placeholder), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_CLEAR_BUTTON).assertDoesNotExist()
  }

  /** Verifies that the keyboard's search key submits the code and hides the keyboard. */
  @Test
  fun searchKey_submitsCodeAndDropsFocus() {
    var submitted: String? = null
    setContent(onSubmitCode = { submitted = it })

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performTextInput("abc123")
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performImeAction()

    composeTestRule.runOnIdle { assertEquals("abc123", submitted) }
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).assertIsNotFocused()
  }

  /** Verifies that a code nobody has shows the not found message. */
  @Test
  fun unknownCode_showsNotFoundMessage() {
    uiState = NO_FRIENDS.copy(codeResult = FriendCodeResult.NotFound)
    setContent()

    composeTestRule
        .onNodeWithTag(FriendListTestTags.CODE_NOT_FOUND)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.friends_code_not_found))
  }

  /** Verifies that a user found shows their card with an add button that reports taps. */
  @Test
  fun foundUserAddable_showsCardWithAddButton() {
    var addClicks = 0
    uiState = NO_FRIENDS.copy(codeResult = FriendCodeResult.Found(FOUND_USER, canAdd = true))
    setContent(onAddClick = { addClicks++ })

    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).assertIsDisplayed()
    composeTestRule.onNodeWithText(FOUND_USER.userName!!).assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_add, FOUND_USER.userName!!))
        .performClick()

    composeTestRule.runOnIdle { assertEquals(1, addClicks) }
  }

  /**
   * Verifies that the card of a user just added pulses: it is smaller for a moment once the add
   * button goes away, then back to its size.
   */
  @Test
  fun addingTheFoundUser_makesTheirCardPulse() {
    uiState = NO_FRIENDS.copy(codeResult = FriendCodeResult.Found(FOUND_USER, canAdd = true))
    setContent()
    val restWidth =
        composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).getBoundsInRoot().width
    composeTestRule.mainClock.autoAdvance = false

    uiState = uiState.copy(codeResult = FriendCodeResult.Found(FOUND_USER, canAdd = false))
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(ADDED_PULSE_SHRINK_MS.toLong())
    val pulseWidth =
        composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).getBoundsInRoot().width
    assertTrue(pulseWidth < restWidth)

    composeTestRule.mainClock.advanceTimeBy(2_000)
    val settledWidth =
        composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).getBoundsInRoot().width
    assertEquals(restWidth.value, settledWidth.value, 0.5f)
  }

  /** Verifies that a card shown without the add button from the start does not pulse. */
  @Test
  fun foundUserNotAddable_doesNotPulse() {
    uiState = NO_FRIENDS.copy(codeResult = FriendCodeResult.Found(FOUND_USER, canAdd = false))
    setContent()
    val restWidth =
        composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).getBoundsInRoot().width
    composeTestRule.mainClock.autoAdvance = false

    composeTestRule.mainClock.advanceTimeBy(ADDED_PULSE_SHRINK_MS.toLong())
    val laterWidth =
        composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).getBoundsInRoot().width

    assertEquals(restWidth.value, laterWidth.value, 0.5f)
  }

  /** Verifies that a user who cannot be added, e.g. already a friend, has no add button. */
  @Test
  fun foundUserNotAddable_showsCardWithoutButton() {
    uiState = NO_FRIENDS.copy(codeResult = FriendCodeResult.Found(FOUND_USER, canAdd = false))
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertDoesNotExist()
  }

  /** Verifies that a loading indicator is shown while the friends load. */
  @Test
  fun friendsLoading_showsLoadingIndicator() {
    uiState = FriendListUiState(friendsList = FriendsList.Loading)
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.EMPTY_MESSAGE).assertDoesNotExist()
  }

  /** Verifies that the friends are shown as cards, in the order given, instead of the message. */
  @Test
  fun friendsLoaded_showsTheFriendsInOrder() {
    uiState = FriendListUiState(friendsList = FriendsList.Loaded(listOf(FOUND_USER, OTHER_USER)))
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LIST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.EMPTY_MESSAGE).assertDoesNotExist()
    val first = composeTestRule.onNodeWithText(FOUND_USER.userName!!).getUnclippedBoundsInRoot()
    val second = composeTestRule.onNodeWithText(OTHER_USER.userName!!).getUnclippedBoundsInRoot()
    assertTrue(first.top < second.top)
  }

  /** Verifies that friends in the list have no add or remove button. */
  @Test
  fun friendsLoaded_cardsHaveNoButton() {
    uiState = FriendListUiState(friendsList = FriendsList.Loaded(listOf(FOUND_USER)))
    setContent()

    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertDoesNotExist()
  }

  /**
   * Verifies that the result of a code fades the list out rather than removing it at once: it is
   * still there during the fade, and gone once the fade is over.
   */
  @Test
  fun codeResult_fadesTheListOut() {
    uiState = FriendListUiState(friendsList = FriendsList.Loaded(listOf(FOUND_USER)))
    setContent()
    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LIST).assertExists()
    composeTestRule.mainClock.autoAdvance = false

    uiState = uiState.copy(codeResult = FriendCodeResult.NotFound)
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(50)
    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LIST).assertExists()

    composeTestRule.mainClock.advanceTimeBy(1_000)
    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LIST).assertDoesNotExist()
  }

  /** Verifies that a failed load shows an error with a button retrying it. */
  @Test
  fun friendsError_showsErrorWithRetry() {
    var retries = 0
    uiState = FriendListUiState(friendsList = FriendsList.Error)
    setContent(onRetryFriends = { retries++ })

    composeTestRule.onNodeWithText(string(R.string.friends_load_error)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_RETRY).performClick()

    composeTestRule.runOnIdle { assertEquals(1, retries) }
  }

  /** Verifies that the friends of the signed-in user are loaded and shown with the ViewModel. */
  @Test
  fun friendsList_withViewModel_showsTheFriends() {
    val userRepository = UserRepositoryLocal()
    val friendRepository = FriendRepositoryLocal(currentUserId = { OWN_ID })
    runBlocking {
      userRepository.createUser(FOUND_USER)
      friendRepository.addFriend(FOUND_USER.uid)
    }
    val viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            friendRepository,
        )

    composeTestRule.setContent {
      ArtistaTheme { FriendListScreen(onBackClick = {}, friendListViewModel = viewModel) }
    }

    composeTestRule.onNodeWithText(FOUND_USER.userName!!).assertIsDisplayed()
  }

  /** Verifies that the pen is offered with friends, and starts edit mode. */
  @Test
  fun editButton_withFriends_startsEditing() {
    var starts = 0
    uiState = NO_FRIENDS.copy(friendsList = FriendsList.Loaded(listOf(FOUND_USER)))
    setContent(onStartEditing = { starts++ })

    composeTestRule
        .onNodeWithTag(FriendListTestTags.EDIT_BUTTON)
        .assertContentDescriptionEquals(string(R.string.friends_edit))
        .performClick()

    composeTestRule.runOnIdle { assertEquals(1, starts) }
  }

  /** Verifies that there is no pen without friends, as there is nothing to edit. */
  @Test
  fun editButton_withoutFriends_isHidden() {
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).assertDoesNotExist()
  }

  /** Verifies that edit mode shows the check, which ends it, instead of the pen. */
  @Test
  fun editMode_showsDoneButtonThatStopsEditing() {
    var stops = 0
    uiState =
        NO_FRIENDS.copy(friendsList = FriendsList.Loaded(listOf(FOUND_USER)), isEditing = true)
    setContent(onStopEditing = { stops++ })
    val stopsBefore = composeTestRule.runOnIdle { stops }

    composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(FriendListTestTags.EDIT_DONE_BUTTON)
        .assertContentDescriptionEquals(string(R.string.friends_edit_done))
        .performClick()

    composeTestRule.runOnIdle { assertEquals(stopsBefore + 1, stops) }
  }

  /**
   * Verifies that the system back ends edit mode first, and once it is over, is no longer taken by
   * the screen, so that it leaves it as usual through the navigation.
   */
  @Test
  fun back_inEditMode_stopsEditingBeforeLeaving() {
    var stops = 0
    var backClicks = 0
    uiState =
        NO_FRIENDS.copy(friendsList = FriendsList.Loaded(listOf(FOUND_USER)), isEditing = true)
    setContent(
        onBackClick = { backClicks++ },
        onStopEditing = {
          stops++
          uiState = uiState.copy(isEditing = false)
        },
    )
    val dispatcher = composeTestRule.activity.onBackPressedDispatcher
    composeTestRule.runOnIdle { assertTrue(dispatcher.hasEnabledCallbacks()) }

    pressSystemBack()

    composeTestRule.runOnIdle {
      assertEquals(1, stops)
      assertEquals(0, backClicks)
      assertFalse(dispatcher.hasEnabledCallbacks())
    }
    composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).assertIsDisplayed()
  }

  /** Verifies that in edit mode every card has a remove button reporting its friend. */
  @Test
  fun editMode_removeButton_requestsTheRemovalOfItsFriend() {
    var requested: User? = null
    uiState =
        NO_FRIENDS.copy(
            friendsList = FriendsList.Loaded(listOf(FOUND_USER, OTHER_USER)),
            isEditing = true,
        )
    setContent(onRequestRemoval = { requested = it })

    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_remove, OTHER_USER.userName!!))
        .performClick()

    composeTestRule.runOnIdle { assertEquals(OTHER_USER, requested) }
    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_remove, FOUND_USER.userName!!))
        .assertIsDisplayed()
  }

  /**
   * Verifies that leaving edit mode makes the remove buttons go away smoothly: still there halfway
   * through, gone once the animation is over.
   */
  @Test
  fun leavingEditMode_removeButtonsFadeAway() {
    uiState =
        NO_FRIENDS.copy(friendsList = FriendsList.Loaded(listOf(FOUND_USER)), isEditing = true)
    setContent()
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertExists()
    composeTestRule.mainClock.autoAdvance = false

    uiState = uiState.copy(isEditing = false)
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(50)
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertExists()

    composeTestRule.mainClock.advanceTimeBy(1_000)
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertDoesNotExist()
  }

  /**
   * Verifies that the cards below a removed friend slide up into the gap rather than jumping:
   * during the animation, the next card is on its way, between its old and its new place.
   *
   * The removed card itself cannot be checked while it fades out: the list keeps drawing it, but
   * takes it out of the semantics tree at once, so that screen readers stop announcing a friend who
   * is gone, and tests find nodes through that same tree.
   */
  @Test
  fun removingAFriend_slidesTheCardsBelowUp() {
    uiState = NO_FRIENDS.copy(friendsList = FriendsList.Loaded(listOf(FOUND_USER, OTHER_USER)))
    setContent()
    val topBefore = otherCardTop()
    composeTestRule.mainClock.autoAdvance = false

    uiState = uiState.copy(friendsList = FriendsList.Loaded(listOf(OTHER_USER)))
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(50)
    val topMoving = otherCardTop()

    composeTestRule.mainClock.advanceTimeBy(2_000)
    val topAfter = otherCardTop()
    composeTestRule.onNodeWithText(FOUND_USER.userName!!).assertDoesNotExist()
    // Moved up in the end, and only part of the way during the animation.
    assertTrue(topAfter < topBefore)
    assertTrue(topMoving < topBefore)
    assertTrue(topMoving > topAfter)
  }

  /** Returns the top of the card of [OTHER_USER] in the list, found by their name. */
  private fun otherCardTop(): Dp =
      composeTestRule.onNodeWithText(OTHER_USER.userName!!).getUnclippedBoundsInRoot().top

  /** Verifies that a removal waiting for confirmation shows the dialog naming the friend. */
  @Test
  fun pendingRemoval_showsConfirmationDialog() {
    var confirms = 0
    var cancels = 0
    uiState =
        NO_FRIENDS.copy(
            friendsList = FriendsList.Loaded(listOf(FOUND_USER)),
            isEditing = true,
            pendingRemoval = FOUND_USER,
        )
    setContent(onConfirmRemoval = { confirms++ }, onCancelRemoval = { cancels++ })

    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.friends_remove_title, FOUND_USER.userName!!))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_CANCEL).performClick()
    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_CONFIRM).performClick()

    composeTestRule.runOnIdle {
      assertEquals(1, cancels)
      assertEquals(1, confirms)
    }
  }

  /** Verifies that both buttons are disabled while the removal runs, so it is confirmed once. */
  @Test
  fun pendingRemoval_whileRemoving_disablesTheButtons() {
    uiState =
        NO_FRIENDS.copy(
            friendsList = FriendsList.Loaded(listOf(FOUND_USER)),
            isEditing = true,
            pendingRemoval = FOUND_USER,
            isRemoving = true,
        )
    setContent()

    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_CONFIRM).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_CANCEL).assertIsNotEnabled()
  }

  /**
   * Verifies the whole removal with the ViewModel: edit, tap the remove button, confirm, and the
   * friend is gone from the list and from the repository.
   */
  @Test
  fun removingAFriend_withViewModel_removesThem() {
    val userRepository = UserRepositoryLocal()
    val friendRepository = FriendRepositoryLocal(currentUserId = { OWN_ID })
    runBlocking {
      userRepository.createUser(FOUND_USER)
      userRepository.createUser(OTHER_USER)
      friendRepository.addFriend(FOUND_USER.uid)
      friendRepository.addFriend(OTHER_USER.uid)
    }
    val viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            friendRepository,
        )
    composeTestRule.setContent {
      ArtistaTheme { FriendListScreen(onBackClick = {}, friendListViewModel = viewModel) }
    }

    composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).performClick()
    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_remove, FOUND_USER.userName!!))
        .performClick()
    composeTestRule.onNodeWithTag(FriendListTestTags.REMOVE_CONFIRM).performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithText(FOUND_USER.userName!!).fetchSemanticsNodes().isEmpty()
    }
    composeTestRule.onNodeWithText(OTHER_USER.userName!!).assertIsDisplayed()
    assertFalse(runBlocking { friendRepository.isFriend(FOUND_USER.uid) })
  }

  /**
   * Verifies that a failed lookup, e.g. offline, reaches the screen: it shows the error, then
   * clears it so it is not shown again, and the friends, here the message for none, are back.
   */
  @Test
  fun failedLookup_withViewModel_showsErrorOnce() {
    val userRepository = FakeUserRepository().apply { readFailure = AppException.Network() }
    val viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            FriendRepositoryLocal(currentUserId = { OWN_ID }),
        )
    composeTestRule.setContent {
      ArtistaTheme { FriendListScreen(onBackClick = {}, friendListViewModel = viewModel) }
    }

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performTextInput(FOUND_USER.uid)
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performImeAction()

    // The lookup failed once it has read the profile and the loading state is gone.
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      userRepository.readCount == 1 && viewModel.uiState.value.codeResult == FriendCodeResult.None
    }
    // The message was set by the failure, so it being gone means the screen showed and cleared it.
    composeTestRule.runOnIdle { assertNull(viewModel.uiState.value.errorMessageResId) }
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_NOT_FOUND).assertDoesNotExist()
    composeTestRule.onNodeWithTag(FriendListTestTags.EMPTY_MESSAGE).assertIsDisplayed()
  }

  /**
   * Verifies the whole flow with the ViewModel: a submitted code shows the user it belongs to, and
   * adding them removes the add button.
   */
  @Test
  fun submittingCodeThenAdding_withViewModel_addsTheUser() {
    val userRepository = UserRepositoryLocal()
    val friendRepository = FriendRepositoryLocal(currentUserId = { OWN_ID })
    runBlocking { userRepository.createUser(FOUND_USER) }
    val viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            friendRepository,
        )
    composeTestRule.setContent {
      ArtistaTheme { FriendListScreen(onBackClick = {}, friendListViewModel = viewModel) }
    }

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performTextInput(FOUND_USER.uid)
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD).performImeAction()
    val addDescription = string(R.string.friend_card_add, FOUND_USER.userName!!)
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule.onAllNodesWithContentDescription(addDescription).fetchSemanticsNodes().size ==
          1
    }
    composeTestRule.onNodeWithContentDescription(addDescription).performClick()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      composeTestRule
          .onAllNodesWithContentDescription(addDescription)
          .fetchSemanticsNodes()
          .isEmpty()
    }
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_RESULT_CARD).assertIsDisplayed()
    assertTrue(runBlocking { friendRepository.isFriend(FOUND_USER.uid) })
  }

  /** State the screen shows; set before [setContent], or changed during a test. */
  // A user without friends by default, so the message inviting to connect is shown.
  private var uiState by mutableStateOf(NO_FRIENDS)

  private fun setContent(
      onBackClick: () -> Unit = {},
      onTabSelected: (Tab) -> Unit = {},
      onSubmitCode: (String) -> Unit = {},
      onAddClick: () -> Unit = {},
      onRetryFriends: () -> Unit = {},
      onStartEditing: () -> Unit = {},
      onStopEditing: () -> Unit = {},
      onRequestRemoval: (User) -> Unit = {},
      onCancelRemoval: () -> Unit = {},
      onConfirmRemoval: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      ArtistaTheme {
        FriendListScreenContent(
            uiState = uiState,
            onBackClick = onBackClick,
            onSubmitCode = onSubmitCode,
            onAddClick = onAddClick,
            onRetryFriends = onRetryFriends,
            onStartEditing = onStartEditing,
            onStopEditing = onStopEditing,
            onRequestRemoval = onRequestRemoval,
            onCancelRemoval = onCancelRemoval,
            onConfirmRemoval = onConfirmRemoval,
            onTabSelected = onTabSelected,
        )
      }
    }
  }

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
  }

  private fun string(resId: Int, vararg args: Any): String =
      composeTestRule.activity.getString(resId, *args)

  private companion object {
    /**
     * State of a user without friends, which every test changes from with copy(). A new
     * FriendListUiState starts with the friends loading, which shows a spinner instead of the
     * message the tests check for.
     */
    val NO_FRIENDS = FriendListUiState(friendsList = FriendsList.Loaded(emptyList()))

    const val OWN_ID = "own-user"
    val FOUND_USER =
        User(uid = "found-user", userName = "Claude Monet", preference = UserPreference())
    val OTHER_USER =
        User(uid = "other-user", userName = "Berthe Morisot", preference = UserPreference())
  }
}
