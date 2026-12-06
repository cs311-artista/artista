// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.notifications

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtworkNotificationManagerProviderTest {
  private val appContext: Context = ApplicationProvider.getApplicationContext<Application>()
  private var created = 0
  private val factory: (Context) -> ArtworkNotificationManager = {
    created++
    mockk(relaxed = true)
  }

  @Before
  fun setUp() {
    ArtworkNotificationManagerProvider.reset()
  }

  @After
  fun tearDown() {
    ArtworkNotificationManagerProvider.reset()
  }

  @Test
  fun get_returnsTheSameManagerOnEveryCall() {
    val first = ArtworkNotificationManagerProvider.get(appContext, factory)
    val second = ArtworkNotificationManagerProvider.get(appContext, factory)

    assertSame(first, second)
    assertEquals(1, created)
  }

  @Test
  fun get_keepsTheSameManagerWhenTheActivityIsRecreated() {
    val firstActivity = Robolectric.buildActivity(Activity::class.java).setup()
    val first = ArtworkNotificationManagerProvider.get(firstActivity.get(), factory)
    firstActivity.destroy()

    val secondActivity = Robolectric.buildActivity(Activity::class.java).setup()
    val second = ArtworkNotificationManagerProvider.get(secondActivity.get(), factory)

    assertSame(first, second)
    assertEquals(1, created)
  }

  @Test
  fun get_handsTheApplicationContextToTheFactory() {
    var received: Context? = null
    val activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    ArtworkNotificationManagerProvider.get(activity) { context ->
      received = context
      mockk(relaxed = true)
    }

    assertSame(appContext, received)
  }

  @Test
  fun reset_letsTheNextCallCreateANewManager() {
    val first = ArtworkNotificationManagerProvider.get(appContext, factory)
    ArtworkNotificationManagerProvider.reset()
    val second = ArtworkNotificationManagerProvider.get(appContext, factory)

    assertNotSame(first, second)
    assertEquals(2, created)
  }
}
