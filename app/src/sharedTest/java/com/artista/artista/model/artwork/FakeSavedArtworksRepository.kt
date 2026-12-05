// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.artwork

import kotlinx.coroutines.CompletableDeferred

/**
 * In-memory [SavedArtworksRepository] for unit tests, which can also simulate failures and slow
 * loads.
 *
 * It lives in the shared test sources so that every test needing saved artworks uses this single
 * copy instead of growing its own, as [com.artista.artista.model.user.FakeUserRepository] does for
 * the profiles.
 *
 * @author timo-by, patrickmcdan
 */
class FakeSavedArtworksRepository : SavedArtworksRepository {

  /** When set, [getSavedArtworks] throws it. */
  var loadFailure: Exception? = null

  /** When set, [removeArtworkFromSaved] throws it. */
  var removeFailure: Exception? = null

  /** When set, [saveArtwork] throws it. */
  var saveFailure: Exception? = null

  /** Saved artworks stored on the device, returned by [getCachedSavedArtworks]. */
  var cachedList: List<Artwork> = emptyList()

  /** When set, [getCachedSavedArtworks] throws it. */
  var cacheFailure: Exception? = null

  /** Artworks passed to [saveArtwork], in call order. */
  val saveCalls = mutableListOf<Artwork>()

  /** Saved artworks list returned when [pendingLoads] is empty. */
  var savedList: List<Artwork> = emptyList()

  /** Answers given to successive loads, each one suspending until the test completes it. */
  val pendingLoads = ArrayDeque<CompletableDeferred<List<Artwork>>>()

  override suspend fun isArtworkSaved(uid: ArtworkId): Boolean = false

  override suspend fun saveArtwork(artwork: Artwork) {
    saveFailure?.let { throw it }
    saveCalls += artwork
  }

  override suspend fun removeArtworkFromSaved(uid: ArtworkId) {
    removeFailure?.let { throw it }
  }

  override suspend fun getSavedArtworks(): List<Artwork> {
    loadFailure?.let { throw it }
    return pendingLoads.removeFirstOrNull()?.await() ?: savedList
  }

  override suspend fun getSavedArtworksOf(userId: String): List<Artwork> = emptyList()

  override suspend fun getSavedArtwork(uid: ArtworkId): Artwork? = savedList.firstOrNull {
    it.uid == uid
  }

  override suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork? = getSavedArtwork(uid)

  override suspend fun getCachedSavedArtworks(): List<Artwork> {
    cacheFailure?.let { throw it }
    return cachedList
  }
}
