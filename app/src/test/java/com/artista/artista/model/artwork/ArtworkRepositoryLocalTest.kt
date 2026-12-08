// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.model.artwork

import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.ArtistCandidate
import com.artista.artista.model.error.AppException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [ArtworkRepositoryLocal].
 *
 * @author 5kyPhy, Timz3rr
 */
class ArtworkRepositoryLocalTest {

  @Test
  fun getArtistsFromQuery_returnsCaseInsensitivePartialNameMatch() = runTest {
    val repository = ArtworkRepositoryLocal()
    val expected = mockPopularArtists.first { it.name == "Pablo Picasso" }

    assertEquals(listOf(expected), repository.getArtistsFromQuery("PICASSO"))
  }

  @Test
  fun getArtistsFromQuery_returnsNullWhenNoNameMatches() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertEquals(emptyList<Artist>(), repository.getArtistsFromQuery("Unknown artist"))
  }

  @Test
  fun getArtistCandidates_returnsCaseInsensitiveMatchesUpToLimit() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertEquals(
        listOf(ArtistCandidate("mock-artist-001", "Pablo Picasso", null)),
        repository.getArtistCandidates("p", limit = 1),
    )
  }

  @Test
  fun getArtworkCandidates_returnsCaseInsensitiveMatchesUpToLimit() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertEquals(
        listOf(ArtworkCandidate("mock-001", "The Thinker", null)),
        repository.getArtworkCandidates("the", ArtworkType.entries, limit = 1),
    )
  }

  @Test
  fun getArtist_returnsArtistWithExactUidMatch() = runTest {
    val repository = ArtworkRepositoryLocal()
    val expected = mockPopularArtists.first { it.uid == "mock-artist-001" }

    assertEquals(expected, repository.getArtist("mock-artist-001"))
  }

  @Test
  fun getArtist_returnsNullWhenUidDoesNotMatchExactly() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertNull(repository.getArtist("MOCK-ARTIST-001"))
    assertNull(repository.getArtist("unknown"))
  }

  @Test
  fun getArtwork_returnsArtworkWithMatchingUid() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("starry-night", "The Starry Night")
    repository.putArtworkInRepositoryUnsavedSection(artwork)

    assertEquals(artwork, repository.getArtwork("starry-night"))
  }

  @Test
  fun getArtwork_whenUidIsUnknown_throwsNotFound() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.NotFound> { repository.getArtwork("unknown") }
  }

  @Test
  fun getArtwork_whenUidIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> { repository.getArtwork(" ") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.getArtwork("") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.getArtwork("\n") }
  }

  // putArtworkInRepositoryUnsavedSection is a helper to fill the repository for demos and tests,
  // not part of the repository interface. A duplicate uid there is a programming mistake, never an
  // error shown to the user, so it keeps IllegalArgumentException instead of an AppException.
  @Test
  fun putArtworkInRepositoryUnsavedSection_withExistingUid_throwIllegalArgumentException() =
      runTest {
        val repository = ArtworkRepositoryLocal()
        val original = artwork("same-id", "Original")
        val replacement = artwork("same-id", "Replacement")
        repository.putArtworkInRepositoryUnsavedSection(original)

        assertThrowsSuspend<IllegalArgumentException> {
          repository.putArtworkInRepositoryUnsavedSection(replacement)
        }
      }

  @Test
  fun searchArtworks_returnsArtworksWhoseNamesContainQueryIgnoringCase() = runTest {
    val repository = ArtworkRepositoryLocal()
    val matchingArtwork = artwork("starry-night", "The Starry Night")
    val artistOnlyMatch = artwork("other-artwork", "Other Artwork", "The Starry Night")
    repository.putArtworkInRepositoryUnsavedSection(matchingArtwork)
    repository.putArtworkInRepositoryUnsavedSection(artistOnlyMatch)

    val results = repository.getArtworksFromQuery("STARRY")

    assertEquals(listOf(matchingArtwork), results)
  }

  @Test
  fun searchArtworks_withEmptyQuery_returnsEmptyList() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artworks = listOf(artwork("first", "First"), artwork("second", "Second"))
    artworks.forEach(repository::putArtworkInRepositoryUnsavedSection)

    assert(repository.getArtworksFromQuery("").toSet().isEmpty())
  }

  @Test
  fun searchArtworks_skipsArtworksWithoutAName() = runTest {
    val repository = ArtworkRepositoryLocal()
    val namedArtwork = artwork("starry-night", "The Starry Night")
    val unnamedArtwork = artwork("untitled", null, "Starry Painter")
    repository.putArtworkInRepositoryUnsavedSection(namedArtwork)
    repository.putArtworkInRepositoryUnsavedSection(unnamedArtwork)

    val results = repository.getArtworksFromQuery("starry")

    assertEquals(listOf(namedArtwork), results)
  }

  @Test
  fun savedArtworks_areEmptyInitially() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertTrue(repository.getSavedArtworks().isEmpty())
  }

  @Test
  fun saveArtwork_makesArtworkSavedAndReturnsIt() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")

    repository.saveArtwork(artwork)

    assertTrue(repository.isArtworkSaved("saved"))
    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  @Test
  fun saveArtwork_calledTwiceForSameUid_doesNotCreateDuplicate() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    repository.saveArtwork(artwork)

    assertEquals(listOf(artwork), repository.getSavedArtworks())
  }

  @Test
  fun isArtworkSaved_whenUidIsUnknown_returnsFalse() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertFalse(repository.isArtworkSaved("unknown"))
  }

  @Test
  fun isArtworkSaved_whenUidIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> { repository.isArtworkSaved("") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.isArtworkSaved(" ") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.isArtworkSaved("\n") }
  }

  @Test
  fun getSavedArtwork_returnsSavedArtworkOrNull() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    assertEquals(artwork, repository.getSavedArtwork("saved"))
    assertNull(repository.getSavedArtwork("unknown"))
  }

  @Test
  fun getCachedSavedArtwork_returnsSavedArtworkOrNull() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    assertEquals(artwork, repository.getCachedSavedArtwork("saved"))
    assertNull(repository.getCachedSavedArtwork("unknown"))
  }

  @Test
  fun getCachedSavedArtworks_returnsAllSavedArtworks() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    assertEquals(listOf(artwork), repository.getCachedSavedArtworks())
  }

  @Test
  fun getSavedArtworksOf_returnsOnlyThatUsersArtworks() = runTest {
    val repository = ArtworkRepositoryLocal()
    val ownArtwork = artwork("own", "Own Artwork")
    val friendArtwork = artwork("friend-artwork", "Friend Artwork")
    repository.saveArtwork(ownArtwork)
    repository.putSavedArtworksOfUser("friend", listOf(friendArtwork))

    assertEquals(listOf(friendArtwork), repository.getSavedArtworksOf("friend"))
    assertTrue(repository.getSavedArtworksOf("stranger").isEmpty())
    assertEquals(listOf(ownArtwork), repository.getSavedArtworks())
  }

  @Test
  fun getSavedArtworksOf_whenUserIdIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> { repository.getSavedArtworksOf(" ") }
  }

  @Test
  fun getSavedArtwork_whenUidIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> { repository.getSavedArtwork(" ") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.getCachedSavedArtwork(" ") }
  }

  @Test
  fun removeArtworkFromSaved_removesExistingArtwork() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    repository.removeArtworkFromSaved("saved")

    assertFalse(repository.isArtworkSaved("saved"))
    assertTrue(repository.getSavedArtworks().isEmpty())
  }

  @Test
  fun removeArtworkFromSaved_whenUidIsUnknown_throwsNotFound() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.NotFound> { repository.removeArtworkFromSaved("unknown") }
  }

  @Test
  fun removeArtworkFromSaved_whenUidIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> { repository.removeArtworkFromSaved("") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.removeArtworkFromSaved(" ") }
    assertThrowsSuspend<AppException.InvalidInput> { repository.removeArtworkFromSaved("\n") }
  }

  /** Checks that storing the address of a saved artwork keeps it with that saved artwork. */
  @Test
  fun saveArtworkAddress_storesAddressOfSavedArtwork() = runTest {
    val repository = ArtworkRepositoryLocal()
    val artwork = artwork("saved", "Saved Artwork")
    repository.saveArtwork(artwork)

    repository.saveArtworkAddress("saved", "77 Rue de Varenne, Paris")

    val expected = artwork.copy(address = "77 Rue de Varenne, Paris")
    assertEquals(expected, repository.getSavedArtwork("saved"))
    assertEquals(listOf(expected), repository.getSavedArtworks())
  }

  /** Checks that storing the address of an artwork that is not saved throws NotFound. */
  @Test
  fun saveArtworkAddress_whenArtworkIsNotSaved_throwsNotFound() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.NotFound> {
      repository.saveArtworkAddress("unknown", "77 Rue de Varenne, Paris")
    }
    assertTrue(repository.getSavedArtworks().isEmpty())
  }

  /** Checks that storing an address for a blank artwork uid throws InvalidInput. */
  @Test
  fun saveArtworkAddress_whenUidIsBlank_throwsInvalidInput() = runTest {
    val repository = ArtworkRepositoryLocal()

    assertThrowsSuspend<AppException.InvalidInput> {
      repository.saveArtworkAddress(" ", "77 Rue de Varenne, Paris")
    }
  }

  /** Verifies that the nearby query returns the populated artworks in insertion order. */
  @Test
  fun getArtworksNearLocation_returnsPopulatedArtworksInInsertionOrder() = runTest {
    val repository = ArtworkRepositoryLocal()
    mockArtworks.forEach { repository.putArtworkInRepositoryUnsavedSection(it) }

    assertEquals(mockArtworks, repository.getArtworksNearLocation(SearchArea(0.0, 0.0, 1.0)))
  }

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

  private fun artwork(uid: String, name: String?, artistName: String? = null) =
      Artwork(
          uid = uid,
          name = name,
          artist = artistName?.let { Artist(uid = "test-$it", name = it) },
          location = null,
          conceptionDate = null,
          dimension = null,
          description = null,
          museum = null,
      )
}
