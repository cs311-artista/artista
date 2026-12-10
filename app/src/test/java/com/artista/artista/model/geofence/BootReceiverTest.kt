// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.geofence

import android.Manifest
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.notifications.NotifyingArtwork
import com.artista.artista.model.notifications.NotifyingArtworksCacheDataStore
import com.artista.artista.model.notifications.NotifyingArtworksSnapshot
import com.artista.artista.model.notifications.notifyingArtworksDataStore
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BootReceiverTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val cache =
      FakeNotifyingArtworksCache(
          NotifyingArtworksSnapshot(
              "user",
              listOf(NotifyingArtwork("a", "Artwork a", latitude = 46.52, longitude = 6.63)),
          )
      )
  private val client = mockk<GeofencingClient>()
  private val broadcast = AsyncBroadcast()
  private val receiver = BootReceiver(cache).asyncOn(broadcast)

  @Before
  fun setUp() {
    mockkStatic(LocationServices::class)
    every { LocationServices.getGeofencingClient(any<Context>()) } returns client
    every { client.removeGeofences(any<PendingIntent>()) } returns Tasks.forResult<Void>(null)
    every { client.addGeofences(any(), any()) } returns Tasks.forResult<Void>(null)
    grantNearbyAlertPermissions()
  }

  @After fun tearDown() = unmockkAll()

  private fun boot() = receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

  @Test
  fun `re-registers the cached notifying artworks after boot`() {
    boot()
    broadcast.awaitFinished()

    verify {
      client.addGeofences(
          match { request -> request.geofences.map { it.requestId } == listOf("a") },
          any(),
      )
    }
  }

  @Test
  fun `unregisters geofences instead of re-registering when notification permission is missing`() {
    shadowOf(context.applicationContext as Application)
        .denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

    boot()
    broadcast.awaitFinished()

    verify(exactly = 1) { client.removeGeofences(any<PendingIntent>()) }
    verify(exactly = 0) { client.addGeofences(any(), any()) }
  }

  @Test
  fun `uses the DataStore cache when no cache is injected`() = runBlocking {
    val dataStoreCache = NotifyingArtworksCacheDataStore(context.notifyingArtworksDataStore)
    val snapshot =
        NotifyingArtworksSnapshot(
            "user",
            listOf(NotifyingArtwork("from-datastore", "Cached artwork", 46.52, 6.63)),
        )
    dataStoreCache.clear()
    dataStoreCache.write(snapshot)
    val fallbackBroadcast = AsyncBroadcast()
    val fallbackReceiver = BootReceiver().asyncOn(fallbackBroadcast)

    try {
      fallbackReceiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
      fallbackBroadcast.awaitFinished()

      verify {
        client.addGeofences(
            match { request -> request.geofences.map { it.requestId } == listOf("from-datastore") },
            any(),
        )
      }
    } finally {
      dataStoreCache.clear()
    }
  }

  @Test
  fun `ignores every other action`() {
    receiver.onReceive(context, Intent("some.other.ACTION"))

    verify(exactly = 0) { receiver.goAsync() }
    verify(exactly = 0) { client.addGeofences(any(), any()) }
  }

  @Test
  fun `a cache failure registers nothing but still finishes the broadcast`() {
    cache.readFailure = IllegalStateException("boom")

    boot()
    broadcast.awaitFinished()

    verify(exactly = 0) { client.addGeofences(any(), any()) }
  }

  @Test
  fun `a registration failure still finishes the broadcast`() {
    every { client.addGeofences(any(), any()) } returns
        Tasks.forException<Void>(IllegalStateException("boom"))

    boot()
    broadcast.awaitFinished()
  }

  private fun grantNearbyAlertPermissions() {
    shadowOf(context.applicationContext as Application)
        .grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
  }
}
