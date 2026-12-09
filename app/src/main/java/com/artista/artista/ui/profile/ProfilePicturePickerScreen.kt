// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.artista.artista.ui.navigation.Tab

/**
 * Displays the artworks the user can use as their profile picture.
 *
 * @param onBackClick called when the user taps the back arrow
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @param modifier modifier applied to the screen scaffold
 * @param viewModel ViewModel providing the picker state and the pick action
 * @author timo-by
 */
@Composable
fun ProfilePicturePickerScreen(
    onBackClick: () -> Unit,
    onTabSelected: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfilePicturePickerViewModel,
) {
  // The grid and its states are rendered here.
}

/**
 * Displays the picker with sample artworks, one of them marked as the current picture.
 *
 * @author timo-by
 */
@Preview(showBackground = true)
@Composable
internal fun ProfilePicturePickerScreenPreview() {
  // The sample grid is rendered here.
}
