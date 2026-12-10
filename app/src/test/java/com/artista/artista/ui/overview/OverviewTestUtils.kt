// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS

/**
 * Grants the location permissions to the app under test, so the Overview screen loads the artworks
 * around the user instead of waiting for the permission.
 *
 * @author krfpn
 */
fun grantLocationPermissions() {
  val instrumentation = InstrumentationRegistry.getInstrumentation()
  instrumentation.uiAutomation.adoptShellPermissionIdentity()
  USER_LOCATION_PERMISSIONS.forEach { permission ->
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        permission,
    )
  }
}
