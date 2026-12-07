// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friends

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.friends.FriendRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserRepository
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Result of looking up a friend code.
 *
 * @author hixeum
 */
sealed interface FriendCodeResult {

  /** No code was submitted, or the field was cleared since. */
  data object None : FriendCodeResult

  /** The code is being looked up. */
  data object Loading : FriendCodeResult

  /** No user has this code. */
  data object NotFound : FriendCodeResult

  /**
   * A user has this code.
   *
   * @property user the user the code belongs to
   * @property canAdd whether the user can be added: false for the signed-in user's own code and for
   *   someone already a friend, so the card shows no add button for them
   */
  data class Found(val user: User, val canAdd: Boolean) : FriendCodeResult
}

/**
 * The signed-in user's friends, as shown while there is no code result.
 *
 * @author hixeum
 */
sealed interface FriendsList {

  /** The friends are being loaded. */
  data object Loading : FriendsList

  /**
   * The friends were loaded.
   *
   * @property friends the friends' profiles, the most recently added first; empty when the user has
   *   no friends yet
   */
  data class Loaded(val friends: List<User>) : FriendsList

  /** The friends could not be loaded, e.g. offline; [FriendListViewModel.loadFriends] retries. */
  data object Error : FriendsList
}

/**
 * UI state of the friend list screen.
 *
 * @property friendsList the signed-in user's friends
 * @property codeResult result of the last friend code submitted
 * @property isAdding whether the user found is being added, so the add button cannot be tapped
 *   twice
 * @property errorMessageResId string resource of the message shown when looking up a code, loading,
 *   adding or removing a friend fails, or null when there is nothing to show
 * @property isEditing whether the friend list is in edit mode, where every friend can be removed
 * @property pendingRemoval the friend the user asked to remove, whose removal waits for their
 *   confirmation, or null when no confirmation is asked
 * @property isRemoving whether the friend waiting for confirmation is being removed, so the removal
 *   cannot be confirmed twice
 * @author hixeum
 */
data class FriendListUiState(
    val friendsList: FriendsList = FriendsList.Loading,
    val codeResult: FriendCodeResult = FriendCodeResult.None,
    val isAdding: Boolean = false,
    @param:StringRes val errorMessageResId: Int? = null,
    val isEditing: Boolean = false,
    val pendingRemoval: User? = null,
    val isRemoving: Boolean = false,
)

/**
 * Loads the signed-in user's friends, looks up the user a friend code belongs to and adds them to
 * the friends, and removes friends after the user confirms it.
 *
 * The friends are loaded when the ViewModel is created, that is each time the screen opens, so that
 * names and pictures changed by friends since show up. Friendship is one-way: adding a user takes
 * effect at once, without asking them.
 *
 * @param authRepository source of the signed-in user, to recognize their own code
 * @param userRepository storage of the user profiles, where codes are looked up
 * @param friendRepository storage of the signed-in user's friends
 * @author hixeum
 */
class FriendListViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val friendRepository: FriendRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(FriendListUiState())

  /** The current state of the friend list screen. */
  val uiState: StateFlow<FriendListUiState> = _uiState.asStateFlow()

  // Only the latest lookup is kept: a slow one for an older code must not replace the result of
  // the code the user submitted after it.
  private var lookupJob: Job? = null

  // Only the latest load is kept, so a retry replaces a load still running instead of racing it.
  private var loadJob: Job? = null

  init {
    loadFriends()
  }

  /**
   * Loads the signed-in user's friends with their current profile, the most recently added first.
   *
   * Friends whose profile no longer exists, e.g. a deleted account, are left out rather than shown
   * as empty cards. If the friends cannot be loaded, the list is in error and an error message is
   * exposed; calling this again retries.
   */
  fun loadFriends() {
    loadJob?.cancel()
    // Edit mode works on the loaded list, so it ends while the list is replaced.
    _uiState.update {
      it.copy(friendsList = FriendsList.Loading, isEditing = false, pendingRemoval = null)
    }
    loadJob =
        viewModelScope.launchCatching(
            TAG,
            onError = { error ->
              _uiState.update {
                it.copy(friendsList = FriendsList.Error, errorMessageResId = error.toMessageRes())
              }
            },
        ) {
          val friends = loadProfiles(friendRepository.getFriends())
          _uiState.update { it.copy(friendsList = FriendsList.Loaded(friends)) }
        }
  }

  /**
   * Looks up the user a friend code belongs to.
   *
   * Spaces around the code are ignored, as a pasted code often carries some. A code that cannot be
   * a user id is reported as not found, like an unknown one: for the user, both are a wrong code.
   *
   * @param code the code as typed or pasted by the user
   */
  fun submitCode(code: String) {
    lookupJob?.cancel()
    val trimmedCode = code.trim()
    if (trimmedCode.isEmpty()) {
      clearCode()
      return
    }
    _uiState.update { it.copy(codeResult = FriendCodeResult.Loading, isAdding = false) }
    lookupJob =
        viewModelScope.launchCatching(
            TAG,
            onError = { error ->
              _uiState.update {
                it.copy(
                    codeResult = FriendCodeResult.None,
                    errorMessageResId = error.toMessageRes(),
                )
              }
            },
        ) {
          val result = lookUp(trimmedCode)
          _uiState.update { it.copy(codeResult = result) }
        }
  }

  /** Forgets the last code submitted, e.g. once the user clears the field. */
  fun clearCode() {
    lookupJob?.cancel()
    _uiState.update { it.copy(codeResult = FriendCodeResult.None, isAdding = false) }
  }

  /**
   * Adds the user found for the last code to the signed-in user's friends. Does nothing when no
   * user that can be added was found, or while they are already being added.
   *
   * On success, the user stays displayed without the add button, as when they turn out to be a
   * friend already, and shows up first in the friend list, which is loaded again if it was still
   * loading. On failure, the button stays, so the user can try again, and an error message is
   * exposed.
   */
  fun addFoundUser() {
    val state = _uiState.value
    val found = state.codeResult as? FriendCodeResult.Found ?: return
    if (!found.canAdd || state.isAdding) return
    _uiState.update { it.copy(isAdding = true) }
    viewModelScope.launchCatching(
        TAG,
        onError = { error ->
          _uiState.update { it.copy(isAdding = false, errorMessageResId = error.toMessageRes()) }
        },
    ) {
      try {
        friendRepository.addFriend(found.user.uid)
      } catch (_: AppException.AlreadyExists) {
        // Added meanwhile, e.g. from another device: what the user asked for is already done.
      }
      _uiState.update { current ->
        // Only updates the card if it still shows this user: the user may have submitted another
        // code while the friend was being added.
        val stillShown = (current.codeResult as? FriendCodeResult.Found)?.user == found.user
        current.copy(
            codeResult = if (stillShown) found.copy(canAdd = false) else current.codeResult,
            isAdding = false,
            friendsList = current.friendsList.withNewFriend(found.user),
        )
      }
      // A load still running may have read the friends before this add and would then leave the
      // new friend out, so it is restarted to read them again.
      if (_uiState.value.friendsList is FriendsList.Loading) loadFriends()
    }
  }

  /**
   * Enters edit mode, where every friend can be removed. Does nothing without friends to edit,
   * since the screen then offers no edit button.
   */
  fun startEditing() {
    _uiState.update { state ->
      val hasFriends = (state.friendsList as? FriendsList.Loaded)?.friends?.isNotEmpty() == true
      if (hasFriends) state.copy(isEditing = true) else state
    }
  }

  /**
   * Leaves edit mode, e.g. with the done button or when a code is submitted. A confirmation still
   * asked is dropped with it, unless the removal is already running.
   */
  fun stopEditing() {
    _uiState.update {
      it.copy(isEditing = false, pendingRemoval = if (it.isRemoving) it.pendingRemoval else null)
    }
  }

  /**
   * Asks the user to confirm the removal of a friend. Only possible in edit mode, where the remove
   * buttons are shown.
   *
   * @param friend the friend to remove once confirmed
   */
  fun requestRemoval(friend: User) {
    _uiState.update { state ->
      if (state.isEditing && !state.isRemoving) state.copy(pendingRemoval = friend) else state
    }
  }

  /** Drops the removal waiting for confirmation, keeping the friend. */
  fun cancelRemoval() {
    _uiState.update { if (it.isRemoving) it else it.copy(pendingRemoval = null) }
  }

  /**
   * Removes the friend waiting for confirmation. They leave the list only once the removal is
   * stored, so that a failure leaves the list as it was; it is then reported with an error message.
   * Edit mode ends by itself once the last friend is removed, as there is nothing left to edit. If
   * the last code result shows the friend removed, it offers to add them again.
   */
  fun confirmRemoval() {
    val state = _uiState.value
    val friend = state.pendingRemoval ?: return
    if (state.isRemoving) return
    _uiState.update { it.copy(isRemoving = true) }
    viewModelScope.launchCatching(
        TAG,
        onError = { error ->
          _uiState.update {
            it.copy(
                isRemoving = false,
                pendingRemoval = null,
                errorMessageResId = error.toMessageRes(),
            )
          }
        },
    ) {
      friendRepository.removeFriend(friend.uid)
      _uiState.update { current ->
        val friendsList = current.friendsList.without(friend)
        val hasFriendsLeft = (friendsList as? FriendsList.Loaded)?.friends?.isNotEmpty() == true
        // The screen shows the friends or a code result, but the state can hold both: without this,
        // a result for the removed friend would still show them as one, with no add button.
        val codeResult = current.codeResult
        val showsRemovedFriend =
            codeResult is FriendCodeResult.Found && codeResult.user.uid == friend.uid
        current.copy(
            friendsList = friendsList,
            codeResult = if (showsRemovedFriend) codeResult.copy(canAdd = true) else codeResult,
            isRemoving = false,
            pendingRemoval = null,
            isEditing = current.isEditing && hasFriendsLeft,
        )
      }
    }
  }

  /** Clears the error message once the screen has shown it. */
  fun clearErrorMessage() {
    _uiState.update { it.copy(errorMessageResId = null) }
  }

  /**
   * Reads the profiles of the given friends, all at once rather than one after the other, so the
   * list does not take longer to appear with every friend added.
   *
   * @param friendIds the ids of the friends, in the order to show them
   * @return the profiles of the friends that still have one, in the same order
   */
  private suspend fun loadProfiles(friendIds: List<UserId>): List<User> = coroutineScope {
    friendIds
        .map { id ->
          async {
            try {
              userRepository.getUser(id)
            } catch (_: AppException.NotFound) {
              // The friend deleted their account: they are left out rather than failing the list.
              null
            } catch (_: AppException.InvalidInput) {
              // An id the rules would never have let through; skipped the same way.
              null
            }
          }
        }
        .awaitAll()
        .filterNotNull()
  }

  /**
   * Shows a friend just added at the top of the loaded list, as the newest friend, without loading
   * the whole list again.
   *
   * @param friend the friend just added
   * @return the list with the friend first, or the list unchanged while it is not loaded
   */
  private fun FriendsList.withNewFriend(friend: User): FriendsList =
      if (this is FriendsList.Loaded) {
        FriendsList.Loaded(listOf(friend) + friends.filterNot { it.uid == friend.uid })
      } else this

  /**
   * Takes a removed friend out of the loaded list.
   *
   * @param friend the friend removed
   * @return the list without the friend, or the list unchanged while it is not loaded
   */
  private fun FriendsList.without(friend: User): FriendsList =
      if (this is FriendsList.Loaded) FriendsList.Loaded(friends.filterNot { it.uid == friend.uid })
      else this

  /**
   * Finds the user a code belongs to, and whether they can be added.
   *
   * A code that no user has, or that cannot be a user id, is not a failure: it returns
   * [FriendCodeResult.NotFound]. Every other failure is thrown, so callers must handle it, e.g. by
   * calling this inside [launchCatching], as [submitCode] does.
   *
   * @param code the trimmed code
   * @return the result to display
   * @throws AppException.Unauthorized if nobody is signed in or the session expired, when reading
   *   the user or checking whether they are a friend
   * @throws AppException.InvalidInput if the id of the user found is not a valid user id, when
   *   checking whether they are a friend
   * @throws AppException if reading the user or checking whether they are a friend fails otherwise,
   *   e.g. [AppException.Network] when the backend cannot be reached
   */
  private suspend fun lookUp(code: String): FriendCodeResult {
    val user =
        try {
          userRepository.getUser(code)
        } catch (_: AppException.NotFound) {
          // Caught here because launchCatching would report them as failures, while they only
          // mean that the code is wrong.
          return FriendCodeResult.NotFound
        } catch (_: AppException.InvalidInput) {
          return FriendCodeResult.NotFound
        }
    val ownId = authRepository.authState.first()?.uid
    val canAdd = user.uid != ownId && !friendRepository.isFriend(user.uid)
    return FriendCodeResult.Found(user, canAdd)
  }

  /** Holds the log tag and the factory that creates [FriendListViewModel]. */
  companion object {
    /** Log tag identifying messages emitted by [FriendListViewModel]. */
    private const val TAG = "FriendListViewModel"

    /**
     * Creates a factory for a friend list ViewModel with its repository dependencies.
     *
     * @param authRepository source of the signed-in user
     * @param userRepository storage of the user profiles
     * @param friendRepository storage of the signed-in user's friends
     * @return a factory that creates [FriendListViewModel] instances
     * @author hixeum
     */
    fun provideFactory(
        authRepository: AuthRepository,
        userRepository: UserRepository,
        friendRepository: FriendRepository,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(FriendListViewModel::class.java)) {
              return FriendListViewModel(authRepository, userRepository, friendRepository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
