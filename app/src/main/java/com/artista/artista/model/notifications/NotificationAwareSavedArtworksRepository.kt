// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import android.util.Log
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import kotlinx.coroutines.CancellationException

/**
 * Removes notification registration when an artwork is removed from saved artworks.
 *
 * @param delegate repository that stores saved artworks
 * @param notificationManager manager that owns notification registration
 * @author 5kyPhy
 */
class NotificationAwareSavedArtworksRepository(
    private val delegate: SavedArtworksRepository,
    private val notificationManager: ArtworkNotificationManager,
) : SavedArtworksRepository by delegate {
  override suspend fun removeArtworkFromSaved(uid: ArtworkId) {
    delegate.removeArtworkFromSaved(uid)
    try {
      if (notificationManager.isNotifying(uid)) {
        notificationManager.disable(uid)
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (exception: Exception) {
      Log.e(TAG, "Artwork '$uid' was unsaved but its notification cleanup failed", exception)
    }
  }

  private companion object {
    const val TAG = "NotificationAwareSavedArtworksRepository"
  }
}
