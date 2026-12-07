// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests coordinate validation for notification artworks. */
class NotifyingArtworkTest {
  @Test
  fun hasValidCoordinates_acceptsValidBoundariesAndCoordinates() {
    assertTrue(hasValidCoordinates(-90.0, -180.0))
    assertTrue(hasValidCoordinates(90.0, 180.0))
    assertTrue(hasValidCoordinates(48.8606, 2.3376))
  }

  @Test
  fun hasValidCoordinates_rejectsCoordinatesOutsideValidRanges() {
    assertFalse(hasValidCoordinates(-90.1, 0.0))
    assertFalse(hasValidCoordinates(90.1, 0.0))
    assertFalse(hasValidCoordinates(0.0, -180.1))
    assertFalse(hasValidCoordinates(0.0, 180.1))
  }

  @Test
  fun notifyingArtwork_rejectsInvalidCoordinates() {
    assertThrows(IllegalArgumentException::class.java) {
      NotifyingArtwork(id = "art-1", name = null, latitude = 90.1, longitude = 0.0)
    }
    assertThrows(IllegalArgumentException::class.java) {
      NotifyingArtwork(id = "art-1", name = null, latitude = 0.0, longitude = -180.1)
    }
  }
}
