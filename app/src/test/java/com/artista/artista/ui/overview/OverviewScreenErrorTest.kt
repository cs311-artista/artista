// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.R
import com.artista.artista.model.artist.failingWikiDataRepository
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import org.junit.Assert.assertEquals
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
        )

    composeTestRule.setContent { MaterialTheme { OverviewScreen(viewModel = viewModel) } }
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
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
    assertEquals("Oops! We couldn't find artworks around you right now.", loadError)
  }
}
