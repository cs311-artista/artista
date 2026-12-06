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
    listOf(FRIEND_ID, OTHER_FRIEND_ID, MIDDLE_FRIEND_ID).forEach { id ->
      FirebaseEmulator.createDocumentBypassingRules(
          C.Constants.USER_COLLECTION_PATH,
          id,
          """{"uid":{"stringValue":"$id"}}""",
      )
    }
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

  /** Checks that a user without friends gets an empty list. */
  @Test
  fun getFriends_withoutFriends_isEmpty() = runTest {
    assertEquals(emptyList<String>(), repository.getFriends())
  }

  /**
   * Checks that friends are listed with the most recently added first, by the server time.
   *
   * They are added in an order that sorts their ids neither ascending nor descending, so the test
   * fails if the friends are listed by id instead of by the time they were added.
   */
  @Test
  fun getFriends_listsMostRecentFirst() = runTest {
    repository.addFriend(OTHER_FRIEND_ID)
    repository.addFriend(FRIEND_ID)
    repository.addFriend(MIDDLE_FRIEND_ID)

    assertEquals(listOf(MIDDLE_FRIEND_ID, FRIEND_ID, OTHER_FRIEND_ID), repository.getFriends())
  }

  /** Checks that a removed friend is deleted from Firestore and no longer listed. */
  @Test
  fun removeFriend_deletesTheFriend() = runTest {
    repository.addFriend(FRIEND_ID)
    repository.addFriend(OTHER_FRIEND_ID)

    repository.removeFriend(FRIEND_ID)

    assertFalse(repository.isFriend(FRIEND_ID))
    assertEquals(listOf(OTHER_FRIEND_ID), repository.getFriends())
  }

  /** Checks that removing someone who is not a friend succeeds without changing anything. */
  @Test
  fun removeFriend_notAFriend_changesNothing() = runTest {
    repository.addFriend(FRIEND_ID)

    repository.removeFriend(OTHER_FRIEND_ID)

    assertEquals(listOf(FRIEND_ID), repository.getFriends())
  }

  /**
   * Checks that removing a friend while offline fails instead of waiting for the network, and
   * leaves nothing queued: the friend is still one once back online.
   */
  @Test
  fun removeFriend_offline_throwsNetworkAndKeepsTheFriend() = runBlocking {
    repository.addFriend(FRIEND_ID)

    firestore.disableNetwork().await()
    try {
      repository.removeFriend(FRIEND_ID)
      fail("Expected AppException.Network")
    } catch (_: AppException.Network) {
      // Expected: the server cannot be reached.
    } finally {
      firestore.enableNetwork().await()
    }

    assertTrue(repository.isFriend(FRIEND_ID))
    assertEquals(listOf(FRIEND_ID), repository.getFriends())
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

    /** Id of a second existing user, to check the order of the friends. */
    const val OTHER_FRIEND_ID = "other-friend-user"

    /** Id of a third existing user, sorting between the other two, to check the order. */
    const val MIDDLE_FRIEND_ID = "middle-friend-user"
  }
}
