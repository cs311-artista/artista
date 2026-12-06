// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId
import com.artista.artista.model.user.requireValidUserId

/**
 * In-memory friend repository for local development, demos and tests. It behaves like
 * [FriendRepositoryFirestore], including its errors, without needing Firebase.
 *
 * @param currentUserId returns the id of the signed-in user, or null when nobody is signed in; read
 *   on every call, so a test can switch users
 * @author hixeum
 */
class FriendRepositoryLocal(private val currentUserId: () -> UserId?) : FriendRepository {

  /**
   * Friends of every user, by user id, so that switching users keeps each one's friends apart. Each
   * set keeps the order friends were added in, the most recent last.
   */
  private val friendsByUser: MutableMap<UserId, LinkedHashSet<UserId>> = mutableMapOf()

  override suspend fun addFriend(friendId: UserId) {
    requireValidUserId(friendId)
    val userId = signedInUserId()
    if (friendId == userId) throw AppException.InvalidInput("Users cannot add themselves")
    val added = friendsByUser.getOrPut(userId) { LinkedHashSet() }.add(friendId)
    if (!added) throw AppException.AlreadyExists("This user already is a friend")
  }

  override suspend fun isFriend(friendId: UserId): Boolean {
    requireValidUserId(friendId)
    return friendsByUser[signedInUserId()]?.contains(friendId) ?: false
  }

  override suspend fun getFriends(): List<UserId> =
      friendsByUser[signedInUserId()]?.toList()?.asReversed().orEmpty()

  override suspend fun removeFriend(friendId: UserId) {
    requireValidUserId(friendId)
    // Like a Firestore delete, removing someone who is not a friend is not an error.
    friendsByUser[signedInUserId()]?.remove(friendId)
  }

  /** Returns the signed-in user's id, or rejects access when signed out, as Firestore does. */
  private fun signedInUserId(): UserId =
      currentUserId()?.takeIf(String::isNotBlank)
          ?: throw AppException.Unauthorized("A signed-in user is required to access friends")
}
