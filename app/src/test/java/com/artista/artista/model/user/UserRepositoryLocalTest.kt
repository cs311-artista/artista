// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.model.user

import com.artista.artista.model.error.AppException
import com.artista.artista.utils.TEST_OTHER_PICTURE_URL
import com.artista.artista.utils.TEST_PICTURE_URL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    repository.updatePhotoUrl("user-1", TEST_OTHER_PICTURE_URL, PhotoSource.PROVIDER)

    assertEquals(
        stored.copy(photoUrl = TEST_OTHER_PICTURE_URL),
        repository.getUser("user-1"),
    )
  }

  /**
   * Checks that an artwork-owned picture and its owner survive a round trip.
   *
   * The local repository backs the demo and preview builds, so a field it dropped would make those
   * builds disagree with Firestore without any other test noticing.
   */
  @Test
  fun createUser_keepsAnArtworkPicture() = runTest {
    val repository = UserRepositoryLocal()

    repository.createUser(
        userWith("user-1", photoUrl = TEST_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )

    val stored = repository.getUser("user-1")
    assertEquals(TEST_PICTURE_URL, stored.photoUrl)
    assertEquals(PhotoSource.ARTWORK, stored.photoSource)
  }

  /**
   * Checks that a picture written by the picker replaces the URL and the owner in one call.
   *
   * The picker only has the write to say "this artwork is now my picture": a URL stored without its
   * owner would be read as provider-owned, and the next sign-in would replace it.
   */
  @Test
  fun updatePhotoUrl_withAnArtwork_replacesUrlAndOwner() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1", photoUrl = TEST_PICTURE_URL))

    repository.updatePhotoUrl("user-1", TEST_OTHER_PICTURE_URL, PhotoSource.ARTWORK)

    assertEquals(
        userWith("user-1", photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK),
        repository.getUser("user-1"),
    )
  }

  /**
   * Checks that choosing the provider picture again hands the picture back to the provider.
   *
   * If the owner stayed artwork-owned, the next sign-in would never refresh it, so the "use my
   * Google picture" choice would freeze the picture instead of following the account.
   */
  @Test
  fun updatePhotoUrl_withTheProvider_returnsToProviderOwnership() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(
        userWith("user-1", photoUrl = TEST_OTHER_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )

    repository.updatePhotoUrl("user-1", TEST_PICTURE_URL, PhotoSource.PROVIDER)

    val stored = repository.getUser("user-1")
    assertEquals(TEST_PICTURE_URL, stored.photoUrl)
    assertEquals(PhotoSource.PROVIDER, stored.photoSource)
  }

  /**
   * Checks that a rename keeps the picture owner.
   *
   * The provider sync is what reads the owner, so a rename resetting it would hand a picture the
   * user chose back to the provider at the next sign-in.
   */
  @Test
  fun updateUsername_keepsThePictureOwner() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(
        userWith("user-1", photoUrl = TEST_PICTURE_URL, photoSource = PhotoSource.ARTWORK)
    )

    repository.updateUsername("user-1", "Renamed User")

    assertEquals(PhotoSource.ARTWORK, repository.getUser("user-1").photoSource)
  }

  /**
   * Checks that an unreadable source cannot be written back as if it were a choice.
   *
   * `UNKNOWN` only describes what was read, so writing it would mark a picture as unreadable on
   * purpose. The repository rejects it instead of leaving the KDoc as the only guard.
   */
  @Test
  fun updatePhotoUrl_withUnknownSource_throwsIllegalArgumentException() = runTest {
    val repository = UserRepositoryLocal()
    repository.createUser(userWith("user-1", photoUrl = TEST_PICTURE_URL))

    assertRepositoryThrows<IllegalArgumentException> {
      repository.updatePhotoUrl("user-1", TEST_OTHER_PICTURE_URL, PhotoSource.UNKNOWN)
    }
    assertEquals(TEST_PICTURE_URL, repository.getUser("user-1").photoUrl)
  }

  /** Checks that writing a picture to a profile that does not exist reports a missing user. */
  @Test
  fun updatePhotoUrl_forAMissingProfile_throwsNotFound() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.NotFound> {
      repository.updatePhotoUrl("unknown", TEST_PICTURE_URL, PhotoSource.ARTWORK)
    }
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

  /** Checks that an id that would change a Firestore path is rejected, as Firestore does. */
  @Test
  fun getUser_withPathInId_throwsInvalidInput() = runTest {
    val repository = UserRepositoryLocal()

    assertRepositoryThrows<AppException.InvalidInput> { repository.getUser("user-1/other") }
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

  /** Checks that observing an unknown user emits one confirmed snapshot without a name. */
  @Test
  fun observeUsername_withoutUser_emitsConfirmedSnapshotWithoutName() = runBlocking {
    val snapshot = UserRepositoryLocal().observeUsername("uid-1").first()

    assertNull(snapshot.userName)
    assertFalse(snapshot.isFromCache)
    assertFalse(snapshot.hasPendingWrites)
  }

  /** Checks that observing a stored user emits its name as a confirmed snapshot. */
  @Test
  fun observeUsername_withStoredUser_emitsItsName() = runBlocking {
    val repository = UserRepositoryLocal()
    repository.updateUsername("uid-1", "Alice")

    val snapshot = repository.observeUsername("uid-1").first()

    assertEquals("Alice", snapshot.userName)
    assertFalse(snapshot.isFromCache)
    assertFalse(snapshot.hasPendingWrites)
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
   * @param photoSource what set the picture; provider-owned by default, like every profile written
   *   before the owner existed.
   * @return a user with deterministic preferences.
   */
  private fun userWith(
      uid: UserId,
      userName: String = "Test User",
      photoUrl: String? = null,
      photoSource: PhotoSource = PhotoSource.PROVIDER,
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
          photoSource = photoSource,
      )
}
