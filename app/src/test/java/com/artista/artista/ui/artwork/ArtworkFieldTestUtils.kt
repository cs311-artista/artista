// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import org.robolectric.RuntimeEnvironment

/**
 * Matches a node showing [text] itself or through one of its descendants.
 *
 * A field is a card holding separate label and value texts when it has a value, but can be a single
 * text when it has none, so the tag may sit on the text itself or on one of its ancestors.
 *
 * @param text the exact text to look for
 * @return a matcher accepting nodes that show [text] or contain a node showing it
 * @author Timz3rr
 */
fun hasTextInside(text: String): SemanticsMatcher = hasText(text) or hasAnyDescendant(hasText(text))

/**
 * Reads a string resource of the app under test.
 *
 * @param resId identifier of the string resource
 * @return the resolved string
 * @author Timz3rr
 */
fun string(@StringRes resId: Int): String = RuntimeEnvironment.getApplication().getString(resId)

/**
 * Returns the vertical position of the node in the root, ignoring the clipping of scrolled
 * containers, so nodes below the visible part of the screen can still be ordered.
 *
 * @return the top of the node in pixels, relative to the root
 * @author Timz3rr
 */
fun SemanticsNodeInteraction.topInRoot(): Float = fetchSemanticsNode().positionInRoot.y
