// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import com.artista.artista.MainDispatcherRule
import com.artista.artista.R
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UsernameCache
import com.artista.artista.model.user.UsernameCacheInMemory
import com.artista.artista.utils.TEST_OTHER_PICTURE_URL
import com.artista.artista.utils.TEST_PICTURE_URL
import com.artista.artista.utils.userNamed
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
/**
 * Tests the state exposed by [UserProfileViewModel], the saving of the username for the signed-in
 * user, and the username validation rule.
 *
 * @author Timz3rr
 */
class UserProfileViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val authRepository = FakeAuthRepository()
  private val userRepository = FakeUserRepository()
  private val usernameCache = RecordingUsernameCache()
  private lateinit var viewModel: UserProfileViewModel

  private companion object {
    /** Identifier of the users built by [userNamed]. */
    const val UID = "uid-1"
    const val OTHER_UID = "uid-2"
  }

  @Before
  fun setUp() {
    viewModel = UserProfileViewModel(authRepository, userRepository, usernameCache)
  }

  /** Checks that the username stored for the signed-in user is displayed once loaded. */
  @Test
  fun signIn_displaysStoredUsername() {
    userRepository.store(userNamed("Alice"))

    signIn()

    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /** Checks that the picture stored in the profile is displayed once the profile is loaded. */
  @Test
  fun signIn_displaysStoredPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))

    signIn()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /** Checks that typing the cached name during a load does not overwrite the remote name. */
  @Test
  fun updateUsername_whenNameMatchesCacheDuringLoad_doesNotCancelLoadOrWrite() {
    usernameCache.seed(UID, "Alice")
    userRepository.store(userNamed("Carol"))
    userRepository.readDelays[UID] = 1_000

    authRepository.setAuthState(FakeAuthUser(UID))
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.updateUsername("Alice")
    runPendingCoroutines()

    assertEquals(0, userRepository.writeCount)
    assertEquals("Carol", userRepository.storedUser(UID)?.userName)
    assertEquals("Carol", viewModel.uiState.value.username)
  }

  /** Checks that the picture the provider reports is exposed, so the sheet can offer it. */
  @Test
  fun signIn_exposesTheProviderPicture() {
    userRepository.store(userNamed("Alice"))

    signInWithProviderPicture(TEST_PICTURE_URL)

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.providerPhotoUrl)
  }

  /** Checks that a profile with no picture exposes no owner either. */
  @Test
  fun signIn_withoutAStoredPicture_exposesNoOwner() {
    userRepository.store(userNamed("Alice"))

    signIn()

    assertNull(viewModel.uiState.value.photoSource)
  }

  /** Checks that using the provider picture stores it as provider-owned. */
  @Test
  fun useProviderPicture_storesTheProviderUrlWithProviderOwnership() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)

    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, userRepository.storedUser(UID)?.photoUrl)
    assertEquals(PhotoSource.PROVIDER, userRepository.storedUser(UID)?.photoSource)
  }

  /** Checks that using the provider picture updates the banner without another load. */
  @Test
  fun useProviderPicture_updatesTheBanner() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)

    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertEquals(PhotoSource.PROVIDER, viewModel.uiState.value.photoSource)
  }

  /** Checks that picking the provider picture it already is writes nothing. */
  @Test
  fun useProviderPicture_whenItIsAlreadyThePicture_writesNothing() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signInWithProviderPicture(TEST_PICTURE_URL)

    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(0, userRepository.writeCount)
  }

  /**
   * Checks that a provider write that fails is reported and leaves the previous picture displayed.
   *
   * The sheet decides which card is current from the displayed picture, so a failed write that kept
   * the optimistic value would mark the Google card as the saved choice while the store still holds
   * the artwork.
   */
  @Test
  fun useProviderPicture_whenTheWriteFails_reportsItAndKeepsThePreviousPicture() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeFailure = AppException.Network()

    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(TEST_OTHER_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertEquals(PhotoSource.ARTWORK, viewModel.uiState.value.photoSource)
    assertNotNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a provider write stopped by a sign-out repaints nothing of the user who left.
   *
   * The write ignores cancellation, as a backend may, so the failure really arrives: the point is
   * that the ViewModel stops waiting for it, so it never reaches the handler that would put the
   * previous user's picture back.
   */
  @Test
  fun useProviderPicture_whenTheSessionChangedBeforeTheWriteFails_doesNotRestoreThePicture() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    userRepository.store(User(uid = OTHER_UID, userName = "Bob", preference = UserPreference()))
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000
    // The write runs to its end even once its caller is cancelled, so the failure really arrives.
    userRepository.writesIgnoreCancellation = true
    userRepository.writeFailure = AppException.Network()

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.photoUrl)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a provider write still running when the user signs out is cancelled, not reported.
   */
  @Test
  fun signOut_whileAProviderWriteRuns_cancelsTheWrite() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    authRepository.setAuthState(null)
    runPendingCoroutines()

    // A write cancelled during its delay never reaches the backend, so nothing is left to fail.
    assertEquals(0, userRepository.writeCount)
    assertNull(viewModel.uiState.value.photoUrl)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a repeated notice of the same user leaves a picture write alone.
   *
   * The ViewModel stops its jobs whenever the session changes, so a repeat it did not filter would
   * cancel the write and drop a picture the user had just picked.
   */
  @Test
  fun useProviderPicture_whenTheSameUserIsNoticedAgain_keepsTheWriteRunning() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    authRepository.reemitAuthState()
    runPendingCoroutines()

    assertEquals(1, userRepository.writeCount)
    assertEquals(TEST_PICTURE_URL, userRepository.storedUser(UID)?.photoUrl)
  }

  /** Checks that a provider pick made while another write runs is ignored. */
  @Test
  fun useProviderPicture_whileAWriteRuns_writesOnce() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    // A profile read finishing now leaves the picture of the write alone; without the in-flight
    // guard this second pick would start another write.
    viewModel.setUser(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(1, userRepository.writeCount)
  }

  /**
   * Checks that a profile read landing during a provider write leaves the written picture alone.
   *
   * The sign-in load goes through the same method, so a read that started before the write and
   * finishes after it would otherwise undo a save that succeeded.
   */
  @Test
  fun setUser_whileAProviderWriteRuns_keepsTheSavedPicture() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.setUser(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertEquals(PhotoSource.PROVIDER, viewModel.uiState.value.photoSource)
  }

  /** Checks that a refresh finishing after the session moved on shows nothing of the old user. */
  @Test
  fun refreshPicture_afterTheSessionChanged_doesNotShowTheOldPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signIn()

    userRepository.readDelays[UID] = 1_000
    viewModel.refreshPicture()
    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.photoUrl)
  }

  /**
   * Checks that a refresh started while a provider write runs leaves the written picture alone.
   *
   * The read answers with the picture that write is replacing, so displaying it would leave the
   * banner and the sheet on a choice the store no longer holds.
   */
  @Test
  fun refreshPicture_whileAProviderWriteRuns_keepsTheWrite() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.writeDelays[UID] = 1_000

    viewModel.useProviderPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.refreshPicture()
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertEquals(PhotoSource.PROVIDER, viewModel.uiState.value.photoSource)
  }

  /**
   * Checks that a refresh which started before a provider write cannot undo it by finishing last.
   *
   * The stored picture is what the read sees; displaying it after the write would leave the banner
   * and the sheet on a choice the store no longer holds.
   */
  @Test
  fun refreshPicture_whenItFinishesAfterAProviderWrite_keepsTheSavedPicture() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signInWithProviderPicture(TEST_PICTURE_URL)
    userRepository.readDelays[UID] = 1_000

    viewModel.refreshPicture()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertEquals(PhotoSource.PROVIDER, viewModel.uiState.value.photoSource)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that the provider picture cannot be picked when the account reports none. */
  @Test
  fun useProviderPicture_withoutAProviderPhoto_doesNothing() {
    userRepository.store(
        userNamed("Alice")
            .copy(photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )
    signIn()

    viewModel.useProviderPicture()
    runPendingCoroutines()

    assertEquals(0, userRepository.writeCount)
  }

  /** Checks that refreshing the picture shows the one the picker stored. */
  @Test
  fun refreshPicture_showsTheStoredPicture() {
    userRepository.store(userNamed("Alice"))
    signIn()

    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_OTHER_PICTURE_URL))
    viewModel.refreshPicture()
    runPendingCoroutines()

    assertEquals(TEST_OTHER_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /** Checks that a failed picture refresh keeps the picture already displayed, without an error. */
  @Test
  fun refreshPicture_whenItFails_keepsTheDisplayedPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signIn()

    userRepository.readFailure = AppException.Network()
    viewModel.refreshPicture()
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that refreshing the picture never clears the username. */
  @Test
  fun refreshPicture_keepsTheUsername() {
    userRepository.store(userNamed("Alice"))
    signIn()
    val changesBeforeTheRefresh = usernameCache.modificationCount

    viewModel.refreshPicture()
    runPendingCoroutines()

    // The cache is the only path that can blank the Name card: a refresh that re-read the whole
    // profile would write the name through it again, so counting its changes tells the two apart
    // where the displayed value alone cannot.
    assertEquals(changesBeforeTheRefresh, usernameCache.modificationCount)
    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /**
   * Checks that a first sign-in, with no profile stored yet, shows the placeholder and no error.
   */
  @Test
  fun signIn_withoutStoredUser_displaysNoUsernameAndNoError() {
    signIn()

    assertNull(viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a failed load reports the message of its failure. */
  @Test
  fun signIn_whenLoadFails_showsErrorMessage() {
    userRepository.readFailure = AppException.Network()

    signIn()

    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a failed load leaves the picture empty and reports the failure through the existing
   * error message. The image itself never produces an error state of its own.
   */
  @Test
  fun signIn_whenLoadFails_keepsPictureEmptyAndReportsError() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    userRepository.readFailure = AppException.Network()

    signIn()

    assertNull(viewModel.uiState.value.photoUrl)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that signing in as another user replaces the username with theirs. */
  @Test
  fun signIn_asAnotherUser_displaysTheirUsername() {
    userRepository.store(userNamed("Alice"))
    userRepository.store(User(uid = OTHER_UID, userName = "Bob", preference = UserPreference()))

    signIn()
    signIn(OTHER_UID)

    assertEquals("Bob", viewModel.uiState.value.username)
  }

  /**
   * Checks that the picture of the user who left is cleared as soon as another user signs in, so
   * that their face never stays on screen while the new profile loads.
   */
  @Test
  fun signIn_asAnotherUser_clearsThePreviousPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    userRepository.store(User(uid = OTHER_UID, userName = "Bob", preference = UserPreference()))
    userRepository.readDelays[OTHER_UID] = 1_000
    signIn()

    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertNull(viewModel.uiState.value.photoUrl)
  }

  /**
   * Checks that a slow load of a user who signed out does not replace the username of the next user
   * when it finishes last.
   */
  @Test
  fun signIn_afterSlowLoadOfPreviousUser_keepsNewUsername() {
    userRepository.store(userNamed("Alice"))
    userRepository.store(User(uid = OTHER_UID, userName = "Bob", preference = UserPreference()))
    userRepository.readDelays[UID] = 1_000
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    // runCurrent starts each load without letting time pass, so Alice's load is still waiting
    // when she signs out and Bob signs in.
    authRepository.setAuthState(FakeAuthUser(UID))
    scheduler.runCurrent()
    authRepository.setAuthState(null)
    scheduler.runCurrent()
    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    runPendingCoroutines()

    assertEquals("Bob", viewModel.uiState.value.username)
  }

  /**
   * Checks that renaming while the profile is still loading keeps the new name, instead of the
   * stored one the load brings back when it finishes.
   */
  @Test
  fun updateUsername_whileProfileLoads_keepsNewUsername() {
    userRepository.store(userNamed("Alice"))
    userRepository.readDelays[UID] = 1_000

    // runCurrent starts the load without letting time pass, so it is still waiting when the user
    // renames.
    authRepository.setAuthState(FakeAuthUser(UID))
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals("Bob", userRepository.storedUser(UID)?.userName)
  }

  /** Checks that the friend code is the signed-in user's id, so it needs no profile to load. */
  @Test
  fun signIn_whenLoadFails_stillExposesFriendCode() {
    userRepository.readFailure = AppException.Network()

    signIn()

    assertEquals(UID, viewModel.uiState.value.friendCode)
  }

  /** Checks that signing in as another user replaces the friend code with theirs. */
  @Test
  fun signIn_asAnotherUser_exposesTheirFriendCode() {
    signIn()

    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    runPendingCoroutines()

    assertEquals(OTHER_UID, viewModel.uiState.value.friendCode)
  }

  /** Checks that signing out clears the friend code, so the share button disappears. */
  @Test
  fun signOut_clearsFriendCode() {
    signIn()

    authRepository.setAuthState(null)
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.friendCode)
  }

  /** Checks that displaying a given user also exposes their friend code. */
  @Test
  fun setUser_exposesFriendCode() {
    viewModel.setUser(userNamed("Alice"))

    assertEquals(UID, viewModel.uiState.value.friendCode)
  }

  /** Checks that signing out clears the username of the user who left. */
  @Test
  fun signOut_clearsUsername() {
    userRepository.store(userNamed("Alice"))
    signIn()

    authRepository.setAuthState(null)
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.username)
  }

  /** Checks that signing out clears the picture of the user who left, as it clears their name. */
  @Test
  fun signOut_clearsThePicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signIn()

    authRepository.setAuthState(null)
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.photoUrl)
  }

  /**
   * Checks that being signed out from the start does not clear a username already displayed, since
   * no user left.
   */
  @Test
  fun signedOutFromStart_keepsDisplayedUsername() {
    viewModel.setUser(userNamed("Alice"))

    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /** Checks that a new username is saved for the signed-in user. */
  @Test
  fun updateUsername_whenSignedIn_savesUsername() {
    userRepository.store(userNamed("Alice"))
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Bob", userRepository.storedUser(UID)?.userName)
  }

  /** Checks that saving the already stored name does not queue another write or cache update. */
  @Test
  fun updateUsername_whenNameMatchesSavedUsername_doesNotSaveAgain() {
    userRepository.store(userNamed("Alice"))
    signIn()
    val writeCount = userRepository.writeCount
    val cacheModificationCount = usernameCache.modificationCount

    viewModel.updateUsername(" Alice ")
    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals(writeCount, userRepository.writeCount)
    assertEquals(cacheModificationCount, usernameCache.modificationCount)
  }

  /** Checks that returning to the saved name replaces an in-flight rename. */
  @Test
  fun updateUsername_whenReturningToSavedName_cancelsPendingRename() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeDelays[UID] = 1_000
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    viewModel.updateUsername("Bob")
    scheduler.runCurrent()
    viewModel.updateUsername("Alice")
    runPendingCoroutines()

    assertEquals(1, userRepository.writeCount)
    assertEquals("Alice", userRepository.storedUser(UID)?.userName)
    assertEquals("Alice", usernameCache.stored(UID))
    assertNull(usernameCache.pending(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that returning to the saved name replaces reconciliation after a cold start. */
  @Test
  fun updateUsername_whenReturningToSavedNameDuringColdStart_rewritesPreviousName() {
    userRepository.store(userNamed("Alice"))
    usernameCache.seedPending(UID, "Alice", "Bob")
    signIn()
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    viewModel.updateUsername("Alice")
    runPendingCoroutines()

    assertEquals("Alice", userRepository.storedUser(UID)?.userName)
    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertNull(usernameCache.pending(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a pending rename does not stop the profile picture from loading. */
  @Test
  fun signIn_withPendingRename_stillLoadsProfilePicture() {
    userRepository.store(userNamed("Bob").copy(photoUrl = TEST_PICTURE_URL))
    usernameCache.seedPending(UID, "Alice", "Bob")
    userRepository.publishConfirmedUsername(UID, "Bob")

    signIn()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /**
   * Checks that a non-offline profile read failure during recovery is shown after reconciliation.
   */
  @Test
  fun signIn_withPendingRenameAndUnauthorizedProfileRead_showsMappedError() {
    userRepository.readFailure = AppException.Unauthorized()
    userRepository.publishConfirmedUsername(UID, "Bob")
    usernameCache.seedPending(UID, "Alice", "Bob")

    signIn()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.photoUrl)
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that an offline profile read during recovery stays silent. */
  @Test
  fun signIn_withPendingRenameAndOfflineProfileRead_showsNoError() {
    userRepository.readFailure = AppException.Network()
    userRepository.publishConfirmedUsername(UID, "Bob")
    usernameCache.seedPending(UID, "Alice", "Bob")

    signIn()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a failed sync check restores the old name and clears its pending marker. */
  @Test
  fun signIn_withPendingRenameAndSyncCheckFailure_restoresPreviousNameAndShowsSyncError() {
    userRepository.usernameSyncFailure = AppException.Unauthorized()
    usernameCache.seedPending(UID, "Alice", "Bob")

    signIn()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertNull(usernameCache.pending(UID))
    assertEquals(R.string.error_username_sync_failed, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a transient sync-check failure retains the pending rename for the next load. */
  @Test
  fun signIn_withPendingRenameAndNetworkSyncCheckFailure_keepsPendingRename() {
    userRepository.usernameSyncFailure = AppException.Network()
    usernameCache.seedPending(UID, "Alice", "Bob")

    signIn()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertNotNull(usernameCache.pending(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that saving the username keeps the other stored fields, such as the preferences. */
  @Test
  fun updateUsername_keepsStoredPreferences() {
    val preference = UserPreference(artists = listOf("VanGogh"))
    userRepository.store(userNamed("Alice").copy(preference = preference))
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(preference, userRepository.storedUser(UID)?.preference)
  }

  /** Checks that renaming the user leaves their picture on screen. */
  @Test
  fun updateUsername_keepsTheDisplayedPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /**
   * Checks that saving the username keeps the stored picture unchanged.
   *
   * @author timo-by
   */
  @Test
  fun updateUsername_keepsTheStoredPicture() {
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, userRepository.storedUser(UID)?.photoUrl)
  }

  /** Checks that the first username of a user with no stored profile creates that profile. */
  @Test
  fun updateUsername_withoutStoredUser_createsUser() {
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(
        User(uid = UID, userName = "Bob", preference = UserPreference()),
        userRepository.storedUser(UID),
    )
  }

  /** Checks that without a signed-in user the username is displayed but not saved. */
  @Test
  fun updateUsername_whenSignedOut_displaysButDoesNotSave() {
    runPendingCoroutines()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals(0, userRepository.writeCount)
  }

  /** Checks that a failed save puts the previous username back and reports the failure. */
  @Test
  fun updateUsername_whenSaveFails_restoresPreviousUsernameAndShowsError() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeFailure = AppException.Network()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that an invalid username is not saved. */
  @Test
  fun updateUsername_withInvalidName_doesNotSave() {
    userRepository.store(userNamed("Alice"))
    signIn()

    viewModel.updateUsername("Alice!")
    runPendingCoroutines()

    assertEquals(0, userRepository.writeCount)
  }

  /** Checks that the error message is removed once the screen has shown it. */
  @Test
  fun clearErrorMessage_removesErrorMessage() {
    userRepository.readFailure = AppException.Network()
    signIn()

    viewModel.clearErrorMessage()

    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that the cached name is displayed while the profile is still loading, so that a slow or
   * missing connection does not leave the placeholder on screen.
   */
  @Test
  fun signIn_displaysCachedUsernameBeforeSlowLoadFinishes() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("Alice"))
    userRepository.readDelays[UID] = 1_000

    authRepository.setAuthState(FakeAuthUser(UID))
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertEquals("Cached", viewModel.uiState.value.username)
  }

  /**
   * Checks that a cached name does not bring a picture with it: the picture is only known once the
   * profile has been read, so the screen shows its placeholder until then.
   */
  @Test
  fun signIn_withCachedUsernameButNoPictureYet_exposesNoPicture() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    userRepository.readDelays[UID] = 1_000

    authRepository.setAuthState(FakeAuthUser(UID))
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertEquals("Cached", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.photoUrl)

    runPendingCoroutines()

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /** Checks that the Firestore name replaces the cached one on screen and in the cache. */
  @Test
  fun signIn_withStoredProfile_replacesCachedUsernameAndRefreshesCache() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("Alice"))

    signIn()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
  }

  /** Checks that a profile with no name removes the outdated name from the screen and the cache. */
  @Test
  fun signIn_withProfileWithoutName_clearsCacheEntry() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed(null))

    signIn()

    assertNull(viewModel.uiState.value.username)
    assertNull(usernameCache.stored(UID))
  }

  /** Checks that a blank remote name counts as no name, as it does on the screen. */
  @Test
  fun signIn_withProfileWithBlankName_clearsCacheEntry() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("   "))

    signIn()

    assertNull(viewModel.uiState.value.username)
    assertNull(usernameCache.stored(UID))
  }

  /**
   * Checks that being offline with a cached name shows that name and no error: the user has what
   * they need on screen, so a toast at every start without connection would only be noise.
   */
  @Test
  fun signIn_whenNetworkFailsWithCachedUsername_keepsItWithoutError() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Network()

    signIn()

    assertEquals("Cached", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.errorMessageResId)
    assertEquals("Cached", usernameCache.stored(UID))
  }

  /** Checks that being offline with nothing to display still reports the failure. */
  @Test
  fun signIn_whenNetworkFailsWithoutCachedUsername_showsError() {
    userRepository.readFailure = AppException.Network()

    signIn()

    assertNull(viewModel.uiState.value.username)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a failure other than the network is reported even with a cached name, because being
   * offline is the only failure the cache is meant to hide.
   */
  @Test
  fun signIn_whenLoadFailsForAnotherReasonWithCachedUsername_showsError() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Unauthorized()

    signIn()

    assertEquals("Cached", viewModel.uiState.value.username)
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a user with no profile keeps their cached name: a rename made offline is cached
   * before its profile reaches Firestore, so a missing profile does not mean the name is wrong.
   */
  @Test
  fun signIn_withoutStoredProfile_leavesCacheAlone() {
    usernameCache.seed(UID, "Cached")

    signIn()

    assertEquals("Cached", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.errorMessageResId)
    assertEquals(0, usernameCache.modificationCount)
  }

  /**
   * Checks that the cache is written while the Firestore write is still pending. Offline,
   * Firestore's write does not complete until the connection returns, so a cache write placed after
   * it would never happen and the new name would be lost on a cold start.
   */
  @Test
  fun updateUsername_whileFirestoreWriteIsPending_writesCache() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeDelays[UID] = 1_000

    viewModel.updateUsername("Bob")
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertEquals("Alice", userRepository.storedUser(UID)?.userName)
    assertEquals("Bob", usernameCache.stored(UID))
  }

  /** Checks that a failed save puts the previous name back on screen and in the cache. */
  @Test
  fun updateUsername_whenSaveFails_rollsBackScreenAndCache() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeFailure = AppException.Network()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a failed first name removes the entry written before the save was attempted. */
  @Test
  fun updateUsername_whenSaveFailsWithNoEarlierName_clearsCacheEntry() {
    signIn()
    userRepository.writeDelays[UID] = 1_000
    userRepository.writeFailure = AppException.Network()
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    viewModel.updateUsername("Bob")
    scheduler.runCurrent()
    assertEquals("Bob", usernameCache.stored(UID))
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.username)
    assertNull(usernameCache.stored(UID))
  }

  /**
   * Checks that a failed rename goes back to a name saved by an earlier rename, not to the one
   * loaded at sign-in.
   */
  @Test
  fun updateUsername_whenSaveFailsAfterSuccessfulRename_rollsBackToThatRename() {
    userRepository.store(userNamed("Alice"))
    signIn()
    viewModel.updateUsername("Bob")
    runPendingCoroutines()
    userRepository.writeFailure = AppException.Network()

    viewModel.updateUsername("Carol")
    runPendingCoroutines()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals("Bob", usernameCache.stored(UID))
  }

  /**
   * Checks that a cached name shown after an offline start counts as the earlier name, so that a
   * failed rename does not wipe the only copy the device has. The write is refused for another
   * reason than the network, so the reported message proves the write failed, not a profile read.
   */
  @Test
  fun updateUsername_whenSaveFailsAfterOfflineStart_rollsBackToCachedUsername() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Network()
    signIn()
    userRepository.writeFailure = AppException.Unauthorized()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Cached", viewModel.uiState.value.username)
    assertEquals("Cached", usernameCache.stored(UID))
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that an offline rename succeeds when the profile is not in Firestore's local cache, so
   * that reading it fails: the rename writes only the name, without reading the profile first.
   */
  @Test
  fun updateUsername_whenProfileCannotBeRead_savesNameWithoutError() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.readFailure = AppException.Network()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals("Bob", usernameCache.stored(UID))
    assertEquals("Bob", userRepository.storedUser(UID)?.userName)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that renaming keeps the stored preferences even when the profile cannot be read, since
   * the rename must not write back a profile it never loaded.
   */
  @Test
  fun updateUsername_whenProfileCannotBeRead_keepsStoredPreferences() {
    val preference = UserPreference(artists = listOf("VanGogh"))
    userRepository.store(userNamed("Alice").copy(preference = preference))
    signIn()
    userRepository.readFailure = AppException.Network()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(
        User(uid = UID, userName = "Bob", preference = preference),
        userRepository.storedUser(UID),
    )
  }

  /**
   * Checks that the first rename of a user with no profile creates it even offline, when reading
   * the missing profile fails with a network error instead of reporting it as missing.
   */
  @Test
  fun updateUsername_whenOfflineWithoutStoredUser_createsUser() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Network()
    signIn()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(
        User(uid = UID, userName = "Bob", preference = UserPreference()),
        userRepository.storedUser(UID),
    )
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that an offline rename whose write has not completed yet stays on screen and in the
   * cache with no error: offline, Firestore's write waits for the connection instead of failing.
   */
  @Test
  fun updateUsername_offlineWhileWriteIsPending_keepsNameWithoutError() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Network()
    signIn()
    userRepository.writeDelays[UID] = 1_000

    viewModel.updateUsername("Bob")
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals("Bob", usernameCache.stored(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that an offline rename still pending when the app is closed is displayed at the next
   * start, which is still offline, from the cache.
   */
  @Test
  fun updateUsername_offlinePendingThenColdStart_displaysNewName() {
    usernameCache.seed(UID, "Cached")
    userRepository.readFailure = AppException.Network()
    signIn()
    userRepository.writeDelays[UID] = 1_000
    viewModel.updateUsername("Bob")
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    // A new ViewModel on the same cache plays the app started again while the write is pending.
    val restarted = UserProfileViewModel(authRepository, userRepository, usernameCache)
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()

    assertEquals("Bob", restarted.uiState.value.username)
    assertNull(restarted.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a refused rename from an earlier process restores the server name and reports it.
   */
  @Test
  fun signIn_afterColdStartAndRenameRefusal_restoresSavedNameAndShowsError() {
    usernameCache.seedPending(UID, "Alice", "Bob")
    userRepository.publishConfirmedUsername(UID, "Alice")

    signIn()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertNull(usernameCache.pending(UID))
    assertEquals(R.string.error_username_sync_failed, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a rename accepted after a cold start is retained without an error. */
  @Test
  fun signIn_afterColdStartAndRenameAccepted_keepsSavedNameWithoutError() {
    usernameCache.seedPending(UID, "Alice", "Bob")
    userRepository.publishConfirmedUsername(UID, "Bob")

    signIn()

    assertEquals("Bob", viewModel.uiState.value.username)
    assertEquals("Bob", usernameCache.stored(UID))
    assertNull(usernameCache.pending(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that the ViewModel replaces a pending offline rename with the newer one: one write
   * reaches the fake repository, and the second name is shown and cached, with no error. Real
   * Firestore would queue both writes and the last one wins, so `writeCount == 1` reflects the
   * ViewModel's cancellation, not Firestore's queue.
   */
  @Test
  fun updateUsername_twiceOffline_keepsOnlySecondName() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("Alice"))
    userRepository.readFailure = AppException.Network()
    signIn()
    userRepository.writeDelays[UID] = 1_000
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    viewModel.updateUsername("Bob")
    scheduler.runCurrent()
    viewModel.updateUsername("Carol")
    runPendingCoroutines()

    assertEquals(1, userRepository.writeCount)
    assertEquals("Carol", userRepository.storedUser(UID)?.userName)
    assertEquals("Carol", viewModel.uiState.value.username)
    assertEquals("Carol", usernameCache.stored(UID))
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that signing out during a pending offline rename clears the cached name of the user who
   * left, stops the ViewModel's save (the fake cancels the write before it happens) and shows no
   * error. A real Firestore write already queued stays in that user's own queue and is sent when
   * they sign in again, so this test covers the ViewModel, not Firestore's queue.
   */
  @Test
  fun signOut_duringPendingOfflineRename_clearsCacheWithoutError() {
    usernameCache.seed(UID, "Cached")
    userRepository.store(userNamed("Alice"))
    userRepository.readFailure = AppException.Network()
    signIn()
    userRepository.writeDelays[UID] = 1_000
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    viewModel.updateUsername("Bob")
    scheduler.runCurrent()
    authRepository.setAuthState(null)
    runPendingCoroutines()

    assertNull(usernameCache.stored(UID))
    assertEquals(0, userRepository.writeCount)
    assertEquals("Alice", userRepository.storedUser(UID)?.userName)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a rename refused for another reason than the network is reported to the user and
   * rolled back, since only being offline is meant to leave a rename pending silently. Firestore
   * refuses it as Unauthorized when the session of the user has expired or been revoked, or if a
   * future security rule rejects the name. An invalid name never gets here: the ViewModel ignores
   * it before writing anything.
   */
  @Test
  fun updateUsername_whenSaveIsRefused_rollsBackAndShowsError() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeFailure = AppException.Unauthorized()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a rename with nobody signed in stays in memory and leaves the cache untouched. */
  @Test
  fun updateUsername_whenSignedOut_doesNotTouchCache() {
    usernameCache.seed(UID, "Cached")
    runPendingCoroutines()

    viewModel.updateUsername("Bob")
    runPendingCoroutines()

    assertEquals(0, usernameCache.modificationCount)
    assertEquals("Cached", usernameCache.stored(UID))
  }

  /** Checks that a rename replacing a save still running is the only one written. */
  @Test
  fun updateUsername_twiceQuickly_writesOnlySecondName() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeDelays[UID] = 1_000

    // runCurrent lets the first save reach its write without letting time pass, so it is still
    // running when the second rename replaces it.
    viewModel.updateUsername("Bob")
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    viewModel.updateUsername("Carol")
    runPendingCoroutines()

    assertEquals(1, userRepository.writeCount)
    assertEquals("Carol", userRepository.storedUser(UID)?.userName)
    assertEquals("Carol", viewModel.uiState.value.username)
    assertEquals("Carol", usernameCache.stored(UID))
  }

  /**
   * Checks that a failed rename which replaced a running one goes back to the last name actually
   * saved. The name of the canceled rename never reached Firestore, so restoring it would display
   * and cache a name the backend does not have.
   */
  @Test
  fun updateUsername_whenReplacingRenameFails_restoresLastSavedUsername() {
    userRepository.store(userNamed("Alice"))
    signIn()
    userRepository.writeDelays[UID] = 1_000

    viewModel.updateUsername("Bob")
    mainDispatcherRule.testDispatcher.scheduler.runCurrent()
    userRepository.writeFailure = AppException.Network()
    viewModel.updateUsername("Carol")
    runPendingCoroutines()

    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", usernameCache.stored(UID))
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a save failing after its user signed out changes nothing for the next user: the
   * write ignores cancellation here because a backend can still report a failure once it is too
   * late to matter.
   */
  @Test
  fun signOut_duringSave_doesNotChangeNextUserState() {
    userRepository.store(userNamed("Alice"))
    userRepository.store(User(uid = OTHER_UID, userName = "Carol", preference = UserPreference()))
    signIn()
    userRepository.writeDelays[UID] = 1_000
    userRepository.writesIgnoreCancellation = true
    userRepository.writeFailure = AppException.Network()
    val scheduler = mainDispatcherRule.testDispatcher.scheduler

    viewModel.updateUsername("Bob")
    scheduler.runCurrent()
    authRepository.setAuthState(null)
    scheduler.runCurrent()
    authRepository.setAuthState(FakeAuthUser(OTHER_UID))
    runPendingCoroutines()

    assertEquals("Carol", viewModel.uiState.value.username)
    assertNull(viewModel.uiState.value.errorMessageResId)
    assertEquals("Carol", usernameCache.stored(OTHER_UID))
    assertNull(usernameCache.stored(UID))
  }

  /**
   * Checks that signing out removes the entry of the user who left, and only theirs, so that their
   * name does not remain on a shared device.
   */
  @Test
  fun signOut_clearsCacheEntryOfLeavingUser() {
    usernameCache.seed(UID, "Alice")
    usernameCache.seed(OTHER_UID, "Bob")
    userRepository.store(userNamed("Alice"))
    signIn()

    authRepository.setAuthState(null)
    runPendingCoroutines()

    assertNull(usernameCache.stored(UID))
    assertEquals("Bob", usernameCache.stored(OTHER_UID))
  }

  /** Checks that being signed out from the start clears nothing, since no user left. */
  @Test
  fun signedOutFromStart_doesNotClearCache() {
    usernameCache.seed(UID, "Alice")

    runPendingCoroutines()

    assertEquals("Alice", usernameCache.stored(UID))
    assertEquals(0, usernameCache.modificationCount)
  }

  /** Verifies that no username is displayed before a user is provided. */
  @Test
  fun initialState_hasNoUsername() {
    assertNull(viewModel.uiState.value.username)
  }

  /** Verifies that no picture is displayed before a user is provided. */
  @Test
  fun initialState_hasNoPicture() {
    assertNull(viewModel.uiState.value.photoUrl)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Verifies that the username of the provided user is exposed. */
  @Test
  fun setUser_exposesUsername() {
    viewModel.setUser(userNamed("Alice"))

    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /** Verifies that a user without a username exposes no username. */
  @Test
  fun setUser_withoutUsername_exposesNoUsername() {
    viewModel.setUser(userNamed("Alice"))
    viewModel.setUser(userNamed(null))

    assertNull(viewModel.uiState.value.username)
  }

  /** Verifies that a blank username is treated as missing so the placeholder is shown instead. */
  @Test
  fun setUser_withBlankUsername_exposesNoUsername() {
    viewModel.setUser(userNamed("   "))

    assertNull(viewModel.uiState.value.username)
  }

  /** Verifies that the picture of the provided user is exposed to the screen. */
  @Test
  fun setUser_exposesThePicture() {
    viewModel.setUser(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))

    assertEquals(TEST_PICTURE_URL, viewModel.uiState.value.photoUrl)
  }

  /** Verifies that a user without a picture exposes no picture, so the placeholder is shown. */
  @Test
  fun setUser_withoutPicture_exposesNoPicture() {
    viewModel.setUser(userNamed("Alice").copy(photoUrl = TEST_PICTURE_URL))
    viewModel.setUser(userNamed("Alice"))

    assertNull(viewModel.uiState.value.photoUrl)
  }

  /** Verifies that a blank picture link is treated as missing, as a blank username is. */
  @Test
  fun setUser_withBlankPicture_exposesNoPicture() {
    viewModel.setUser(userNamed("Alice").copy(photoUrl = "   "))

    assertNull(viewModel.uiState.value.photoUrl)
  }

  /** Verifies that providing another user replaces the previously displayed username. */
  @Test
  fun setUser_replacesPreviousUsername() {
    viewModel.setUser(userNamed("Alice"))
    viewModel.setUser(userNamed("Bob"))

    assertEquals("Bob", viewModel.uiState.value.username)
  }

  /** Verifies that a valid username replaces the placeholder. */
  @Test
  fun updateUsername_exposesNewUsername() {
    viewModel.updateUsername("Alice")

    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /** Verifies that a username entered by the user replaces the one of the provided user. */
  @Test
  fun updateUsername_replacesUsernameSetByUser() {
    viewModel.setUser(userNamed("Alice"))
    viewModel.updateUsername("Bob")

    assertEquals("Bob", viewModel.uiState.value.username)
  }

  /** Verifies that surrounding whitespace typed by mistake is not stored in the username. */
  @Test
  fun updateUsername_trimsWhitespace() {
    viewModel.updateUsername("  John Doe  ")

    assertEquals("John Doe", viewModel.uiState.value.username)
  }

  /** Verifies that an invalid username leaves the current username unchanged. */
  @Test
  fun updateUsername_withInvalidName_keepsPreviousUsername() {
    viewModel.setUser(userNamed("Alice"))
    viewModel.updateUsername("Alice!")

    assertEquals("Alice", viewModel.uiState.value.username)
  }

  /** Verifies that an invalid username does not replace the placeholder. */
  @Test
  fun updateUsername_withInvalidName_keepsPlaceholder() {
    viewModel.updateUsername("   ")

    assertNull(viewModel.uiState.value.username)
  }

  /** Verifies that the username is stored in composed form, whatever form it was typed in. */
  @Test
  fun updateUsername_storesComposedForm() {
    viewModel.updateUsername("Timothe\u0301e")

    assertEquals("Timothée", viewModel.uiState.value.username)
  }

  /** Verifies that letters, digits and spaces are accepted. */
  @Test
  fun isValidUsername_acceptsLettersDigitsAndSpaces() {
    assertTrue(isValidUsername("John Doe 42"))
  }

  /** Verifies that accented letters are accepted, so users can write their real name. */
  @Test
  fun isValidUsername_acceptsAccentedLetters() {
    assertTrue(isValidUsername("Timothée"))
  }

  /** Verifies that accents typed in decomposed form (letter + combining mark) are accepted. */
  @Test
  fun isValidUsername_acceptsDecomposedAccents() {
    assertTrue(isValidUsername("Timothe\u0301e"))
  }

  /** Verifies that a combining accent does not count as an extra character for the length limit. */
  @Test
  fun isValidUsername_countsDecomposedAccentAsOneCharacter() {
    assertTrue(isValidUsername("e\u0301".repeat(MAX_USERNAME_LENGTH)))
  }

  /** Verifies that surrounding whitespace is ignored, since it is trimmed before saving. */
  @Test
  fun isValidUsername_ignoresSurroundingWhitespace() {
    assertTrue(isValidUsername("  Alice  "))
  }

  /** Verifies that an empty or blank username is rejected. */
  @Test
  fun isValidUsername_rejectsBlankName() {
    assertFalse(isValidUsername(""))
    assertFalse(isValidUsername("   "))
  }

  /** Verifies that a username of exactly the maximum length is accepted. */
  @Test
  fun isValidUsername_acceptsMaxLength() {
    assertTrue(isValidUsername("a".repeat(MAX_USERNAME_LENGTH)))
  }

  /** Verifies that a username longer than the maximum length is rejected. */
  @Test
  fun isValidUsername_rejectsTooLongName() {
    assertFalse(isValidUsername("a".repeat(MAX_USERNAME_LENGTH + 1)))
  }

  /** Verifies that the length is measured after trimming, as the trimmed name is what is saved. */
  @Test
  fun isValidUsername_measuresLengthAfterTrimming() {
    assertTrue(isValidUsername("  " + "a".repeat(MAX_USERNAME_LENGTH) + "  "))
  }

  /** Verifies that symbols and punctuation are rejected. */
  @Test
  fun isValidUsername_rejectsSpecialCharacters() {
    assertFalse(isValidUsername("Tim_42"))
    assertFalse(isValidUsername("tim@epfl"))
    assertFalse(isValidUsername("Alice!"))
  }

  /** Verifies that tabs and line breaks are rejected: only plain spaces may separate words. */
  @Test
  fun isValidUsername_rejectsTabsAndLineBreaks() {
    assertFalse(isValidUsername("John\tDoe"))
    assertFalse(isValidUsername("John\nDoe"))
  }

  /** Verifies that the counter ignores leading spaces, which are always removed on save. */
  @Test
  fun countUsernameCharacters_ignoresLeadingSpaces() {
    assertEquals(3, countUsernameCharacters("   Bob"))
  }

  /** Verifies that trailing spaces count, so the counter moves while the user types a space. */
  @Test
  fun countUsernameCharacters_countsTrailingSpaces() {
    assertEquals(4, countUsernameCharacters("Bob "))
  }

  /** Verifies that spaces between words count, since they are kept on save. */
  @Test
  fun countUsernameCharacters_countsInnerSpaces() {
    assertEquals(8, countUsernameCharacters("John Doe"))
  }

  /** Verifies that a decomposed accent counts as one character, as in the length limit. */
  @Test
  fun countUsernameCharacters_countsDecomposedAccentAsOneCharacter() {
    assertEquals(8, countUsernameCharacters("Timothe\u0301e"))
  }

  /** Verifies that a valid username breaks no rule. */
  @Test
  fun findUsernameIssue_returnsNull_forValidName() {
    assertNull(findUsernameIssue("Timothée 42"))
    assertNull(findUsernameIssue("a".repeat(MAX_USERNAME_LENGTH)))
  }

  /** Verifies that an empty or blank name is not reported, since the user has not typed yet. */
  @Test
  fun findUsernameIssue_returnsNull_forBlankName() {
    assertNull(findUsernameIssue(""))
    assertNull(findUsernameIssue("   "))
  }

  /** Verifies that symbols, tabs and line breaks are reported as invalid characters. */
  @Test
  fun findUsernameIssue_reportsInvalidCharacters() {
    assertEquals(UsernameIssue.INVALID_CHARACTERS, findUsernameIssue("Tim_42"))
    assertEquals(UsernameIssue.INVALID_CHARACTERS, findUsernameIssue("John\tDoe"))
    assertEquals(UsernameIssue.INVALID_CHARACTERS, findUsernameIssue("John\nDoe"))
  }

  /** Verifies that a name longer than the maximum length is reported as too long. */
  @Test
  fun findUsernameIssue_reportsTooLongName() {
    assertEquals(UsernameIssue.TOO_LONG, findUsernameIssue("a".repeat(MAX_USERNAME_LENGTH + 1)))
  }

  /** Verifies that invalid characters win when both rules are broken, as removing them may help. */
  @Test
  fun findUsernameIssue_prefersInvalidCharacters_whenBothRulesAreBroken() {
    assertEquals(
        UsernameIssue.INVALID_CHARACTERS,
        findUsernameIssue("_".repeat(MAX_USERNAME_LENGTH + 1)),
    )
  }

  /** Verifies that the length is measured after trimming, like the name that is saved. */
  @Test
  fun findUsernameIssue_measuresLengthAfterTrimming() {
    assertNull(findUsernameIssue("  " + "a".repeat(MAX_USERNAME_LENGTH) + "  "))
  }

  /** Verifies that a decomposed accent counts as one character, like the name that is saved. */
  @Test
  fun findUsernameIssue_countsDecomposedAccentAsOneCharacter() {
    assertNull(findUsernameIssue("é".repeat(MAX_USERNAME_LENGTH)))
  }

  /**
   * Signs in as the user with the given identifier and lets the ViewModel load their profile.
   *
   * @param uid identifier of the user to sign in as
   */
  private fun signIn(uid: UserId = UID) {
    authRepository.setAuthState(FakeAuthUser(uid))
    runPendingCoroutines()
  }

  /**
   * Signs in as [UID] with the given picture reported by the provider, and lets the ViewModel load
   * the profile.
   *
   * @param providerPhotoUrl the picture the provider reports
   */
  private fun signInWithProviderPicture(providerPhotoUrl: String) {
    authRepository.setAuthState(FakeAuthUser(UID, photoUrl = providerPhotoUrl))
    runPendingCoroutines()
  }

  /** Runs the coroutines the ViewModel launched, such as loading or saving the profile. */
  private fun runPendingCoroutines() {
    mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
  }

  /** [UsernameCacheInMemory] that also counts the changes made through [UsernameCache]. */
  private class RecordingUsernameCache : UsernameCache {
    private val cache = UsernameCacheInMemory()

    /** Number of calls to [saveUsername] and [clearUsername]. */
    var modificationCount: Int = 0
      private set

    /**
     * Stores a name without counting as a change, to set up the state a test starts from.
     *
     * @param userId identifier of the user
     * @param username the name to store
     */
    fun seed(userId: UserId, username: String) = runBlocking {
      cache.saveUsername(userId, username)
    }

    /**
     * Reads the name currently cached for a user.
     *
     * @param userId identifier of the user
     * @return the cached name, or null if there is none
     */
    fun stored(userId: UserId): String? = runBlocking { cache.getUsername(userId) }

    /**
     * Seeds a pending rename as if the previous app process had queued it offline.
     *
     * @param userId identifier of the user
     * @param previousUsername the last name known to be saved
     * @param requestedUsername the pending name
     */
    fun seedPending(userId: UserId, previousUsername: String?, requestedUsername: String) =
        runBlocking {
          cache.savePendingRename(userId, previousUsername, requestedUsername)
        }

    /** Reads the pending rename for a user. */
    fun pending(userId: UserId) = runBlocking { cache.getPendingRename(userId) }

    override suspend fun getUsername(userId: UserId): String? = cache.getUsername(userId)

    override suspend fun saveUsername(userId: UserId, username: String) {
      modificationCount++
      cache.saveUsername(userId, username)
    }

    override suspend fun clearUsername(userId: UserId) {
      modificationCount++
      cache.clearUsername(userId)
    }

    override suspend fun getPendingRename(userId: UserId) = cache.getPendingRename(userId)

    override suspend fun savePendingRename(
        userId: UserId,
        previousUsername: String?,
        requestedUsername: String,
    ) {
      modificationCount++
      cache.savePendingRename(userId, previousUsername, requestedUsername)
    }

    override suspend fun resolvePendingRename(userId: UserId, username: String?) {
      modificationCount++
      cache.resolvePendingRename(userId, username)
    }
  }
}
