// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import com.artista.artista.model.artwork.ArtworkId
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates stored on-device for an artwork registered for nearby notifications.
 *
 * @property id the artwork identifier used by the geofence
 * @property name the display name used in the notification, if available
 * @property latitude latitude of the artwork location
 * @property longitude longitude of the artwork location
 * @author 5kyPhy
 */
data class NotifyingArtwork(
    val id: ArtworkId,
    val name: String?,
    val latitude: Double,
    val longitude: Double,
) {
  init {
    require(hasValidCoordinates(latitude, longitude)) { "Invalid coordinates" }
  }
}

/**
 * Checks if the given latitude and longitude are valid.
 *
 * @param latitude the latitude to check
 * @param longitude the longitude to check
 * @return true if the coordinates are valid, false otherwise
 * @author 5kyPhy, krfpn
 */
internal fun hasValidCoordinates(latitude: Double, longitude: Double): Boolean {
  return latitude in -90.0..90.0 && longitude in -180.0..180.0
}

/**
 * Per-user snapshot of artworks that this device should monitor.
 *
 * @property userId account that owns the notifying-artwork list
 * @property artworks artworks and coordinates needed by geofences and notifications
 * @author 5kyPhy
 */
data class NotifyingArtworksSnapshot(val userId: String, val artworks: List<NotifyingArtwork>)

/**
 * Persistent device cache used by the geofence receivers without requiring network access.
 *
 * @author 5kyPhy
 */
interface NotifyingArtworksCache {
  /** Emits the stored snapshot, or null when no snapshot has been written. */
  val snapshots: Flow<NotifyingArtworksSnapshot?>

  /**
   * Reads the current snapshot without waiting for a network request.
   *
   * @return the stored snapshot, or null when the cache is empty
   */
  suspend fun read(): NotifyingArtworksSnapshot?

  /**
   * Replaces the cached snapshot.
   *
   * @param snapshot the snapshot to persist
   */
  suspend fun write(snapshot: NotifyingArtworksSnapshot)

  /** Removes the cached snapshot. */
  suspend fun clear()
}
