// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.notifications

import android.content.Context
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.authentication.AuthRepositoryProvider
import com.artista.artista.model.geofence.GeofenceManager
import com.artista.artista.model.user.UserRepositoryProvider

/**
 * Provides the single [ArtworkNotificationManager] of the process.
 *
 * There must be exactly one: its lock is what serializes the updates of the device cache and the
 * geofences, so two instances would each hold their own lock and could interleave their writes. It
 * therefore cannot be created in a Composable, whose `remember` is rebuilt every time the activity
 * is recreated while the activity-scoped ViewModels keep the instance they were given first.
 *
 * @author 5kyPhy, krfpn
 */
object ArtworkNotificationManagerProvider {
  @Volatile private var instance: ArtworkNotificationManager? = null

  /**
   * Returns the manager of the process, creating it on the first call.
   *
   * @param context any context: only its application context is kept, so an activity is not leaked
   * @return the manager shared by the whole process
   * @author 5kyPhy, krfpn
   */
  fun get(context: Context): ArtworkNotificationManager = get(context, ::create)

  /**
   * Returns the manager of the process, creating it with [factory] on the first call.
   *
   * @param context any context: only its application context is handed to [factory]
   * @param factory builds the manager; the seam a test uses to avoid the Firebase-backed defaults
   * @return the manager shared by the whole process
   * @author 5kyPhy, krfpn
   */
  internal fun get(
      context: Context,
      factory: (Context) -> ArtworkNotificationManager,
  ): ArtworkNotificationManager =
      instance
          ?: synchronized(this) {
            instance ?: factory(context.applicationContext).also { instance = it }
          }

  /** Forgets the current manager, so that a test starts from a fresh one. */
  internal fun reset() {
    instance = null
  }

  private fun create(appContext: Context): ArtworkNotificationManager =
      ArtworkNotificationManagerImpl(
          context = appContext,
          authRepository = AuthRepositoryProvider.repository,
          userRepository = UserRepositoryProvider.repository,
          savedArtworksRepository = ArtworkRepositoryProvider.savedArtworksRepository,
          cache = NotifyingArtworksCacheDataStore(appContext.notifyingArtworksDataStore),
          geofenceManager = GeofenceManager(appContext),
      )
}
