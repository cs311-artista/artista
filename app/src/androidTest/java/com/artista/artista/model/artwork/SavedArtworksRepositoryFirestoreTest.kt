// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.artwork

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.error.AppException
import com.artista.artista.model.map.Location
import com.artista.artista.resources.C
import com.artista.artista.utils.FirebaseEmulator
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith

/**
 * Verifies the Firestore repository against the local Firebase emulators.
 *
 * @author hixeum
 */
@RunWith(AndroidJUnit4::class)
class SavedArtworksRepositoryFirestoreTest {

  @get:Rule val testTimeout: Timeout = Timeout.seconds(30)

  private lateinit var auth: FirebaseAuth
  private lateinit var firestore: FirebaseFirestore
  private lateinit var repository: SavedArtworksRepositoryFirestore
  private lateinit var userId: String
  private lateinit var userEmail: String

  @Before
  fun setUp() = runBlocking {
    auth = FirebaseEmulator.auth
    firestore = FirebaseEmulator.firestore
    auth.signOut()
    userEmail = "saved-artworks-${UUID.randomUUID()}@example.com"
    userId =
        checkNotNull(auth.createUserWithEmailAndPassword(userEmail, TEST_PASSWORD).await().user).uid
    repository = SavedArtworksRepositoryFirestore(firestore, auth)
  }

  @After
  fun tearDown() = runBlocking {
    // The rules only let a user clear their own artworks, and a test may end signed out or as
    // another user, so the data is wiped through the emulator's admin endpoint.
    FirebaseEmulator.clearFirestore()
    auth.signOut()
  }

  @Test
  fun saveArtworkThenReadAndRemovePersistsAllArtworkFields() = runBlocking {
    val artwork = completeArtwork()

    repository.saveArtwork(artwork)

    assertTrue(repository.isArtworkSaved(artwork.uid))
    assertEquals(listOf(artwork), repository.getSavedArtworks())
    assertEquals(
        listOf(artwork.uid),
        savedArtworksCollection(userId).get().await().documents.map { it.id },
    )

    repository.removeArtworkFromSaved(artwork.uid)

    assertFalse(repository.isArtworkSaved(artwork.uid))
    assertTrue(repository.getSavedArtworks().isEmpty())
  }

  @Test
  fun getSavedArtworksPreservesNullableFields() = runBlocking {
    val artwork =
        Artwork(
            uid = "artwork-nullable",
            name = null,
            artist = null,
            description = null,
            conceptionDate = null,
            museum = null,
            location = null,
            dimension = null,
        )
    repository.saveArtwork(artwork)

    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  /** Checks that the image link of a saved artwork is still there when it is read back. */
  @Test
  fun saveArtworkThenReadPreservesImageUrl() = runBlocking {
    val artwork =
        completeArtwork()
            .copy(
                imageUrl =
                    "https://commons.wikimedia.org/wiki/Special:FilePath/The%20Thinker.jpg?width=800"
            )

    repository.saveArtwork(artwork)

    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  /** Checks that a document stored before image links were saved loads without an image. */
  @Test
  fun getSavedArtworksLoadsDocumentWithoutImageUrlAsNull() = runBlocking {
    seedDocument("artwork-1", artworkData("artwork-1"))

    assertNull(repository.getSavedArtworks().single().imageUrl)
  }

  /** Checks that the address stored with a saved artwork is still there when it is read back. */
  @Test
  fun saveArtworkThenReadPreservesAddress() = runBlocking {
    val artwork = completeArtwork().copy(address = TEST_ADDRESS)

    repository.saveArtwork(artwork)

    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  /** Checks that a document stored before addresses were saved loads without an address. */
  @Test
  fun getSavedArtworksLoadsDocumentWithoutAddressAsNull() = runBlocking {
    seedDocument("artwork-1", artworkData("artwork-1"))

    assertNull(repository.getSavedArtworks().single().address)
  }

  /** Checks that the address of an already saved artwork can be stored afterwards. */
  @Test
  fun saveArtworkAddressStoresTheAddressOfASavedArtwork() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    repository.saveArtworkAddress(artwork.uid, TEST_ADDRESS)

    assertEquals(artwork.copy(address = TEST_ADDRESS), repository.getSavedArtwork(artwork.uid))
  }

  /** Checks that storing the address of an artwork that is not saved throws NotFound. */
  @Test
  fun saveArtworkAddressThrowsNotFoundForAnUnsavedArtwork() = runBlocking {
    assertThrowsSuspend<AppException.NotFound> {
      repository.saveArtworkAddress("not-saved", TEST_ADDRESS)
    }
    assertNull(repository.getSavedArtwork("not-saved"))
  }

  /** Checks that saved artworks are available from the local cache, even while offline. */
  @Test
  fun getCachedSavedArtworksAnswersFromTheLocalCacheWhileOffline() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    firestore.disableNetwork().await()
    try {
      assertEquals(listOf(artwork), repository.getCachedSavedArtworks())
    } finally {
      firestore.enableNetwork().await()
    }
  }

  /** Checks that an empty cache is an empty list rather than an error. */
  @Test
  fun getCachedSavedArtworksReturnsEmptyListWhenNothingIsCached() = runBlocking {
    assertTrue(repository.getCachedSavedArtworks().isEmpty())
  }

  /** Checks that one saved artwork can be read back on its own, and an unknown one is null. */
  @Test
  fun getSavedArtworkReturnsTheSavedArtworkOrNull() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    assertEquals(artwork, repository.getSavedArtwork(artwork.uid))
    assertNull(repository.getSavedArtwork("not-saved"))
  }

  /** Checks that a saved artwork is available from the local cache without a network read. */
  @Test
  fun getCachedSavedArtworkReturnsArtworkKeptInTheLocalCache() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    assertEquals(artwork, repository.getCachedSavedArtwork(artwork.uid))
  }

  /** Checks that a document never read on this device is a cache miss rather than an error. */
  @Test
  fun getCachedSavedArtworkReturnsNullForADocumentMissingFromTheCache() = runBlocking {
    assertNull(repository.getCachedSavedArtwork("never-read"))
  }

  /** Checks that the cached copy is still served while Firestore cannot reach the network. */
  @Test
  fun getCachedSavedArtworkAnswersWhileOffline() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    firestore.disableNetwork().await()
    try {
      assertEquals(artwork, repository.getCachedSavedArtwork(artwork.uid))
    } finally {
      firestore.enableNetwork().await()
    }
  }

  /** Checks that a removed artwork is no longer served from the local cache. */
  @Test
  fun getCachedSavedArtworkReturnsNullAfterRemoval() = runBlocking {
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)
    repository.removeArtworkFromSaved(artwork.uid)

    assertNull(repository.getCachedSavedArtwork(artwork.uid))
  }

  @Test
  fun isArtworkSavedReturnsFalseForAnUnknownUid() = runBlocking {
    assertFalse(repository.isArtworkSaved("not-saved"))
  }

  @Test
  fun removeArtworkFromSavedThrowsNotFoundForAnUnknownUid() = runBlocking {
    assertThrowsSuspend<AppException.NotFound> { repository.removeArtworkFromSaved("not-saved") }
  }

  /** Checks that every operation taking an artwork id rejects a blank one. */
  @Test
  fun operationsRejectBlankArtworkIds() = runBlocking {
    assertThrowsSuspend<AppException.InvalidInput> { repository.isArtworkSaved(" ") }
    assertThrowsSuspend<AppException.InvalidInput> {
      repository.saveArtwork(completeArtwork().copy(uid = ""))
    }
    assertThrowsSuspend<AppException.InvalidInput> { repository.removeArtworkFromSaved("\n") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.getSavedArtwork("") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.getCachedSavedArtwork(" ") }
    assertThrowsSuspend<AppException.InvalidInput> {
      repository.saveArtworkAddress("", TEST_ADDRESS)
    }
  }

  /** Checks that every operation is rejected while nobody is signed in. */
  @Test
  fun allOperationsRequireAnAuthenticatedUser() = runBlocking {
    auth.signOut()

    assertThrowsSuspend<AppException.Unauthorized> { repository.isArtworkSaved("artwork-1") }
    assertThrowsSuspend<AppException.Unauthorized> { repository.saveArtwork(completeArtwork()) }
    assertThrowsSuspend<AppException.Unauthorized> {
      repository.removeArtworkFromSaved("artwork-1")
    }
    assertThrowsSuspend<AppException.Unauthorized> { repository.getSavedArtworks() }
    assertThrowsSuspend<AppException.Unauthorized> { repository.getSavedArtwork("artwork-1") }
    assertThrowsSuspend<AppException.Unauthorized> { repository.getCachedSavedArtwork("artwork-1") }
    assertThrowsSuspend<AppException.Unauthorized> { repository.getCachedSavedArtworks() }
    assertThrowsSuspend<AppException.Unauthorized> { repository.getSavedArtworksOf(userId) }
    assertThrowsSuspend<AppException.Unauthorized> {
      repository.saveArtworkAddress("artwork-1", TEST_ADDRESS)
    }
  }

  /** Checks that a user can read the artworks another user saved, e.g. those of a friend. */
  @Test
  fun getSavedArtworksOfReadsAnotherUsersArtworks() = runBlocking {
    // The user signed in by setUp is the friend who saved an artwork.
    val friendId = userId
    val artwork = completeArtwork()
    repository.saveArtwork(artwork)

    // Creating an account signs it in, so the viewer replaces the friend as the signed-in user.
    val viewerEmail = "saved-artworks-${UUID.randomUUID()}@example.com"
    val viewerId =
        checkNotNull(auth.createUserWithEmailAndPassword(viewerEmail, TEST_PASSWORD).await().user)
            .uid
    // Checks that the current signed-in user is the viewer that we just created
    assertEquals(viewerId, auth.currentUser?.uid)
    // Checks that the current signed-in user (= viewer) can see the artwork that the friend saved
    assertEquals(listOf(artwork), repository.getSavedArtworksOf(friendId))
  }

  /** Checks that reading the saved artworks of a blank user id is rejected before any query. */
  @Test
  fun getSavedArtworksOfRejectsABlankUserId() = runBlocking {
    assertThrowsSuspend<AppException.InvalidInput> { repository.getSavedArtworksOf(" ") }
  }

  @Test
  fun savedArtworksAreIsolatedByAuthenticatedUser() = runBlocking {
    repository.saveArtwork(completeArtwork())

    val secondUserEmail = "saved-artworks-${UUID.randomUUID()}@example.com"
    val secondUserId =
        checkNotNull(
                auth.createUserWithEmailAndPassword(secondUserEmail, TEST_PASSWORD).await().user
            )
            .uid
    val secondUserRepository = SavedArtworksRepositoryFirestore(firestore, auth)
    assertFalse(secondUserRepository.isArtworkSaved("artwork-1"))

    auth.signInWithEmailAndPassword(userEmail, TEST_PASSWORD).await()
    assertTrue(repository.isArtworkSaved("artwork-1"))
  }

  @Test
  fun getSavedArtworksDeserializesFirestoreTimestamps() = runBlocking {
    seedDocument(
        "artwork-1",
        artworkData("artwork-1") + ("conceptionDate" to Timestamp(Date(1_234L))),
    )

    assertEquals(listOf(completeArtwork()), repository.getSavedArtworks())
  }

  @Test
  fun getSavedArtworksRejectsMissingBlankAndMismatchedUids() = runBlocking {
    val malformedDocuments =
        listOf(
            "missing" to (artworkData("missing") - "uid"),
            "blank" to artworkData(" "),
            "mismatch" to artworkData("another-id"),
        )

    malformedDocuments.forEach { (documentId, data) ->
      clearSavedArtworks()
      seedDocument(documentId, data)
      assertThrowsSuspend<AppException.InvalidData> { repository.getSavedArtworks() }
    }
  }

  /** Checks that a document with a malformed optional or nested field is rejected. */
  @Test
  fun getSavedArtworksRejectsMalformedOptionalAndNestedFields() = runBlocking {
    val malformedDocuments =
        listOf(
            artworkData() + ("name" to 3),
            artworkData() + ("artist" to "unknown"),
            artworkData() + ("artist" to mapOf("name" to "Missing uid")),
            artworkData() + ("artist" to mapOf("uid" to "artist-1")),
            artworkData() + ("artist" to mapOf("uid" to " ", "name" to "Invalid uid")),
            artworkData() + ("location" to "unknown"),
            artworkData() + ("location" to mapOf("latitude" to 1.0, "name" to null)),
            artworkData() +
                ("location" to mapOf("longitude" to 1.0, "latitude" to "north", "name" to null)),
            artworkData() +
                ("location" to mapOf("longitude" to 1.0, "latitude" to 2.0, "name" to 4)),
            artworkData() + ("dimension" to "unknown"),
            artworkData() + ("dimension" to mapOf("height" to 2.0)),
            artworkData() + ("dimension" to mapOf("width" to 1.0, "height" to "tall")),
            artworkData() + ("conceptionDate" to "yesterday"),
            artworkData() + ("museum" to 4),
            artworkData() + ("description" to 4),
            artworkData() + ("address" to 4),
        )

    malformedDocuments.forEachIndexed { index, data ->
      val documentId = "malformed-$index"
      clearSavedArtworks()
      seedDocument(documentId, data + ("uid" to documentId))
      assertThrowsSuspend<AppException.InvalidData> { repository.getSavedArtworks() }
    }
  }

  private suspend fun seedDocument(documentId: String, data: Map<String, Any?>) {
    savedArtworksCollection(userId).document(documentId).set(data).await()
  }

  private suspend fun clearSavedArtworks() {
    savedArtworksCollection(userId).get().await().documents.forEach {
      it.reference.delete().await()
    }
  }

  private fun savedArtworksCollection(id: String) =
      firestore
          .collection(C.Constants.USER_COLLECTION_PATH)
          .document(id)
          .collection(C.Constants.SAVED_ARTWORKS_COLLECTION_PATH)

  private fun completeArtwork() =
      Artwork(
          uid = "artwork-1",
          name = "The Thinker",
          artist = Artist("artist-1", "Auguste Rodin"),
          description = "A bronze study",
          conceptionDate = Date(1_234L),
          museum = "Musée Rodin",
          location = Location(2.3158, 48.8554, "Paris"),
          dimension = Dimension(98.0, 189.0),
      )

  private fun artworkData(uid: String = "artwork-1"): Map<String, Any?> =
      mapOf(
          "uid" to uid,
          "name" to "The Thinker",
          "artist" to mapOf("uid" to "artist-1", "name" to "Auguste Rodin"),
          "description" to "A bronze study",
          "conceptionDate" to Date(1_234L),
          "museum" to "Musée Rodin",
          "location" to mapOf("longitude" to 2.3158, "latitude" to 48.8554, "name" to "Paris"),
          "dimension" to mapOf("width" to 98.0, "height" to 189.0),
      )

  private suspend inline fun <reified T : Throwable> assertThrowsSuspend(
      crossinline block: suspend () -> Unit
  ) {
    try {
      block()
      assertTrue("Expected ${T::class.simpleName} to be thrown", false)
    } catch (exception: Throwable) {
      assertTrue(
          "Expected ${T::class.simpleName}, got ${exception::class.simpleName}",
          exception is T,
      )
    }
  }

  private companion object {
    const val TEST_PASSWORD = "test-password"
    const val TEST_ADDRESS = "77 Rue de Varenne, 75007 Paris, France"
  }
}
