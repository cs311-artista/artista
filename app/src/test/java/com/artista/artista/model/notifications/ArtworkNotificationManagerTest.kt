// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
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
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
  fun enable_withNearbyAlertPermissionsRegistersArtworkGeofence() = runTest {
    grantNearbyAlertPermissions()
    val artwork = artwork("art-1")

    manager.enable(artwork)

    coVerify(exactly = 1) {
      geofenceManager.register(listOf(NotifyingArtwork("art-1", "Artwork art-1", 46.5, 6.6)))
    }
  }

  @Test
  fun notifyingArtworkIds_emitsEmptyWhenCachedSnapshotBelongsToAnotherUser() = runTest {
    cache.write(
        NotifyingArtworksSnapshot(
            "another-user",
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    )

    assertEquals(emptySet<String>(), manager.notifyingArtworkIds.first())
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
  fun enable_withoutNearbyAlertPermissionsWritesPreferenceAndCacheWithoutRegisteringGeofences() =
      runTest {
        denyNearbyAlertPermissions()
        val artwork = artwork("art-1")

        manager.enable(artwork)

        assertEquals(
            listOf("art-1"),
            userRepository.storedUser(userId)?.preference?.notifyingArtworks,
        )
        assertEquals(listOf("art-1"), cache.read()?.artworks?.map { it.id })
        coVerify(exactly = 0) { geofenceManager.register(any()) }
      }

  @Test
  fun enable_withOnlyCoarseLocationPermissionDoesNotRegisterGeofences() = runTest {
    denyNearbyAlertPermissions()
    shadowOf(context.applicationContext as Application)
        .grantPermissions(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    val artwork = artwork("art-1")

    manager.enable(artwork)

    assertEquals(
        PackageManager.PERMISSION_DENIED,
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION),
    )
    assertEquals(
        PackageManager.PERMISSION_GRANTED,
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION),
    )
    assertEquals(listOf("art-1"), userRepository.storedUser(userId)?.preference?.notifyingArtworks)
    assertEquals(listOf("art-1"), cache.read()?.artworks?.map { it.id })
    coVerify(exactly = 0) { geofenceManager.register(any()) }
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
  fun enable_whenPreferenceWriteIsCancelled_rollsBackCacheAndRethrowsCancellation() = runTest {
    denyNearbyAlertPermissions()
    val previous =
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("existing", "Existing", 46.5, 6.6)),
        )
    cache.write(previous)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf("existing")),
        )
    )
    userRepository.writeFailure = CancellationException("Preference write cancelled")

    val thrown = runCatching { manager.enable(artwork("art-1")) }.exceptionOrNull()

    assertTrue(thrown is CancellationException)
    assertEquals(previous, cache.read())
    assertEquals(
        listOf("existing"),
        userRepository.storedUser(userId)?.preference?.notifyingArtworks,
    )
  }

  @Test
  fun disable_removesLocalAndRemoteRegistration() = runTest {
    grantNearbyAlertPermissions()
    val artwork = artwork("art-1")
    savedArtworksRepository.saveArtwork(artwork)
    manager.enable(artwork)

    manager.disable(artwork.uid)

    assertTrue(cache.read()?.artworks.isNullOrEmpty())
    assertTrue(userRepository.storedUser(userId)?.preference?.notifyingArtworks.isNullOrEmpty())
    assertFalse("art-1" in manager.notifyingArtworkIds.first())
  }

  @Test
  fun disable_withNearbyAlertPermissionsRegistersRemainingArtworkGeofences() = runTest {
    grantNearbyAlertPermissions()
    val initialArtworks =
        listOf(
            NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6),
            NotifyingArtwork("art-2", "Artwork 2", 46.6, 6.7),
        )
    cache.write(NotifyingArtworksSnapshot(userId, initialArtworks))
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf("art-1", "art-2")),
        )
    )

    manager.disable("art-1")

    coVerify(exactly = 1) {
      geofenceManager.register(listOf(NotifyingArtwork("art-2", "Artwork 2", 46.6, 6.7)))
    }
  }

  @Test
  fun disable_withoutNearbyAlertPermissionsStillRemovesLocalAndRemoteRegistration() = runTest {
    denyNearbyAlertPermissions()
    val snapshot =
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    cache.write(snapshot)
    userRepository.store(
        User(uid = userId, preference = UserPreference(notifyingArtworks = listOf("art-1")))
    )

    manager.disable("art-1")

    coVerify(exactly = 0) { geofenceManager.unregisterAll() }
    coVerify(exactly = 0) { geofenceManager.register(any()) }
    assertTrue(cache.read()?.artworks.isNullOrEmpty())
    assertTrue(userRepository.storedUser(userId)?.preference?.notifyingArtworks.isNullOrEmpty())
  }

  @Test
  fun disable_whenGeofenceRegistrationIsCancelled_rethrowsCancellation() = runTest {
    grantNearbyAlertPermissions()
    val initialArtworks =
        listOf(
            NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6),
            NotifyingArtwork("art-2", "Artwork 2", 46.6, 6.7),
        )
    val previous = NotifyingArtworksSnapshot(userId, initialArtworks)
    cache.write(previous)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf("art-1", "art-2")),
        )
    )
    val cancellation = CancellationException("Geofence registration cancelled")
    coEvery { geofenceManager.register(any()) } throws cancellation

    val thrown = runCatching { manager.disable("art-1") }.exceptionOrNull()

    assertSame(cancellation, thrown)
    assertEquals(previous, cache.read())
    assertEquals(
        listOf("art-1", "art-2"),
        userRepository.storedUser(userId)?.preference?.notifyingArtworks,
    )
    coVerify(exactly = 2) { geofenceManager.register(any()) }
  }

  @Test
  fun disable_whenPreferenceRemovalIsCancelled_rethrowsCancellation() = runTest {
    grantNearbyAlertPermissions()
    val previous =
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    cache.write(previous)
    userRepository.store(
        User(uid = userId, preference = UserPreference(notifyingArtworks = listOf("art-1")))
    )
    val cancellation = CancellationException("Preference removal cancelled")
    userRepository.writeFailure = cancellation

    val thrown = runCatching { manager.disable("art-1") }.exceptionOrNull()

    assertSame(cancellation, thrown)
    assertEquals(previous, cache.read())
    assertEquals(
        listOf("art-1"),
        userRepository.storedUser(userId)?.preference?.notifyingArtworks,
    )
    coVerify(exactly = 1) { geofenceManager.register(emptyList()) }
    coVerify(exactly = 1) { geofenceManager.register(previous.artworks) }
  }

  @Test
  fun disable_whenGeofenceRegistrationFails_rollsBackWithoutRemovingPreference() = runTest {
    grantNearbyAlertPermissions()
    val initialArtworks =
        listOf(
            NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6),
            NotifyingArtwork("art-2", "Artwork 2", 46.6, 6.7),
        )
    val previous = NotifyingArtworksSnapshot(userId, initialArtworks)
    cache.write(previous)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf("art-1", "art-2")),
        )
    )
    val geofenceFailure = IllegalStateException("Could not register geofences")
    coEvery { geofenceManager.register(any()) } throws geofenceFailure

    val thrown = runCatching { manager.disable("art-1") }.exceptionOrNull()

    assertEquals(IllegalStateException::class.java, thrown?.javaClass)
    assertEquals(previous, cache.read())
    assertEquals(
        listOf("art-1", "art-2"),
        userRepository.storedUser(userId)?.preference?.notifyingArtworks,
    )
    coVerify(exactly = 1) {
      geofenceManager.register(match { it.map(NotifyingArtwork::id) == listOf("art-2") })
    }
    coVerify(exactly = 1) { geofenceManager.register(previous.artworks) }
  }

  @Test
  fun disable_whenPreferenceRemovalFails_rollsBackDeviceStateWithoutPropagatingFailure() = runTest {
    grantNearbyAlertPermissions()
    val previous =
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    cache.write(previous)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf("art-1")),
        )
    )
    val writeFailure = IllegalStateException("Could not update preference")
    userRepository.writeFailure = writeFailure

    val thrown = runCatching { manager.disable("art-1") }.exceptionOrNull()

    assertEquals(IllegalStateException::class.java, thrown?.javaClass)
    assertEquals(listOf("art-1"), cache.read()?.artworks?.map { it.id })
    assertEquals(
        listOf("art-1"),
        userRepository.storedUser(userId)?.preference?.notifyingArtworks,
    )
    coVerify(exactly = 1) { geofenceManager.register(emptyList()) }
    coVerify(exactly = 1) { geofenceManager.register(previous.artworks) }
  }

  @Test
  fun isNotifying_returnsWhetherArtworkExistsInCurrentUsersCache() = runTest {
    cache.write(
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    )

    assertTrue(manager.isNotifying("art-1"))
    assertFalse(manager.isNotifying("unknown"))
  }

  @Test
  fun clear_unregistersAllGeofencesAndClearsDeviceCache() = runTest {
    denyNearbyAlertPermissions()
    cache.write(
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    )

    manager.clear()

    assertEquals(null, cache.read())
    coVerify(exactly = 1) { geofenceManager.unregisterAll() }
  }

  @Test
  fun isNotifying_returnsFalseWhenCacheBelongsToAnotherUser() = runTest {
    cache.write(
        NotifyingArtworksSnapshot(
            "another-user",
            listOf(NotifyingArtwork("art-1", "Artwork 1", 46.5, 6.6)),
        )
    )

    assertFalse(manager.isNotifying("art-1"))
  }

  @Test
  fun isNotifying_whenSignedOut_throwsUnauthorized() = runTest {
    authRepository.setAuthState(null)

    val thrown = runCatching { manager.isNotifying("art-1") }.exceptionOrNull()

    assertTrue(thrown is AppException.Unauthorized)
  }

  @Test
  fun reconcile_replacesOtherUsersCacheAndKeepsOnlyDistinctSavedArtworksWithLocations() = runTest {
    grantNearbyAlertPermissions()
    val current = artwork("keep")
    val noLocation = artwork("no-location").copy(location = null)
    savedArtworksRepository.saveArtwork(current)
    savedArtworksRepository.saveArtwork(noLocation)
    userRepository.store(
        User(
            uid = userId,
            preference =
                UserPreference(
                    notifyingArtworks = listOf("keep", "keep", "no-location", "not-saved")
                ),
        )
    )
    cache.write(
        NotifyingArtworksSnapshot(
            "previous-user",
            listOf(NotifyingArtwork("old", "Old artwork", 40.0, 5.0)),
        )
    )

    manager.reconcile(userId)

    val expected =
        NotifyingArtworksSnapshot(
            userId,
            listOf(
                NotifyingArtwork(
                    id = "keep",
                    name = "Artwork keep",
                    latitude = 46.5,
                    longitude = 6.6,
                )
            ),
        )
    assertEquals(expected, cache.read())
    coVerify(exactly = 1) { geofenceManager.unregisterAll() }
    coVerify(exactly = 1) { geofenceManager.register(expected.artworks) }
  }

  @Test
  fun reconcile_whenCacheIsMalformed_rebuildsCacheAndRegistersGeofences() = runTest {
    grantNearbyAlertPermissions()
    val artwork = artwork("art-1")
    savedArtworksRepository.saveArtwork(artwork)
    userRepository.store(
        User(
            uid = userId,
            preference = UserPreference(notifyingArtworks = listOf(artwork.uid)),
        )
    )
    cache.readFailure = AppException.InvalidData("Malformed cache")

    manager.reconcile(userId)
    cache.readFailure = null

    val expected =
        NotifyingArtworksSnapshot(
            userId,
            listOf(NotifyingArtwork(artwork.uid, artwork.name, 46.5, 6.6)),
        )
    assertEquals(expected, cache.read())
    coVerify(exactly = 1) { geofenceManager.register(expected.artworks) }
    coVerify(exactly = 0) { geofenceManager.unregisterAll() }
  }

  private fun denyNearbyAlertPermissions() {
    shadowOf(context.applicationContext as Application)
        .denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
  }

  private fun grantNearbyAlertPermissions() {
    shadowOf(context.applicationContext as Application)
        .grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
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
