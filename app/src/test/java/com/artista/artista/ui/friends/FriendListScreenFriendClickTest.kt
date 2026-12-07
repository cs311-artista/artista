// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertAll
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.ui.theme.ArtistaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Local tests for opening a friend from [FriendListScreenContent].
 *
 * The rest of the screen is covered by the instrumented `FriendListScreenTest`; these stay local so
 * that the wiring to the friend screen is checked by `./gradlew check`.
 *
 * @author krfpn
 */
@RunWith(RobolectricTestRunner::class)
class FriendListScreenFriendClickTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Verifies that tapping a friend's card reports that friend. The second card is tapped, so that a
   * list where every card reported the first friend would fail.
   */
  @Test
  fun friendCardClick_reportsThatFriend() {
    val clicked = mutableListOf<User>()
    setContent(isEditing = false, onFriendClick = { clicked += it })

    composeTestRule.onAllNodesWithTag(FriendCardTestTags.CARD)[1].performClick()

    composeTestRule.runOnIdle { assertEquals(listOf(SECOND_FRIEND), clicked) }
  }

  /** Verifies that in edit mode the cards cannot be opened, so a tap only targets removal. */
  @Test
  fun friendCard_inEditMode_isNotClickable() {
    setContent(isEditing = true)

    composeTestRule
        .onAllNodesWithTag(FriendCardTestTags.CARD)
        .assertAll(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
  }

  /**
   * Displays the friend list holding [FIRST_FRIEND] and [SECOND_FRIEND], in that order.
   *
   * @param isEditing whether the list is in edit mode
   * @param onFriendClick invoked with the friend whose card is tapped
   */
  private fun setContent(isEditing: Boolean, onFriendClick: (User) -> Unit = {}) {
    composeTestRule.setContent {
      ArtistaTheme {
        FriendListScreenContent(
            uiState =
                FriendListUiState(
                    friendsList = FriendsList.Loaded(listOf(FIRST_FRIEND, SECOND_FRIEND)),
                    isEditing = isEditing,
                ),
            onBackClick = {},
            onFriendClick = onFriendClick,
        )
      }
    }
  }

  private companion object {
    val FIRST_FRIEND =
        User(uid = "first-friend", userName = "Claude Monet", preference = UserPreference())
    val SECOND_FRIEND =
        User(uid = "second-friend", userName = "Berthe Morisot", preference = UserPreference())
  }
}
