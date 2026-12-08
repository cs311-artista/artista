// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.error.AppException
import kotlinx.coroutines.flow.Flow

/**
 * A username snapshot emitted while waiting for a server-confirmed rename.
 *
 * @property userName the username in this snapshot, or null if no name is stored
 * @property isFromCache whether this snapshot has not yet been confirmed by the server
 * @property hasPendingWrites whether Firestore still has local writes for this document
 * @author patrickmcdan
 */
data class UsernameSyncSnapshot(
    val userName: String?,
    val isFromCache: Boolean,
    val hasPendingWrites: Boolean,
)

/**
 * Represents a repository that manages User related data such as username or preferences.
 *
 * Failures are reported as [AppException]. Besides the cases documented on each function, any
 * operation can fail with another [AppException] type when the backend cannot be reached or refuses
 * the request.
 *
 * @author Kaio R. Freitas Pereira Nascimento (krfpn)
 * @author Copilot (223556219+Copilot@users.noreply.github.com)
 */
interface UserRepository {

  /**
   * Creates a new User in the repository.
   *
   * @param user The User object to create.
   * @throws AppException.AlreadyExists if the user-id is already taken.
   */
  suspend fun createUser(user: User)

  /**
   * Retrieves a User information by its unique identifier.
   *
   * @param userId The unique identifier of the user to retrieve.
   * @return The User object with this specific id.
   * @throws AppException.InvalidInput if [userId] is not a valid user id, see [requireValidUserId].
   * @throws AppException.NotFound if the user is not found.
   */
  suspend fun getUser(userId: UserId): User

  /**
   * Updates an existing User in the repository.
   *
   * The whole profile is replaced, including [UserPreference.notifyingArtworks]: write back a
   * profile that was read, and use [addNotifyingArtwork] and [removeNotifyingArtwork] to change
   * that list.
   *
   * @param userId The unique identifier of the user to edit.
   * @param newValue The new value for the User object.
   * @throws AppException.NotFound if the user is not found.
   */
  suspend fun updateUser(userId: UserId, newValue: User)

  /**
   * Saves the username of a user without reading their profile first, so that a rename made offline
   * can be queued even when the profile has never been read on this device.
   *
   * Every other field of the profile, such as the preferences, is left unchanged. When the user has
   * no profile yet, one is created with this username and empty preferences.
   *
   * @param userId The unique identifier of the user to rename.
   * @param userName The new username, already normalized by the caller.
   * @throws AppException if the backend refuses or cannot complete the write.
   * @author Timz3rr
   */
  suspend fun updateUsername(userId: UserId, userName: String)

  /**
   * Observes username snapshots until the caller cancels collection.
   *
   * @param userId the unique identifier of the user
   * @return snapshots including their cache and pending-write status
   * @throws AppException if Firestore cannot continue observing the profile
   * @author patrickmcdan
   */
  fun observeUsername(userId: UserId): Flow<UsernameSyncSnapshot>

  /**
   * Updates only the profile picture of an existing User, leaving its other fields untouched.
   *
   * Screens that read a profile and write it back rewrite all of its fields, so a picture written
   * through [updateUser] could revert a name or a preference saved meanwhile, and their save could
   * revert the picture.
   *
   * The URL and its source are stored in the same write, so no reader can observe a picture whose
   * source contradicts it. A caller writing the picture the identity provider reports passes
   * [PhotoSource.PROVIDER], which keeps it refreshable; a caller writing a picture the user chose
   * passes [PhotoSource.ARTWORK], which takes it away from the provider for good.
   *
   * [PhotoSource.UNKNOWN] describes a source that was read and could not be interpreted, so it is
   * never passed here: writing it would mark a picture as unreadable on purpose.
   *
   * @param userId The unique identifier of the user to edit.
   * @param photoUrl The URL of the picture to store.
   * @param photoSource What set the picture, recorded with it.
   * @throws IllegalArgumentException if [photoSource] is [PhotoSource.UNKNOWN].
   * @throws AppException.NotFound if the user is not found.
   * @author timo-by
   */
  suspend fun updatePhotoUrl(
      userId: UserId,
      photoUrl: String,
      photoSource: PhotoSource,
  )

  /**
   * Adds an artwork to the artworks the user is notified about, leaving every other field of the
   * profile untouched.
   *
   * Like [updateUsername], it needs no read first, so it can be queued offline, and it creates the
   * profile when the user has none yet. Adding an artwork that is already there changes nothing, so
   * the stored list never holds duplicates. The limit on the number of notifying artworks is not
   * checked here: the caller enforces it.
   *
   * @param userId The unique identifier of the user to edit.
   * @param artworkId The identifier of the artwork to be notified about.
   * @throws AppException.InvalidInput if [artworkId] is blank.
   * @throws AppException if the backend refuses or cannot complete the write.
   */
  suspend fun addNotifyingArtwork(userId: UserId, artworkId: ArtworkId)

  /**
   * Removes an artwork from the artworks the user is notified about, leaving every other field of
   * the profile untouched.
   *
   * Like [addNotifyingArtwork], it needs no read first, so it can be queued offline. Removing an
   * artwork that is not there changes nothing.
   *
   * @param userId The unique identifier of the user to edit.
   * @param artworkId The identifier of the artwork to stop being notified about.
   * @throws AppException.InvalidInput if [artworkId] is blank.
   * @throws AppException if the backend refuses or cannot complete the write.
   */
  suspend fun removeNotifyingArtwork(userId: UserId, artworkId: ArtworkId)

  /**
   * Deletes a User object from the repository.
   *
   * @param userId The unique identifier of the user to delete.
   * @throws AppException.NotFound if the user is not found.
   */
  suspend fun deleteUser(userId: UserId)
}
