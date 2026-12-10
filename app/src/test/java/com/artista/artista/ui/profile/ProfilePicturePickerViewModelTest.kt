// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import androidx.lifecycle.ViewModel
import com.artista.artista.MainDispatcherRule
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
import com.artista.artista.utils.TEST_OTHER_PICTURE_URL
import com.artista.artista.utils.TEST_PICTURE_URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests for [ProfilePicturePickerViewModel].
 *
 * Drives the ViewModel through the fakes of the authentication, user and saved-artwork
 * repositories: what the picker offers, what it writes when an artwork is chosen, what it forgets
 * on sign-out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePicturePickerViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val userId = "user-1"

  private lateinit var authRepository: FakeAuthRepository
  private lateinit var userRepository: FakeUserRepository
  private lateinit var savedArtworksRepository: FakeSavedArtworksRepository
  private lateinit var viewModel: ProfilePicturePickerViewModel

  private val monaLisa = artwork("monaLisa", "Mona Lisa", "https://example.test/mona-lisa.jpg")
  private val guernica = artwork("guernica", "Guernica", "https://example.test/guernica.jpg")
  private val headlessStatue = artwork("headlessStatue", "Headless Statue", imageUrl = null)

  @Before
  fun setUp() {
    authRepository = FakeAuthRepository(FakeAuthUser(uid = userId, photoUrl = TEST_PICTURE_URL))
    userRepository = FakeUserRepository()
    savedArtworksRepository = FakeSavedArtworksRepository()
  }

  /** Checks that the picker offers the artworks the user saved, in the order they are stored. */
  @Test
  fun start_loadsTheSavedArtworks() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)

    startPicker()

    assertEquals(listOf(monaLisa, guernica), viewModel.uiState.value.artworks)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  /**
   * Checks that the picker knows which picture the profile holds and what set it.
   *
   * The same artwork may be the picture or simply a picture the provider happens to report, so the
   * screen cannot mark the current choice from the URL alone.
   */
  @Test
  fun start_exposesTheCurrentPictureAndItsOwner() = runTest {
    userRepository.store(pictureOwnedByAnArtwork())

    startPicker()

    assertEquals(TEST_OTHER_PICTURE_URL, viewModel.uiState.value.currentPhotoUrl)
    assertEquals(PhotoSource.ARTWORK, viewModel.uiState.value.currentPhotoSource)
  }

  /** Checks that a profile with no picture exposes no owner either. */
  @Test
  fun start_withoutAPicture_exposesNoPictureAndNoOwner() = runTest {
    userRepository.store(User(uid = userId, preference = UserPreference()))

    startPicker()

    assertNull(viewModel.uiState.value.currentPhotoUrl)
    assertNull(viewModel.uiState.value.currentPhotoSource)
  }

  /** Checks that a blank picture URL is no picture: it has nothing to display and no owner. */
  @Test
  fun start_withABlankPictureUrl_exposesNoPictureAndNoOwner() = runTest {
    userRepository.store(User(uid = userId, photoUrl = "   ", preference = UserPreference()))

    startPicker()

    assertNull(viewModel.uiState.value.currentPhotoUrl)
    assertNull(viewModel.uiState.value.currentPhotoSource)
  }

  /**
   * Checks that a user whose profile document does not exist yet is not reported as a failure.
   *
   * The picker opens on the first sign-in of an account whose profile is still being created, so a
   * missing document is a user who set no picture, not a load that went wrong.
   */
  @Test
  fun start_whenTheProfileIsMissing_offersNoPicture() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)

    startPicker()

    val state = viewModel.uiState.value
    assertNull(state.currentPhotoUrl)
    assertNull(state.currentPhotoSource)
    assertFalse(state.hasLoadFailed)
    assertEquals(listOf(monaLisa), state.artworks)
  }

  /** Checks that an artwork without an image is not offered: it holds no picture to store. */
  @Test
  fun start_withArtworksWithoutImages_hidesThem() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa, headlessStatue)

    startPicker()

    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
  }

  /** Checks that an artwork whose image is blank is hidden like one without an image. */
  @Test
  fun start_withABlankArtworkImage_hidesIt() = runTest {
    savedArtworksRepository.savedList =
        listOf(monaLisa, artwork("blankImage", "Blank Image", imageUrl = "   "))

    startPicker()

    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
  }

  /** Checks that no saved artwork is an empty picker, not a failure. */
  @Test
  fun start_withNoSavedArtwork_isEmpty() = runTest {
    startPicker()

    assertTrue(viewModel.uiState.value.isEmpty)
    assertFalse(viewModel.uiState.value.hasLoadFailed)
  }

  /**
   * Checks that a picker is empty only once it has loaded, succeeded, and found nothing.
   *
   * A spinner and a failure both show no artwork, so without these the screen would invite the user
   * to save one while it is still loading or after a failure.
   */
  @Test
  fun isEmpty_whenLoadingFailedOrFilled_isFalse() {
    assertFalse(ProfilePicturePickerUiState(isLoading = true).isEmpty)
    assertFalse(ProfilePicturePickerUiState(isLoading = false, hasLoadFailed = true).isEmpty)
    assertFalse(
        ProfilePicturePickerUiState(isLoading = false, artworks = listOf(monaLisa)).isEmpty,
    )
    assertTrue(ProfilePicturePickerUiState(isLoading = false).isEmpty)
  }

  /** Checks that a load that cannot reach the backend reports it in the app's own vocabulary. */
  @Test
  fun start_onNetworkFailure_reportsTheNetworkMessage() = runTest {
    savedArtworksRepository.loadFailure = AppException.Network()

    startPicker()

    assertEquals(R.string.error_network, viewModel.uiState.value.loadErrorMessageResId)
    assertTrue(viewModel.uiState.value.hasLoadFailed)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Checks that an unexpected failure is reported as unknown instead of taking the screen down. */
  @Test
  fun start_onUnexpectedFailure_reportsTheUnknownMessage() = runTest {
    savedArtworksRepository.loadFailure = IllegalStateException("Simulated failure")

    startPicker()

    assertEquals(R.string.error_unknown, viewModel.uiState.value.loadErrorMessageResId)
    assertTrue(viewModel.uiState.value.hasLoadFailed)
  }

  /**
   * Checks that picking an artwork stores its image as the picture, as a picture the user chose.
   *
   * The owner is asserted next to the URL because it is what keeps the choice from being replaced
   * at the next sign-in.
   */
  @Test
  fun select_storesTheArtworkPicture() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    startPicker()

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    val stored = userRepository.storedUser(userId)
    assertEquals(monaLisa.imageUrl, stored?.photoUrl)
    assertEquals(PhotoSource.ARTWORK, stored?.photoSource)
    // The screen marks the chosen tile from the state, not from the repository: without these two
    // the marker would never move and the suite would still pass.
    assertEquals(monaLisa.imageUrl, viewModel.uiState.value.currentPhotoUrl)
    assertEquals(PhotoSource.ARTWORK, viewModel.uiState.value.currentPhotoSource)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /**
   * Checks that a write that succeeded notifies the screen, which is what the profile reads.
   *
   * Without it the profile would either keep the old picture or read the profile on every visit.
   */
  @Test
  fun select_whenTheWriteSucceeds_notifiesASavedPicture() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    startPicker()
    var saves = 0
    val collector = launch { viewModel.pictureSaves.collect { saves++ } }

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    collector.cancel()
    assertEquals(1, saves)
  }

  /** Checks that a failed write notifies nothing: the profile still holds the stored picture. */
  @Test
  fun select_whenTheWriteFails_notifiesNothing() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    userRepository.writeFailure = AppException.Network()
    startPicker()
    var saves = 0
    val collector = launch { viewModel.pictureSaves.collect { saves++ } }

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    collector.cancel()
    assertEquals(0, saves)
  }

  /** Checks that picking an artwork leaves the name and the preferences alone. */
  @Test
  fun select_keepsNameAndPreferences() = runTest {
    val preference = UserPreference(artists = listOf("VanGogh"), type = listOf("Painting"))
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, userName = "Alice", preference = preference))
    startPicker()

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    val stored = userRepository.storedUser(userId)
    assertEquals("Alice", stored?.userName)
    assertEquals(preference, stored?.preference)
  }

  /** Checks that picking the artwork already displayed as the picture writes nothing. */
  @Test
  fun select_theCurrentArtwork_writesNothing() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(pictureOwnedByAnArtwork())
    startPicker()

    viewModel.selectArtwork(monaLisa.copy(imageUrl = TEST_OTHER_PICTURE_URL))
    advanceUntilIdle()

    assertEquals(0, userRepository.writeCount)
  }

  /**
   * Checks that an artwork holding no picture, or only a blank one, is never written.
   *
   * Storing a blank URL would replace the picture the user has with nothing to display.
   */
  @Test
  fun select_withoutAPicture_writesNothing() = runTest {
    userRepository.store(User(uid = userId, preference = UserPreference()))
    startPicker()

    viewModel.selectArtwork(headlessStatue)
    viewModel.selectArtwork(artwork("blankImage", "Blank Image", imageUrl = "   "))
    advanceUntilIdle()

    assertEquals(0, userRepository.writeCount)
    assertNull(viewModel.uiState.value.currentPhotoUrl)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Checks that a pick made while nobody is signed in is dropped instead of written. */
  @Test
  fun select_whenSignedOut_writesNothing() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    startPicker()
    authRepository.setAuthState(null)
    advanceUntilIdle()

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    assertEquals(0, userRepository.writeCount)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Checks that a failed pick keeps the stored picture and reports the failure. */
  @Test
  fun select_onFailure_keepsTheStoredPicture() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(pictureOwnedByAnArtwork())
    userRepository.writeFailure = AppException.Network("offline")
    startPicker()

    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    assertEquals(TEST_OTHER_PICTURE_URL, userRepository.storedUser(userId)?.photoUrl)
    // The marker stays on the picture the user already had, not on the one that failed to save.
    assertEquals(TEST_OTHER_PICTURE_URL, viewModel.uiState.value.currentPhotoUrl)
    assertEquals(PhotoSource.ARTWORK, viewModel.uiState.value.currentPhotoSource)
    assertFalse(viewModel.uiState.value.isSaving)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that clearing the error of a failed pick removes the message and nothing else. */
  @Test
  fun clearError_afterAFailedPick_removesOnlyTheMessage() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(pictureOwnedByAnArtwork())
    userRepository.writeFailure = AppException.Network("offline")
    startPicker()
    viewModel.selectArtwork(monaLisa)
    advanceUntilIdle()

    viewModel.clearErrorMessage()

    val state = viewModel.uiState.value
    assertNull(state.errorMessageResId)
    assertEquals(TEST_OTHER_PICTURE_URL, state.currentPhotoUrl)
    assertEquals(PhotoSource.ARTWORK, state.currentPhotoSource)
    assertFalse(state.isSaving)
  }

  /**
   * Checks that a second pick made while the first is written is ignored.
   *
   * Two writes racing could leave the first choice stored while the screen shows the second.
   */
  @Test
  fun select_whileSaving_ignoresTheSecondPick() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    userRepository.writeDelays[userId] = 1_000
    startPicker()

    viewModel.selectArtwork(monaLisa)
    runCurrent()
    viewModel.selectArtwork(guernica)
    advanceUntilIdle()

    assertEquals(1, userRepository.writeCount)
    assertEquals(monaLisa.imageUrl, userRepository.storedUser(userId)?.photoUrl)
  }

  /**
   * Checks that the picker names the artwork being written while its save runs.
   *
   * The screen spins that tile from this field: without it a tap would look ignored until the
   * marker moves.
   */
  @Test
  fun select_whileSaving_exposesTheArtworkBeingWritten() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa, guernica)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    userRepository.writeDelays[userId] = 1_000
    startPicker()

    viewModel.selectArtwork(guernica)
    runCurrent()

    assertEquals(guernica.uid, viewModel.uiState.value.savingArtworkUid)
    assertTrue(viewModel.uiState.value.isSaving)

    advanceUntilIdle()

    assertNull(viewModel.uiState.value.savingArtworkUid)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  /** Checks that a failed write stops naming an artwork, so that no tile spins once it is over. */
  @Test
  fun select_onFailure_stopsNamingTheArtworkBeingWritten() = runTest {
    savedArtworksRepository.savedList = listOf(guernica)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    userRepository.writeFailure = AppException.Network("offline")
    startPicker()

    viewModel.selectArtwork(guernica)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertNull(state.savingArtworkUid)
    assertFalse(state.isSaving)
  }

  /**
   * Checks that a load overtaken by a newer one cannot replace the newer list.
   *
   * A user who refreshes before the first answer arrives would otherwise see an older list win.
   */
  @Test
  fun refresh_whenAStaleLoadFinishesLate_keepsTheNewerList() = runTest {
    val olderLoad = CompletableDeferred<List<Artwork>>()
    val newerLoad = CompletableDeferred<List<Artwork>>()
    savedArtworksRepository.pendingLoads += listOf(olderLoad, newerLoad)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    startPicker()

    viewModel.refresh()
    newerLoad.complete(listOf(guernica))
    olderLoad.complete(listOf(monaLisa))
    advanceUntilIdle()

    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)
  }

  /** Checks that refreshing while nobody is signed in starts no load at all. */
  @Test
  fun refresh_whenSignedOut_loadsNothing() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    startPicker()
    authRepository.setAuthState(null)
    advanceUntilIdle()
    val readsAfterSignOut = userRepository.readCount

    viewModel.refresh()
    advanceUntilIdle()

    assertEquals(readsAfterSignOut, userRepository.readCount)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /**
   * Checks that the backend notifying the same user again does not reload the picker.
   *
   * A repeat would cancel an in-flight save and reload the old picture, dropping a pick the user
   * just made. The read is the cost the reload pays, so counting reads proves the reload is gone.
   */
  @Test
  fun start_withRepeatedAuthEmissionsOfSameUser_loadsOnce() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(pictureOwnedByAnArtwork())
    startPicker()

    repeat(3) { authRepository.reemitAuthState() }
    advanceUntilIdle()

    assertEquals(1, userRepository.readCount)
    assertEquals(TEST_OTHER_PICTURE_URL, viewModel.uiState.value.currentPhotoUrl)
  }

  /**
   * Checks that a signed-out cold start finishes instead of spinning.
   *
   * The guard that ignores a repeated user must not swallow the first signed-out notification: both
   * the missing user and the missing identifier are null.
   */
  @Test
  fun start_whenSignedOut_doesNotLoad() = runTest {
    authRepository.setAuthState(null)

    startPicker()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(0, userRepository.readCount)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /**
   * Checks that signing out empties the picker.
   *
   * On a shared phone the grid would otherwise offer one person's artworks to whoever signs in
   * next.
   */
  @Test
  fun signOut_clearsThePicker() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(pictureOwnedByAnArtwork())
    startPicker()

    authRepository.setAuthState(null)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.artworks.isEmpty())
    assertNull(state.currentPhotoUrl)
    assertNull(state.currentPhotoSource)
    assertFalse(state.isLoading)
  }

  /**
   * Checks that a pick still being written when the user signs out is cancelled, not reported.
   *
   * A write landing after the session ended could set a picture for an account nobody is looking
   * at. A write already committed to the backend cannot be recalled; what the ViewModel guarantees
   * is that it stops waiting and reports nothing.
   */
  @Test
  fun signOut_whileSaving_cancelsTheWrite() = runTest {
    savedArtworksRepository.savedList = listOf(monaLisa)
    userRepository.store(User(uid = userId, preference = UserPreference()))
    userRepository.writeDelays[userId] = 1_000
    startPicker()

    viewModel.selectArtwork(monaLisa)
    runCurrent()
    authRepository.setAuthState(null)
    advanceUntilIdle()

    assertEquals(0, userRepository.writeCount)
    assertNull(userRepository.storedUser(userId)?.photoUrl)
    // The picker forgets the write it dropped: a tile left spinning would report a save that is
    // never going to land.
    assertNull(viewModel.uiState.value.savingArtworkUid)
  }

  // ---- Factory ----

  // Only meant for coverage: the factory is boilerplate with no behavior of its own.
  /** Verifies that the factory creates the ViewModel it is meant for. */
  @Test
  fun provideFactory_createsProfilePicturePickerViewModel() {
    val factory =
        ProfilePicturePickerViewModel.provideFactory(
            authRepository,
            userRepository,
            savedArtworksRepository,
        )

    assertNotNull(factory.create(ProfilePicturePickerViewModel::class.java))
  }

  /** Verifies that the factory refuses a ViewModel class it does not build. */
  @Test
  fun provideFactory_forUnknownViewModelClass_throws() {
    val factory =
        ProfilePicturePickerViewModel.provideFactory(
            authRepository,
            userRepository,
            savedArtworksRepository,
        )

    assertThrows(IllegalArgumentException::class.java) {
      factory.create(OtherViewModel::class.java)
    }
  }

  /** Creates the ViewModel under test with the fakes, and lets its first load finish. */
  private fun TestScope.startPicker() {
    viewModel =
        ProfilePicturePickerViewModel(authRepository, userRepository, savedArtworksRepository)
    advanceUntilIdle()
  }

  /** Builds a stored profile whose picture was set by an artwork. */
  private fun pictureOwnedByAnArtwork(): User =
      User(
          uid = userId,
          userName = "Alice",
          preference = UserPreference(),
          photoUrl = TEST_OTHER_PICTURE_URL,
          photoSource = PhotoSource.ARTWORK,
      )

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

  /** A ViewModel the picker's factory does not build, used to check that it refuses one. */
  private class OtherViewModel : ViewModel()
}
