// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.R
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artist.failingWikiDataRepository
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.utils.FakeActivityResultRegistryOwner
import com.artista.artista.utils.RecordingActivityResultRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/**
 * Tests how the Overview screen reports a failure to the user.
 *
 * It runs on Robolectric so that the text of the toast can be read through [ShadowToast].
 *
 * @author Timz3rr
 */
@RunWith(RobolectricTestRunner::class)
class OverviewScreenErrorTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()

  @Before
  fun setup() {
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    USER_LOCATION_PERMISSIONS.forEach { permission ->
      instrumentation.uiAutomation.grantRuntimePermission(
          instrumentation.targetContext.packageName,
          permission,
      )
    }
  }

  /**
   * Checks that a network failure while loading shows the network error in a toast.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewScreen_whenLoadFailsWithNetworkError_showsNetworkErrorToast() {
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(AppException.Network()),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    composeTestRule.setContent { MaterialTheme { OverviewScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
  }

  /**
   * Checks that a saved-artist load failure shows a toast and is cleared from the ViewModel state.
   *
   * @author Copilot
   */
  @Test
  fun overviewScreen_whenSavedArtistLoadFails_showsToastAndClearsError() {
    val authRepository = FakeAuthRepository()
    val userRepository = FakeUserRepository().apply { readFailure = AppException.Network() }
    val viewModel =
        OverviewViewModel(
            ArtworkRepositoryLocal(),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            authRepository,
            SavedArtistsRepository(userRepository),
        )

    composeTestRule.setContent { MaterialTheme { OverviewScreen(viewModel = viewModel) } }
    authRepository.setAuthState(FakeAuthUser(uid = "saved-artist-user"))
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
    assertNull(viewModel.uiState.value.artistPreferenceErrorMessageRes)
  }

  /**
   * Checks that a failure while loading shows the friendly load error message on screen.
   *
   * @author Timz3rr
   */
  @Test
  fun overviewScreen_whenLoadFails_showsFriendlyLoadErrorMessage() {
    val viewModel =
        OverviewViewModel(
            failingWikiDataRepository(AppException.Network()),
            ArtworkRepositoryLocal(),
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    composeTestRule.setContent { MaterialTheme { OverviewScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()

    val loadError =
        ApplicationProvider.getApplicationContext<Context>().getString(R.string.overview_load_error)
    composeTestRule
        .onNode(
            hasText(loadError) and hasAnyAncestor(hasTestTag(OverviewTestTags.ERROR_MESSAGE)),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
    assertEquals("Oops! We couldn't load artworks around you right now.", loadError)
  }

  /**
   * Checks that Overview never launches the location dialog on its own.
   *
   * The explanation screen owns the request, so Overview only observes the result. Otherwise the
   * user who chose to continue without location would be prompted again immediately.
   */
  @Test
  fun overviewScreen_whenLocationIsMissing_doesNotLaunchTheSystemDialog() {
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    val registry = RecordingActivityResultRegistry()
    val registryOwner = FakeActivityResultRegistryOwner(registry)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
        MaterialTheme { OverviewScreen(viewModel = viewModel, hasLocationPermissions = { false }) }
      }
    }
    composeTestRule.waitForIdle()

    assertNull(registry.launchedRequestCode)
  }

  /**
   * Checks that a missing permission leaves Overview on its load error and the Saved artworks
   * action, not an empty list.
   *
   * The error now arrives implicitly from `UserLocationProvider.getUserLocation()` throwing; the
   * old explicit `setErrorMessage` call was removed with the request ownership.
   */
  @Test
  fun overviewScreen_whenPermissionIsMissing_showsLoadErrorAndSavedArtworksAction() {
    val repository = ArtworkRepositoryLocal()
    val viewModel =
        OverviewViewModel(
            repository,
            repository,
            FakeLocationProvider(errorType = AppException.PermissionsError()),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    val registry = RecordingActivityResultRegistry()
    val registryOwner = FakeActivityResultRegistryOwner(registry)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
        MaterialTheme { OverviewScreen(viewModel = viewModel, hasLocationPermissions = { false }) }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(OverviewTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.SAVED_ARTWORKS_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS).assertDoesNotExist()
    assertNull(registry.launchedRequestCode)
  }
}
