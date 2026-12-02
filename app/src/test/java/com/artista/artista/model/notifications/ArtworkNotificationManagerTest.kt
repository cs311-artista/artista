// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.geofence.FakeNotifyingArtworksCache
import com.artista.artista.model.geofence.GeofenceManager
import com.artista.artista.model.map.Location
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtworkNotificationManagerTest {
  private val userId = "user-1"
  private val authRepository = FakeAuthRepository(FakeAuthUser(userId))
  private val userRepository =
      FakeUserRepository().apply { store(User(userId, preference = UserPreference())) }
  private val savedArtworksRepository = ArtworkRepositoryLocal()
  private val cache = FakeNotifyingArtworksCache()
  private val geofenceManager = mockk<GeofenceManager>(relaxed = true)
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val manager =
      ArtworkNotificationManagerImpl(
          context,
          authRepository,
          userRepository,
          savedArtworksRepository,
          cache,
          geofenceManager,
      )

  @Test
  fun enable_savesNotificationPreferenceAndDeviceSnapshot() = runTest {
    val artwork = artwork("art-1")
    savedArtworksRepository.saveArtwork(artwork)

    manager.ensureCanEnable(artwork.uid)
    manager.enable(artwork)

    assertEquals(listOf("art-1"), userRepository.storedUser(userId)?.preference?.notifyingArtworks)
    assertEquals(listOf("art-1"), cache.read()?.artworks?.map { it.id })
    assertEquals(setOf("art-1"), manager.notifyingArtworkIds.first())
  }

  @Test
  fun enable_withoutLocationFailsBeforeChangingCacheOrPreference() = runTest {
    val artwork = artwork("art-1").copy(location = null)
    savedArtworksRepository.saveArtwork(artwork)

    val error = runCatching { manager.enable(artwork) }.exceptionOrNull()

    assertTrue(error is AppException.ArtworkLocationUnavailable)
    assertTrue(cache.read()?.artworks.isNullOrEmpty())
    assertTrue(userRepository.storedUser(userId)?.preference?.notifyingArtworks.isNullOrEmpty())
  }

  @Test
  fun ensureCanEnable_whenAtLimitThrowsNotificationLimitReached() = runTest {
    val fullSnapshot =
        NotifyingArtworksSnapshot(
            userId,
            List(100) { index -> NotifyingArtwork("art-$index", "Artwork $index", 46.5, 6.6) },
        )
    cache.write(fullSnapshot)

    val error = runCatching { manager.ensureCanEnable("new-artwork") }.exceptionOrNull()

    assertEquals(100, (error as AppException.NotificationLimitReached).max)
  }

  @Test
  fun enable_whenPreferenceWriteFailsRollsBackDeviceCache() = runTest {
    val artwork = artwork("art-1")
    savedArtworksRepository.saveArtwork(artwork)
    userRepository.writeFailure = IllegalStateException("write failed")

    val error = runCatching { manager.enable(artwork) }.exceptionOrNull()

    assertTrue(error is IllegalStateException)
    assertTrue(cache.read()?.artworks.isNullOrEmpty())
  }

  @Test
  fun disable_removesLocalAndRemoteRegistration() = runTest {
    val artwork = artwork("art-1")
    savedArtworksRepository.saveArtwork(artwork)
    manager.enable(artwork)

    manager.disable(artwork.uid)

    assertTrue(cache.read()?.artworks.isNullOrEmpty())
    assertTrue(userRepository.storedUser(userId)?.preference?.notifyingArtworks.isNullOrEmpty())
    assertFalse("art-1" in manager.notifyingArtworkIds.first())
  }

  private fun artwork(id: String) =
      Artwork(
          uid = id,
          name = "Artwork $id",
          artist = null,
          description = null,
          conceptionDate = null,
          museum = null,
          location = Location(longitude = 6.6, latitude = 46.5, name = null),
          dimension = null,
      )
}
