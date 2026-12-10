// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.model.geofence

import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.error.AppException
import com.artista.artista.model.notifications.NotifyingArtwork
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.tasks.Tasks
import io.mockk.every
import io.mockk.mockk
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GeofenceManagerTest {
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val client = mockk<GeofencingClient>()
  private val manager = GeofenceManager(context, client)

  private val calls = mutableListOf<String>()
  private val removedWith = mutableListOf<PendingIntent>()
  private val requests = mutableListOf<GeofencingRequest>()

  @Before
  fun setUp() {
    every { client.removeGeofences(any<PendingIntent>()) } answers
        {
          calls += "remove"
          removedWith += firstArg<PendingIntent>()
          Tasks.forResult<Void>(null)
        }
    every { client.addGeofences(any(), any()) } answers
        {
          calls += "add"
          requests += firstArg<GeofencingRequest>()
          Tasks.forResult<Void>(null)
        }
  }

  @Test
  fun `register with no artworks only clears existing geofences`() = runTest {
    manager.register(emptyList())
    assertEquals(listOf("remove"), calls)
  }

  @Test
  fun `register replaces old geofences before adding the new ones`() = runTest {
    manager.register(listOf(testNotifyingArtwork("a"), testNotifyingArtwork("b")))

    assertEquals(listOf("remove", "add"), calls)
    val request = requests.single()
    assertEquals(listOf("a", "b"), request.geofences.map { it.requestId })
    assertEquals(GeofencingRequest.INITIAL_TRIGGER_DWELL, request.initialTrigger)
  }

  @Test
  fun `exactly 100 artworks are registered`() = runTest {
    manager.register(List(100) { testNotifyingArtwork("id$it") })
    assertEquals(100, requests.single().geofences.size)
  }

  @Test
  fun `more than 100 artworks are rejected with the notification limit error`() = runTest {
    val error = runCatching {
      manager.register(List(101) { testNotifyingArtwork("id$it") })
    }
        .exceptionOrNull()

    assertTrue(error is AppException.NotificationLimitReached)
    assertTrue(requests.isEmpty()) // nothing was added
  }

  @Test
  fun `duplicate artwork identifiers register a single geofence`() = runTest {
    manager.register(listOf(testNotifyingArtwork("a"), testNotifyingArtwork("a")))

    assertEquals(listOf("a"), requests.single().geofences.map { it.requestId })
  }

  @Test
  fun `the pending intent is an explicit mutable broadcast to the receiver`() = runTest {
    manager.register(listOf(testNotifyingArtwork("a")))

    val shadow = shadowOf(removedWith.single())
    assertTrue(shadow.isBroadcastIntent)
    assertEquals(
        GeofenceBroadcastReceiver::class.java.name,
        shadow.savedIntent.component?.className,
    )
    assertTrue(shadow.flags and PendingIntent.FLAG_MUTABLE != 0)
  }

  @Test
  fun `a failure from Play Services propagates`() = runTest {
    every { client.addGeofences(any(), any()) } returns
        Tasks.forException<Void>(IllegalStateException("boom"))

    val error = runCatching {
      manager.register(listOf(testNotifyingArtwork("a")))
    }
        .exceptionOrNull()
    assertTrue(error is IllegalStateException)
  }

  @Test
  fun `unregisterAll removes existing geofences`() = runTest {
    manager.unregisterAll()
    assertEquals(listOf("remove"), calls)
  }

  @Test
  fun `unregisterAll propagates failure`() = runTest {
    every { client.removeGeofences(any<PendingIntent>()) } returns
        Tasks.forException<Void>(IllegalStateException("boom"))
    val error = runCatching { manager.unregisterAll() }.exceptionOrNull()
    assertTrue(error is IllegalStateException)
  }

  @Test
  fun geofencingOperation_propagatesSecurityException_asPermissionsError() = runTest {
    assertThrowsSuspend<AppException.PermissionsError> {
      manager.geofencingOperation { throw SecurityException("boom") }
    }
  }

  @Test
  fun geofencingOperation_propagatesApiException_withErrorCode_asUserLocationError() = runTest {
    val error =
        ApiException(
            com.google.android.gms.common.api.Status(
                GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE,
                "boom",
            )
        )
    assertThrowsSuspend<AppException.UserLocationError> {
      manager.geofencingOperation { throw error }
    }
  }
}

private fun testNotifyingArtwork(id: String) =
    NotifyingArtwork(
        id = id,
        name = "Artwork $id",
        latitude = 46.52,
        longitude = 6.63,
    )

private suspend inline fun <reified T : Throwable> assertThrowsSuspend(
    crossinline block: suspend () -> Unit
) {
  try {
    block()
  } catch (exception: Throwable) {
    if (exception is T) return
    throw AssertionError(
        "Expected ${T::class.simpleName}, got ${exception::class.simpleName}",
        exception,
    )
  }
  throw AssertionError("Expected ${T::class.simpleName} to be thrown")
}
