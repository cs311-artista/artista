// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.artwork

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.request.ErrorResult
import coil3.test.FakeImageLoaderEngine
import java.io.IOException

/**
 * Default time a test waits for an image to load, in milliseconds.
 *
 * Kept apart from [IMAGE_TIMEOUT_MS], which stays next to the artwork samples that use it, because
 * this file is shared by both test suites and cannot depend on a constant of the unit test sources.
 */
private const val DEFAULT_IMAGE_TIMEOUT_MS = 5_000L

/**
 * Replaces Coil's process-wide image loader with one answering from [engine], so tests never reach
 * the network. Callers must call [SingletonImageLoader.reset] after each test.
 *
 * It lives in the shared test sources, next to the other fakes, because the artwork and the profile
 * screen both display a downloaded image and Coil's singleton can only be replaced once: a copy per
 * suite would be two things to keep in sync on every Coil upgrade.
 *
 * @param engine fake engine deciding the result of each image request
 * @param useMemoryCache whether a picture already loaded is served from memory without asking
 *   [engine] again, which a test asserting on the requests of the same link twice must turn off
 * @author Timz3rr
 */
@OptIn(DelicateCoilApi::class, ExperimentalCoilApi::class)
fun installFakeImageLoader(engine: FakeImageLoaderEngine, useMemoryCache: Boolean = true) {
  val context = ApplicationProvider.getApplicationContext<Context>()
  val builder = ImageLoader.Builder(context).components { add(engine) }
  // A null cache is how Coil turns the memory cache off, so every request reaches the engine.
  if (!useMemoryCache) builder.memoryCache(null)
  SingletonImageLoader.setUnsafe(builder.build())
}

/**
 * Builds a fake engine that answers every request with an image and records what it was asked for,
 * so a test can tell which links a screen requested.
 *
 * @param requested collects the data of each request
 */
@OptIn(ExperimentalCoilApi::class)
fun recordingImageEngine(requested: MutableList<Any?>): FakeImageLoaderEngine =
    FakeImageLoaderEngine.Builder()
        .intercept(
            predicate = { data ->
              requested += data
              true
            },
            image = ColorImage(Color.Red.toArgb()),
        )
        .build()

/**
 * Builds a fake engine for which the download of [imageUrl] always fails.
 *
 * @param imageUrl link whose download must fail
 * @param onRequested called when the image is requested, so a test can wait for the attempt
 * @return the fake engine, to give to [installFakeImageLoader]
 * @author Timz3rr
 */
@OptIn(ExperimentalCoilApi::class)
fun failingImageEngine(imageUrl: String, onRequested: () -> Unit): FakeImageLoaderEngine =
    FakeImageLoaderEngine.Builder()
        .intercept({ it == imageUrl }) { chain ->
          onRequested()
          ErrorResult(image = null, request = chain.request, throwable = IOException("404"))
        }
        .build()

/**
 * Waits until the fallback icon is gone from the composition, meaning the image has loaded.
 *
 * @param fallbackTag test tag of the fallback icon
 * @param timeoutMs how long to wait for the image before failing the test
 * @author Timz3rr
 */
fun ComposeTestRule.waitUntilFallbackDisappears(
    fallbackTag: String,
    timeoutMs: Long = DEFAULT_IMAGE_TIMEOUT_MS,
) {
  waitUntil(timeoutMs) {
    onAllNodesWithTag(fallbackTag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
  }
}
