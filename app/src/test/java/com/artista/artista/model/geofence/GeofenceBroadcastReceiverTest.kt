// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.geofence

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.R
import com.artista.artista.model.notifications.NotificationHelper
import com.artista.artista.model.notifications.NotifyingArtwork
import com.artista.artista.model.notifications.NotifyingArtworksSnapshot
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import io.mockk.verifySequence
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GeofenceBroadcastReceiverTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val cache =
      FakeNotifyingArtworksCache(
          NotifyingArtworksSnapshot(
              "user",
              listOf(
                  NotifyingArtwork("a", "Mona Lisa", latitude = 46.52, longitude = 6.63),
                  NotifyingArtwork("b", "Artwork b", latitude = 46.53, longitude = 6.63),
              ),
          )
      )
  private val broadcast = AsyncBroadcast()
  private val receiver = GeofenceBroadcastReceiver(cache).asyncOn(broadcast)
  private val geofencingClient = mockk<GeofencingClient>()

  @Before
  fun setUp() {
    mockkStatic(GeofencingEvent::class)
    mockkStatic(LocationServices::class)
    mockkObject(NotificationHelper)
    every { LocationServices.getGeofencingClient(any<Context>()) } returns geofencingClient
    every { geofencingClient.removeGeofences(any<PendingIntent>()) } returns
        Tasks.forResult<Void>(null)
    every { geofencingClient.addGeofences(any(), any()) } returns Tasks.forResult<Void>(null)
    every { NotificationHelper.showProximityNotification(any(), any(), any(), any()) } just Runs
  }

  @After fun tearDown() = unmockkAll()

  private fun event(
      transition: Int = Geofence.GEOFENCE_TRANSITION_DWELL,
      failed: Boolean = false,
      eventErrorCode: Int = 1,
      ids: List<String>? = listOf("a"),
  ): GeofencingEvent = mockk {
    every { hasError() } returns failed
    every { errorCode } returns eventErrorCode
    every { geofenceTransition } returns transition
    every { triggeringGeofences } returns
        ids?.map { id -> mockk<Geofence> { every { requestId } returns id } }
  }

  private fun deliver(event: GeofencingEvent?) {
    every { GeofencingEvent.fromIntent(any()) } returns event
    receiver.onReceive(context, Intent())
  }

  private fun verifyNotifications(count: Int) =
      verify(exactly = count) {
        NotificationHelper.showProximityNotification(any(), any(), any(), any())
      }

  private fun assertIgnored() {
    verify(exactly = 0) { receiver.goAsync() }
    verifyNotifications(0)
  }

  @Test
  fun `ignores intents without a geofencing event`() {
    deliver(null)
    assertIgnored()
  }

  @Test
  fun `ignores events that carry an error`() {
    deliver(event(failed = true))
    assertIgnored()
  }

  @Test
  fun `re-registers cached geofences when geofencing is unavailable`() {
    deliver(event(failed = true, eventErrorCode = GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE))
    broadcast.awaitFinished()

    verify(exactly = 1) { receiver.goAsync() }
    verifySequence {
      geofencingClient.removeGeofences(any<PendingIntent>())
      geofencingClient.addGeofences(
          match { request -> request.geofences.map { it.requestId } == listOf("a", "b") },
          any(),
      )
    }
    verifyNotifications(0)
  }

  @Test
  fun `ignores transitions other than dwell`() {
    deliver(event(transition = Geofence.GEOFENCE_TRANSITION_ENTER))
    assertIgnored()
  }

  @Test
  fun `ignores events without triggering geofences`() {
    deliver(event(ids = null))
    assertIgnored()
  }

  @Test
  fun `posts a proximity notification for a saved artwork`() {
    deliver(event(ids = listOf("a")))
    broadcast.awaitFinished()

    verify(exactly = 1) {
      NotificationHelper.showProximityNotification(
          any(),
          "a",
          context.getString(R.string.notification_proximity_title, "Mona Lisa"),
          context.getString(R.string.notification_proximity_text, "Mona Lisa"),
      )
    }
  }

  @Test
  fun `posts one notification per triggering geofence`() {
    deliver(event(ids = listOf("a", "b")))
    broadcast.awaitFinished()

    verifyNotifications(2)
  }

  @Test
  fun `skips geofences that are no longer notifying`() {
    deliver(event(ids = listOf("gone")))
    broadcast.awaitFinished()

    verifyNotifications(0)
  }

  @Test
  fun `a cache failure posts nothing but still finishes the broadcast`() {
    cache.readFailure = IllegalStateException("boom")

    deliver(event())
    broadcast.awaitFinished()

    verifyNotifications(0)
  }
}
