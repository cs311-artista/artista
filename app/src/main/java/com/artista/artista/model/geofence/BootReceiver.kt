// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.geofence

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.artista.artista.model.notifications.NotifyingArtworksCache
import com.artista.artista.model.notifications.NotifyingArtworksCacheDataStore
import com.artista.artista.model.notifications.notifyingArtworksDataStore
import com.artista.artista.ui.error.launchCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Re-registers geofences for cached notifying artworks after the device finishes booting.
 *
 * @param notifyingArtworksCache cache used to retrieve the notifying artworks
 * @author 5kyPhy
 */
class BootReceiver(private val notifyingArtworksCache: NotifyingArtworksCache? = null) :
    BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val appContext = context.applicationContext
    val pending = goAsync()
    receiverScope
        .launchCatching(
            tag = TAG,
            onError = { error -> Log.e(TAG, "Error occurred while processing boot event", error) },
        ) {
          val cache =
              notifyingArtworksCache
                  ?: NotifyingArtworksCacheDataStore(appContext.notifyingArtworksDataStore)
          val geofenceManager = GeofenceManager(appContext)
          if (hasNearbyAlertPermissions(appContext)) {
            val snapshot = cache.read()
            geofenceManager.register(snapshot?.artworks.orEmpty())
          } else {
            geofenceManager.unregisterAll()
          }
        }
        .invokeOnCompletion { pending.finish() }
  }

  private fun hasNearbyAlertPermissions(context: Context): Boolean {
    val hasForegroundLocation = granted(context, Manifest.permission.ACCESS_FINE_LOCATION)
    val hasBackgroundLocation =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            granted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    val hasNotifications =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            granted(context, Manifest.permission.POST_NOTIFICATIONS)
    return hasForegroundLocation && hasBackgroundLocation && hasNotifications
  }

  private fun granted(context: Context, permission: String): Boolean =
      ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  private companion object {
    private var TAG = BootReceiver::class.java.simpleName
    val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  }
}
