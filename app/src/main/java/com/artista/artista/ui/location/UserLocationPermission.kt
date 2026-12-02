// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal val USER_LOCATION_PERMISSIONS =
    setOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Requests the permissions required to access the user's location.
 *
 * The permission state is checked again whenever the hosting screen resumes so that a permission
 * change made in system settings is reported without requiring the screen to be recreated.
 *
 * @param onPermissionResult called with the current permission state.
 * @param hasPermissions checks whether the location permissions are granted.
 * @param requestOnStart whether to launch the system request when permissions are missing, or only
 *   report the current state. Screens that explain the request on their own screen first set this
 *   to false so the dialog is not shown twice.
 * @author 5kyPhy
 */
@Composable
fun UserLocationPermission(
    onPermissionResult: (Boolean) -> Unit,
    hasPermissions: (Context) -> Boolean = ::hasUserLocationPermissions,
    requestOnStart: Boolean = true,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentPermissionResult by rememberUpdatedState(onPermissionResult)
  val hasAllPermissions = hasPermissions(context)
  val permissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        currentPermissionResult(hasPermissions(context))
      }

  LaunchedEffect(Unit) {
    if (hasAllPermissions || !requestOnStart) {
      currentPermissionResult(hasAllPermissions)
    } else {
      permissionLauncher.launch(USER_LOCATION_PERMISSIONS.toTypedArray())
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        currentPermissionResult(hasPermissions(context))
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
}

/**
 * Checks whether the user granted location access.
 *
 * Either permission is enough: on Android 12+ the user can grant approximate location only, which
 * grants `ACCESS_COARSE_LOCATION` without `ACCESS_FINE_LOCATION`. Requiring both would send a user
 * who tapped Allow back to the refused screen and would also lock Map and the nearby alerts out of
 * approximate location.
 *
 * @param context the current [Context]
 * @return true when either location permission is granted
 * @author 5kyPhy
 */
internal fun hasUserLocationPermissions(context: Context): Boolean = USER_LOCATION_PERMISSIONS.any {
  ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}
