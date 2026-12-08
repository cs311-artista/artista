// Co-authored-by: Gemini & Copilot
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.artwork

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId

/**
 * Contract defining persistent storage operations for artworks saved by the user, and reading the
 * artworks saved by other users.
 *
 * ViewModels interact with this abstraction rather than concrete implementations to maintain clean
 * separation between UI state management and persistence.
 *
 * Failures are reported as [AppException]. Besides the cases documented on each function, any
 * operation can fail with another [AppException] type when the backend cannot be reached or refuses
 * the request.
 *
 * @author hixeum, IJJA3141, 5kyPhy
 */
interface SavedArtworksRepository {

  /**
   * Checks whether an artwork with the specified identifier is currently bookmarked or saved.
   *
   * @param uid unique identifier of the artwork
   * @return true if the artwork is already saved, false otherwise
   * @throws AppException.InvalidInput if [uid] is blank
   * @author hixeum,
   */
  suspend fun isArtworkSaved(uid: ArtworkId): Boolean

  /**
   * Persists an artwork to storage, updating any existing record with the same identifier.
   *
   * @param artwork the complete artwork entity to persist
   * @throws AppException.InvalidInput if the artwork uid is blank
   * @author hixeum,
   */
  suspend fun saveArtwork(artwork: Artwork)

  /**
   * Deletes an artwork from storage using its unique identifier.
   *
   * @param uid unique identifier of the artwork to remove
   * @throws AppException.InvalidInput if [uid] is blank
   * @throws AppException.NotFound if no artwork matches [uid]
   * @author hixeum,
   */
  suspend fun removeArtworkFromSaved(uid: ArtworkId)

  /**
   * Retrieves artworks saved by the current user.
   *
   * @return the current user's saved artworks
   * @author IJJA3141
   */
  suspend fun getSavedArtworks(): List<Artwork>

  /**
   * Retrieves the artworks saved by any user, not only the signed-in one, e.g. to show a friend's
   * saved artworks.
   *
   * @param userId identifier of the user whose saved artworks are read
   * @return the user's saved artworks, empty if they have saved none
   * @throws AppException.InvalidInput if [userId] is blank
   * @throws AppException.Unauthorized if nobody is signed in
   * @author krfpn
   */
  suspend fun getSavedArtworksOf(userId: UserId): List<Artwork>

  /**
   * Retrieves the current user's saved artworks from the copy kept on the device only, without
   * waiting for the network.
   *
   * It lets the saved list appear instantly, even offline. The result may be stale or incomplete,
   * and an empty list can also mean nothing is stored locally yet, so callers should still refresh
   * it with [getSavedArtworks].
   *
   * @return the locally stored saved artworks, empty if none are stored locally
   * @author hixeum
   */
  suspend fun getCachedSavedArtworks(): List<Artwork>

  /**
   * Retrieves one artwork saved by the current user, with the most up-to-date data available.
   *
   * @param uid unique identifier of the artwork
   * @return the saved artwork, or null if the current user has not saved it
   * @throws AppException.InvalidInput if [uid] is blank
   * @author hixeum
   */
  suspend fun getSavedArtwork(uid: ArtworkId): Artwork?

  /**
   * Retrieves one saved artwork from the copy kept on the device only, without waiting for the
   * network.
   *
   * It lets a saved artwork open instantly, even offline. The result may be stale, so callers
   * should still refresh it with [getSavedArtwork].
   *
   * @param uid unique identifier of the artwork
   * @return the locally stored saved artwork, or null if it is not saved or not stored locally
   * @throws AppException.InvalidInput if [uid] is blank
   * @author hixeum
   */
  suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork?

  /**
   * Stores the readable address of an artwork already saved by the current user, so it can be shown
   * later without looking it up again, even offline.
   *
   * @param uid unique identifier of the saved artwork
   * @param address the readable address of the artwork coordinates
   * @throws AppException.InvalidInput if [uid] is blank
   * @throws AppException.NotFound if the current user has not saved the artwork
   * @author Timz3rr
   */
  suspend fun saveArtworkAddress(uid: ArtworkId, address: String)
}
