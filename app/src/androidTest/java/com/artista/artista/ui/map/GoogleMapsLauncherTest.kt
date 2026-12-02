// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.model.map.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests that Google Maps directions are launched with the expected intent.
 *
 * @author patrickmcdan
 */
class GoogleMapsLauncherTest {
  private val destination = Coordinate(48.8584, 2.2945)
  private val baseContext: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun openGoogleMaps_startsViewIntentWithDirectionsUrl() {
    var started: Intent? = null
    val context =
        object : ContextWrapper(baseContext) {
          override fun startActivity(intent: Intent) {
            started = intent
          }
        }

    openGoogleMaps(context, destination)

    assertEquals(Intent.ACTION_VIEW, started?.action)
    assertEquals(googleMapsDirectionsUrl(destination), started?.data.toString())
  }

  @Test
  fun openGoogleMaps_noActivityAvailable_doesNotCrash() {
    val context =
        object : ContextWrapper(baseContext) {
          override fun startActivity(intent: Intent) {
            throw ActivityNotFoundException()
          }
        }

    // Toasts need a Looper, so run on the main thread.
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
      openGoogleMaps(context, destination)
    }
  }
}
