// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.model.error.AppException
import com.artista.artista.resources.C
import com.artista.artista.utils.FirebaseEmulator
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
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
   * Checks that removing a friend fails when the server cannot be reached, as offline, instead of
   * waiting for it.
   *
   * [FirebaseFirestore.disableNetwork] cannot stand for being offline here: it only pauses
   * listeners and queued writes, while a transaction still reaches the server. So the removal goes
   * through a Firestore instance pointed at a port where no server listens.
   */
  @Test
  fun removeFriend_serverUnreachable_throwsNetwork() = runBlocking {
    val unreachableRepository = FriendRepositoryFirestore(unreachableFirestore, auth)

    try {
      unreachableRepository.removeFriend(FRIEND_ID)
      fail("Expected AppException.Network")
    } catch (_: AppException.Network) {
      // Expected: the server cannot be reached.
    }
  }

  /** Returns the friends subcollection of the signed-in user. */
  private fun friendsCollection() =
      firestore
          .collection(C.Constants.USER_COLLECTION_PATH)
          .document(userId)
          .collection(C.Constants.FRIENDS_COLLECTION_PATH)

  private companion object {
    /** Name of the Firebase app whose Firestore points at no server. */
    const val UNREACHABLE_APP_NAME = "unreachable-firestore"

    /** A port of the emulator host where no server listens. */
    const val UNREACHABLE_PORT = 1

    /**
     * Firestore of a separate Firebase app, pointed at [UNREACHABLE_PORT]. Created once per
     * process, as an emulator address can only be set before the instance is first used.
     */
    val unreachableFirestore: FirebaseFirestore by lazy {
      val context = InstrumentationRegistry.getInstrumentation().targetContext
      val app =
          FirebaseApp.getApps(context).firstOrNull { it.name == UNREACHABLE_APP_NAME }
              ?: FirebaseApp.initializeApp(
                  context,
                  FirebaseApp.getInstance().options,
                  UNREACHABLE_APP_NAME,
              )
      FirebaseFirestore.getInstance(app).also {
        it.useEmulator(FirebaseEmulator.HOST, UNREACHABLE_PORT)
      }
    }

    /** Id of an existing user, who is never signed in. */
    const val FRIEND_ID = "friend-user"

    /** Id of a second existing user, to check the order of the friends. */
    const val OTHER_FRIEND_ID = "other-friend-user"

    /** Id of a third existing user, sorting between the other two, to check the order. */
    const val MIDDLE_FRIEND_ID = "middle-friend-user"
  }
}
