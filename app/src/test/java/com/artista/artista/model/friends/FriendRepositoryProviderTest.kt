// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.friends

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [FriendRepositoryProvider].
 *
 * Only the override is covered here: the default is the Firestore-backed repository, which cannot
 * be built on the JVM because it needs an initialised Firebase app. The swap covered here is what
 * the end-to-end friend journey depends on to run with a fake signed-in user.
 *
 * @author Timz3rr
 */
class FriendRepositoryProviderTest {

  /**
   * Puts the application's repository back, so the swap of a test does not outlive it.
   *
   * @author Timz3rr
   */
  @After
  fun tearDown() {
    FriendRepositoryProvider.resetToApplicationRepository()
  }

  /**
   * Checks that a repository set on the provider is the one the application reads back, which is
   * how a test points the friend screens at an in-memory repository.
   *
   * @author Timz3rr
   */
  @Test
  fun anOverriddenRepositoryIsReturned() {
    val fake: FriendRepository = FriendRepositoryLocal { null }

    FriendRepositoryProvider.repository = fake

    assertSame(fake, FriendRepositoryProvider.repository)
  }

  /**
   * Checks that setting a repository marks the provider as overridden, so the check after a reset
   * below cannot pass only because the flag never changes.
   *
   * @author Timz3rr
   */
  @Test
  fun settingARepositoryMarksTheProviderAsOverridden() {
    FriendRepositoryProvider.repository = FriendRepositoryLocal { null }

    assertTrue(FriendRepositoryProvider.isOverridden)
  }

  /**
   * Checks that resetting the provider discards the installed repository, which is what lets a test
   * swap in a fake without deciding the friends of the tests that follow it.
   *
   * @author Timz3rr
   */
  @Test
  fun resettingToTheApplicationRepositoryDiscardsTheOverride() {
    FriendRepositoryProvider.repository = FriendRepositoryLocal { null }

    FriendRepositoryProvider.resetToApplicationRepository()

    assertFalse(FriendRepositoryProvider.isOverridden)
  }
}
