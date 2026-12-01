// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.permission

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.location.hasUserLocationPermissions

/**
 * Explains why Artista needs location access and drives the system permission request.
 *
 * The route owns the platform interaction - the launcher, the lifecycle observer and the system
 * Back handling - because the ViewModel layer cannot reach them. It reports the outcome through
 * [onPermissionGranted] and [onContinueWithoutLocation]; the caller decides where each leads.
 *
 * A user who already granted access is handed over immediately, and a permission granted in system
 * settings hands over on the next resume. Not now shows the refused state, so the user learns what
 * is lost before continuing, and system Back takes the continue path so the explanation never traps
 * the user.
 *
 * @param onPermissionGranted invoked when location access is available, either already granted or
 *   just granted through the system dialog
 * @param onContinueWithoutLocation invoked when the user keeps using the app without location
 * @param hasPermissions checks whether the location permissions are granted; injectable for tests
 * @author timo-by
 */
@Composable
fun LocationPermissionRoute(
    onPermissionGranted: () -> Unit,
    onContinueWithoutLocation: () -> Unit,
    hasPermissions: (Context) -> Boolean = ::hasUserLocationPermissions,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val currentOnPermissionGranted by rememberUpdatedState(onPermissionGranted)
  var permissionDenied by rememberSaveable { mutableStateOf(false) }
  // The start effect and the lifecycle observer can observe the same grant. Reporting it only
  // once keeps a double navigation from stacking two Overview entries.
  var handoverReported by remember { mutableStateOf(false) }

  fun handOverToOverview() {
    if (!handoverReported) {
      handoverReported = true
      currentOnPermissionGranted()
    }
  }

  val permissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasPermissions(context)) {
          handOverToOverview()
        } else {
          permissionDenied = true
        }
      }

  LaunchedEffect(Unit) {
    if (hasPermissions(context)) {
      handOverToOverview()
    }
  }

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME && hasPermissions(context)) {
        handOverToOverview()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // The continue path needs no once-only guard: popping the destination removes this route from
  // the composition, and `launchSingleTop` drops any duplicate navigation.
  BackHandler { onContinueWithoutLocation() }

  // Not now and Continue share the screen's continue callback. Declining from the initial state
  // shows the consequence first, so the user learns what is lost before leaving; Continue from the
  // refused state is what actually hands over to Overview.
  val skipForNow: () -> Unit = {
    if (permissionDenied) {
      onContinueWithoutLocation()
    } else {
      permissionDenied = true
    }
  }

  LocationPermissionScreen(
      permissionDenied = permissionDenied,
      onAllowClick = { permissionLauncher.launch(USER_LOCATION_PERMISSIONS.toTypedArray()) },
      onContinueWithoutLocation = skipForNow,
      onBackClick = { permissionDenied = false },
  )
}
