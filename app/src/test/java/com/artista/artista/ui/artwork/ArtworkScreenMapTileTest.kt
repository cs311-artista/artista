package com.artista.artista.ui.artwork

import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkScreenMapTileTest {
  @Test
  fun recenterCamera_animatesToArtworkLocation() = runTest {
    val cameraPositionState = CameraPositionState()
    val location = LatLng(23.45, 17.89)

    recenterCamera(cameraPositionState, location) {}

    assertEquals(location, cameraPositionState.position.target)
  }
}
