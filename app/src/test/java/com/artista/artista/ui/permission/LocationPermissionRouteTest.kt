// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.permission

import android.Manifest
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.location.hasUserLocationPermissions
import com.artista.artista.utils.FakeActivityResultRegistryOwner
import com.artista.artista.utils.ManualLifecycleOwner
import com.artista.artista.utils.RecordingActivityResultRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * Local (Robolectric) tests for [LocationPermissionRoute].
 *
 * The launcher is replaced by a [RecordingActivityResultRegistry] and the lifecycle by a
 * [ManualLifecycleOwner], so the tests observe the request and answer it without the real system
 * dialog. Back is driven through the host activity's dispatcher.
 */
@RunWith(AndroidJUnit4::class)
class LocationPermissionRouteTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val registry = RecordingActivityResultRegistry()
  private val lifecycleOwner = ManualLifecycleOwner()

  /** Verifies that an existing grant hands over immediately without showing the system dialog. */
  @Test
  fun route_whenAlreadyGranted_handsOverWithoutLaunching() {
    var handedOver = 0
    setRoute(hasPermissions = { true }, onPermissionGranted = { handedOver++ })
    composeTestRule.waitForIdle()

    assertEquals(1, handedOver)
    assertNull(registry.launchedRequestCode)
  }

  /**
   * Verifies that a missing grant shows the explanation instead of launching the dialog on entry.
   */
  @Test
  fun route_whenPermissionMissing_showsExplanationWithoutLaunching() {
    setRoute(hasPermissions = { false })
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.SCREEN).assertIsDisplayed()
    assertNull(registry.launchedRequestCode)
  }

  /**
   * Verifies that Not now shows the consequence and Continue without launching or leaving, and that
   * Continue from there hands over.
   */
  @Test
  fun route_whenNotNowClicked_showsRefusedStateWithoutLaunching() {
    var handedOver = 0
    var continued = 0
    setRoute(
        hasPermissions = { false },
        onPermissionGranted = { handedOver++ },
        onContinueWithoutLocation = { continued++ },
    )

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.NOT_NOW_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).assertDoesNotExist()
    assertNull(registry.launchedRequestCode)
    assertEquals(0, handedOver)
    assertEquals(0, continued)

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertEquals(1, continued)
    assertNull(registry.launchedRequestCode)
    assertEquals(0, handedOver)
  }

  /** Verifies that the allow action requests both location permissions from the system. */
  @Test
  fun route_whenAllowClicked_requestsBothLocationPermissions() {
    setRoute(hasPermissions = { false })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    composeTestRule.waitForIdle()

    val requested = (registry.launchedInput as Array<*>).map { it.toString() }.toSet()
    assertEquals(USER_LOCATION_PERMISSIONS, requested)
  }

  /** Verifies that granting in the system dialog hands over to the caller. */
  @Test
  fun route_whenDialogGrants_handsOverToOverview() {
    var permissionGranted = false
    var handedOver = 0
    setRoute(hasPermissions = { permissionGranted }, onPermissionGranted = { handedOver++ })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    permissionGranted = true
    deliverPermissions(fine = true, coarse = true)
    composeTestRule.waitForIdle()

    assertEquals(1, handedOver)
  }

  /** Verifies that denying in the system dialog shows the refused state and does not hand over. */
  @Test
  fun route_whenDialogDenies_showsRefusedStateWithoutHandingOver() {
    var handedOver = 0
    setRoute(hasPermissions = { false }, onPermissionGranted = { handedOver++ })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    deliverPermissions(fine = false, coarse = false)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.CONTINUE_BUTTON).assertIsDisplayed()
    assertEquals(0, handedOver)
  }

  /** Verifies that a coarse-only grant hands over instead of showing the refused state. */
  @Test
  fun route_whenOnlyApproximateGranted_handsOverInsteadOfShowingRefusedState() {
    var handedOver = 0
    shadowOf(composeTestRule.activity.application)
        .denyPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    setRoute(hasPermissions = ::hasUserLocationPermissions, onPermissionGranted = { handedOver++ })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    shadowOf(composeTestRule.activity.application)
        .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
    deliverPermissions(fine = false, coarse = true)
    composeTestRule.waitForIdle()

    assertEquals(1, handedOver)
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertDoesNotExist()
  }

  /** Verifies that the refused state's back action returns to the explanation without a request. */
  @Test
  fun route_whenBackClickedFromRefusedState_returnsToExplanation() {
    var handedOver = 0
    var continued = 0
    setRoute(
        hasPermissions = { false },
        onPermissionGranted = { handedOver++ },
        onContinueWithoutLocation = { continued++ },
    )

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    deliverPermissions(fine = false, coarse = false)
    composeTestRule.waitForIdle()
    val requestCodeAfterDenial = registry.launchedRequestCode
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.NOT_NOW_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertDoesNotExist()
    assertEquals(requestCodeAfterDenial, registry.launchedRequestCode)
    assertEquals(0, handedOver)
    assertEquals(0, continued)
  }

  /** Verifies that a grant made in system settings hands over when the user returns. */
  @Test
  fun route_whenGrantedInSettings_handsOverOnResume() {
    var permissionGranted = false
    var handedOver = 0
    setRoute(
        hasPermissions = { permissionGranted },
        onPermissionGranted = { handedOver++ },
        lifecycleState = Lifecycle.State.CREATED,
    )

    permissionGranted = true
    lifecycleOwner.moveTo(Lifecycle.State.RESUMED)
    composeTestRule.waitForIdle()

    assertEquals(1, handedOver)
  }

  /** Verifies that a grant observed twice, by the dialog and on resume, hands over only once. */
  @Test
  fun route_whenGrantObservedTwice_handsOverOnce() {
    var permissionGranted = false
    var handedOver = 0
    setRoute(
        hasPermissions = { permissionGranted },
        onPermissionGranted = { handedOver++ },
        lifecycleState = Lifecycle.State.CREATED,
    )

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    permissionGranted = true
    deliverPermissions(fine = true, coarse = true)
    lifecycleOwner.moveTo(Lifecycle.State.RESUMED)
    composeTestRule.waitForIdle()

    assertEquals(1, handedOver)
  }

  /** Verifies that system Back takes the same path as Continue without location. */
  @Test
  fun route_whenBackPressed_continuesWithoutLocation() {
    var continued = 0
    setRoute(hasPermissions = { false }, onContinueWithoutLocation = { continued++ })

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()

    assertEquals(1, continued)
  }

  /** Verifies that Back in the refused state still takes the continue path. */
  @Test
  fun route_whenBackPressedFromRefusedState_continuesWithoutLocation() {
    var continued = 0
    setRoute(hasPermissions = { false }, onContinueWithoutLocation = { continued++ })

    composeTestRule.onNodeWithTag(LocationPermissionTestTags.ALLOW_BUTTON).performClick()
    deliverPermissions(fine = false, coarse = false)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(LocationPermissionTestTags.DENIED_MESSAGE).assertIsDisplayed()

    composeTestRule.runOnUiThread {
      composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
    }
    composeTestRule.waitForIdle()

    assertEquals(1, continued)
  }

  private fun deliverPermissions(fine: Boolean, coarse: Boolean) {
    composeTestRule.runOnUiThread {
      registry.deliver(
          mapOf(
              Manifest.permission.ACCESS_FINE_LOCATION to fine,
              Manifest.permission.ACCESS_COARSE_LOCATION to coarse,
          )
      )
    }
  }

  private fun setRoute(
      hasPermissions: (Context) -> Boolean,
      onPermissionGranted: () -> Unit = {},
      onContinueWithoutLocation: () -> Unit = {},
      lifecycleState: Lifecycle.State = Lifecycle.State.RESUMED,
  ) {
    lifecycleOwner.moveTo(lifecycleState)
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides FakeActivityResultRegistryOwner(registry),
          LocalLifecycleOwner provides lifecycleOwner,
      ) {
        LocationPermissionRoute(
            onPermissionGranted = onPermissionGranted,
            onContinueWithoutLocation = onContinueWithoutLocation,
            hasPermissions = hasPermissions,
        )
      }
    }
  }
}
