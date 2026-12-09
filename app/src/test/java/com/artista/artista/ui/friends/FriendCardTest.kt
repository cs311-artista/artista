// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for the shared [FriendCard].
 *
 * @author hixeum
 */
@RunWith(RobolectricTestRunner::class)
class FriendCardTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Checks that the card shows the user's name. */
  @Test
  fun friendCard_displaysName() {
    setCard(name = "Claude Monet")

    composeTestRule.onNodeWithText("Claude Monet").assertIsDisplayed()
  }

  /** Checks that a user without a name gets the generic label instead of an empty card. */
  @Test
  fun friendCard_nullName_displaysUnnamedLabel() {
    setCard(name = null)

    composeTestRule.onNodeWithText(string(R.string.friend_card_unnamed)).assertIsDisplayed()
  }

  /** Checks that a blank name counts as no name. */
  @Test
  fun friendCard_blankName_displaysUnnamedLabel() {
    setCard(name = "   ")

    composeTestRule.onNodeWithText(string(R.string.friend_card_unnamed)).assertIsDisplayed()
  }

  /** Checks that the placeholder is shown when the user has no profile picture. */
  @Test
  fun friendCard_noPhoto_displaysPlaceholder() {
    setCard(photoUrl = null)

    composeTestRule
        .onNodeWithTag(FriendCardTestTags.PICTURE_PLACEHOLDER, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(FriendCardTestTags.PICTURE, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /** Checks that no action slot is drawn when the caller gives no action. */
  @Test
  fun friendCard_withoutAction_hasNoActionSlot() {
    setCard(action = null)

    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertDoesNotExist()
  }

  /** Checks that the given action is displayed and receives clicks. */
  @Test
  fun friendCard_action_isDisplayedAndClickable() {
    var clicks = 0
    setCard(
        action = {
          IconButton(onClick = { clicks++ }, modifier = Modifier.testTag(ACTION_BUTTON_TAG)) {
            Text("+")
          }
        }
    )

    composeTestRule.onNodeWithTag(ACTION_BUTTON_TAG).assertIsDisplayed().performClick()

    composeTestRule.runOnIdle { assertEquals(1, clicks) }
  }

  /** Checks that tapping a card given a click callback invokes it. */
  @Test
  fun friendCard_withOnClick_receivesClicks() {
    var clicks = 0
    setCard(onClick = { clicks++ })

    composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).performClick()

    composeTestRule.runOnIdle { assertEquals(1, clicks) }
  }

  /** Checks that a card without a click callback offers no click to tests or screen readers. */
  @Test
  fun friendCard_withoutOnClick_isNotClickable() {
    setCard(onClick = null)

    composeTestRule
        .onNodeWithTag(FriendCardTestTags.CARD)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
  }

  /** Checks that tapping the action does not also open the card. */
  @Test
  fun friendCard_actionClick_doesNotInvokeOnClick() {
    var cardClicks = 0
    setCard(
        action = {
          IconButton(onClick = {}, modifier = Modifier.testTag(ACTION_BUTTON_TAG)) { Text("+") }
        },
        onClick = { cardClicks++ },
    )

    composeTestRule.onNodeWithTag(ACTION_BUTTON_TAG).performClick()

    composeTestRule.runOnIdle { assertEquals(0, cardClicks) }
  }

  /**
   * Checks that the action slot is centered on the card's border, halfway along the rounded top-end
   * corner, as in the mock.
   */
  @Test
  fun friendCard_action_isCenteredOnRoundedCornerBorder() {
    setCard(action = { Text("+") })

    val card = composeTestRule.onNodeWithTag(FriendCardTestTags.CARD).getUnclippedBoundsInRoot()
    val action = composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).getUnclippedBoundsInRoot()

    // Middle of the border line along the corner arc, measured from the card's bounding corner.
    val radius = Dimensions.cornerRadiusMedium.value
    val borderMiddleRadius = radius - Dimensions.standardStrokeWidth.value / 2
    val inset = radius - borderMiddleRadius / sqrt(2f)
    assertEquals(card.right.value - inset, ((action.left + action.right) / 2).value, TOLERANCE_DP)
    assertEquals(card.top.value + inset, ((action.top + action.bottom) / 2).value, TOLERANCE_DP)
  }

  /** Checks that the action slot has the size given by the design. */
  @Test
  fun friendCard_action_hasDesignSize() {
    setCard(action = { Text("+") })

    val action = composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).getUnclippedBoundsInRoot()
    assertEquals(Dimensions.friendCardActionSize, action.width)
    assertEquals(Dimensions.friendCardActionSize, action.height)
  }

  /**
   * Checks that removing the action makes its slot go away smoothly, e.g. when edit mode ends:
   * still there right after, gone once the animation is over.
   */
  @Test
  fun friendCard_actionRemoved_slotFadesAway() {
    var action: FriendCardAction? by mutableStateOf({ Text("+") })
    composeTestRule.setContent {
      ArtistaTheme { FriendCard(name = "Claude Monet", photoUrl = null, action = action) }
    }
    composeTestRule.mainClock.autoAdvance = false

    action = null
    composeTestRule.mainClock.advanceTimeByFrame()
    composeTestRule.mainClock.advanceTimeBy(50)
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertExists()

    composeTestRule.mainClock.advanceTimeBy(1_000)
    composeTestRule.onNodeWithTag(FriendCardTestTags.ACTION).assertDoesNotExist()
  }

  /** Checks that the card keeps the same size whether or not it carries an action. */
  @Test
  fun friendCard_sizeDoesNotDependOnAction() {
    composeTestRule.setContent {
      ArtistaTheme {
        Column {
          FriendCard(
              name = "With action",
              photoUrl = null,
              modifier = Modifier.testTag(WITH_ACTION_TAG),
              action = { Text("+") },
          )
          FriendCard(
              name = "Without action",
              photoUrl = null,
              modifier = Modifier.testTag(WITHOUT_ACTION_TAG),
          )
        }
      }
    }

    val withAction = composeTestRule.onNodeWithTag(WITH_ACTION_TAG).getUnclippedBoundsInRoot()
    val withoutAction = composeTestRule.onNodeWithTag(WITHOUT_ACTION_TAG).getUnclippedBoundsInRoot()
    assertEquals(withAction.width, withoutAction.width)
    assertEquals(withAction.height, withoutAction.height)
  }

  /** Checks that the add action is described with the user's name and receives clicks. */
  @Test
  fun addAction_isDescribedAndClickable() {
    var clicks = 0
    setCard(name = "Claude Monet", action = FriendCardActions.add("Claude Monet") { clicks++ })

    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_add, "Claude Monet"))
        .assertIsDisplayed()
        .performClick()

    composeTestRule.runOnIdle { assertEquals(1, clicks) }
  }

  /** Checks that the remove action is described with the user's name and receives clicks. */
  @Test
  fun removeAction_isDescribedAndClickable() {
    var clicks = 0
    setCard(name = "Claude Monet", action = FriendCardActions.remove("Claude Monet") { clicks++ })

    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_remove, "Claude Monet"))
        .assertIsDisplayed()
        .performClick()

    composeTestRule.runOnIdle { assertEquals(1, clicks) }
  }

  /** Checks that an action for a user without a name uses the same label as the card. */
  @Test
  fun action_withoutName_usesUnnamedLabel() {
    setCard(name = null, action = FriendCardActions.add(null) {})

    val unnamed = string(R.string.friend_card_unnamed)
    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_add, unnamed))
        .assertIsDisplayed()
  }

  /** Checks that the preview shows its three cards with their names. */
  @Test
  fun friendCardPreview_displaysAllCards() {
    composeTestRule.setContent { FriendCardPreview() }

    composeTestRule.onAllNodesWithTag(FriendCardTestTags.CARD).assertCountEquals(3)
    composeTestRule.onNodeWithText("Ivan Shishkin").assertIsDisplayed()
    composeTestRule.onNodeWithText("Claude Monet").assertIsDisplayed()
    composeTestRule.onNodeWithText("Berthe Morisot").assertIsDisplayed()
  }

  /** Checks that the preview shows the add and the remove action, and only on two cards. */
  @Test
  fun friendCardPreview_displaysAddAndRemoveActions() {
    composeTestRule.setContent { FriendCardPreview() }

    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_add, "Ivan Shishkin"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(string(R.string.friend_card_remove, "Claude Monet"))
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(FriendCardTestTags.ACTION).assertCountEquals(2)
  }

  /**
   * Displays a single card inside the app theme.
   *
   * @param name the user's name
   * @param photoUrl link of the user's picture
   * @param action content of the corner slot
   * @param onClick invoked when the card is tapped, or null for an inert card
   */
  private fun setCard(
      name: String? = "Claude Monet",
      photoUrl: String? = null,
      action: FriendCardAction? = null,
      onClick: (() -> Unit)? = null,
  ) {
    composeTestRule.setContent {
      ArtistaTheme {
        FriendCard(name = name, photoUrl = photoUrl, action = action, onClick = onClick)
      }
    }
  }

  private fun string(resId: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<android.content.Context>().getString(resId, *args)

  private companion object {
    const val ACTION_BUTTON_TAG = "test_action_button"
    const val WITH_ACTION_TAG = "test_card_with_action"
    const val WITHOUT_ACTION_TAG = "test_card_without_action"
    /** Allowed rounding difference, in dp, between the slot's center and the card's corner. */
    val TOLERANCE_DP = 0.5.dp.value
  }
}
