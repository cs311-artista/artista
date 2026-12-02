// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
// Co-authored-by: qwen3.5
package com.artista.artista.model.geofence

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.artista.artista.model.error.AppException
import com.artista.artista.model.notifications.NotifyingArtwork
import com.artista.artista.resources.C
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlin.jvm.java
import kotlinx.coroutines.tasks.await

/**
 * Manages geofences for artworks in the application.
 *
 * This class provides functionality to register and unregister geofences for a list of artworks. It
 * uses the Geofencing API to monitor the user's proximity to the artworks and triggers
 * notifications when the user loiters within a specified region.
 */
class GeofenceManager(
    private val context: Context,
    private val client: GeofencingClient = LocationServices.getGeofencingClient(context),
) {
  companion object {
    private const val MILLIS_PER_MINUTE = 60_000
    private const val LOITERING_MINUTES = 2
  }

  private val pendingIntent: PendingIntent by lazy {
    // Must be explicit (Android 14) and mutable (Android 12+)
    val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
    val flags =
        PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
    PendingIntent.getBroadcast(context, 0, intent, flags)
  }

  /**
   * Registers geofences for a list of artworks.
   *
   * @param artworks cached artworks for which geofences need to be registered
   * @throws AppException.NotificationLimitReached when the geofence limit is exceeded
   * @throws AppException.PermissionsError when required location permissions are missing
   * @throws AppException.UserLocationError when geofencing is unavailable
   * @author 5kyPhy
   */
  @SuppressLint("MissingPermission") // caller guarantees permissions
  suspend fun register(artworks: List<NotifyingArtwork>) {
    val uniqueArtworks = artworks.distinctBy { it.id }
    if (uniqueArtworks.size > C.Geofence.MAX_NOTIFIABLE_ARTWORKS) {
      throw AppException.NotificationLimitReached(C.Geofence.MAX_NOTIFIABLE_ARTWORKS)
    }

    if (uniqueArtworks.isEmpty()) {
      unregisterAll()
      return
    }

    val geofences = uniqueArtworks.map { artwork ->
      Geofence.Builder()
          .setRequestId(artwork.id)
          .setCircularRegion(
              artwork.latitude,
              artwork.longitude,
              C.Geofence.GEOFENCE_RADIUS,
          )
          .setExpirationDuration(Geofence.NEVER_EXPIRE)
          .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_DWELL)
          .setLoiteringDelay(LOITERING_MINUTES * MILLIS_PER_MINUTE)
          .build()
    }

    unregisterAll()

    val request =
        GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_DWELL)
            .addGeofences(geofences)
            .build()

    geofencingOperation { client.addGeofences(request, pendingIntent).await() }
  }

  /**
   * Unregisters all geofences associated with the current pending intent.
   *
   * @throws AppException.PermissionsError when required location permissions are missing
   * @throws AppException.UserLocationError when geofencing is unavailable
   * @author 5kyPhy
   */
  suspend fun unregisterAll() {
    geofencingOperation { client.removeGeofences(pendingIntent).await() }
  }

  private suspend fun geofencingOperation(block: suspend () -> Unit) {
    try {
      block()
    } catch (exception: SecurityException) {
      throw AppException.PermissionsError("Location permission is missing", exception)
    } catch (exception: ApiException) {
      if (exception.statusCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) {
        throw AppException.UserLocationError("Geofencing is unavailable", exception)
      }
      throw exception
    }
  }
}
