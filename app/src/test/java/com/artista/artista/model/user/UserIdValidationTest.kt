// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Unit tests for [requireValidUserId].
 *
 * @author hixeum
 */
class UserIdValidationTest {

  /** Checks that a Firebase Authentication id, the usual friend code, is accepted. */
  @Test
  fun firebaseAuthId_isAccepted() {
    requireValidUserId("kX9fQ2mZ7aR4tLwP0vBnC8yHs1E3")
  }

  /** Checks that ids with underscores and hyphens, as the mock users have, are accepted. */
  @Test
  fun mockIds_areAccepted() {
    requireValidUserId("Johns_ID")
    requireValidUserId("user-1")
  }

  /** Checks that an id of the maximum length is accepted. */
  @Test
  fun longestId_isAccepted() {
    requireValidUserId("a".repeat(128))
  }

  /** Checks that every id that would change the Firestore path, or crash it, is rejected. */
  @Test
  fun unsafeIds_areRejected() {
    val unsafeIds =
        listOf(
            "",
            " ",
            " kX9fQ2mZ7aR4 ",
            "abc/def",
            "abc/saved_artworks/def",
            ".",
            "..",
            "__name__",
            "a".repeat(129),
            "abc\n",
            "äbc",
        )
    unsafeIds.forEach { id ->
      assertThrows("'$id' should be rejected", AppException.InvalidInput::class.java) {
        requireValidUserId(id)
      }
    }
  }
}
