// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

/**
 * A username change that has been cached but not yet confirmed by the server.
 *
 * @property previousUsername the last name known to be saved, or null if there was none
 * @property requestedUsername the new name waiting for server confirmation
 * @author patrickmcdan
 */
data class PendingUsernameRename(
    val previousUsername: String?,
    val requestedUsername: String,
)

/**
 * Best-effort local copy of usernames, keyed by user, so that a name can be displayed offline.
 *
 * Firestore stays the source of truth. Implementations never throw except
 * [kotlinx.coroutines.CancellationException]: a failure is logged and acts as a cache miss.
 *
 * @author Timz3rr, patrickmcdan
 */
interface UsernameCache {

  /**
   * Reads the cached name of a user.
   *
   * @param userId identifier of the user
   * @return the cached name, or null if there is none or it cannot be read
   * @throws kotlinx.coroutines.CancellationException if the calling coroutine is cancelled
   * @author Timz3rr
   */
  suspend fun getUsername(userId: UserId): String?

  /**
   * Stores the name of a user, replacing the one already cached.
   *
   * @param userId identifier of the user
   * @param username the name to cache
   * @throws kotlinx.coroutines.CancellationException if the calling coroutine is cancelled
   * @author Timz3rr
   */
  suspend fun saveUsername(userId: UserId, username: String)

  /**
   * Removes the cached name of a user.
   *
   * @param userId identifier of the user
   * @throws kotlinx.coroutines.CancellationException if the calling coroutine is cancelled
   * @author Timz3rr
   */
  suspend fun clearUsername(userId: UserId)

  /**
   * Reads a rename waiting for server confirmation.
   *
   * @param userId identifier of the user
   * @return the pending rename, or null if none is recorded or it cannot be read
   * @author patrickmcdan
   */
  suspend fun getPendingRename(userId: UserId): PendingUsernameRename?

  /**
   * Atomically caches an optimistic name and its rollback value before submitting the server write.
   *
   * @param userId identifier of the user
   * @param previousUsername the last name known to be saved, or null if there was none
   * @param requestedUsername the new name being submitted
   * @author patrickmcdan
   */
  suspend fun savePendingRename(
      userId: UserId,
      previousUsername: String?,
      requestedUsername: String,
  )

  /**
   * Replaces the cached name with the server-confirmed value and removes pending rename metadata.
   *
   * @param userId identifier of the user
   * @param username the confirmed name, or null if the server has no name
   * @author patrickmcdan
   */
  suspend fun resolvePendingRename(userId: UserId, username: String?)
}
