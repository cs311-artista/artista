// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.FakeSavedArtworksRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.ui.navigation.NavigationTestTags
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for [ProfilePicturePickerScreen].
 *
 * Drives the screen through a real [ProfilePicturePickerViewModel] backed by the shared fakes, so
 * what is asserted is what the user sees for each state the picker can be in.
 */
@RunWith(AndroidJUnit4::class)
class ProfilePicturePickerScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val userId = "user-1"

  private lateinit var authRepository: FakeAuthRepository
  private lateinit var userRepository: FakeUserRepository
  private lateinit var savedArtworksRepository: FakeSavedArtworksRepository

  private val monaLisa = artwork("monaLisa", "Mona Lisa", "https://example.test/mona-lisa.jpg")
  private val guernica = artwork("guernica", "Guernica", "https://example.test/guernica.jpg")

  @Before
  fun setUp() {
    authRepository = FakeAuthRepository(FakeAuthUser(uid = userId))
    userRepository = FakeUserRepository()
    savedArtworksRepository = FakeSavedArtworksRepository()
    userRepository.store(User(uid = userId, preference = UserPreference()))
  }

  /** Checks that the picker shows the app's spinner while it gathers the artworks. */
  @Test
  fun loading_showsTheLoadingState() {
    savedArtworksRepository.pendingLoads += CompletableDeferred()

    setPickerContent()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.LOADING_STATE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.LOADING_INDICATOR)
        .assertIsDisplayed()
  }

  /**
   * Checks that every pickable artwork gets its own tile, found by its tag rather than its text.
   */
  @Test
  fun loaded_showsATilePerArtwork() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)

    setPickerContent()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(monaLisa)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).assertIsDisplayed()
  }

  /**
   * Checks that the artwork already used as the picture is marked as the current choice.
   *
   * Without the marker, the user cannot tell which artwork their profile already shows, and would
   * have to close the screen to find out.
   */
  @Test
  fun loaded_marksTheCurrentPicture() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(),
            photoUrl = monaLisa.imageUrl,
            photoSource = PhotoSource.ARTWORK,
        )
    )

    setPickerContent()

    composeTestRule
        .onNodeWithTag(
            ProfilePicturePickerTestTags.currentMarker(monaLisa),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  /**
   * Checks that an artwork whose image equals the provider picture is not marked.
   *
   * The picture the profile holds may be the Google one while an artwork happens to share its URL:
   * marking that tile would tell the user they had chosen a picture they never chose, and tapping
   * it would be a no-op the screen says already happened.
   */
  @Test
  fun loaded_providerOwnsTheSameUrl_marksNoTile() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(),
            photoUrl = monaLisa.imageUrl,
            photoSource = PhotoSource.PROVIDER,
        )
    )

    val viewModel = setPickerContent()

    // The picture is really in the state: without this, the absence below would also pass for a
    // profile read that never brought the picture in.
    composeTestRule.runOnIdle {
      assertEquals(monaLisa.imageUrl, viewModel.uiState.value.currentPhotoUrl)
      assertEquals(PhotoSource.PROVIDER, viewModel.uiState.value.currentPhotoSource)
    }
    composeTestRule
        .onNodeWithTag(
            ProfilePicturePickerTestTags.currentMarker(monaLisa),
            useUnmergedTree = true,
        )
        .assertDoesNotExist()
  }

  /** Checks that the title of the screen is shown in its pill, in the top bar. */
  @Test
  fun picker_showsItsTitle() {
    savedArtworksRepository.savedList = listOf(monaLisa)

    setPickerContent()

    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.TITLE)
        .assertTextContains(
            composeTestRule.activity.getString(R.string.profile_picture_picker_title),
        )
  }

  /** Checks that no bottom-navigation tab is selected: picking a picture belongs to the profile. */
  @Test
  fun picker_selectsNoTab() {
    savedArtworksRepository.savedList = listOf(monaLisa)

    setPickerContent()

    composeTestRule
        .onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Overview))
        .assertIsNotSelected()
    composeTestRule.onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Map)).assertIsNotSelected()
    composeTestRule
        .onNodeWithTag(NavigationTestTags.getTabTestTag(Tab.Profile))
        .assertIsNotSelected()
  }

  /** Checks that tapping a tile moves the marker to it, without leaving the screen. */
  @Test
  fun tileClick_marksTheChosenTile() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    // Mona Lisa starts as the picture, so the assertion below shows the marker moving rather than
    // merely appearing.
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(),
            photoUrl = monaLisa.imageUrl,
            photoSource = PhotoSource.ARTWORK,
        )
    )

    setPickerContent()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.currentMarker(guernica), useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.currentMarker(monaLisa), useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Checks that a user with no saved artwork is invited to save one, and sees no empty grid.
   *
   * The message and the absence of the grid are both asserted: an empty grid would look like a
   * broken screen rather than an invitation.
   */
  @Test
  fun empty_showsTheEmptyState() {
    setPickerContent()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.EMPTY_STATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.GRID).assertDoesNotExist()
  }

  /**
   * Checks that a failed load offers a retry, and that retrying displays the artworks.
   *
   * The error state must be recoverable: a user who opened the picker while offline has no other
   * way back than closing and reopening the screen.
   */
  @Test
  fun failure_showsTheErrorAndRetryingLoadsTheList() {
    savedArtworksRepository.loadFailure = AppException.Network()
    setPickerContent()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.LOAD_ERROR_STATE).assertIsDisplayed()

    savedArtworksRepository.loadFailure = null
    savedArtworksRepository.savedList = listOf(monaLisa)
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.RETRY_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(monaLisa)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.LOAD_ERROR_STATE)
        .assertDoesNotExist()
  }

  /**
   * Checks that tapping a tile stores that artwork as the picture, owned by the artwork.
   *
   * The source is asserted with the URL: a picture stored without it would be overwritten by the
   * provider at the next sign-in.
   */
  @Test
  fun tappingATile_storesThatArtworkAsThePicture() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    setPickerContent()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.runOnIdle {
      assertEquals(guernica.imageUrl, userRepository.storedUser(userId)?.photoUrl)
      assertEquals(PhotoSource.ARTWORK, userRepository.storedUser(userId)?.photoSource)
    }
  }

  /** Checks that the back button reports the navigation intent to its caller. */
  @Test
  fun backButton_invokesTheBackCallback() {
    var wentBack = false
    setPickerContent(onBackClick = { wentBack = true })

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()

    assertTrue(wentBack)
  }

  /**
   * Checks that the tapped tile spins until its save lands, and carries the marker afterwards.
   *
   * Without the spinner a save looks ignored: the marker only moves once the backend answered, and
   * until then every further tap is dropped.
   */
  @Test
  fun tileClick_showsASpinnerUntilTheSaveLands() {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    userRepository.writeDelays[userId] = 1_000
    setPickerContent()

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()

    composeTestRule
        .onNodeWithTag(
            ProfilePicturePickerTestTags.savingIndicator(guernica),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()

    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      userRepository.storedUser(userId)?.photoUrl == guernica.imageUrl
    }
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(
            ProfilePicturePickerTestTags.savingIndicator(guernica),
            useUnmergedTree = true,
        )
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(ProfilePicturePickerTestTags.currentMarker(guernica), useUnmergedTree = true)
        .assertIsDisplayed()
  }

  /**
   * Checks that neither the back arrow nor the system back leaves the screen during a save.
   *
   * Popping the destination clears the ViewModel and cancels the write, so the user would lose the
   * picture they just picked without being told.
   */
  @Test
  fun backWhileSaving_isIgnored() {
    savedArtworksRepository.savedList = listOf(guernica)
    userRepository.writeDelays[userId] = 1_000
    var wentBack = false
    setPickerContent(onBackClick = { wentBack = true })

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }

    composeTestRule.runOnIdle { assertFalse(wentBack) }
    // The write is still running and lands: the press was swallowed, not the save.
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      userRepository.storedUser(userId)?.photoUrl == guernica.imageUrl
    }
  }

  /** Checks that the back arrow works again once the save is over. */
  @Test
  fun backAfterTheSave_invokesTheBackCallback() {
    savedArtworksRepository.savedList = listOf(guernica)
    userRepository.writeDelays[userId] = 1_000
    var wentBack = false
    setPickerContent(onBackClick = { wentBack = true })

    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.tile(guernica)).performClick()
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      userRepository.storedUser(userId)?.photoUrl == guernica.imageUrl
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(ProfilePicturePickerTestTags.BACK_BUTTON).performClick()

    composeTestRule.runOnIdle { assertTrue(wentBack) }
  }

  /**
   * Composes the picker with a ViewModel built from the fakes of the test.
   *
   * @return the ViewModel driving the composed screen, for tests that assert on its state
   */
  private fun setPickerContent(onBackClick: () -> Unit = {}): ProfilePicturePickerViewModel {
    val viewModel =
        ProfilePicturePickerViewModel(authRepository, userRepository, savedArtworksRepository)
    composeTestRule.setContent {
      ArtistaTheme {
        ProfilePicturePickerScreen(
            onBackClick = onBackClick,
            onTabSelected = {},
            viewModel = viewModel,
        )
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
