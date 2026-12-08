// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.artwork

import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.ArtistCandidate
import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId

/**
 * In-memory repository for artwork data used during local app development and testing.
 *
 * <p>The repository keeps two internal maps: one for all known artworks and one for the current
 * user's saved artworks. It supports lookups by identifier, search by name or artist, and spatial
 * filtering by a radius from a given location.</p>
 *
 * @author 5kyPhy, patrickmcdan
 */
class ArtworkRepositoryLocal : SavedArtworksRepository, WikiDataRepository {
  /** Stores all artworks available in the local repository. */
  private val artworks: LinkedHashMap<ArtworkId, Artwork> = linkedMapOf()

  /** Stores the artworks currently saved by the user. */
  private val artworksSaved: HashMap<ArtworkId, Artwork> = hashMapOf()

  /** Stores the artworks saved by other users, e.g. friends, per user. */
  private val otherUsersSavedArtworks: HashMap<UserId, List<Artwork>> = hashMapOf()

  /** Returns the artworks populated in the local repository. */
  override suspend fun getArtworksNearLocation(
      searchArea: SearchArea,
      typeValues: List<ArtworkType>,
      limit: Int,
  ): List<Artwork> = artworks.values.toList()

  override suspend fun getArtworkCandidates(
      query: String,
      typeValues: List<ArtworkType>,
      limit: Int,
  ): List<ArtworkCandidate> {
    return mockArtworks
        .filter { it.name?.contains(query, ignoreCase = true) ?: false }
        .take(limit)
        .map {
          ArtworkCandidate(
              qid = it.uid,
              label = it.name ?: "",
              description = null,
          )
        }
  }

  override suspend fun getArtistCandidates(
      query: String,
      limit: Int,
  ): List<ArtistCandidate> {
    return mockPopularArtists
        .filter { it.name.contains(query, ignoreCase = true) }
        .take(limit)
        .map {
          ArtistCandidate(
              qid = it.uid,
              label = it.name,
              description = null,
          )
        }
  }

  override suspend fun getArtistsFromQuery(query: String, limit: Int): List<Artist> {
    return mockPopularArtists.filter { it.name.contains(query, ignoreCase = true) }.take(limit)
  }

  override suspend fun getArtist(uid: ArtistId): Artist? {
    return mockPopularArtists.find { it.uid == uid }
  }

  override suspend fun getArtwork(uid: ArtworkId): Artwork {
    if (uid.isBlank()) throw AppException.InvalidInput("uid is blank")
    return artworks[uid] ?: throw AppException.NotFound("No Artwork match uid: $uid was found")
  }

  override suspend fun getArtworksFromQuery(
      artworkTitle: String,
      typeValues: List<ArtworkType>,
      limit: Int,
  ): List<Artwork> {
    if (artworkTitle.isBlank()) return emptyList()
    // Artworks without a name can never match a name search.
    return artworks.values.filter { it.name?.contains(artworkTitle, ignoreCase = true) == true }
  }

  override suspend fun isArtworkSaved(uid: ArtworkId): Boolean {
    if (uid.isBlank()) throw AppException.InvalidInput("uid is empty")
    return artworksSaved.containsKey(uid)
  }

  override suspend fun saveArtwork(artwork: Artwork) {
    if (isArtworkSaved(artwork.uid)) return
    artworksSaved[artwork.uid] = artwork
  }

  override suspend fun removeArtworkFromSaved(uid: ArtworkId) {
    if (!isArtworkSaved(uid)) throw AppException.NotFound("No artwork matching uid $uid was found")
    artworksSaved.remove(uid)
  }

  override suspend fun getSavedArtworks(): List<Artwork> {
    return artworksSaved.values.toList()
  }

  override suspend fun saveArtworkAddress(uid: ArtworkId, address: String) {
    val saved =
        getSavedArtwork(uid)
            ?: throw AppException.NotFound("No artwork matching uid $uid was found")
    artworksSaved[uid] = saved.copy(address = address)
  }

  override suspend fun getSavedArtwork(uid: ArtworkId): Artwork? {
    if (uid.isBlank()) throw AppException.InvalidInput("uid is empty")
    return artworksSaved[uid]
  }

  // Everything lives in memory, so the local copy is always the complete, up-to-date one.
  override suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork? = getSavedArtwork(uid)

  override suspend fun getCachedSavedArtworks(): List<Artwork> = getSavedArtworks()

  override suspend fun getSavedArtworksOf(userId: UserId): List<Artwork> {
    if (userId.isBlank()) throw AppException.InvalidInput("userId is empty")
    return otherUsersSavedArtworks[userId].orEmpty()
  }

  /**
   * Sets the artworks another user has saved, so tests and previews can show a friend's artworks.
   *
   * Like [putArtworkInRepositoryUnsavedSection], it is a test/demo helper that is not part of the
   * repository interface.
   *
   * @param userId identifier of the user who saved the artworks
   * @param artworks the artworks that user has saved, replacing any set before
   * @author krfpn
   */
  fun putSavedArtworksOfUser(userId: UserId, artworks: List<Artwork>) {
    otherUsersSavedArtworks[userId] = artworks
  }

  /**
   * This function is a helper to instantiate a test/demo environment. It accesses parts of the
   * Repository which would not be accessible like it in production code. Its purpose is to set up
   * the repository in a way such that tests and demos using [ArtworkRepositoryLocal] can have data
   * to work with.
   *
   * It is not part of the repository interface, so a duplicate uid here is a programming mistake,
   * never an error shown to the user: it keeps [IllegalArgumentException] instead of an
   * [AppException].
   *
   * @param artwork the [Artwork] which should be added to the fictional backend
   * @throws IllegalArgumentException if trying to put a second artwork with the same [Artwork.uid]
   *   into the repo
   * @author 5kyPhy
   */
  fun putArtworkInRepositoryUnsavedSection(artwork: Artwork) {
    if (artworks.keys.contains(artwork.uid))
        throw IllegalArgumentException("uid ${artwork.uid} already in use!")
    artworks[artwork.uid] = artwork
  }

  /** Clears all artwork data from this in-memory repository. */
  fun clear() {
    artworks.clear()
    artworksSaved.clear()
    otherUsersSavedArtworks.clear()
  }
}
