// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.artista.artista.model.artwork.mockArtworks
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests rendering [ProfilePicturePickerScreenPreview], the sample picker screen.
 *
 * The preview is the only place this screen is laid out without a device, so it doubles as the
 * check that the sample it renders still shows a picture to mark.
 */
@RunWith(RobolectricTestRunner::class)
class ProfilePicturePickerScreenPreviewTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    composeTestRule.setContent { ProfilePicturePickerScreenPreview() }
  }

  /** Checks that the preview shows the grid, its title and the way back to the profile. */
  @Test
  fun pickerPreview_displaysGridAndTopBarButtons() {
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.GRID).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  /**
   * Checks that the preview marks the first artwork as the picture and leaves the others unmarked.
   *
   * The sample must carry a picture for this to mean anything: an artwork without an image would
   * match a profile without one, and every tile would be marked.
   */
  @Test
  fun pickerPreview_marksTheFirstArtworkOnly() {
    val first = mockArtworks.first()
    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.currentMarker(first), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(
            ProfilePicturePickerTestTags.currentMarker(mockArtworks[1]),
            useUnmergedTree = true,
        )
        .assertDoesNotExist()
  }
}
