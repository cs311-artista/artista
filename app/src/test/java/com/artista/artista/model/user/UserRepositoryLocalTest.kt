// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import com.artista.artista.utils.TEST_OTHER_PICTURE_URL
import com.artista.artista.utils.TEST_PICTURE_URL
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Unit tests for [UserRepositoryLocal].
 *
 * @author 5kyPhy
 */
class UserRepositoryLocalTest {

  @Test
  fun createUserThenGetUserReturnsTheSameUser() = runTest {
    val repository = UserRepositoryLocal()
    val user = userWith("user-1")

    repository.createUser(user)

    assertEquals(user, repository.getUser("user-1"))
  }

  /** Checks that the picture URL survives a round trip through the local repository. */
  @Test
  fun createUser_keepsThePictureUrl() = runTest {
    val repository = UserRepositoryLocal()

    repository.createUser(userWith("user-1", photoUrl = TEST_PICTURE_URL))

    assertEquals(TEST_PICTURE_URL, repository.getUser("user-1").photoUrl)
  }

  /** Checks that updating the picture replaces it and leaves the rest of the profile as it was. */
  @Test
  fun updatePhotoUrl_replacesThePictureUrl() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1", photoUrl = TEST_PICTURE_URL))
    val stored = repository.getUser("user-1")

    repository.updatePhotoUrl("user-1", TEST_OTHER_PICTURE_URL)

    assertEquals(
        stored.copy(photoUrl = TEST_OTHER_PICTURE_URL),
        repository.getUser("user-1"),
    )
  }

  @Test
  fun createUserThrowsWhenUserIdAlreadyExists() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1"))

    assertRepositoryThrows<AppException.AlreadyExists> {
      repository.createUser(userWith("user-1", userName = "Different User"))
    }
  }

  @Test
  fun getUserThrowsWhenUserDoesNotExist() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.NotFound> { repository.getUser("unknown") }
  }

  @Test
  fun updateUserThenGetUserReturnsTheUpdatedUser() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1", userName = "Original User"))
    val updatedUser = userWith("user-1", userName = "Updated User")

    repository.updateUser("user-1", updatedUser)

    assertEquals(updatedUser, repository.getUser("user-1"))
  }

  @Test
  fun updateUserThrowsWhenUserDoesNotExist() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.NotFound> {
      repository.updateUser("unknown", userWith("unknown"))
    }
  }

  /** Checks that renaming a user replaces only their username and keeps their preferences. */
  @Test
  fun updateUsernameKeepsStoredPreferences() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1", userName = "Original User"))

    repository.updateUsername("user-1", "Renamed User")

    assertEquals(userWith("user-1", userName = "Renamed User"), repository.getUser("user-1"))
  }

  /** Checks that renaming a user with no profile creates it with empty preferences. */
  @Test
  fun updateUsernameCreatesMissingUserWithEmptyPreferences() = runTest {
    val repository = UserRepositoryLocal()

    repository.updateUsername("user-1", "New User")

    assertEquals(
        User(uid = "user-1", userName = "New User", preference = UserPreference()),
        repository.getUser("user-1"),
    )
  }

  @Test
  fun addNotifyingArtworkCreatesMissingUserWithArtwork() = runTest {
    val repository = UserRepositoryLocal()

    repository.addNotifyingArtwork("user-1", "artwork-1")

    assertEquals(
        User(
            uid = "user-1",
            preference = UserPreference(notifyingArtworks = listOf("artwork-1")),
        ),
        repository.getUser("user-1"),
    )
  }

  @Test
  fun addNotifyingArtwork_appendsArtworkWhenNotAlreadyPresent() = runTest {
    val repository = UserRepositoryLocal()
    val originalUser = userWith("user-1")
    val user =
        originalUser.copy(
            preference = originalUser.preference.copy(notifyingArtworks = listOf("first"))
        )
    repository.createUser(user)

    repository.addNotifyingArtwork("user-1", "second")

    val updatedUser = repository.getUser("user-1")
    assertEquals(
        listOf("first", "second"),
        updatedUser.preference.notifyingArtworks,
    )
    assertEquals(
        user.preference.copy(notifyingArtworks = listOf("first", "second")),
        updatedUser.preference,
    )
  }

  @Test
  fun addNotifyingArtwork_doesNotAddDuplicateArtwork() = runTest {
    val repository = UserRepositoryLocal()
    val originalUser = userWith("user-1")
    val user =
        originalUser.copy(
            preference = originalUser.preference.copy(notifyingArtworks = listOf("artwork-1"))
        )
    repository.createUser(user)

    repository.addNotifyingArtwork("user-1", "artwork-1")

    assertEquals(listOf("artwork-1"), repository.getUser("user-1").preference.notifyingArtworks)
  }

  @Test
  fun addNotifyingArtworkThrowsWhenArtworkIdIsBlank() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.InvalidInput> {
      repository.addNotifyingArtwork("user-1", " ")
    }
  }

  @Test
  fun removeNotifyingArtworkCreatesMissingUserWithEmptyNotifyingArtworks() = runTest {
    val repository = UserRepositoryLocal()

    repository.removeNotifyingArtwork("user-1", "artwork-1")

    assertEquals(
        User(uid = "user-1", preference = UserPreference()),
        repository.getUser("user-1"),
    )
  }

  @Test
  fun removeNotifyingArtwork_removesArtworkAndPreservesOtherPreferences() = runTest {
    val repository = UserRepositoryLocal()
    val originalUser = userWith("user-1")
    val user =
        originalUser.copy(
            preference =
                originalUser.preference.copy(notifyingArtworks = listOf("first", "second", "third"))
        )
    repository.createUser(user)

    repository.removeNotifyingArtwork("user-1", "second")

    assertEquals(
        user.preference.copy(notifyingArtworks = listOf("first", "third")),
        repository.getUser("user-1").preference,
    )
  }

  @Test
  fun removeNotifyingArtwork_whenArtworkIsNotPresent_leavesListUnchanged() = runTest {
    val repository = UserRepositoryLocal()
    val originalUser = userWith("user-1")
    val user =
        originalUser.copy(
            preference = originalUser.preference.copy(notifyingArtworks = listOf("first"))
        )
    repository.createUser(user)

    repository.removeNotifyingArtwork("user-1", "unknown")

    assertEquals(user, repository.getUser("user-1"))
  }

  @Test
  fun removeNotifyingArtworkThrowsWhenArtworkIdIsBlank() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.InvalidInput> {
      repository.removeNotifyingArtwork("user-1", "")
    }
  }

  @Test
  fun deleteUserThenGetUserThrowsForTheDeletedUser() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1"))

    repository.deleteUser("user-1")

    assertRepositoryThrows<AppException.NotFound> { repository.getUser("user-1") }
  }

  @Test
  fun deleteUserThrowsWhenUserDoesNotExist() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.NotFound> { repository.deleteUser("unknown") }
  }

  /**
   * Asserts that a suspending repository operation throws the expected exception type.
   *
   * @param action the repository operation expected to fail.
   */
  private suspend inline fun <reified T : Throwable> assertRepositoryThrows(
      crossinline action: suspend () -> Unit
  ) {
    val actualException =
        try {
          action()
          null
        } catch (exception: Throwable) {
          exception
        }

    assertNotNull("Expected the repository operation to throw an exception.", actualException)
    assertEquals(T::class, actualException!!::class)
  }

  /**
   * Creates a user for repository tests.
   *
   * @param uid the unique identifier assigned to the user.
   * @param userName the display name assigned to the user.
   * @param photoUrl the URL of the profile picture of the user, if any.
   * @return a user with deterministic preferences.
   */
  private fun userWith(
      uid: UserId,
      userName: String = "Test User",
      photoUrl: String? = null,
  ): User =
      User(
          uid = uid,
          userName = userName,
          preference =
              UserPreference(
                  artists = listOf("Van Gogh"),
                  type = listOf("Painting"),
                  timePeriod = listOf("19th century"),
              ),
          photoUrl = photoUrl,
      )
}
