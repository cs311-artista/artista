// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.artist

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Manages the saved artist IDs in user profiles.
 *
 * Updates read the latest profile and write its preferences back while preserving the other user
 * fields. Writes made through this instance are serialized to prevent concurrent preference updates
 * from overwriting one another.
 *
 * @param userRepository repository used to read and update user profiles
 * @author IJJA3141
 */
class SavedArtistsRepository(private val userRepository: UserRepository) {
  // Serialize this instance's read-modify-write operations to preserve concurrent preference edits.
  private val writeMutex = Mutex()

  /**
   * Gets the distinct saved artist IDs for a user.
   *
   * A missing profile is treated as having no saved artists.
   *
   * @param uid identifier of the user whose saved artists to retrieve
   * @return distinct saved artist IDs, or an empty list if the user profile does not exist
   * @throws AppException if the profile cannot be read for a reason other than not being found
   * @author IJJA3141
   */
  suspend fun getSavedArtistIds(uid: UserId): List<ArtistId> =
      findUser(uid)?.preference?.artists.orEmpty().distinct()

  /**
   * Adds or removes an artist from a user's saved artist preferences.
   *
   * Adding an already-saved artist or removing an artist that is not saved has no additional
   * effect.
   *
   * @param uid identifier of the user whose preferences to update
   * @param artistId identifier of the artist to add or remove
   * @param saved true to save the artist, or false to remove it
   * @throws AppException.NotFound if the user profile does not exist
   * @throws AppException if the profile cannot be read or updated
   * @author IJJA3141
   */
  suspend fun setArtistSaved(uid: UserId, artistId: ArtistId, saved: Boolean) =
      update(uid, mustExist = true) { artists ->
        if (saved) (artists + artistId).distinct() else artists - artistId
      }

  /**
   * Removes a set of artists from a user's saved artist preferences.
   *
   * If the user profile does not exist, this operation does nothing.
   *
   * @param uid identifier of the user whose preferences to update
   * @param artistIds identifiers of the artists to remove
   * @throws AppException if an existing profile cannot be read or updated
   * @author IJJA3141
   */
  suspend fun removeArtists(uid: UserId, artistIds: Set<ArtistId>) =
      update(uid, mustExist = false) { artists -> artists.filterNot { it in artistIds } }

  /**
   * Reads a user's current artist preferences, transforms them, and writes the updated profile.
   *
   * The read-modify-write operation is serialized so concurrent updates through this repository
   * instance do not overwrite one another.
   *
   * @param uid identifier of the user whose preferences to update
   * @param mustExist whether to throw [AppException.NotFound] when the user profile is missing;
   *   when false, a missing profile makes this a no-op
   * @param transform function that produces the updated artist IDs from the current IDs
   * @return `Unit` after the profile is updated or the missing-profile no-op completes
   * @throws AppException if reading or updating the user profile fails
   * @author IJJA3141
   */
  private suspend fun update(
      uid: UserId,
      mustExist: Boolean,
      transform: (List<ArtistId>) -> List<ArtistId>,
  ): Unit = writeMutex.withLock {
    val user =
        findUser(uid)
            ?: if (mustExist) throw AppException.NotFound("No user profile exists for $uid")
            else return
    userRepository.updateUser(
        uid,
        user.copy(preference = user.preference.copy(artists = transform(user.preference.artists))),
    )
  }

  private suspend fun findUser(uid: UserId): User? =
      try {
        userRepository.getUser(uid)
      } catch (_: AppException.NotFound) {
        null
      }
}
