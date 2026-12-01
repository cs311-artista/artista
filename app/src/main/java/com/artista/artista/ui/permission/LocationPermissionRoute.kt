// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.ui.permission

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.artista.artista.ui.location.hasUserLocationPermissions

/**
 * Explains why Artista needs location access and drives the system permission request.
 *
 * The route owns the platform interaction - the launcher, the lifecycle observer and the system
 * Back handling - because the ViewModel layer cannot reach them. It reports the outcome through
 * [onPermissionGranted] and [onContinueWithoutLocation]; the caller decides where each leads.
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
  // Skeleton for the RED commit; the launcher and lifecycle handling are implemented in GREEN.
  Box(Modifier.fillMaxSize().testTag(LocationPermissionTestTags.SCREEN))
}
