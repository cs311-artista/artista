// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.FakeSavedArtworksRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/**
 * Tests how the picture picker reports a failure to the user.
 *
 * It runs on Robolectric rather than with the instrumented picker tests because the fakes that
 * simulate failures, [FakeSavedArtworksRepository] and [FakeUserRepository], belong to the unit
 * test sources, and because a toast is not in the Compose semantics tree: the shadow is the only
 * way to read one, as [UserProfileScreenErrorTest] does for the profile screen.
 */
@RunWith(RobolectricTestRunner::class)
class ProfilePicturePickerScreenErrorTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val userId = "user-1"
  private val guernica = artwork("guernica", "Guernica", "https://example.test/guernica.jpg")

  private lateinit var userRepository: FakeUserRepository
  private lateinit var savedArtworksRepository: FakeSavedArtworksRepository

  @Before
  fun setUp() {
    userRepository = FakeUserRepository()
    savedArtworksRepository = FakeSavedArtworksRepository()
    userRepository.store(User(uid = userId, preference = UserPreference()))
  }

  /** Checks that a failed load is announced in a toast, with the error state left on screen. */
  @Test
  fun pickerScreen_whenTheLoadFails_showsAnErrorToast() {
    savedArtworksRepository.loadFailure = AppException.Network()

    composePicker()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.LOAD_ERROR_STATE).assertExists()
  }

  /** Checks that a failed write is announced in a toast, then cleared so it is not shown again. */
  @Test
  fun pickerScreen_whenTheWriteFails_showsAnErrorToastOnce() {
    savedArtworksRepository.savedList = listOf(guernica)
    userRepository.writeFailure = AppException.Network()
    val viewModel = composePicker()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
    composeTestRule.runOnIdle { assertNull(viewModel.uiState.value.errorMessageResId) }
  }

  /** Composes the picker with a ViewModel built from the fakes of the test. */
  private fun composePicker(): ProfilePicturePickerViewModel {
    val viewModel =
        ProfilePicturePickerViewModel(
            FakeAuthRepository(FakeAuthUser(uid = userId)),
            userRepository,
            savedArtworksRepository,
        )
    composeTestRule.setContent {
      MaterialTheme {
        ProfilePicturePickerScreen(onBackClick = {}, onTabSelected = {}, viewModel = viewModel)
      }
    }
    return viewModel
  }

  /** Builds an artwork with every optional field empty, so a test states only what it needs. */
  private fun artwork(uid: String, name: String, imageUrl: String?): Artwork =
      Artwork(
          uid = uid,
          name = name,
          artist = null,
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
          imageUrl = imageUrl,
      )
}
