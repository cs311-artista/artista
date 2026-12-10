// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.profile

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.ui.theme.ArtistaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests the username onboarding screen.
 *
 * It runs on Robolectric because nothing on the screen needs a device: no permission, no system
 * intent and no cross-process I/O. The callbacks are recorded by the test, since the screen reports
 * the typed name and never saves it itself.
 */
@RunWith(RobolectricTestRunner::class)
class UsernameOnboardingScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun usernameOnboardingScreen_whenComposed_thenShowsTheForm() {
    setScreen()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.SCREEN).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.username_onboarding_title))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.username_onboarding_subtitle))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.LOGOUT).assertIsDisplayed()
  }

  @Test
  fun usernameOnboardingScreen_whenNameIsBlank_thenContinueIsDisabled() {
    setScreen()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("   ")

    // The hint is what states the rule until the user breaks it.
    composeTestRule
        .onNodeWithText(context.getString(R.string.profile_username_hint))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).assertIsNotEnabled()
  }

  @Test
  fun usernameOnboardingScreen_whenNameHasInvalidCharacters_thenShowsTheRule() {
    setScreen()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet!")

    composeTestRule
        .onNodeWithText(context.getString(R.string.profile_username_error_characters))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).assertIsNotEnabled()
  }

  @Test
  fun usernameOnboardingScreen_whenNameIsTooLong_thenShowsTheLimit() {
    setScreen()

    composeTestRule
        .onNodeWithTag(UsernameOnboardingTestTags.FIELD)
        .performTextInput("a".repeat(MAX_USERNAME_LENGTH + 1))

    composeTestRule
        .onNodeWithText(
            context.getString(R.string.profile_username_error_too_long, MAX_USERNAME_LENGTH)
        )
        .assertIsDisplayed()
    // The counter shows the overflow too, as the dialog's does.
    composeTestRule
        .onNodeWithText(
            context.getString(
                R.string.profile_username_counter,
                MAX_USERNAME_LENGTH + 1,
                MAX_USERNAME_LENGTH,
            )
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).assertIsNotEnabled()
  }

  @Test
  fun usernameOnboardingScreen_whenNameIsValid_thenContinueSubmitsIt() {
    var submitted: String? = null
    setScreen(onContinue = { submitted = it })

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet")
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).assertIsEnabled()
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.CONTINUE).performClick()

    composeTestRule.runOnIdle { assertEquals("Monet", submitted) }
  }

  @Test
  fun usernameOnboardingScreen_whenImeDoneIsPressed_thenSubmitsTheName() {
    var submitted: String? = null
    setScreen(onContinue = { submitted = it })

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet")
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performImeAction()

    composeTestRule.runOnIdle { assertEquals("Monet", submitted) }
  }

  @Test
  fun usernameOnboardingScreen_whenImeDoneIsPressedWithInvalidName_thenSubmitsNothing() {
    var submitted: String? = null
    setScreen(onContinue = { submitted = it })

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet!")
    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performImeAction()

    composeTestRule.runOnIdle { assertEquals(null, submitted) }
  }

  @Test
  fun usernameOnboardingScreen_whenRotated_thenKeepsTheDraft() {
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      ArtistaTheme { UsernameOnboardingScreen(onContinue = {}, onLogout = {}) }
    }

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).performTextInput("Monet")
    restorationTester.emulateSavedInstanceStateRestore()

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.FIELD).assertTextContains("Monet")
  }

  @Test
  fun usernameOnboardingScreen_whenLogoutIsClicked_thenReportsIt() {
    var loggedOut = false
    setScreen(onLogout = { loggedOut = true })

    composeTestRule.onNodeWithTag(UsernameOnboardingTestTags.LOGOUT).performClick()

    composeTestRule.runOnIdle { assertTrue(loggedOut) }
  }

  /** Composes the screen with callbacks the test can observe. */
  private fun setScreen(
      onContinue: (String) -> Unit = {},
      onLogout: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      ArtistaTheme { UsernameOnboardingScreen(onContinue = onContinue, onLogout = onLogout) }
    }
  }
}
