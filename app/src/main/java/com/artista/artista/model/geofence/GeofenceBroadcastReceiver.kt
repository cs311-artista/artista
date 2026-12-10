// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.geofence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.artista.artista.R
import com.artista.artista.model.notifications.NotificationHelper
import com.artista.artista.model.notifications.NotifyingArtworksCache
import com.artista.artista.model.notifications.NotifyingArtworksCacheDataStore
import com.artista.artista.model.notifications.notifyingArtworksDataStore
import com.artista.artista.ui.error.launchCatching
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Handles geofence dwell events and shows proximity notifications for cached notifying artworks.
 *
 * @param notifyingArtworksCache cache used to retrieve notifying artworks
 * @author 5kyPhy
 */
class GeofenceBroadcastReceiver(
    private val notifyingArtworksCache: NotifyingArtworksCache? = null
) : BroadcastReceiver() {

  override fun onReceive(
      context: Context,
      intent: Intent,
  ) {
    val event = GeofencingEvent.fromIntent(intent) ?: return
    if (event.hasError()) {
      Log.e("Geofence", GeofenceStatusCodes.getStatusCodeString(event.errorCode))
      if (event.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) {
        val appContext = context.applicationContext
        val pending = goAsync()
        receiverScope
            .launchCatching(
                tag = TAG,
                onError = { error -> Log.e(TAG, "Could not restore unavailable geofences", error) },
            ) {
              val cache =
                  notifyingArtworksCache
                      ?: NotifyingArtworksCacheDataStore(appContext.notifyingArtworksDataStore)
              val snapshot = cache.read()
              GeofenceManager(appContext).register(snapshot?.artworks.orEmpty())
            }
            .invokeOnCompletion { pending.finish() }
      }
      return
    }
    if (event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_DWELL) return

    val ids = event.triggeringGeofences?.map { it.requestId } ?: return
    val appContext = context.applicationContext
    val pending = goAsync() // safely enables short async work for DB lookup

    receiverScope
        .launchCatching(
            tag = TAG,
            onError = { error ->
              Log.e(TAG, "Error occurred while processing geofence event", error)
            },
        ) {
          val cache =
              notifyingArtworksCache
                  ?: NotifyingArtworksCacheDataStore(appContext.notifyingArtworksDataStore)
          val artworks = cache.read()?.artworks.orEmpty()
          ids.forEach { id ->
            val artwork = artworks.find { it.id == id } ?: return@forEach
            val title = artwork.name ?: appContext.getString(R.string.artwork_unknown_title)
            NotificationHelper.showProximityNotification(
                appContext,
                artwork.id,
                appContext.getString(R.string.notification_proximity_title, title),
                appContext.getString(R.string.notification_proximity_text, title),
            )
          }
        }
        .invokeOnCompletion { pending.finish() }
  }

  private companion object {
    private var TAG = GeofenceBroadcastReceiver::class.java.simpleName
    val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  }
}
