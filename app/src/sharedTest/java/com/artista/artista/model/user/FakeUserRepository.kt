// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.error.AppException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * In-memory [UserRepository] for unit and instrumented tests, which can also simulate backend
 * failures and slow reads.
 *
 * [UserRepositoryLocal] stores users the same way but never fails, while the profile and
 * preferences tests need to check what the user sees when reading or saving a profile fails. It
 * lives in the shared test sources so that both suites use this single copy.
 *
 * @author Timz3rr, patrickmcdan
 */
class FakeUserRepository : UserRepository {

  private val users = mutableMapOf<UserId, User>()
  private val confirmedUsernames = mutableMapOf<UserId, MutableSharedFlow<String?>>()

  /** When set, [getUser] throws it instead of reading. */
  var readFailure: Throwable? = null

  /** When set, [awaitUsernameSync] throws it instead of waiting for server confirmation. */
  var usernameSyncFailure: Throwable? = null

  /**
   * Delay in milliseconds before [getUser] returns, per user, to simulate a slow network for one
   * user while the others load at once.
   */
  val readDelays = mutableMapOf<UserId, Long>()

  /**
   * Delay in milliseconds before [createUser], [updateUser] and [updateUsername] reach the backend,
   * per user, to simulate a write that has not completed yet, as with Firestore while offline.
   */
  val writeDelays = mutableMapOf<UserId, Long>()

  /**
   * When true, a write in [writeDelays] runs to its end even once its caller is cancelled, to
   * simulate a backend reporting a failure after the save it belongs to was cancelled.
   */
  var writesIgnoreCancellation: Boolean = false

  /** When set, [createUser], [updateUser] and [updateUsername] throw it instead of writing. */
  var writeFailure: Throwable? = null

  /**
   * Number of calls to [createUser], [updateUser] and [updateUsername] that reached the backend,
   * failed ones included. A write cancelled during its [writeDelays] does not count.
   */
  var writeCount: Int = 0
    private set

  /**
   * Number of calls to [getUser] that reached the backend, failed ones included.
   *
   * A repeated notification of the same session must not cost a read, which is the only cost a
   * profile initialization per emission would pay, so tests count reads to check that it does not.
   *
   * @author timo-by
   */
  var readCount: Int = 0
    private set

  /**
   * Stores a user directly, without counting as a write, to set up the state a test starts from.
   *
   * @param user the user to store
   * @author Timz3rr
   */
  fun store(user: User) {
    users[user.uid] = user
  }

  /**
   * Reads a stored user without going through [getUser], so it never fails.
   *
   * @param userId the identifier of the user to read
   * @return the stored user, or null if there is none
   * @author Timz3rr
   */
  fun storedUser(userId: UserId): User? = users[userId]

  override suspend fun createUser(user: User) {
    waitForWrite(user.uid)
    writeCount++
    writeFailure?.let { throw it }
    if (user.uid in users) throw AppException.AlreadyExists("uid ${user.uid} already taken")
    users[user.uid] = user
  }

  override suspend fun getUser(userId: UserId): User {
    readDelays[userId]?.let { delay(it) }
    readCount++
    readFailure?.let { throw it }
    return users[userId] ?: throw AppException.NotFound("No user with uid $userId")
  }

  override suspend fun updateUser(userId: UserId, newValue: User) {
    waitForWrite(userId)
    writeCount++
    writeFailure?.let { throw it }
    if (userId !in users) throw AppException.NotFound("No user with uid $userId")
    users[userId] = newValue
  }

  /**
   * Replaces the username of a user without reading the profile, so [readFailure] and [readDelays]
   * do not apply, and creates the user with empty preferences when there is none yet.
   *
   * @param userId identifier of the user to rename
   * @param userName the new username
   * @author Timz3rr
   */
  override suspend fun updateUsername(userId: UserId, userName: String) {
    // Same order as createUser and updateUser: a write cancelled during its delay is not counted,
    // while a failed one is, as writeCount documents.
    waitForWrite(userId)
    writeCount++
    writeFailure?.let { throw it }
    users[userId] =
        users[userId]?.copy(userName = userName)
            ?: User(uid = userId, userName = userName, preference = UserPreference())
  }

  /**
   * Publishes a server-confirmed username to any test waiting for a pending rename.
   *
   * @param userId identifier of the user
   * @param username the confirmed username, or null if no name is stored
   * @author patrickmcdan
   */
  fun publishConfirmedUsername(userId: UserId, username: String?) {
    confirmedUsernames.getOrPut(userId) { MutableSharedFlow(replay = 1) }.tryEmit(username)
  }

  override suspend fun awaitUsernameSync(userId: UserId): String? {
    usernameSyncFailure?.let { throw it }
    return confirmedUsernames
        .getOrPut(userId) { MutableSharedFlow(replay = 1) }
        .asSharedFlow()
        .first()
  }

  /**
   * Replaces the picture of a stored user, counting the write like the other writes of the fake.
   *
   * @param userId the identifier of the user to update
   * @param photoUrl the URL of the picture to store
   * @param photoSource what set the picture, stored with it as Firestore stores it
   * @throws AppException.NotFound if the user does not exist
   * @author timo-by
   */
  override suspend fun updatePhotoUrl(
      userId: UserId,
      photoUrl: String,
      photoSource: PhotoSource,
  ) {
    waitForWrite(userId)
    writeCount++
    writeFailure?.let { throw it }
    val stored = users[userId] ?: throw AppException.NotFound("No user with uid $userId")
    users[userId] = stored.copy(photoUrl = photoUrl, photoSource = photoSource)
  }

  /**
   * Adds an artwork to the notifying artworks of a user, never twice, counting the write like the
   * other writes of the fake. Creates the user with empty preferences when there is none yet, as
   * the backend does.
   *
   * @param userId the identifier of the user to edit
   * @param artworkId the identifier of the artwork to add
   * @throws AppException.InvalidInput if [artworkId] is blank
   */
  override suspend fun addNotifyingArtwork(userId: UserId, artworkId: ArtworkId) {
    requireArtworkId(artworkId)
    changeNotifyingArtworks(userId) { (it + artworkId).distinct() }
  }

  /**
   * Removes an artwork from the notifying artworks of a user, counting the write like the other
   * writes of the fake. Removing an artwork that is not there changes nothing.
   *
   * @param userId the identifier of the user to edit
   * @param artworkId the identifier of the artwork to remove
   * @throws AppException.InvalidInput if [artworkId] is blank
   */
  override suspend fun removeNotifyingArtwork(userId: UserId, artworkId: ArtworkId) {
    requireArtworkId(artworkId)
    changeNotifyingArtworks(userId) { current -> current.filterNot { it == artworkId } }
  }

  override suspend fun deleteUser(userId: UserId) {
    users.remove(userId) ?: throw AppException.NotFound("No user with uid $userId")
  }

  /**
   * Rewrites the notifying artworks of a user, in the order of the other writes of the fake: a
   * write cancelled during its delay is not counted, while a failed one is.
   *
   * @param userId the identifier of the user to edit
   * @param change computes the new list from the stored one
   */
  private suspend fun changeNotifyingArtworks(
      userId: UserId,
      change: (List<ArtworkId>) -> List<ArtworkId>,
  ) {
    waitForWrite(userId)
    writeCount++
    writeFailure?.let { throw it }
    val stored = users[userId] ?: User(uid = userId, preference = UserPreference())
    val preference = stored.preference
    val updated = preference.copy(notifyingArtworks = change(preference.notifyingArtworks))
    users[userId] = stored.copy(preference = updated)
  }

  /**
   * Rejects a blank artwork identifier before the write reaches the backend, like the real one.
   *
   * @param artworkId the identifier to check
   * @throws AppException.InvalidInput if [artworkId] is blank
   */
  private fun requireArtworkId(artworkId: ArtworkId) {
    if (artworkId.isBlank()) throw AppException.InvalidInput("Artwork uid is blank")
  }

  /**
   * Waits for the delay configured in [writeDelays] for a user, if any.
   *
   * @param userId identifier of the user being written
   */
  private suspend fun waitForWrite(userId: UserId) {
    val writeDelay = writeDelays[userId] ?: return
    if (writesIgnoreCancellation) withContext(NonCancellable) { delay(writeDelay) }
    else delay(writeDelay)
  }
}
