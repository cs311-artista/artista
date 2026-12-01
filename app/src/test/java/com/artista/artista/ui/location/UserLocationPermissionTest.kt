// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.location

import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.utils.FakeActivityResultRegistryOwner
import com.artista.artista.utils.ManualLifecycleOwner
import com.artista.artista.utils.RecordingActivityResultRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Local (Robolectric) tests for [UserLocationPermission].
 *
 * The launcher and lifecycle are replaced by test doubles, so the tests observe when the system
 * request is made and what is reported on start and on resume without touching a real dialog.
 */
@RunWith(AndroidJUnit4::class)
class UserLocationPermissionTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val registry = RecordingActivityResultRegistry()
  private val lifecycleOwner = ManualLifecycleOwner()

  /** Verifies that an existing grant is reported without launching a request. */
  @Test
  fun userLocationPermission_whenGranted_reportsWithoutLaunching() {
    var result: Boolean? = null
    setContent(hasPermissions = { true }, onResult = { result = it })
    composeTestRule.waitForIdle()

    assertEquals(true, result)
    assertNull(registry.launchedRequestCode)
  }

  /** Verifies that the default behavior requests the permissions when they are missing. */
  @Test
  fun userLocationPermission_whenMissing_requestsOnStart() {
    setContent(hasPermissions = { false })
    composeTestRule.waitForIdle()

    val requested = (registry.launchedInput as Array<*>).map { it.toString() }.toSet()
    assertEquals(USER_LOCATION_PERMISSIONS, requested)
  }

  /** Verifies that requestOnStart = false only reports the state and never launches the dialog. */
  @Test
  fun userLocationPermission_whenRequestOnStartFalse_reportsWithoutLaunching() {
    var result: Boolean? = null
    setContent(hasPermissions = { false }, requestOnStart = false, onResult = { result = it })
    composeTestRule.waitForIdle()

    assertEquals(false, result)
    assertNull(registry.launchedRequestCode)
  }

  /** Verifies that a permission granted while the screen is stopped is reported when it resumes. */
  @Test
  fun userLocationPermission_whenResumed_reportsCurrentState() {
    var permissionGranted = false
    var result: Boolean? = null
    setContent(
        hasPermissions = { permissionGranted },
        requestOnStart = false,
        onResult = { result = it },
        lifecycleState = Lifecycle.State.CREATED,
    )
    composeTestRule.waitForIdle()
    assertEquals(false, result)

    permissionGranted = true
    lifecycleOwner.moveTo(Lifecycle.State.RESUMED)
    composeTestRule.waitForIdle()

    assertEquals(true, result)
  }

  private fun setContent(
      hasPermissions: (Context) -> Boolean,
      requestOnStart: Boolean = true,
      onResult: (Boolean) -> Unit = {},
      lifecycleState: Lifecycle.State = Lifecycle.State.RESUMED,
  ) {
    lifecycleOwner.moveTo(lifecycleState)
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides FakeActivityResultRegistryOwner(registry),
          LocalLifecycleOwner provides lifecycleOwner,
      ) {
        UserLocationPermission(
            onPermissionResult = onResult,
            hasPermissions = hasPermissions,
            requestOnStart = requestOnStart,
        )
      }
    }
  }
}
