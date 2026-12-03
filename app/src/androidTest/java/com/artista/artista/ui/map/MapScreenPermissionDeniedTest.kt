// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.ui.error.toMessageRes
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import org.junit.Assert
import org.junit.Rule
import org.junit.Test

/**
 * Verifies that [MapScreen] reports the missing permission instead of launching the system dialog.
 *
 * The explanation before the request belongs to the app-start onboarding, so Map only observes the
 * resulting state.
 *
 * @author 5kyPhy
 */
class MapScreenPermissionDeniedTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /** Activity-result registry that would answer every location request with a denial. */
  private val denyingOwner =
      object : ActivityResultRegistryOwner {
        val launches = mutableListOf<Any?>()

        override val activityResultRegistry =
            object : ActivityResultRegistry() {
              override fun <I : Any?, O : Any?> onLaunch(
                  requestCode: Int,
                  contract: ActivityResultContract<I, O>,
                  input: I,
                  options: ActivityOptionsCompat?,
              ) {
                launches += input
                @Suppress("UNCHECKED_CAST")
                dispatchResult(
                    requestCode,
                    USER_LOCATION_PERMISSIONS.associateWith { false } as O,
                )
              }
            }
      }

  /** Verifies that a missing grant reports the permission error without launching a request. */
  @Test
  fun mapScreen_whenLocationIsMissing_thenReportsWithoutLaunching() {
    val viewModel =
        MapViewModel(
            wikiDataRepository = ArtworkRepositoryProvider.mockRepository,
            savedArtworksRepository = ArtworkRepositoryProvider.mockRepository,
            walkingRouteRepository = WalkingRouteRepositoryRemote(),
            FakeLocationProvider(errorType = AppException.PermissionsError()),
        )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides denyingOwner) {
        MapScreen(mapViewModel = viewModel, hasLocationPermissions = { false })
      }
    }
    composeTestRule.waitForIdle()

    Assert.assertFalse(viewModel.uiState.hasLocationPermission)
    Assert.assertEquals(AppException.PermissionsError().toMessageRes(), viewModel.uiState.errorMsg)
    Assert.assertTrue(denyingOwner.launches.isEmpty())
  }
}
