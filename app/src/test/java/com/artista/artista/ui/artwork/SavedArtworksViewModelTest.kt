// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import com.artista.artista.MainDispatcherRule
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.FakeSavedArtworksRepository
import com.artista.artista.model.error.AppException
import com.artista.artista.model.map.Location
import java.time.Instant
import java.util.Date
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests for [SavedArtworksViewModel].
 *
 * @author krfpn, hixeum, patrickmcdan
 */
class SavedArtworksViewModelTest {

  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  private val repository = FakeSavedArtworksRepository()
  private val viewModel = SavedArtworksViewModel(repository)

  private val daVinci = Artist(uid = "davinci", name = "Leonardo da Vinci")
  private val picasso = Artist(uid = "picasso", name = "Pablo Picasso")

  private val monaLisa =
      Artwork(
          uid = "monaLisa",
          name = "Mona Lisa",
          artist = daVinci,
          description = "Portrait",
          conceptionDate = Date.from(Instant.parse("1503-01-01T00:00:00Z")),
          museum = "Louvre",
          location = Location(latitude = 48.86, longitude = 2.33, name = "Paris"),
          dimension = null,
      )

  private val guernica =
      Artwork(
          uid = "guernica",
          name = "Guernica",
          artist = picasso,
          description = "Mural",
          conceptionDate = Date.from(Instant.parse("1937-01-01T00:00:00Z")),
          museum = "Reina Sofia",
          location = Location(latitude = 40.4, longitude = -3.69, name = "Madrid"),
          dimension = null,
      )

  private val olderArtwork = artwork("olderId")
  private val newerArtwork = artwork("newerId")

  /** Verifies that a load failing with an [AppException] stores that type's message. */
  @Test
  fun refreshSavedArtworks_onAppException_usesItsMessage() {
    repository.loadFailure = AppException.Network()

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(R.string.error_network, viewModel.uiState.value.loadErrorMessageResId)
  }

  /** Verifies that a load failing with any other exception stores the unknown error message. */
  @Test
  fun refreshSavedArtworks_onUnexpectedException_usesUnknownMessage() {
    repository.loadFailure = IllegalStateException("Simulated unexpected failure")

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(R.string.error_unknown, viewModel.uiState.value.loadErrorMessageResId)
  }

  /** Verifies that a slower older load cannot replace the list delivered by a newer one. */
  @Test
  fun refreshSavedArtworks_whenReplaced_olderLoadDoesNotOverwriteList() {
    val olderLoad = CompletableDeferred<List<Artwork>>()
    val newerLoad = CompletableDeferred<List<Artwork>>()
    repository.pendingLoads += listOf(olderLoad, newerLoad)

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    // Queues the second load, which cancels the first.
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    // Answers in the wrong order: without the cancellation, the older list would be kept.
    newerLoad.complete(listOf(newerArtwork))
    runPendingCoroutines()
    olderLoad.complete(listOf(olderArtwork))
    // Would let the first load finish if it was still running.
    runPendingCoroutines()

    assertEquals(listOf(newerArtwork), viewModel.uiState.value.artworks)
  }

  /** Verifies that the artworks stored on the device are shown without waiting for the network. */
  @Test
  fun refreshSavedArtworks_withCachedArtworks_showsThemWithoutWaitingForNetwork() {
    repository.cachedList = listOf(monaLisa)
    val neverAnswers = CompletableDeferred<List<Artwork>>()
    repository.pendingLoads += neverAnswers

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    val state = viewModel.uiState.value
    assertEquals(listOf(monaLisa), state.artworks)
    assertEquals(listOf("Leonardo da Vinci"), state.artistOptions)
    assertFalse(state.isLoading)
    neverAnswers.cancel()
  }

  /** Verifies that the cached list is replaced by the up-to-date one once it arrives. */
  @Test
  fun refreshSavedArtworks_withCachedArtworks_replacesThemWithUpToDateList() {
    repository.cachedList = listOf(monaLisa)
    val freshLoad = CompletableDeferred<List<Artwork>>()
    repository.pendingLoads += freshLoad
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    freshLoad.complete(listOf(monaLisa, guernica))
    runPendingCoroutines()

    assertEquals(listOf(monaLisa, guernica), viewModel.uiState.value.artworks)
  }

  /** Verifies that a failed refresh, e.g. offline, keeps the cached list without an error. */
  @Test
  fun refreshSavedArtworks_whenRefreshFailsAfterCache_keepsCachedListWithoutError() {
    repository.cachedList = listOf(monaLisa)
    repository.loadFailure = AppException.Network()

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    val state = viewModel.uiState.value
    assertEquals(listOf(monaLisa), state.artworks)
    assertFalse(state.hasLoadFailed)
    assertNull(state.loadErrorMessageResId)
  }

  /**
   * Verifies that a refresh failing with an unexpected exception, not an AppException, also keeps
   * the cached list without an error.
   */
  @Test
  fun refreshSavedArtworks_whenRefreshFailsUnexpectedlyAfterCache_keepsCachedListWithoutError() {
    repository.cachedList = listOf(monaLisa)
    repository.loadFailure = IllegalStateException("Simulated unexpected failure")

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    val state = viewModel.uiState.value
    assertEquals(listOf(monaLisa), state.artworks)
    assertFalse(state.hasLoadFailed)
    assertNull(state.loadErrorMessageResId)
  }

  /** Verifies that an empty cache keeps the loading state until the network answers. */
  @Test
  fun refreshSavedArtworks_withEmptyCache_staysLoadingUntilNetworkAnswers() {
    val freshLoad = CompletableDeferred<List<Artwork>>()
    repository.pendingLoads += freshLoad

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    assertTrue(viewModel.uiState.value.isLoading)

    freshLoad.complete(listOf(guernica))
    runPendingCoroutines()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)
  }

  /** Verifies that cached artworks are filtered by the filter already applied. */
  @Test
  fun refreshSavedArtworks_withCachedArtworks_appliesActiveFilter() {
    viewModel.applyFilter(ArtworkFilter(artists = setOf("Pablo Picasso")))
    repository.cachedList = listOf(monaLisa, guernica)
    repository.pendingLoads += CompletableDeferred<List<Artwork>>()

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)
  }

  /** Verifies that a failing cache read is reported like a failing load. */
  @Test
  fun refreshSavedArtworks_whenCacheReadFails_showsLoadError() {
    repository.cacheFailure = AppException.Unauthorized()

    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertTrue(viewModel.uiState.value.hasLoadFailed)
    assertEquals(R.string.error_unauthorized, viewModel.uiState.value.loadErrorMessageResId)
  }

  /** Verifies that applying a filter updates the active filter and filters the artwork list. */
  @Test
  fun applyFilter_updatesActiveFilterAndFiltersArtworksList() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(2, viewModel.uiState.value.artworks.size)

    val filter = ArtworkFilter(artists = setOf("Leonardo da Vinci"))
    viewModel.applyFilter(filter)

    assertEquals(filter, viewModel.uiState.value.activeFilter)
    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
  }

  /** Verifies that refreshing reapplies the active filter to the newly loaded artworks. */
  @Test
  fun refreshSavedArtworks_withActiveFilterReappliesFilterToLoadedArtworks() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    val filter = ArtworkFilter(artists = setOf("Pablo Picasso"))
    viewModel.applyFilter(filter)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())

    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(filter, viewModel.uiState.value.activeFilter)
    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)
  }

  /** Verifies that options lists (artists, museums, locations) are populated on refresh. */
  @Test
  fun refreshSavedArtworks_populatesArtistMuseumAndLocationOptions() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    assertEquals(
        listOf("Leonardo da Vinci", "Pablo Picasso"),
        viewModel.uiState.value.artistOptions,
    )
    assertEquals(listOf("Louvre", "Reina Sofia"), viewModel.uiState.value.museumOptions)
    assertEquals(listOf("Madrid", "Paris"), viewModel.uiState.value.locationOptions)
  }

  /** Verifies that clearing an active filter restores the full artwork list. */
  @Test
  fun clearFilter_resetsActiveFilterAndRestoresFullList() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.applyFilter(ArtworkFilter(artists = setOf("Pablo Picasso")))
    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)

    viewModel.clearFilter()
    assertEquals(ArtworkFilter(), viewModel.uiState.value.activeFilter)
    assertEquals(listOf(monaLisa, guernica), viewModel.uiState.value.artworks)
  }

  /**
   * Verifies that unsaving an artwork under an active filter updates the filtered list and options.
   */
  @Test
  fun onArtworkUnsave_withActiveFilter_updatesFilteredListAndOptions() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.applyFilter(ArtworkFilter(museums = setOf("Louvre")))
    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()

    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    assertEquals(listOf("Pablo Picasso"), viewModel.uiState.value.artistOptions)
    assertEquals(listOf("Reina Sofia"), viewModel.uiState.value.museumOptions)
  }

  /** Verifies that unsaving immediately removes an artwork and adds it to the undo batch. */
  @Test
  fun onArtworkUnsave_addsArtworkToPendingUndoBatch() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)

    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    assertEquals(1, viewModel.uiState.value.pendingUndoCount)
  }

  /** Verifies that successive unsaves merge into the same pending batch. */
  @Test
  fun onArtworkUnsave_mergesArtworksIntoPendingUndoBatch() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)
    viewModel.onArtworkUnsave(guernica)
    runPendingCoroutines()

    assertEquals(2, viewModel.uiState.value.pendingUndoCount)
  }

  /** Verifies that undo re-saves every artwork and restores its original list order. */
  @Test
  fun undoPendingUnsave_resavesBatchAndRestoresOriginalOrder() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)
    viewModel.onArtworkUnsave(guernica)
    runPendingCoroutines()
    viewModel.undoPendingUnsave()
    runPendingCoroutines()

    assertEquals(listOf(monaLisa, guernica), viewModel.uiState.value.artworks)
    assertEquals(listOf(monaLisa, guernica), repository.saveCalls)
    assertEquals(0, viewModel.uiState.value.pendingUndoCount)
  }

  /**
   * Verifies that undo waits for an in-flight removal, so the delete cannot land after the save.
   */
  @Test
  fun undoPendingUnsave_whileRemovalInFlight_savesOnlyAfterRemovalCompletes() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    val gate = CompletableDeferred<Unit>()
    repository.removeGate = gate

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    viewModel.undoPendingUnsave()
    runPendingCoroutines()

    assertTrue(repository.saveCalls.isEmpty())
    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)

    gate.complete(Unit)
    runPendingCoroutines()

    assertEquals(listOf("remove:${monaLisa.uid}", "save:${monaLisa.uid}"), repository.writeLog)
    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
  }

  /** Verifies that a removal failing after undo leaves the artwork displayed exactly once. */
  @Test
  fun undoPendingUnsave_whileRemovalInFlightAndRemovalFails_showsArtworkOnce() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    val gate = CompletableDeferred<Unit>()
    repository.removeGate = gate

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    viewModel.undoPendingUnsave()
    runPendingCoroutines()
    repository.removeFailure = IllegalStateException("boom")
    gate.complete(Unit)
    runPendingCoroutines()

    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
    assertEquals(0, viewModel.uiState.value.pendingUndoCount)
    assertNotNull(viewModel.uiState.value.unsaveErrorMessageResId)
  }

  /** Verifies that unsaving again right after an undo is also ordered behind the earlier writes. */
  @Test
  fun onArtworkUnsave_afterUndoWhileRemovalInFlight_keepsWritesInOrder() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    val gate = CompletableDeferred<Unit>()
    repository.removeGate = gate

    viewModel.onArtworkUnsave(monaLisa)
    viewModel.undoPendingUnsave()
    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    gate.complete(Unit)
    runPendingCoroutines()

    val uid = monaLisa.uid
    assertEquals(listOf("remove:$uid", "save:$uid", "remove:$uid"), repository.writeLog)
    assertTrue(viewModel.uiState.value.artworks.isEmpty())
  }

  /** Verifies that dismissing the undo snackbar clears its batch without re-saving artworks. */
  @Test
  fun clearPendingUndo_discardsBatchWithoutSaving() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    viewModel.clearPendingUndo()

    assertEquals(0, viewModel.uiState.value.pendingUndoCount)
    assertTrue(repository.saveCalls.isEmpty())
  }

  /** Verifies that an unsave after undo starts a fresh batch. */
  @Test
  fun onArtworkUnsave_afterUndo_startsNewBatch() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    viewModel.undoPendingUnsave()
    runPendingCoroutines()
    viewModel.onArtworkUnsave(guernica)
    runPendingCoroutines()

    assertEquals(1, viewModel.uiState.value.pendingUndoCount)
    assertEquals(listOf(monaLisa), repository.saveCalls)
  }

  /** Verifies that undo restores the original order when the unsaved artworks were not adjacent. */
  @Test
  fun undoPendingUnsave_withNonAdjacentArtworks_restoresOriginalOrder() {
    repository.savedList = listOf(monaLisa, guernica, olderArtwork)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.onArtworkUnsave(monaLisa)
    viewModel.onArtworkUnsave(olderArtwork)
    runPendingCoroutines()
    viewModel.undoPendingUnsave()
    runPendingCoroutines()

    assertEquals(listOf(monaLisa, guernica, olderArtwork), viewModel.uiState.value.artworks)
  }

  /** Verifies that an unsave that fails is removed from the undo batch and shown again. */
  @Test
  fun onArtworkUnsave_onFailure_removesArtworkFromPendingUndoBatch() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    repository.removeFailure = IllegalStateException("boom")

    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()

    assertEquals(0, viewModel.uiState.value.pendingUndoCount)
    assertEquals(listOf(monaLisa), viewModel.uiState.value.artworks)
  }

  /** Verifies that a failed re-save during undo hides the artwork again and reports the error. */
  @Test
  fun undoPendingUnsave_onSaveFailure_removesArtworkAndShowsError() {
    repository.savedList = listOf(monaLisa)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    viewModel.onArtworkUnsave(monaLisa)
    runPendingCoroutines()
    repository.saveFailure = IllegalStateException("boom")

    viewModel.undoPendingUnsave()
    runPendingCoroutines()

    assertTrue(viewModel.uiState.value.artworks.isEmpty())
    assertNotNull(viewModel.uiState.value.unsaveErrorMessageResId)
  }

  /** Verifies that undo without a pending batch does nothing. */
  @Test
  fun undoPendingUnsave_withEmptyBatch_doesNothing() {
    viewModel.undoPendingUnsave()
    runPendingCoroutines()

    assertTrue(repository.saveCalls.isEmpty())
    assertEquals(0, viewModel.uiState.value.pendingUndoCount)
  }

  /** Verifies that an unsave failure restores the artwork in its original unfiltered position. */
  @Test
  fun onArtworkUnsave_onFailure_restoresArtworkAtOriginalPosition() {
    repository.savedList = listOf(monaLisa, guernica)
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()

    viewModel.applyFilter(ArtworkFilter(artists = setOf("Pablo Picasso")))
    assertEquals(listOf(guernica), viewModel.uiState.value.artworks)

    repository.removeFailure = AppException.Network()
    viewModel.onArtworkUnsave(guernica)
    runPendingCoroutines()

    assertEquals(R.string.error_network, viewModel.uiState.value.unsaveErrorMessageResId)
    assertEquals(
        listOf("Leonardo da Vinci", "Pablo Picasso"),
        viewModel.uiState.value.artistOptions,
    )

    viewModel.clearFilter()

    assertEquals(listOf(monaLisa, guernica), viewModel.uiState.value.artworks)
  }

  /** Verifies that an unsave failing with an [AppException] stores that type's message. */
  @Test
  fun onArtworkUnsave_onAppException_usesItsMessage() {
    repository.removeFailure = AppException.Network()

    viewModel.onArtworkUnsave(olderArtwork)
    runPendingCoroutines()

    assertEquals(R.string.error_network, viewModel.uiState.value.unsaveErrorMessageResId)
  }

  /** Verifies that clearing the load error removes its message. */
  @Test
  fun clearLoadError_clearsMessage() {
    repository.loadFailure = AppException.Network()
    viewModel.refreshSavedArtworks()
    runPendingCoroutines()
    // Confirms there is a message to clear.
    assertNotNull(viewModel.uiState.value.loadErrorMessageResId)

    viewModel.clearLoadError()

    assertNull(viewModel.uiState.value.loadErrorMessageResId)
  }

  /** Verifies that clearing the unsave error removes its message. */
  @Test
  fun clearUnsaveError_clearsMessage() {
    repository.removeFailure = AppException.Network()
    viewModel.onArtworkUnsave(olderArtwork)
    runPendingCoroutines()
    // Confirms there is a message to clear.
    assertNotNull(viewModel.uiState.value.unsaveErrorMessageResId)

    viewModel.clearUnsaveError()

    assertNull(viewModel.uiState.value.unsaveErrorMessageResId)
  }

  /** Runs the coroutines the ViewModel launched, which the test dispatcher holds until asked. */
  private fun runPendingCoroutines() {
    mainDispatcherRule.testDispatcher.scheduler.advanceUntilIdle()
  }

  /**
   * Creates an artwork that only differs by its identifier.
   *
   * @param uid unique identifier of the artwork
   * @return the artwork
   */
  private fun artwork(uid: ArtworkId): Artwork =
      Artwork(
          uid = uid,
          name = "Artwork $uid",
          artist = null,
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )
}
