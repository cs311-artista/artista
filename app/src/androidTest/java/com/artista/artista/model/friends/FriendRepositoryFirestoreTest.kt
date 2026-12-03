// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.error.AppException
import com.artista.artista.resources.C
import com.artista.artista.utils.FirebaseEmulator
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith

/**
 * Verifies [FriendRepositoryFirestore] against the local Firebase emulators, under the real
 * security rules.
 *
 * @author hixeum
 */
@RunWith(AndroidJUnit4::class)
class FriendRepositoryFirestoreTest {

  /** Prevents emulator operations from leaving a test blocked indefinitely. */
  @get:Rule val testTimeout: Timeout = Timeout.seconds(30)

  private val firestore = FirebaseEmulator.firestore
  private val auth = FirebaseEmulator.auth
  private val repository = FriendRepositoryFirestore(firestore, auth)

  /** Uid of the account signed in for the current test. */
  private lateinit var userId: String

  /**
   * Starts every test from an empty database, signed in to a fresh account, with a friend-to-be.
   */
  @Before
  fun setUp() = runBlocking {
    auth.signOut()
    FirebaseEmulator.clearFirestore()
    FirebaseEmulator.clearAccounts()
    userId = checkNotNull(auth.signInAnonymously().await().user).uid
    // The rules only let existing users be added.
    FirebaseEmulator.createDocumentBypassingRules(
        C.Constants.USER_COLLECTION_PATH,
        FRIEND_ID,
        """{"uid":{"stringValue":"$FRIEND_ID"}}""",
    )
  }

  /** Leaves neither a session, data nor an account behind for the next test. */
  @After
  fun tearDown() {
    auth.signOut()
    FirebaseEmulator.clearFirestore()
    FirebaseEmulator.clearAccounts()
  }

  /** Checks that an added user is a friend, stored with their id and the time of adding. */
  @Test
  fun addFriend_storesTheFriend() = runTest {
    repository.addFriend(FRIEND_ID)

    assertTrue(repository.isFriend(FRIEND_ID))
    val stored = friendsCollection().document(FRIEND_ID).get().await()
    assertEquals(FRIEND_ID, stored.getString("uid"))
    assertTrue(stored.get("addedAt") is Timestamp)
  }

  /** Checks that a user nobody added is not a friend. */
  @Test
  fun isFriend_withoutAdding_returnsFalse() = runTest {
    assertFalse(repository.isFriend(FRIEND_ID))
  }

  /**
   * Checks that adding the same friend twice is refused, and leaves the friend stored once with the
   * time they were first added.
   */
  @Test
  fun addFriend_twice_throwsAlreadyExistsAndKeepsTheFirstAdd() = runTest {
    repository.addFriend(FRIEND_ID)
    val firstAddedAt = friendsCollection().document(FRIEND_ID).get().await().getTimestamp("addedAt")

    try {
      repository.addFriend(FRIEND_ID)
      fail("adding a friend twice should be refused")
    } catch (_: AppException.AlreadyExists) {
      // Expected: the friend is already stored.
    }

    val stored = friendsCollection().get().await().documents
    assertEquals(listOf(FRIEND_ID), stored.map { it.id })
    assertEquals(firstAddedAt, stored.single().getTimestamp("addedAt"))
  }

  /** Checks that a user without a profile cannot be added: the rules refuse it. */
  @Test
  fun addFriend_unknownUser_throwsUnauthorized() = runTest {
    try {
      repository.addFriend("unknown-user")
      fail("adding a user without a profile should be refused")
    } catch (_: AppException.Unauthorized) {
      // Expected: the rules deny the write, which is reported as Unauthorized.
    }
    assertFalse(repository.isFriend("unknown-user"))
  }

  /** Returns the friends subcollection of the signed-in user. */
  private fun friendsCollection() =
      firestore
          .collection(C.Constants.USER_COLLECTION_PATH)
          .document(userId)
          .collection(C.Constants.FRIENDS_COLLECTION_PATH)

  private companion object {
    /** Id of an existing user, who is never signed in. */
    const val FRIEND_ID = "friend-user"
  }
}
