// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.profile

/**
 * Provides stable semantics tags for the username onboarding screen's UI tests.
 *
 * @author timo-by
 */
object UsernameOnboardingTestTags {

  /** Tag identifying the root container of the screen. */
  const val SCREEN = "username_onboarding_screen"

  /** Tag identifying the username text field. */
  const val FIELD = "username_onboarding_field"

  /** Tag identifying the button that saves the name and opens the app. */
  const val CONTINUE = "username_onboarding_continue"

  /** Tag identifying the action that signs the user out instead. */
  const val LOGOUT = "username_onboarding_logout"
}
