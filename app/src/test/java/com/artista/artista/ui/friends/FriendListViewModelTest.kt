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
import kotlinx.coroutines.CompletableDeferred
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
    viewModel =
        FriendListViewModel(
            FakeAuthRepository(FakeAuthUser(OWN_ID)),
            userRepository,
            friendRepository,
        )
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

    override suspend fun getFriends(): List<UserId> = friends.toList()
  }

  private companion object {
    const val OWN_ID = "own-user"
    const val OTHER_ID = "other-user"
    val OWN_USER = User(uid = OWN_ID, userName = "Me", preference = UserPreference())
    val OTHER_USER = User(uid = OTHER_ID, userName = "Claude Monet", preference = UserPreference())
  }
}
