// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.UserId

/**
 * Stores the friends of the signed-in user.
 *
 * Friendship is one-way, like following: adding someone makes them a friend of the signed-in user
 * only, without asking them, and does not make the signed-in user one of their friends.
 *
 * Friends are stored by user id only. Their name and picture are read from their profile through
 * the user repository, so that changes they make to it always show.
 *
 * Failures are reported as [AppException]. Besides the cases documented on each function, any
 * operation can fail with another [AppException] type when the backend cannot be reached or refuses
 * the request.
 *
 * @author hixeum
 */
interface FriendRepository {

  /**
   * Adds a user to the friends of the signed-in user. A friend cannot be added twice: adding
   * someone who already is a friend fails and leaves them as they were, including when they were
   * added.
   *
   * The user is not checked to exist: callers add users they have just read from the user
   * repository.
   *
   * @param friendId identifier of the user to add
   * @throws AppException.InvalidInput if [friendId] is not a valid user id, or is the signed-in
   *   user's own id
   * @throws AppException.AlreadyExists if the user already is a friend of the signed-in user
   * @throws AppException.Unauthorized if nobody is signed in
   */
  suspend fun addFriend(friendId: UserId)

  /**
   * Checks whether a user is a friend of the signed-in user.
   *
   * @param friendId identifier of the user to check
   * @return true if the user is a friend of the signed-in user, false otherwise
   * @throws AppException.InvalidInput if [friendId] is not a valid user id
   * @throws AppException.Unauthorized if nobody is signed in
   */
  suspend fun isFriend(friendId: UserId): Boolean

  /**
   * Lists the friends of the signed-in user, the most recently added first. Each friend appears
   * once, at the time they were added, since [addFriend] refuses a friend already added.
   *
   * @return the ids of the friends, empty if the signed-in user has none
   * @throws AppException.Unauthorized if nobody is signed in
   */
  suspend fun getFriends(): List<UserId>

  /**
   * Removes a user from the friends of the signed-in user. Removing someone who is not a friend
   * changes nothing, e.g. a friend already removed from another device, or by a removal retried
   * after its confirmation was lost.
   *
   * Friendship is one-way, so the removed user is not told, and keeps the signed-in user among
   * their own friends if they added them.
   *
   * The removal is done once stored: when the backend cannot be reached, it fails rather than
   * waiting for it or being kept to be stored later, so that callers can tell the user at once and
   * nothing changes after they were told it failed.
   *
   * @param friendId identifier of the user to remove
   * @throws AppException.InvalidInput if [friendId] is not a valid user id
   * @throws AppException.Unauthorized if nobody is signed in
   * @throws AppException.Network if the backend cannot be reached, e.g. offline
   */
  suspend fun removeFriend(friendId: UserId)
}
