// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the checks [UserRepositoryFirestore] makes before reaching Firestore. Reading and
 * writing profiles is tested against the Firebase emulators, in `UserRepositoryFirestoreTest`.
 *
 * @author hixeum, krfpn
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

  /**
   * Checks that a profile is written under the field names the app reads and the security rules
   * check, whatever names the release build gives the properties.
   */
  @Test
  fun toFirestoreData_writesEveryFieldUnderItsName() {
    val user =
        User(
            uid = "user1",
            userName = "Alice",
            preference =
                UserPreference(
                    artists = listOf("Q5582"),
                    type = listOf("painting"),
                    timePeriod = listOf("19th century"),
                    notifyingArtworks = listOf("Q12418"),
                ),
            photoUrl = "https://example.com/alice.png",
            photoSource = PhotoSource.ARTWORK,
        )

    val expected =
        mapOf(
            "uid" to "user1",
            "userName" to "Alice",
            "preference" to
                mapOf(
                    "artists" to listOf("Q5582"),
                    "type" to listOf("painting"),
                    "timePeriod" to listOf("19th century"),
                    "notifyingArtworks" to listOf("Q12418"),
                ),
            "photoUrl" to "https://example.com/alice.png",
            "photoSource" to "ARTWORK",
        )
    assertEquals(expected, user.toFirestoreData())
  }

  /** Checks that optional fields left empty are written as null rather than dropped. */
  @Test
  fun toFirestoreData_withoutOptionalFields_writesNulls() {
    val data = User(uid = "user1", preference = UserPreference()).toFirestoreData()

    assertTrue(data.containsKey("userName") && data["userName"] == null)
    assertTrue(data.containsKey("photoUrl") && data["photoUrl"] == null)
    assertEquals("PROVIDER", data["photoSource"])
  }
}
