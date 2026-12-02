// Co-authored-by: Claude Sonnet 5.5 <noreply@anthropic.com>

package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import com.artista.artista.model.error.toAppException
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies how a Firestore listener callback is turned into a username snapshot or an error.
 *
 * @author patrickmcdan
 */
class UsernameSnapshotTest {

  /** Checks that a listener error is mapped to the matching [AppException]. */
  @Test
  fun toUsernameSnapshot_withException_failsWithMappedException() {
    val exception =
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)

    val failure = toUsernameSnapshot(null, exception).exceptionOrNull()

    assertEquals(exception.toAppException()::class, failure!!::class)
  }

  /** Checks that a callback with neither a snapshot nor an error closes the flow with an error. */
  @Test
  fun toUsernameSnapshot_withoutSnapshotNorException_failsWithUnknown() {
    val failure = toUsernameSnapshot(null, null).exceptionOrNull()

    assertTrue(failure is AppException.Unknown)
  }
}
