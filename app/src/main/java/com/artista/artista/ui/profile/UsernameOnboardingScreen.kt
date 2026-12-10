// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.profile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import com.artista.artista.R
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions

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
 * The content is centred while it fits and scrolls when it does not, so the keyboard, a landscape
 * phone or a large font never hides Continue or Log out.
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
) {
  // Kept in the screen rather than in the ViewModel: it is only a draft, and the profile must not
  // change until the user continues. Saveable so that the text being typed survives a rotation.
  var draft by rememberSaveable { mutableStateOf("") }
  // Recomputed on each keystroke, so the hint, the counter and Continue react while the user types.
  val issue = findUsernameIssue(draft)
  val canContinue = isValidUsername(draft)

  Box(
      modifier =
          modifier
              .fillMaxSize()
              .imePadding()
              .testTag(UsernameOnboardingTestTags.SCREEN)
              .padding(
                  horizontal = Dimensions.usernameOnboardingHorizontalPadding,
                  vertical = Dimensions.usernameOnboardingVerticalPadding,
              ),
      contentAlignment = Alignment.Center,
  ) {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
      Text(
          text = stringResource(R.string.username_onboarding_title),
          style = MaterialTheme.typography.headlineSmall,
      )
      Spacer(modifier = Modifier.height(Dimensions.usernameOnboardingTitleSpacing))
      Text(
          text = stringResource(R.string.username_onboarding_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(Dimensions.usernameOnboardingFieldSpacing))
      OutlinedTextField(
          value = draft,
          // The field only displays draft, so each keystroke must be written back to it.
          onValueChange = { draft = it },
          modifier = Modifier.fillMaxWidth().testTag(UsernameOnboardingTestTags.FIELD),
          label = { Text(stringResource(R.string.profile_username_label)) },
          placeholder = { Text(stringResource(R.string.profile_username_example)) },
          // Turns the outline, the label and the supporting texts to the error color.
          isError = issue != null,
          supportingText = { UsernameSupportingText(draft = draft, issue = issue) },
          // A username fits on one line, and a name often starts with a lowercase letter, so the
          // keyboard must not capitalise it automatically.
          singleLine = true,
          keyboardOptions =
              KeyboardOptions(
                  capitalization = KeyboardCapitalization.None,
                  imeAction = ImeAction.Done,
              ),
          keyboardActions = KeyboardActions(onDone = { if (canContinue) onContinue(draft) }),
      )
      Spacer(modifier = Modifier.height(Dimensions.usernameOnboardingButtonSpacing))
      Button(
          onClick = { onContinue(draft) },
          modifier = Modifier.fillMaxWidth().testTag(UsernameOnboardingTestTags.CONTINUE),
          enabled = canContinue,
      ) {
        Text(stringResource(R.string.username_onboarding_continue))
      }
      TextButton(
          onClick = onLogout,
          modifier = Modifier.testTag(UsernameOnboardingTestTags.LOGOUT),
      ) {
        Text(stringResource(R.string.profile_logout))
      }
    }
  }
}

/** Previews the username onboarding screen in Android Studio. */
@Preview(showBackground = true)
@Composable
internal fun UsernameOnboardingScreenPreview() {
  ArtistaTheme { UsernameOnboardingScreen(onContinue = {}, onLogout = {}) }
}
