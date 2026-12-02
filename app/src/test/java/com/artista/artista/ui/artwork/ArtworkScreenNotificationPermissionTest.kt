// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import android.Manifest
import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import com.artista.artista.model.notifications.ArtworkNotificationManager
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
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
}
