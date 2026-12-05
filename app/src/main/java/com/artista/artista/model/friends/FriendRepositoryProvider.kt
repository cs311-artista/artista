// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

/**
 * Provides the [FriendRepository] used by the app, so that every screen shares the same one.
 *
 * @author hixeum
 */
object FriendRepositoryProvider {
  // Lazy, so that Firebase is only reached once a screen needs the friends.
  private val _repository: FriendRepository by lazy { FriendRepositoryFirestore() }

  /** The repository storing the signed-in user's friends. */
  val repository: FriendRepository
    get() = _repository
}
