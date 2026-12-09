// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

/**
 * Provides the [FriendRepository] used by the app, so that every screen shares the same one.
 *
 * @author hixeum
 */
object FriendRepositoryProvider {
  // Lazy, so that Firebase is only reached once a screen needs the friends.
  private val firestoreRepository: FriendRepository by lazy { FriendRepositoryFirestore() }

  private var overrideRepository: FriendRepository? = null

  /**
   * The repository storing the signed-in user's friends.
   *
   * Settable so a test can point the friend screens at a fake, mirroring
   * [com.artista.artista.model.authentication.AuthRepositoryProvider].
   *
   * @author Timz3rr
   */
  var repository: FriendRepository
    // Unlike AuthRepositoryProvider, reading the default does not store it as the override, so
    // [isOverridden] only reports a repository that was actually set.
    get() = overrideRepository ?: firestoreRepository
    set(value) {
      overrideRepository = value
    }

  /**
   * Whether a repository is currently installed on top of the application's own.
   *
   * Readable so a test can check that [resetToApplicationRepository] cleared the override: reading
   * [repository] instead would build the Firestore implementation, which needs an initialised app.
   *
   * @author Timz3rr
   */
  internal val isOverridden: Boolean
    get() = overrideRepository != null

  /**
   * Puts the application's repository back, discarding one installed through [repository].
   *
   * What a test calls once it is done with a fake: the provider is process-wide, so a repository
   * left in place would be the one every later test - and every later screen - reads.
   *
   * @author Timz3rr
   */
  fun resetToApplicationRepository() {
    overrideRepository = null
  }
}
