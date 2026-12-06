// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.geofence.GeofenceManager
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.UserRepository
import com.artista.artista.resources.C
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates the account preference, local cache, and geofences for nearby-artwork notifications.
 *
 * @author 5kyPhy
 */
interface ArtworkNotificationManager {
  /** Emits the notifying artwork identifiers for the currently authenticated user. */
  val notifyingArtworkIds: Flow<Set<ArtworkId>>

  /**
   * Checks that enabling another artwork will not exceed the geofence limit.
   *
   * @param artworkId identifier of the artwork to enable
   * @throws AppException.NotificationLimitReached when the limit is already reached
   * @throws AppException.Unauthorized when no account is signed in
   */
  suspend fun ensureCanEnable(artworkId: ArtworkId)

  /**
   * Adds an artwork to the device cache, geofences, and account preference.
   *
   * The artwork must have been saved before this call.
   *
   * @param artwork artwork to register
   * @throws AppException.ArtworkLocationUnavailable when it has no location
   * @throws AppException.NotificationLimitReached when the geofence limit is exceeded
   */
  suspend fun enable(artwork: Artwork)

  /**
   * Removes an artwork from the device cache, geofences, and account preference.
   *
   * @param artworkId identifier of the artwork to disable
   */
  suspend fun disable(artworkId: ArtworkId)

  /**
   * Checks whether the artwork is in this user's local notifying-artwork cache.
   *
   * @param artworkId identifier of the artwork to check
   * @return whether the artwork is locally registered for notifications
   */
  suspend fun isNotifying(artworkId: ArtworkId): Boolean

  /**
   * Rebuilds the device cache from the account preference and currently saved artworks.
   *
   * @param userId account whose remote preferences should be reconciled
   */
  suspend fun reconcile(userId: UserId)

  /** Clears this device's cached artworks and unregisters its geofences. */
  suspend fun clear()
}

/**
 * Production [ArtworkNotificationManager] backed by the repositories and Android geofencing API.
 *
 * @param context application context used for runtime permission checks
 * @param authRepository source of the current authenticated account
 * @param userRepository source of the cross-device notification preference
 * @param savedArtworksRepository source of the current account's saved artworks
 * @param cache durable device-local copy used by background receivers
 * @param geofenceManager Android geofence registration service
 * @author 5kyPhy
 */
class ArtworkNotificationManagerImpl(
    context: Context,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val savedArtworksRepository: SavedArtworksRepository,
    private val cache: NotifyingArtworksCache,
    private val geofenceManager: GeofenceManager = GeofenceManager(context.applicationContext),
) : ArtworkNotificationManager {
  private val appContext = context.applicationContext
  private val updateMutex = Mutex()

  override val notifyingArtworkIds: Flow<Set<ArtworkId>> =
      combine(authRepository.authState, cache.snapshots) { user, snapshot ->
        if (snapshot != null && user?.uid == snapshot.userId) {
          snapshot.artworks.mapTo(mutableSetOf()) { it.id }
        } else {
          emptySet()
        }
      }

  override suspend fun ensureCanEnable(artworkId: ArtworkId) {
    val userId = currentUserId()
    updateMutex.withLock { checkLimit(cacheFor(userId), artworkId) }
  }

  override suspend fun enable(artwork: Artwork) {
    val location =
        artwork.location
            ?: throw AppException.ArtworkLocationUnavailable(
                "Artwork '${artwork.uid}' has no location"
            )
    val userId = currentUserId()

    updateMutex.withLock {
      val previous = cacheFor(userId)
      checkLimit(previous, artwork.uid)

      val updated =
          NotifyingArtworksSnapshot(
              userId,
              (previous.artworks.filterNot { it.id == artwork.uid } +
                      NotifyingArtwork(
                          id = artwork.uid,
                          name = artwork.name,
                          latitude = location.latitude,
                          longitude = location.longitude,
                      ))
                  .distinctBy { it.id },
          )
      cache.write(updated)
      try {
        if (hasNearbyAlertPermissions()) {
          geofenceManager.register(updated.artworks)
        }
        userRepository.addNotifyingArtwork(userId, artwork.uid)
      } catch (cancellation: CancellationException) {
        rollback(previous, cancellation)
        throw cancellation
      } catch (exception: Exception) {
        rollback(previous, exception)
        throw exception
      }
    }
  }

  override suspend fun disable(artworkId: ArtworkId) {
    val userId = currentUserId()
    updateMutex.withLock {
      val previous = cacheFor(userId)
      if (!hasNearbyAlertPermissions()) {
        geofenceManager.unregisterAll()
        return@withLock
      }

      val updated = previous.copy(artworks = previous.artworks.filterNot { it.id == artworkId })
      cache.write(updated)
      var geofenceFailure: Exception? = null
      try {
        geofenceManager.register(updated.artworks)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (exception: Exception) {
        geofenceFailure = exception
      }
      try {
        userRepository.removeNotifyingArtwork(userId, artworkId)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (exception: Exception) {
        // The account still lists the artwork, so the next reconcile() would bring the bell back:
        // the device is restored to match the account instead, so the failure is visible now.
        geofenceFailure?.let { exception.addSuppressed(it) }
        rollback(previous, exception)
        throw exception
      }
    }
  }

  override suspend fun isNotifying(artworkId: ArtworkId): Boolean {
    val userId = currentUserId()
    return cacheFor(userId).artworks.any { it.id == artworkId }
  }

  override suspend fun reconcile(userId: UserId) {
    updateMutex.withLock {
      val current =
          try {
            cache.read()
          } catch (e: AppException.InvalidData) {
            Log.w(
                "ArtworkNotificationManagerImpl.reconcile()",
                "Discarding malformed notifying-artworks cache",
                e,
            )
            null
          }
      if (current != null && current.userId != userId) {
        cache.clear()
        geofenceManager.unregisterAll()
      }

      val user = userRepository.getUser(userId)
      val saved = savedArtworksRepository.getSavedArtworks()
      val savedById = saved.associateBy { it.uid }
      val notifying =
          user.preference.notifyingArtworks.distinct().mapNotNull { artworkId ->
            val artwork = savedById[artworkId] ?: return@mapNotNull null
            val location =
                artwork.location?.takeIf { hasValidCoordinates(it.latitude, it.longitude) }
                    ?: return@mapNotNull null
            NotifyingArtwork(
                id = artwork.uid,
                name = artwork.name,
                latitude = location.latitude,
                longitude = location.longitude,
            )
          }
      val snapshot = NotifyingArtworksSnapshot(userId, notifying)
      cache.write(snapshot)
      if (hasNearbyAlertPermissions()) {
        geofenceManager.register(snapshot.artworks)
      }
    }
  }

  override suspend fun clear() {
    updateMutex.withLock {
      cache.clear()
      geofenceManager.unregisterAll()
    }
  }

  private suspend fun currentUserId(): UserId =
      authRepository.authState.first()?.uid ?: throw AppException.Unauthorized()

  private suspend fun cacheFor(userId: UserId): NotifyingArtworksSnapshot =
      cache.read()?.takeIf { it.userId == userId } ?: NotifyingArtworksSnapshot(userId, emptyList())

  private fun checkLimit(snapshot: NotifyingArtworksSnapshot, artworkId: ArtworkId) {
    if (
        snapshot.artworks.none { it.id == artworkId } &&
            snapshot.artworks.size >= C.Geofence.MAX_NOTIFIABLE_ARTWORKS
    ) {
      throw AppException.NotificationLimitReached(C.Geofence.MAX_NOTIFIABLE_ARTWORKS)
    }
  }

  private suspend fun rollback(previous: NotifyingArtworksSnapshot, cause: Exception) {
    withContext(NonCancellable) {
      try {
        cache.write(previous)
        if (hasNearbyAlertPermissions()) geofenceManager.register(previous.artworks)
      } catch (rollbackFailure: Exception) {
        if (rollbackFailure !== cause) cause.addSuppressed(rollbackFailure)
      }
    }
  }

  private fun hasNearbyAlertPermissions(): Boolean {
    val hasForegroundLocation = granted(Manifest.permission.ACCESS_FINE_LOCATION)
    val hasBackgroundLocation =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            granted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    val hasNotifications =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            granted(Manifest.permission.POST_NOTIFICATIONS)
    return hasForegroundLocation && hasBackgroundLocation && hasNotifications
  }

  private fun granted(permission: String): Boolean =
      ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
}
