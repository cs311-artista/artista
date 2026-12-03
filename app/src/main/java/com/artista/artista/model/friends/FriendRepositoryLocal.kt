// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId

/**
 * In-memory friend repository for local development, demos and tests. It behaves like
 * [FriendRepositoryFirestore], including its errors, without needing Firebase.
 *
 * @param currentUserId returns the id of the signed-in user, or null when nobody is signed in; read
 *   on every call, so a test can switch users
 * @author hixeum
 */
class FriendRepositoryLocal(private val currentUserId: () -> UserId?) : FriendRepository {

  /** Friends of every user, by user id, so that switching users keeps each one's friends apart. */
  private val friendsByUser: MutableMap<UserId, MutableSet<UserId>> = mutableMapOf()

  override suspend fun addFriend(friendId: UserId) {
    requireFriendId(friendId)
    val userId = signedInUserId()
    if (friendId == userId) throw AppException.InvalidInput("Users cannot add themselves")
    friendsByUser.getOrPut(userId) { mutableSetOf() }.add(friendId)
  }

  override suspend fun isFriend(friendId: UserId): Boolean {
    requireFriendId(friendId)
    return friendsByUser[signedInUserId()]?.contains(friendId) ?: false
  }

  /** Returns the signed-in user's id, or rejects access when signed out, as Firestore does. */
  private fun signedInUserId(): UserId =
      currentUserId()?.takeIf(String::isNotBlank)
          ?: throw AppException.Unauthorized("A signed-in user is required to access friends")

  /** Rejects a blank friend id, as Firestore does. */
  private fun requireFriendId(friendId: UserId) {
    if (friendId.isBlank()) throw AppException.InvalidInput("Friend uid is blank")
  }
}
