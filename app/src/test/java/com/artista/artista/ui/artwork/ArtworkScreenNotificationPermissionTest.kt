// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import android.Manifest
import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import com.artista.artista.model.notifications.ArtworkNotificationManager
import com.artista.artista.model.user.FakeUserRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Covers enabling artwork notifications from the screen after permissions are already granted. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtworkScreenNotificationPermissionTest {
  @get:Rule val composeRule = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()

  @Before
  fun grantNearbyAlertPermissions() {
    shadowOf(app)
        .grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS,
        )
  }

  @Test
  fun grantedPermissions_toggleNotificationWhenEnableIsPending() {
    val artwork =
        Artwork(
            uid = "artwork-1",
            name = "Test Artwork",
            artist = null,
            description = null,
            conceptionDate = null,
            museum = null,
            location = Location(latitude = 46.5, longitude = 6.6, name = "Museum"),
            dimension = null,
        )
    val artworkRepository =
        ArtworkRepositoryLocal().apply { putArtworkInRepositoryUnsavedSection(artwork) }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } just Runs
    coEvery { notificationManager.enable(artwork) } just Runs
    val viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            artworkRepository,
            artworkRepository,
            FakeAddressRepository(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    composeRule.setContent {
      MaterialTheme {
        ArtworkScreen(
            artworkScreenViewModel = viewModel,
            onBackClick = {},
            onShowOnMapClick = {},
        )
      }
    }
    composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.artwork != null }

    composeRule.onNodeWithTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL).performClick()
    composeRule.waitForIdle()

    coVerify(exactly = 1) { notificationManager.ensureCanEnable(artwork.uid) }
    coVerify(exactly = 1) { notificationManager.enable(artwork) }
  }

  @Test
  fun activeNotification_bellClickDisablesNotificationDirectly() {
    val artwork =
        Artwork(
            uid = "artwork-1",
            name = "Test Artwork",
            artist = null,
            description = null,
            conceptionDate = null,
            museum = null,
            location = Location(latitude = 46.5, longitude = 6.6, name = "Museum"),
            dimension = null,
        )
    val artworkRepository =
        ArtworkRepositoryLocal().apply { putArtworkInRepositoryUnsavedSection(artwork) }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns flowOf(setOf(artwork.uid))
    coEvery { notificationManager.disable(artwork.uid) } just Runs
    val viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            artworkRepository,
            artworkRepository,
            FakeAddressRepository(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    composeRule.setContent {
      MaterialTheme {
        ArtworkScreen(
            artworkScreenViewModel = viewModel,
            onBackClick = {},
            onShowOnMapClick = {},
        )
      }
    }
    composeRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value.artwork != null && viewModel.uiState.value.isNotificationActive
    }

    composeRule.onNodeWithTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL).performClick()
    composeRule.waitForIdle()

    coVerify(exactly = 1) { notificationManager.disable(artwork.uid) }
    coVerify(exactly = 0) { notificationManager.ensureCanEnable(artwork.uid) }
    coVerify(exactly = 0) { notificationManager.enable(artwork) }
  }

  @Test
  fun notificationBell_isDisplayedWhenArtworkHasLocation() {
    val locatedArtwork =
        artwork(location = Location(latitude = 46.5, longitude = 6.6, name = "Museum"))
    val locatedViewModel = createViewModel(locatedArtwork, mockNotificationManager())
    setScreen(locatedViewModel)

    composeRule.onAllNodesWithTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL).assertCountEquals(1)
  }

  @Test
  fun notificationBell_isAbsentWhenArtworkHasNoLocation() {
    val artworkWithoutLocation = artwork(location = null)
    val unlocatedViewModel = createViewModel(artworkWithoutLocation, mockNotificationManager())
    setScreen(unlocatedViewModel)

    composeRule.onAllNodesWithTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL).assertCountEquals(0)
  }

  @Test
  fun notificationBell_isEnabledWhenIdleAndDisabledWhileRegistrationIsInProgress() {
    val artwork = artwork(location = Location(latitude = 46.5, longitude = 6.6, name = "Museum"))
    val notificationManager = mockNotificationManager()
    val canEnable = CompletableDeferred<Unit>()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } coAnswers { canEnable.await() }
    coEvery { notificationManager.enable(artwork) } just Runs
    val viewModel = createViewModel(artwork, notificationManager)
    setScreen(viewModel)
    val notificationBell = composeRule.onNodeWithTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL)
    val saveButton = composeRule.onNodeWithTag(ArtworkTestTags.SAVE_BUTTON)

    notificationBell.assertIsEnabled()
    saveButton.assertIsEnabled()
    composeRule.runOnIdle { viewModel.toggleNotification() }
    composeRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value.isNotificationRegistrationInProgress
    }
    notificationBell.assertIsNotEnabled()
    saveButton.assertIsNotEnabled()

    canEnable.complete(Unit)
    composeRule.waitUntil(timeoutMillis = 5_000) {
      !viewModel.uiState.value.isNotificationRegistrationInProgress
    }
    notificationBell.assertIsEnabled()
  }

  private fun artwork(location: Location?) =
      Artwork(
          uid = "artwork-1",
          name = "Test Artwork",
          artist = null,
          description = null,
          conceptionDate = null,
          museum = null,
          location = location,
          dimension = null,
      )

  private fun mockNotificationManager(): ArtworkNotificationManager =
      mockk<ArtworkNotificationManager>().also {
        every { it.notifyingArtworkIds } returns emptyFlow()
      }

  private fun createViewModel(
      artwork: Artwork,
      notificationManager: ArtworkNotificationManager,
  ): ArtworkScreenViewModel {
    val artworkRepository =
        ArtworkRepositoryLocal().apply { putArtworkInRepositoryUnsavedSection(artwork) }
    return ArtworkScreenViewModel(
        artwork.uid,
        artworkRepository,
        artworkRepository,
        FakeAddressRepository(),
        FakeLocationProvider(),
        FakeAuthRepository(),
        SavedArtistsRepository(FakeUserRepository()),
        notificationManager,
    )
  }

  private fun setScreen(viewModel: ArtworkScreenViewModel) {
    composeRule.setContent {
      MaterialTheme {
        ArtworkScreen(
            artworkScreenViewModel = viewModel,
            onBackClick = {},
            onShowOnMapClick = {},
        )
      }
    }
    composeRule.waitUntil(timeoutMillis = 5_000) { viewModel.uiState.value.artwork != null }
  }
}
