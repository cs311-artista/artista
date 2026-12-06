// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import com.artista.artista.MainDispatcherRule
import com.artista.artista.R
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.friends.FriendRepository
import com.artista.artista.model.friends.FriendRepositoryLocal
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepositoryLocal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests for [FriendListViewModel].
 *
 * @author hixeum
 */
class FriendListViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val userRepository = FakeUserRepository()
  private val friendRepository = RecordingFriendRepository()
  private lateinit var viewModel: FriendListViewModel

  @Before
  fun setUp() {
    userRepository.store(OWN_USER)
    userRepository.store(OTHER_USER)
    userRepository.store(THIRD_USER)
    createViewModel()
  }

  /** Checks that the friends are loading right after the screen opens. */
  @Test
  fun init_isLoadingFriends() {
    assertEquals(FriendsList.Loading, friendsList())
  }

  /** Checks that a user without friends gets an empty list, for the empty message. */
  @Test
  fun init_withoutFriends_loadsAnEmptyList() {
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(emptyList()), friendsList())
  }

  /** Checks that the friends are loaded with their profiles, the most recently added first. */
  @Test
  fun init_loadsFriendsWithTheirProfilesNewestFirst() {
    friendRepository.friends += listOf(OTHER_ID, THIRD_ID)
    createViewModel()

    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(THIRD_USER, OTHER_USER)), friendsList())
  }

  /** Checks that the order is kept even when a profile that comes first takes longer to load. */
  @Test
  fun init_withSlowProfile_keepsTheOrder() {
    friendRepository.friends += listOf(OTHER_ID, THIRD_ID)
    userRepository.readDelays[THIRD_ID] = 1_000
    createViewModel()

    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(THIRD_USER, OTHER_USER)), friendsList())
  }

  /** Checks that a friend whose profile no longer exists is left out, not shown empty. */
  @Test
  fun init_withDeletedFriend_leavesThemOut() {
    friendRepository.friends += listOf(OTHER_ID, "deleted-user")
    createViewModel()

    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a stored friend id that cannot be a user id is left out like a deleted friend,
   * rather than failing the whole list.
   */
  @Test
  fun init_withInvalidFriendId_leavesItOut() {
    // The local repository checks ids like Firestore does, unlike the fake.
    val validatingUserRepository = UserRepositoryLocal()
    runBlocking { validatingUserRepository.createUser(OTHER_USER) }
    friendRepository.friends += listOf(OTHER_ID, "not/a/user/id")
    viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            validatingUserRepository,
            friendRepository,
        )

    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a failed load puts the list in error and shows why. */
  @Test
  fun init_whenFriendsCannotBeLoaded_showsError() {
    friendRepository.getFailure = AppException.Network()
    createViewModel()

    runPendingCoroutines()

    assertEquals(FriendsList.Error, friendsList())
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a profile failing to load for another reason than deletion fails the list. */
  @Test
  fun init_whenAProfileCannotBeLoaded_showsError() {
    friendRepository.friends += OTHER_ID
    userRepository.readFailure = AppException.Network()
    createViewModel()

    runPendingCoroutines()

    assertEquals(FriendsList.Error, friendsList())
  }

  /** Checks that loading again after a failure, e.g. back online, shows the friends. */
  @Test
  fun loadFriends_afterError_retries() {
    friendRepository.friends += OTHER_ID
    friendRepository.getFailure = AppException.Network()
    createViewModel()
    runPendingCoroutines()

    friendRepository.getFailure = null
    viewModel.loadFriends()
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
  }

  /** Checks that a friend added by code shows up first in the list, without loading it again. */
  @Test
  fun addFoundUser_putsTheNewFriendFirstInTheList() {
    friendRepository.friends += THIRD_ID
    createViewModel()
    submit(OTHER_ID)
    val readsBefore = userRepository.readCount

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER, THIRD_USER)), friendsList())
    assertEquals(readsBefore, userRepository.readCount)
  }

  /** Checks that a friend added while the list is still loading is not left out of it. */
  @Test
  fun addFoundUser_whileListLoading_showsTheNewFriend() {
    friendRepository.getGate = CompletableDeferred()
    createViewModel()
    submit(OTHER_ID)

    viewModel.addFoundUser()
    runPendingCoroutines()
    friendRepository.getGate?.complete(Unit)
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
  }

  /** Checks that adding a friend leaves a list in error as it is, for the retry to load it. */
  @Test
  fun addFoundUser_whenListInError_keepsTheError() {
    friendRepository.getFailure = AppException.Network()
    createViewModel()
    submit(OTHER_ID)

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(FriendsList.Error, friendsList())
  }

  /** Checks that a code of another user finds them, with the add button. */
  @Test
  fun submitCode_ofAnotherUser_findsThemAddable() {
    submit(OTHER_ID)

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = true), result())
  }

  /** Checks that spaces around a pasted code are ignored. */
  @Test
  fun submitCode_withSpaces_findsTheUser() {
    submit("  $OTHER_ID \n")

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = true), result())
  }

  /** Checks that a code nobody has is reported as not found, without an error message. */
  @Test
  fun submitCode_unknown_isNotFound() {
    submit("unknown-user")

    assertEquals(FriendCodeResult.NotFound, result())
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a code that cannot be a user id is reported as not found too. */
  @Test
  fun submitCode_invalid_isNotFound() {
    userRepository.readFailure = AppException.InvalidInput("Invalid user id")

    submit("abc/def")

    assertEquals(FriendCodeResult.NotFound, result())
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that the signed-in user's own code finds them, without the add button. */
  @Test
  fun submitCode_ownCode_cannotBeAdded() {
    submit(OWN_ID)

    assertEquals(FriendCodeResult.Found(OWN_USER, canAdd = false), result())
  }

  /** Checks that someone already a friend is found without the add button. */
  @Test
  fun submitCode_ofFriend_cannotBeAdded() {
    friendRepository.friends += OTHER_ID

    submit(OTHER_ID)

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = false), result())
  }

  /** Checks that a blank code clears the result instead of looking anything up. */
  @Test
  fun submitCode_blank_clearsTheResult() {
    submit(OTHER_ID)

    submit("   ")

    assertEquals(FriendCodeResult.None, result())
  }

  /** Checks that the result is loading while the code is looked up. */
  @Test
  fun submitCode_whileLookingUp_isLoading() {
    viewModel.submitCode(OTHER_ID)

    assertEquals(FriendCodeResult.Loading, result())
  }

  /** Checks that a failed lookup, e.g. offline, shows an error and no result. */
  @Test
  fun submitCode_whenLookupFails_showsError() {
    userRepository.readFailure = AppException.Network()

    submit(OTHER_ID)

    assertEquals(FriendCodeResult.None, result())
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a lookup whose friend check fails, e.g. because the session expired, shows the
   * error and no result, rather than the user with a wrong add button.
   */
  @Test
  fun submitCode_whenFriendCheckFails_showsError() {
    friendRepository.isFriendFailure = AppException.Unauthorized()

    submit(OTHER_ID)

    assertEquals(FriendCodeResult.None, result())
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a lookup failing with something else than an [AppException], e.g. a bug or an error
   * a repository does not translate, shows the unknown error instead of crashing the app.
   */
  @Test
  fun submitCode_whenLookupFailsUnexpectedly_showsUnknownError() {
    userRepository.readFailure = IllegalStateException("Unexpected")

    submit(OTHER_ID)

    assertEquals(FriendCodeResult.None, result())
    assertEquals(R.string.error_unknown, viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that clearing the code forgets the result. */
  @Test
  fun clearCode_forgetsTheResult() {
    submit(OTHER_ID)

    viewModel.clearCode()

    assertEquals(FriendCodeResult.None, result())
  }

  /** Checks that adding the user found stores them and hides the add button. */
  @Test
  fun addFoundUser_addsThemAndHidesTheButton() {
    submit(OTHER_ID)

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertTrue(OTHER_ID in friendRepository.friends)
    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = false), result())
    assertFalse(viewModel.uiState.value.isAdding)
  }

  /** Checks that a failed add keeps the add button, so the user can try again, and shows why. */
  @Test
  fun addFoundUser_whenAddFails_keepsTheButtonAndShowsError() {
    submit(OTHER_ID)
    friendRepository.addFailure = AppException.Network()

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = true), result())
    assertFalse(viewModel.uiState.value.isAdding)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that an add failing with something else than an [AppException] keeps the add button and
   * shows the unknown error instead of crashing the app.
   */
  @Test
  fun addFoundUser_whenAddFailsUnexpectedly_keepsTheButtonAndShowsUnknownError() {
    submit(OTHER_ID)
    friendRepository.addFailure = IllegalStateException("Unexpected")

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = true), result())
    assertFalse(viewModel.uiState.value.isAdding)
    assertEquals(R.string.error_unknown, viewModel.uiState.value.errorMessageResId)
  }

  /**
   * Checks that a user found to be a friend already when adding, e.g. added from another device
   * meanwhile, is shown as added, without an error.
   */
  @Test
  fun addFoundUser_whenAlreadyAFriend_hidesTheButtonWithoutError() {
    submit(OTHER_ID)
    friendRepository.addFailure = AppException.AlreadyExists()

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = false), result())
    assertFalse(viewModel.uiState.value.isAdding)
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that the button cannot add the same user twice while the first add is running. */
  @Test
  fun addFoundUser_whileAdding_addsOnce() {
    submit(OTHER_ID)
    friendRepository.addGate = CompletableDeferred()

    viewModel.addFoundUser()
    runPendingCoroutines()
    assertTrue(viewModel.uiState.value.isAdding)
    viewModel.addFoundUser()
    friendRepository.addGate?.complete(Unit)
    runPendingCoroutines()

    assertEquals(1, friendRepository.addCount)
  }

  /** Checks that the user's own code cannot be added, even if the button were tapped. */
  @Test
  fun addFoundUser_ownCode_addsNothing() {
    submit(OWN_ID)

    viewModel.addFoundUser()
    runPendingCoroutines()

    assertEquals(0, friendRepository.addCount)
  }

  /** Checks that an add finishing after another code was submitted leaves the new result alone. */
  @Test
  fun addFoundUser_finishingAfterNewCode_keepsTheNewResult() {
    submit(OTHER_ID)
    friendRepository.addGate = CompletableDeferred()
    viewModel.addFoundUser()
    runPendingCoroutines()

    submit("unknown-user")
    friendRepository.addGate?.complete(Unit)
    runPendingCoroutines()

    assertEquals(FriendCodeResult.NotFound, result())
  }

  /** Checks that edit mode starts when there are friends to edit. */
  @Test
  fun startEditing_withFriends_entersEditMode() {
    loadWithFriends(OTHER_ID)

    viewModel.startEditing()

    assertTrue(viewModel.uiState.value.isEditing)
  }

  /** Checks that edit mode does not start without friends, as there is nothing to edit. */
  @Test
  fun startEditing_withoutFriends_doesNothing() {
    runPendingCoroutines()

    viewModel.startEditing()

    assertFalse(viewModel.uiState.value.isEditing)
  }

  /** Checks that leaving edit mode drops a confirmation still asked. */
  @Test
  fun stopEditing_leavesEditModeAndDropsTheConfirmation() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.stopEditing()

    assertFalse(viewModel.uiState.value.isEditing)
    assertNull(viewModel.uiState.value.pendingRemoval)
  }

  /** Checks that a removal cannot be asked outside edit mode, where no remove button shows. */
  @Test
  fun requestRemoval_outsideEditMode_doesNothing() {
    loadWithFriends(OTHER_ID)

    viewModel.requestRemoval(OTHER_USER)

    assertNull(viewModel.uiState.value.pendingRemoval)
  }

  /** Checks that asking to remove a friend waits for confirmation before removing anything. */
  @Test
  fun requestRemoval_asksForConfirmation() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()

    viewModel.requestRemoval(OTHER_USER)
    runPendingCoroutines()

    assertEquals(OTHER_USER, viewModel.uiState.value.pendingRemoval)
    assertEquals(0, friendRepository.removeCount)
  }

  /** Checks that cancelling keeps the friend and stays in edit mode. */
  @Test
  fun cancelRemoval_keepsTheFriend() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.cancelRemoval()
    runPendingCoroutines()

    assertNull(viewModel.uiState.value.pendingRemoval)
    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
    assertTrue(viewModel.uiState.value.isEditing)
    assertEquals(0, friendRepository.removeCount)
  }

  /** Checks that a confirmed removal removes the friend and keeps edit mode for the others. */
  @Test
  fun confirmRemoval_removesTheFriend() {
    loadWithFriends(OTHER_ID, THIRD_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(THIRD_USER)), friendsList())
    assertFalse(OTHER_ID in friendRepository.friends)
    assertNull(viewModel.uiState.value.pendingRemoval)
    assertFalse(viewModel.uiState.value.isRemoving)
    assertTrue(viewModel.uiState.value.isEditing)
  }

  /** Checks that a code result showing the removed friend offers to add them again. */
  @Test
  fun confirmRemoval_ofFriendShownByCode_offersToAddThemAgain() {
    createViewModel()
    submit(OTHER_ID)
    viewModel.addFoundUser()
    runPendingCoroutines()
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(FriendCodeResult.Found(OTHER_USER, canAdd = true), result())
  }

  /** Checks that removing a friend leaves a code result showing someone else as it is. */
  @Test
  fun confirmRemoval_ofAnotherFriend_keepsTheCodeResult() {
    loadWithFriends(OTHER_ID, THIRD_ID)
    submit(THIRD_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(FriendCodeResult.Found(THIRD_USER, canAdd = false), result())
  }

  /** Checks that the friend stays on the list until the removal is stored. */
  @Test
  fun confirmRemoval_keepsTheFriendUntilStored() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)
    friendRepository.removeGate = CompletableDeferred()

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertTrue(viewModel.uiState.value.isRemoving)
    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
  }

  /** Checks that a failed removal keeps the friend and shows why. */
  @Test
  fun confirmRemoval_whenRemovalFails_keepsTheFriendAndShowsError() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)
    friendRepository.removeFailure = AppException.Network()

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(listOf(OTHER_USER)), friendsList())
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
    assertNull(viewModel.uiState.value.pendingRemoval)
    assertFalse(viewModel.uiState.value.isRemoving)
  }

  /** Checks that removing the last friend ends edit mode, as nothing is left to edit. */
  @Test
  fun confirmRemoval_ofTheLastFriend_endsEditMode() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(FriendsList.Loaded(emptyList()), friendsList())
    assertFalse(viewModel.uiState.value.isEditing)
  }

  /** Checks that confirming twice while the removal runs removes once. */
  @Test
  fun confirmRemoval_twice_removesOnce() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)
    friendRepository.removeGate = CompletableDeferred()

    viewModel.confirmRemoval()
    runPendingCoroutines()
    viewModel.confirmRemoval()
    friendRepository.removeGate?.complete(Unit)
    runPendingCoroutines()

    assertEquals(1, friendRepository.removeCount)
  }

  /** Checks that a removal already running is neither cancelled nor hidden by leaving edit mode. */
  @Test
  fun stopEditingAndCancel_whileRemoving_keepTheRemovalRunning() {
    loadWithFriends(OTHER_ID, THIRD_ID)
    viewModel.startEditing()
    viewModel.requestRemoval(OTHER_USER)
    friendRepository.removeGate = CompletableDeferred()
    viewModel.confirmRemoval()
    runPendingCoroutines()

    viewModel.cancelRemoval()
    viewModel.stopEditing()
    assertEquals(OTHER_USER, viewModel.uiState.value.pendingRemoval)

    friendRepository.removeGate?.complete(Unit)
    runPendingCoroutines()
    assertEquals(FriendsList.Loaded(listOf(THIRD_USER)), friendsList())
    assertNull(viewModel.uiState.value.pendingRemoval)
  }

  /** Checks that confirming without a friend waiting for it does nothing. */
  @Test
  fun confirmRemoval_withoutRequest_doesNothing() {
    loadWithFriends(OTHER_ID)

    viewModel.confirmRemoval()
    runPendingCoroutines()

    assertEquals(0, friendRepository.removeCount)
  }

  /** Checks that loading the friends again ends edit mode, as the list it works on is replaced. */
  @Test
  fun loadFriends_endsEditMode() {
    loadWithFriends(OTHER_ID)
    viewModel.startEditing()

    viewModel.loadFriends()

    assertFalse(viewModel.uiState.value.isEditing)
  }

  /** Checks that clearing the error message removes it once shown. */
  @Test
  fun clearErrorMessage_removesTheMessage() {
    userRepository.readFailure = AppException.Network()
    submit(OTHER_ID)

    viewModel.clearErrorMessage()

    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  private fun submit(code: String) {
    viewModel.submitCode(code)
    runPendingCoroutines()
  }

  private fun result(): FriendCodeResult = viewModel.uiState.value.codeResult

  private fun friendsList(): FriendsList = viewModel.uiState.value.friendsList

  /**
   * Gives the signed-in user these friends, the last one added first, and loads them.
   *
   * @param friendIds the friends, in the order they were added
   */
  private fun loadWithFriends(vararg friendIds: UserId) {
    friendRepository.friends += friendIds
    createViewModel()
    runPendingCoroutines()
  }

  /** Builds the ViewModel, which starts loading the friends the repositories hold at that time. */
  private fun createViewModel() {
    viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            friendRepository,
        )
  }

  private fun runPendingCoroutines() {
    mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
  }

  /**
   * [FriendRepository] that records adds, can fail them, and can hold them until released, to test
   * what happens while an add is running.
   */
  private class RecordingFriendRepository : FriendRepository {
    private val delegate = FriendRepositoryLocal(currentUserId = { OWN_ID })

    /** Ids of the friends of the signed-in user. */
    val friends = mutableSetOf<UserId>()

    /** When set, adding throws it instead of adding. */
    var addFailure: Throwable? = null

    /** When set, checking whether a user is a friend throws it instead of answering. */
    var isFriendFailure: Throwable? = null

    /** When set, listing the friends throws it. */
    var getFailure: Throwable? = null

    /**
     * When set, listing the friends reads them, then waits for it to complete before returning
     * them, like a slow backend answering with the friends as they were when asked.
     */
    var getGate: CompletableDeferred<Unit>? = null

    /** When set, removing throws it instead of removing. */
    var removeFailure: Throwable? = null

    /** When set, removing waits for it to complete before removing. */
    var removeGate: CompletableDeferred<Unit>? = null

    /** Number of times removing was called. */
    var removeCount = 0
      private set

    /** When set, adding waits for it to complete before adding. */
    var addGate: CompletableDeferred<Unit>? = null

    /** Number of times adding was called. */
    var addCount = 0
      private set

    override suspend fun addFriend(friendId: UserId) {
      addCount++
      addGate?.await()
      addFailure?.let { throw it }
      // The local repository checks the id and refuses the user's own one, as Firestore does.
      delegate.addFriend(friendId)
      friends += friendId
    }

    override suspend fun isFriend(friendId: UserId): Boolean {
      isFriendFailure?.let { throw it }
      return friendId in friends
    }

    override suspend fun removeFriend(friendId: UserId) {
      removeCount++
      removeGate?.await()
      removeFailure?.let { throw it }
      friends -= friendId
    }

    // Newest first, as the real repositories: the last one added comes first.
    override suspend fun getFriends(): List<UserId> {
      getFailure?.let { throw it }
      val snapshot = friends.toList().asReversed()
      getGate?.await()
      return snapshot
    }
  }

  private companion object {
    const val OWN_ID = "own-user"
    const val OTHER_ID = "other-user"
    val OWN_USER = User(uid = OWN_ID, userName = "Me", preference = UserPreference())
    val OTHER_USER = User(uid = OTHER_ID, userName = "Claude Monet", preference = UserPreference())
    const val THIRD_ID = "third-user"
    val THIRD_USER =
        User(uid = THIRD_ID, userName = "Berthe Morisot", preference = UserPreference())
  }
}
