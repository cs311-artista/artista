package com.artista.artista.ui.shared

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AnimateOrMoveToTest {
  // Zoom levels high enough that the map's min-zoom clamp doesn't interfere.
  private val initial = CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), 5.0f)
  // Far away, so the animation takes long enough to interrupt reliably.
  private val target = CameraPosition.fromLatLngZoom(LatLng(40.0, 100.0), 12.0f)

  private var mapLoaded by mutableStateOf(false)
  private lateinit var cameraPositionState: CameraPositionState

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Before
  fun setup() {
    MapsInitializer.initialize(InstrumentationRegistry.getInstrumentation().targetContext)
  }

  private fun showMapAndWaitForLoad() {
    composeTestRule.setContent {
      cameraPositionState = rememberCameraPositionState { position = initial }
      GoogleMap(
          modifier = Modifier.size(200.dp),
          cameraPositionState = cameraPositionState,
          onMapLoaded = { mapLoaded = true },
      )
    }
    composeTestRule.waitUntil(15_000) { mapLoaded }
  }

  /** Starts the animation on a background scope and waits until the camera is actually moving. */
  private fun startAnimationAndWaitUntilMoving(finishedCount: AtomicInteger) =
      CoroutineScope(Dispatchers.Default)
          .launch {
            cameraPositionState.animateOrMoveTo(target) { finishedCount.incrementAndGet() }
          }
          .also { composeTestRule.waitUntil(5_000) { cameraPositionState.isMoving } }

  /** Camera ends up at the target and onFinished fires exactly once. */
  @Test
  fun animateOrMoveTo_movesCamera_toExpectedPosition_andFiresOnFinishedOnce() {
    showMapAndWaitForLoad()
    val finishedCount = AtomicInteger(0)

    runBlocking { cameraPositionState.animateOrMoveTo(target) { finishedCount.incrementAndGet() } }
    composeTestRule.waitForIdle()

    val actual = cameraPositionState.position
    assertEquals(1, finishedCount.get())
    assertEquals("Latitude", target.target.latitude, actual.target.latitude, 0.01)
    assertEquals("Longitude", target.target.longitude, actual.target.longitude, 0.01)
    assertEquals("Zoom", target.zoom, actual.zoom, 0.01f)
  }

  /**
   * A move() mid-animation interrupts it: nothing is thrown, caller completes, onFinished fires.
   */
  @Test
  fun onFinished_fires_andCallerCompletesNormally_whenAnimationIsInterrupted() {
    showMapAndWaitForLoad()
    val finishedCount = AtomicInteger(0)
    val job = startAnimationAndWaitUntilMoving(finishedCount)

    composeTestRule.runOnUiThread {
      cameraPositionState.move(CameraUpdateFactory.newLatLng(LatLng(10.0, 10.0)))
    }
    runBlocking { withTimeout(5_000) { job.join() } }

    assertEquals(1, finishedCount.get())
    assertFalse("Interruption must not cancel the caller", job.isCancelled)
  }

  /** Caller is cancelled mid-animation: onFinished fires and the cancellation still propagates. */
  @Test
  fun onFinished_fires_whenCallerIsCancelledMidAnimation() {
    showMapAndWaitForLoad()
    val finishedCount = AtomicInteger(0)
    val job = startAnimationAndWaitUntilMoving(finishedCount)

    runBlocking { withTimeout(5_000) { job.cancelAndJoin() } }

    assertEquals(1, finishedCount.get())
    assertTrue("Real caller cancellation must still propagate", job.isCancelled)
  }
}
