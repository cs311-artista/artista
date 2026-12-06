// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Unit tests for the checks [FriendRepositoryFirestore] makes before reaching Firestore. Reading
 * and writing friends is tested against the Firebase emulators, in `FriendRepositoryFirestoreTest`.
 *
 * @author hixeum
 */
class FriendRepositoryFirestoreUnitTest {

  private val db: FirebaseFirestore = mockk()
  private val user: FirebaseUser = mockk { every { uid } returns USER }
  private val auth: FirebaseAuth = mockk { every { currentUser } returns user }
  private val repository = FriendRepositoryFirestore(db, auth)

  /** Checks that a user cannot add themselves, without any write. */
  @Test
  fun addFriend_self_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.addFriend(USER) } }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that a blank id is rejected when adding, without any write. */
  @Test
  fun addFriend_blankId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.addFriend(" ") } }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that a blank id is rejected when checking, without any read. */
  @Test
  fun isFriend_blankId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.isFriend("") } }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that an id that would change the Firestore path is rejected, without any write. */
  @Test
  fun addFriend_pathInId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) {
      runTest { repository.addFriend("$FRIEND/other") }
    }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that adding a friend requires a signed-in user. */
  @Test
  fun addFriend_signedOut_throwsUnauthorized() {
    every { auth.currentUser } returns null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.addFriend(FRIEND) } }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that listing friends requires a signed-in user, without any read. */
  @Test
  fun getFriends_signedOut_throwsUnauthorized() {
    every { auth.currentUser } returns null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.getFriends() } }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that an id that would change the Firestore path is rejected, without any deletion. */
  @Test
  fun removeFriend_pathInId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) {
      runTest { repository.removeFriend("$FRIEND/other") }
    }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that removing a friend requires a signed-in user, without any deletion. */
  @Test
  fun removeFriend_signedOut_throwsUnauthorized() {
    every { auth.currentUser } returns null

    assertThrows(AppException.Unauthorized::class.java) {
      runTest { repository.removeFriend(FRIEND) }
    }
    verify(exactly = 0) { db.collection(any()) }
  }

  /** Checks that checking a friend requires a signed-in user. */
  @Test
  fun isFriend_signedOut_throwsUnauthorized() {
    every { auth.currentUser } returns null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.isFriend(FRIEND) } }
    verify(exactly = 0) { db.collection(any()) }
  }

  private companion object {
    const val USER = "user-id"
    const val FRIEND = "friend-id"
  }
}
