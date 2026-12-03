// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

package com.artista.artista.utils

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * Lifecycle owner a test can move between states, used to deliver resume events to a composition.
 *
 * Unlike the lifecycle of the test rule, this one lets a test say exactly when the composition
 * resumes, which is what a screen that re-checks a permission on resume observes.
 */
class ManualLifecycleOwner : LifecycleOwner {

  private val registry = LifecycleRegistry(this)

  override val lifecycle: Lifecycle
    get() = registry

  /**
   * Moves the lifecycle to [state] and dispatches the matching events to its observers.
   *
   * @param state state the owner should reach
   */
  fun moveTo(state: Lifecycle.State) {
    registry.currentState = state
  }
}
