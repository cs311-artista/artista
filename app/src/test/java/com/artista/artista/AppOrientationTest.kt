// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for the screen orientation declared in the manifest.
 *
 * The screens are designed for portrait only, so the app is locked in portrait instead of adapting
 * every screen to landscape.
 *
 * @author Timz3rr
 */
@RunWith(RobolectricTestRunner::class)
class AppOrientationTest {

  private val context: Context = ApplicationProvider.getApplicationContext()

  /** Checks that the manifest locks the main activity in portrait orientation. */
  @Test
  fun mainActivity_isLockedInPortrait() {
    val activityInfo =
        context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)

    assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, activityInfo.screenOrientation)
  }
}
