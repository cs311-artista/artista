// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.ui.theme.ArtistaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests the search bar of the friend list screen on Robolectric: it is always visible, and the
 * result of a submitted code takes the place of the friends until the field is emptied.
 *
 * @author Timz3rr
 */
@RunWith(RobolectricTestRunner::class)
class FriendListScreenSearchTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // Enough friends for the list to scroll.
  private val friends =
      List(20) { User(uid = "friend-$it", userName = "Friend $it", preference = UserPreference()) }

  /** State the screen shows, updated by its callbacks as the ViewModel would. */
  private var uiState by mutableStateOf(FriendListUiState(FriendsList.Loaded(friends)))
  private var backClicks = 0
  private var stops = 0

  private val searchField
    get() = composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_FIELD)

  private val friendsList
    get() = composeTestRule.onNodeWithTag(FriendListTestTags.FRIENDS_LIST)

  /**
   * Checks that the bar is there on entry, above the friends, and neither moves nor takes focus.
   */
  @Test
  fun entering_showsTheBarWithoutMovingOrFocusingIt() {
    composeTestRule.mainClock.autoAdvance = false
    setContent()
    val boundsOnEntry = searchField.assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(boundsOnEntry.bottom <= friendsList.getUnclippedBoundsInRoot().top)

    // In small steps, so that a bar moving and coming back would be noticed too.
    repeat(30) {
      composeTestRule.mainClock.advanceTimeBy(100)
      assertEquals(boundsOnEntry, searchField.getUnclippedBoundsInRoot())
    }

    searchField.assertIsNotFocused()
    friendsList.assertIsDisplayed()
  }

  /** Checks that the bar is shown whether the friends are loading, loaded, missing or in error. */
  @Test
  fun everyFriendsState_showsTheBar() {
    setContent()

    mapOf(
            FriendsList.Loading to FriendListTestTags.FRIENDS_LOADING,
            FriendsList.Loaded(friends) to FriendListTestTags.FRIENDS_LIST,
            FriendsList.Loaded(emptyList()) to FriendListTestTags.EMPTY_MESSAGE,
            FriendsList.Error to FriendListTestTags.FRIENDS_ERROR,
        )
        .forEach { (state, tag) ->
          uiState = uiState.copy(friendsList = state)
          composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
          searchField.assertIsDisplayed()
        }
  }

  /** Checks that the bar stays in place when the list is pulled down, and when it scrolls. */
  @Test
  fun swipingTheList_leavesTheBarInPlace() {
    setContent()
    val boundsBefore = searchField.getUnclippedBoundsInRoot()

    friendsList.performTouchInput { swipeDown() }
    assertEquals(boundsBefore, searchField.getUnclippedBoundsInRoot())
    friendsList.assertIsDisplayed()

    friendsList.performTouchInput { swipeUp() }
    // The first friend is gone, so the list did scroll.
    composeTestRule.onNodeWithText(friends.first().userName!!).assertDoesNotExist()
    assertEquals(boundsBefore, searchField.getUnclippedBoundsInRoot())
  }

  /** Checks that the friends, and the pen editing them, stay while a code is only typed. */
  @Test
  fun typingWithoutSubmitting_keepsTheFriends() {
    setContent()

    searchField.performTextInput(CODE)

    friendsList.assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).assertIsDisplayed()
  }

  /** Checks that every result of a submitted code replaces the friends and hides the pen. */
  @Test
  fun submittedCode_showsItsResultInsteadOfTheFriends() {
    setContent()

    submitCode()

    mapOf(
            FriendCodeResult.Loading to FriendListTestTags.CODE_LOADING,
            FriendCodeResult.NotFound to FriendListTestTags.CODE_NOT_FOUND,
            FriendCodeResult.Found(friends.first(), canAdd = false) to
                FriendListTestTags.CODE_RESULT_CARD,
        )
        .forEach { (result, tag) ->
          uiState = uiState.copy(codeResult = result)
          composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
          friendsList.assertDoesNotExist()
          composeTestRule.onNodeWithTag(FriendListTestTags.EDIT_BUTTON).assertDoesNotExist()
          searchField.assertIsDisplayed()
        }
  }

  /** Checks that submitting a code ends edit mode, while entering or typing does not. */
  @Test
  fun submittedCode_inEditMode_stopsEditing() {
    uiState = uiState.copy(isEditing = true)
    setContent()

    searchField.performTextInput(CODE)
    composeTestRule.runOnIdle { assertEquals(0, stops) }

    searchField.performImeAction()
    composeTestRule.runOnIdle { assertEquals(1, stops) }
  }

  /** Checks that emptying the field with the cross brings the friends back. */
  @Test
  fun clearButton_withResult_bringsTheFriendsBack() {
    setContent()
    submitCode()

    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_CLEAR_BUTTON).performClick()

    assertFriendsAreBack()
  }

  /**
   * Checks that the system back empties the field and brings the friends back before leaving, and
   * is then no longer taken by the screen, so that it leaves it as usual through the navigation.
   */
  @Test
  fun systemBack_withResult_bringsTheFriendsBackBeforeLeaving() {
    setContent()
    submitCode()
    val dispatcher = composeTestRule.activity.onBackPressedDispatcher
    composeTestRule.runOnIdle { assertTrue(dispatcher.hasEnabledCallbacks()) }

    composeTestRule.runOnUiThread { dispatcher.onBackPressed() }

    assertFriendsAreBack()
    composeTestRule.runOnIdle {
      assertEquals(0, backClicks)
      assertFalse(dispatcher.hasEnabledCallbacks())
    }
  }

  /**
   * Checks that the system back also brings the friends back from a result shown under an empty
   * field, e.g. a lookup answering after the field was emptied, instead of being stuck on it.
   */
  @Test
  fun systemBack_withResultUnderEmptyField_bringsTheFriendsBack() {
    setContent()
    submitCode()
    pressSystemBack()
    assertFriendsAreBack()

    uiState = uiState.copy(codeResult = FriendCodeResult.NotFound)
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_NOT_FOUND).assertIsDisplayed()

    pressSystemBack()

    assertFriendsAreBack()
    composeTestRule.runOnIdle { assertEquals(0, backClicks) }
  }

  private fun pressSystemBack() {
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
  }

  /** Types a code and submits it, which shows that nobody has it instead of the friends. */
  private fun submitCode() {
    searchField.performTextInput(CODE)
    searchField.performImeAction()
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_NOT_FOUND).assertIsDisplayed()
    friendsList.assertDoesNotExist()
  }

  private fun assertFriendsAreBack() {
    friendsList.assertIsDisplayed()
    composeTestRule.onNodeWithTag(FriendListTestTags.CODE_NOT_FOUND).assertDoesNotExist()
    // The cross is only there with a code in the field, so the field is empty.
    composeTestRule.onNodeWithTag(FriendListTestTags.SEARCH_CLEAR_BUTTON).assertDoesNotExist()
    searchField.assertIsDisplayed()
  }

  private fun setContent() {
    composeTestRule.setContent {
      ArtistaTheme {
        FriendListScreenContent(
            uiState = uiState,
            onBackClick = { backClicks++ },
            onSubmitCode = { uiState = uiState.copy(codeResult = FriendCodeResult.NotFound) },
            onClearCode = { uiState = uiState.copy(codeResult = FriendCodeResult.None) },
            onStopEditing = {
              stops++
              uiState = uiState.copy(isEditing = false)
            },
        )
      }
    }
  }

  private companion object {
    const val CODE = "abc123"
  }
}
