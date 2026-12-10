// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.e2e

import android.Manifest
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry

/** Default time the end-to-end tests wait for an asynchronous state, long enough for CI. */
const val E2E_TIMEOUT_MILLIS = 15_000L

/**
 * Returns the node with [tag] after checking that it exists and is displayed.
 *
 * @param tag test tag of the node
 * @param useUnmergedTree true to look the node up in the unmerged semantics tree
 * @param scrollTo true to scroll to the node before checking that it is displayed
 * @return the interaction on the node
 * @author krfpn
 */
fun ComposeTestRule.onDisplayed(
    tag: String,
    useUnmergedTree: Boolean = false,
    scrollTo: Boolean = false,
): SemanticsNodeInteraction =
    onNodeWithTag(tag, useUnmergedTree).apply {
      assertExists()
      if (scrollTo) performScrollTo()
      assertIsDisplayed()
    }

/**
 * Waits until a node with [tag] is displayed, then checks it.
 *
 * Waiting for the node to be displayed, not only to exist, matters on CI's slow, freshly booted
 * emulator, where a node can exist a moment before it is laid out on screen. With [scrollTo], the
 * node may be off screen until the scroll, so only its existence is awaited.
 *
 * @param tag test tag of the node
 * @param scrollTo true to scroll to the node before checking that it is displayed
 * @param timeoutMillis how long to wait for the node before failing
 * @throws AssertionError if the node is not displayed before the timeout
 * @author krfpn
 */
fun ComposeTestRule.waitForDisplayed(
    tag: String,
    scrollTo: Boolean = false,
    timeoutMillis: Long = E2E_TIMEOUT_MILLIS,
) {
  waitForCondition("$tag to be displayed", timeoutMillis) {
    onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() &&
        (scrollTo || onNodeWithTag(tag).isDisplayed())
  }
  onDisplayed(tag, scrollTo = scrollTo)
}

/**
 * Waits for an asynchronous condition and fails with [description] if it never holds.
 *
 * Named differently from [ComposeTestRule.waitUntil], whose member overloads would otherwise be
 * called instead of this extension.
 *
 * @param description what is awaited, shown in the failure message so CI timeouts explain
 *   themselves
 * @param timeoutMillis how long to wait before failing
 * @param condition returns true once the awaited state is reached
 * @throws AssertionError if the condition is still false after the timeout
 * @author krfpn
 */
fun ComposeTestRule.waitForCondition(
    description: String,
    timeoutMillis: Long = E2E_TIMEOUT_MILLIS,
    condition: () -> Boolean,
) {
  try {
    waitUntil(timeoutMillis) {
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

/**
 * Grants the location permissions to the app, so the location permission screen does not show after
 * sign-in.
 *
 * It adopts the shell permission identity: the test must call `dropShellPermissionIdentity()` on
 * the instrumentation's `uiAutomation` in its teardown.
 *
 * @author krfpn
 */
fun grantLocationPermissions() {
  val instrumentation = InstrumentationRegistry.getInstrumentation()
  val packageName = instrumentation.targetContext.packageName
  instrumentation.uiAutomation.adoptShellPermissionIdentity()
  instrumentation.uiAutomation.grantRuntimePermission(
      packageName,
      Manifest.permission.ACCESS_FINE_LOCATION,
  )
  instrumentation.uiAutomation.grantRuntimePermission(
      packageName,
      Manifest.permission.ACCESS_COARSE_LOCATION,
  )
}
