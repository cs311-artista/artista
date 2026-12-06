// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [FriendRepositoryLocal].
 *
 * @author hixeum
 */
class FriendRepositoryLocalTest {

  private var signedInUser: UserId? = USER
  private val repository = FriendRepositoryLocal(currentUserId = { signedInUser })

  /** Checks that an added user becomes a friend. */
  @Test
  fun addFriend_makesTheUserAFriend() = runTest {
    repository.addFriend(FRIEND)

    assertTrue(repository.isFriend(FRIEND))
  }

  /** Checks that a user nobody added is not a friend. */
  @Test
  fun isFriend_withoutAdding_returnsFalse() = runTest { assertFalse(repository.isFriend(FRIEND)) }

  /** Checks that adding a friend twice is refused and keeps them a friend. */
  @Test
  fun addFriend_twice_throwsAlreadyExists() {
    runTest { repository.addFriend(FRIEND) }

    assertThrows(AppException.AlreadyExists::class.java) {
      runTest { repository.addFriend(FRIEND) }
    }
    runTest { assertTrue(repository.isFriend(FRIEND)) }
  }

  /** Checks that friendship is one-way: the added user does not get the adder as a friend. */
  @Test
  fun addFriend_isOneWay() = runTest {
    repository.addFriend(FRIEND)

    signedInUser = FRIEND
    assertFalse(repository.isFriend(USER))
  }

  /** Checks that a user without friends gets an empty list. */
  @Test
  fun getFriends_withoutFriends_isEmpty() = runTest {
    assertEquals(emptyList<UserId>(), repository.getFriends())
  }

  /** Checks that friends are listed with the most recently added first. */
  @Test
  fun getFriends_listsMostRecentFirst() = runTest {
    repository.addFriend(FRIEND)
    repository.addFriend(OTHER_FRIEND)

    assertEquals(listOf(OTHER_FRIEND, FRIEND), repository.getFriends())
  }

  /** Checks that each user only gets their own friends. */
  @Test
  fun getFriends_listsOnlyTheSignedInUsersFriends() = runTest {
    repository.addFriend(FRIEND)

    signedInUser = OTHER_FRIEND
    assertEquals(emptyList<UserId>(), repository.getFriends())
  }

  /** Checks that listing friends requires a signed-in user. */
  @Test
  fun getFriends_signedOut_throwsUnauthorized() {
    signedInUser = null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.getFriends() } }
  }

  /** Checks that a removed friend is no longer a friend nor listed. */
  @Test
  fun removeFriend_removesTheFriend() = runTest {
    repository.addFriend(FRIEND)
    repository.addFriend(OTHER_FRIEND)

    repository.removeFriend(FRIEND)

    assertFalse(repository.isFriend(FRIEND))
    assertEquals(listOf(OTHER_FRIEND), repository.getFriends())
  }

  /** Checks that removing someone who is not a friend changes nothing and does not fail. */
  @Test
  fun removeFriend_notAFriend_changesNothing() = runTest {
    repository.addFriend(FRIEND)

    repository.removeFriend(OTHER_FRIEND)

    assertEquals(listOf(FRIEND), repository.getFriends())
  }

  /** Checks that removing is one-way: the removed user keeps their own friends. */
  @Test
  fun removeFriend_isOneWay() = runTest {
    signedInUser = FRIEND
    repository.addFriend(USER)
    signedInUser = USER
    repository.addFriend(FRIEND)

    repository.removeFriend(FRIEND)

    signedInUser = FRIEND
    assertTrue(repository.isFriend(USER))
  }

  /** Checks that an id that would change a Firestore path is rejected when removing. */
  @Test
  fun removeFriend_pathInId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) {
      runTest { repository.removeFriend("$FRIEND/other") }
    }
  }

  /** Checks that removing a friend requires a signed-in user. */
  @Test
  fun removeFriend_signedOut_throwsUnauthorized() {
    signedInUser = null

    assertThrows(AppException.Unauthorized::class.java) {
      runTest { repository.removeFriend(FRIEND) }
    }
  }

  /** Checks that a user cannot add themselves. */
  @Test
  fun addFriend_self_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.addFriend(USER) } }
  }

  /** Checks that a blank id is rejected when adding. */
  @Test
  fun addFriend_blankId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.addFriend(" ") } }
  }

  /** Checks that a blank id is rejected when checking. */
  @Test
  fun isFriend_blankId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) { runTest { repository.isFriend("") } }
  }

  /** Checks that an id that would change a Firestore path is rejected. */
  @Test
  fun addFriend_pathInId_throwsInvalidInput() {
    assertThrows(AppException.InvalidInput::class.java) {
      runTest { repository.addFriend("$FRIEND/other") }
    }
  }

  /** Checks that adding a friend requires a signed-in user. */
  @Test
  fun addFriend_signedOut_throwsUnauthorized() {
    signedInUser = null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.addFriend(FRIEND) } }
  }

  /** Checks that checking a friend requires a signed-in user. */
  @Test
  fun isFriend_signedOut_throwsUnauthorized() {
    signedInUser = null

    assertThrows(AppException.Unauthorized::class.java) { runTest { repository.isFriend(FRIEND) } }
  }

  private companion object {
    const val USER = "user-id"
    const val FRIEND = "friend-id"
    const val OTHER_FRIEND = "other-friend-id"
  }
}
