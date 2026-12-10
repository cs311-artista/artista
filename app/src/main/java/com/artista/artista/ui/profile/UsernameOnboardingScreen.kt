// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Full-screen step asking the signed-in user to choose a username.
 *
 * Shown instead of the navigation graph while the stored profile has no non-blank username, so a
 * user who has never named themselves cannot reach the app as "Unnamed user" to their friends. It
 * is not a dialog: there is nothing to dismiss, because the graph has not been composed behind it.
 *
 * The field reuses the rules and the copy of the profile screen's edit dialog, with Continue
 * disabled while the typed name is rejected. The name is kept in the screen while it is typed and
 * reported once, on Continue or on the keyboard's Done action.
 *
 * @param onContinue invoked with the typed username when the user continues
 * @param onLogout invoked when the user signs out instead of naming themselves
 * @param modifier modifier applied to the root of the screen
 * @author timo-by
 */
@Composable
fun UsernameOnboardingScreen(
    onContinue: (String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {}
