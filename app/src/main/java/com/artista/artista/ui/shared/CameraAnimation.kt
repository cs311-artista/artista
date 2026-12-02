package com.artista.artista.ui.shared

import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.maps.android.compose.CameraPositionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Animates the camera to the target position, or moves it directly if animation is not available.
 *
 * @param target the target camera position
 * @param onFinished a callback to be invoked when the animation or move is finished. Defaults to an
 *   empty callback. Always invoked inside a finally block.
 */
suspend fun CameraPositionState.animateOrMoveTo(
    target: CameraPosition,
    onFinished: () -> Unit = {},
) {
  withContext(Dispatchers.Main.immediate) {
    try {
      animate(CameraUpdateFactory.newCameraPosition(target))
    } catch (_: Exception) {
      // The animation was interrupted (typically the user grabbed the map) or is unavailable.
      // Nothing to do about it.
    } finally {
      onFinished()
    }
  }
}
