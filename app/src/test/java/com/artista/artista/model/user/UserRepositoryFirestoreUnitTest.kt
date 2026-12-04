// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Unit tests for the checks [UserRepositoryFirestore] makes before reaching Firestore. Reading and
 * writing profiles is tested against the Firebase emulators, in `UserRepositoryFirestoreTest`.
 *
 * @author hixeum
 */
class UserRepositoryFirestoreUnitTest {

  private val db: FirebaseFirestore = mockk()
  private val repository = UserRepositoryFirestore(db)

  /** Checks that an id read from user input never reaches the Firestore path when unsafe. */
  @Test
  fun getUser_withPathInId_throwsInvalidInputWithoutReading() {
    assertThrows(AppException.InvalidInput::class.java) {
      runTest { repository.getUser("someUid/saved_artworks/someArtwork") }
    }
    verify(exactly = 0) { db.collection(any()) }
  }
}
