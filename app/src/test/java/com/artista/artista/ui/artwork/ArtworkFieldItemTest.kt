// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for [ArtworkFieldItem]: a card when the value is known, a single line otherwise.
 *
 * @author Timz3rr
 */
@RunWith(RobolectricTestRunner::class)
class ArtworkFieldItemTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Checks that a known value is shown in a card, under its label. */
  @Test
  fun artworkFieldItem_withValue_displaysLabelAndValueInCard() {
    setField(value = VALUE)

    field().assert(hasTextInside(LABEL))
    field().assert(hasTextInside(VALUE))
    field().assert(hasAnyDescendant(hasTestTag(ArtworkTestTags.ARTWORK_FIELD_CARD)))
  }

  /** Checks that the unavailable text is not shown when the value is known. */
  @Test
  fun artworkFieldItem_withValue_doesNotDisplayUnavailableText() {
    setField(value = VALUE)

    field().assert(!hasTextInside(UNAVAILABLE_TEXT))
  }

  /** Checks that a missing value shows only the unavailable text, without the label. */
  @Test
  fun artworkFieldItem_withoutValue_displaysOnlyUnavailableText() {
    setField(value = null)

    field().assert(hasTextInside(UNAVAILABLE_TEXT))
    field().assert(!hasTextInside(LABEL))
  }

  /** Checks that a missing value is shown as a plain line, not in a card. */
  @Test
  fun artworkFieldItem_withoutValue_hasNoCard() {
    setField(value = null)

    field().assert(!hasTestTag(ArtworkTestTags.ARTWORK_FIELD_CARD))
    field().assert(!hasAnyDescendant(hasTestTag(ArtworkTestTags.ARTWORK_FIELD_CARD)))
  }

  private fun setField(value: String?) {
    composeTestRule.setContent {
      ArtworkFieldItem(
          label = LABEL,
          value = value,
          unavailableText = UNAVAILABLE_TEXT,
          modifier = Modifier.testTag(FIELD_TAG),
      )
    }
  }

  // The unmerged tree keeps the label and value as separate children of the card.
  private fun field() = composeTestRule.onNodeWithTag(FIELD_TAG, useUnmergedTree = true)

  private companion object {
    const val FIELD_TAG = "field_under_test"
    const val LABEL = "Museum"
    const val VALUE = "Musée du Louvre"
    const val UNAVAILABLE_TEXT = "No museum available"
  }
}
