// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

/**
 * [UsernameCache] kept in memory, for the previews and tests, like [UserRepositoryLocal].
 *
 * @author Timz3rr, patrickmcdan
 */
class UsernameCacheInMemory : UsernameCache {

  private val usernames = mutableMapOf<UserId, String>()
  private val pendingRenames = mutableMapOf<UserId, PendingUsernameRename>()

  override suspend fun getUsername(userId: UserId): String? = usernames[userId]

  override suspend fun saveUsername(userId: UserId, username: String) {
    usernames[userId] = username
  }

  override suspend fun clearUsername(userId: UserId) {
    usernames.remove(userId)
    pendingRenames.remove(userId)
  }

  override suspend fun getPendingRename(userId: UserId): PendingUsernameRename? =
      pendingRenames[userId]

  override suspend fun savePendingRename(
      userId: UserId,
      previousUsername: String?,
      requestedUsername: String,
  ) {
    usernames[userId] = requestedUsername
    pendingRenames[userId] = PendingUsernameRename(previousUsername, requestedUsername)
  }

  override suspend fun resolvePendingRename(userId: UserId, username: String?) {
    if (username == null) usernames.remove(userId) else usernames[userId] = username
    pendingRenames.remove(userId)
  }
}
