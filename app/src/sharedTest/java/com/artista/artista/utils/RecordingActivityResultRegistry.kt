// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.utils

import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat

/**
 * Test double for an [ActivityResultRegistry] that records the last launch and delivers results on
 * demand.
 *
 * Compose's permission launchers go through an [ActivityResultRegistry], so a test can observe what
 * was requested and answer it without an activity or a real system dialog.
 */
class RecordingActivityResultRegistry : ActivityResultRegistry() {

  /** Code assigned by the registry to the last launched request, or null when none was launched. */
  var launchedRequestCode: Int? = null
    private set

  /** Input passed to the last launched request, or null when none was launched. */
  var launchedInput: Any? = null
    private set

  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    launchedRequestCode = requestCode
    launchedInput = input
  }

  /**
   * Delivers [result] to the last launched request, as the system would after its dialog closes.
   *
   * @param result outcome the contract produces
   * @throws IllegalStateException when no request has been launched yet
   */
  fun <O> deliver(result: O) {
    val requestCode =
        checkNotNull(launchedRequestCode) { "No activity result request was launched" }
    dispatchResult(requestCode, result)
  }
}

/**
 * Provides a [registry] as the activity-result owner of a composition under test.
 *
 * @param activityResultRegistry registry the composition's launchers register with
 */
class FakeActivityResultRegistryOwner(
    override val activityResultRegistry: ActivityResultRegistry,
) : ActivityResultRegistryOwner
