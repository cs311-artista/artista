// Co-authored-by: Gemini <gemini@google.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkFilter
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.applyFilter
import com.artista.artista.model.artwork.artistOptions
import com.artista.artista.model.artwork.locationOptions
import com.artista.artista.model.artwork.museumOptions
import com.artista.artista.model.error.AppException
import com.artista.artista.ui.error.launchCatching
import com.artista.artista.ui.error.toMessageRes
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Contains the state required to display the saved artworks screen.
 *
 * @property artworks artworks currently displayed, filtered according to [activeFilter]
 * @property activeFilter criteria currently applied to the saved artwork entries
 * @property artistOptions distinct artist names extracted from the unfiltered saved artworks
 * @property museumOptions distinct museum names extracted from the unfiltered saved artworks
 * @property locationOptions distinct location names extracted from the unfiltered saved artworks
 * @property isLoading whether saved artworks are being loaded
 * @property hasLoadFailed whether the last load failed. Unlike [loadErrorMessageResId], it stays
 *   set after the error has been shown, so the screen can keep offering a retry.
 * @property loadErrorMessageResId string resource of the message shown when loading artworks fails
 * @property unsaveErrorMessageResId string resource of the message shown when unsaving an artwork
 *   fails
 * @property pendingUndoCount number of removed artworks that can still be restored
 * @author krfpn, hixeum
 */
data class SavedArtworksUIState(
    val artworks: List<Artwork> = emptyList(),
    val activeFilter: ArtworkFilter = ArtworkFilter(),
    val artistOptions: List<String> = emptyList(),
    val museumOptions: List<String> = emptyList(),
    val locationOptions: List<String> = emptyList(),
    val isLoading: Boolean = true,
    val hasLoadFailed: Boolean = false,
    @param:StringRes val loadErrorMessageResId: Int? = null,
    @param:StringRes val unsaveErrorMessageResId: Int? = null,
    val pendingUndoCount: Int = 0,
)

/**
 * Provides saved artworks state and actions to [SavedArtworksScreen].
 *
 * @param savedArtworksRepository repository used to load and remove saved artworks
 * @author krfpn, hixeum
 */
class SavedArtworksViewModel(
    private val savedArtworksRepository: SavedArtworksRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SavedArtworksUIState())

  val uiState: StateFlow<SavedArtworksUIState> = _uiState.asStateFlow()

  private var allSavedArtworks: List<Artwork> = emptyList()

  private val pendingUndoBatch = mutableListOf<PendingUnsave>()

  // Capture predecessors before launch so ordering does not depend on dispatcher scheduling.
  private val artworkMutationJobs = ConcurrentHashMap<ArtworkId, Job>()

  private data class PendingUnsave(val artwork: Artwork, val index: Int)

  // Loads can overlap (e.g. quickly leaving and coming back to the screen) and a slow older load
  // could finish last and overwrite newer data, so only the most recent load is kept running.
  private var loadJob: Job? = null

  /**
   * Loads the user's saved artworks from the repository.
   *
   * The artworks stored on the device are shown first, so the list appears instantly even offline,
   * then replaced by the up-to-date list once the network answers. If that refresh fails while
   * artworks are already shown, they stay on screen without an error.
   *
   * The loading state is only shown when no artworks are displayed yet, so refreshing an existing
   * list keeps it visible until the new one arrives.
   *
   * @author krfpn, hixeum
   */
  fun refreshSavedArtworks() {
    _uiState.update {
      it.copy(isLoading = allSavedArtworks.isEmpty(), loadErrorMessageResId = null)
    }
    // A previous load may still be waiting for the repository. Its answer is older than the one
    // we are about to request, so stop it: otherwise, if it arrived last, it would replace the
    // newer list on screen (e.g. showing an artwork the user just unsaved). The stopped load ends
    // silently: launchCatching does not report a cancellation as an error.
    loadJob?.cancel()
    loadJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              _uiState.update {
                it.copy(
                    isLoading = false,
                    hasLoadFailed = true,
                    loadErrorMessageResId = error.toMessageRes(),
                )
              }
            },
        ) {
          // An empty cache can also mean it was never filled (e.g. a fresh install), so the
          // loading state stays until the network answers instead of showing an empty list.
          val cachedArtworks = savedArtworksRepository.getCachedSavedArtworks()
          if (cachedArtworks.isNotEmpty()) showSavedArtworks(cachedArtworks)

          val loadedArtworks =
              try {
                savedArtworksRepository.getSavedArtworks()
              } catch (cancellation: CancellationException) {
                throw cancellation
              } catch (exception: Exception) {
                // Any failure, not only an AppException: one reaching launchCatching would show
                // the load error over the cached list that is already on screen.
                if (cachedArtworks.isEmpty()) throw exception
                Log.w(TAG, "Could not refresh saved artworks, keeping the cached list", exception)
                return@launchCatching
              }
          showSavedArtworks(loadedArtworks)
        }
  }

  /**
   * Displays loaded saved artworks, filtered by the active filter.
   *
   * @param loadedArtworks the unfiltered saved artworks to display
   */
  private fun showSavedArtworks(loadedArtworks: List<Artwork>) {
    allSavedArtworks = loadedArtworks
    _uiState.update { current ->
      current.copy(
          artworks = loadedArtworks.applyFilter(current.activeFilter),
          artistOptions = artistOptions(loadedArtworks),
          museumOptions = museumOptions(loadedArtworks),
          locationOptions = locationOptions(loadedArtworks),
          isLoading = false,
          hasLoadFailed = false,
          loadErrorMessageResId = null,
      )
    }
  }

  /**
   * Applies filter criteria to the user's saved artworks.
   *
   * @param filter criteria to apply to the saved artworks list
   * @author hixeum
   */
  fun applyFilter(filter: ArtworkFilter) {
    _uiState.update { current ->
      current.copy(
          activeFilter = filter,
          artworks = allSavedArtworks.applyFilter(filter),
      )
    }
  }

  /**
   * Clears any active filter criteria, restoring the full saved artworks list.
   *
   * @author hixeum
   */
  fun clearFilter() {
    applyFilter(ArtworkFilter())
  }

  /**
   * Removes an artwork from the saved list.
   *
   * The artwork disappears from the displayed state immediately and is added to the pending undo
   * batch, so it can be brought back with [undoPendingUnsave] while the undo snackbar is visible.
   * If the repository fails to remove it, the artwork is taken out of the batch again and restored
   * at its previous position.
   *
   * @param artwork artwork to remove from the saved list
   * @author krfpn, hixeum, patrickmcdan
   */
  fun onArtworkUnsave(artwork: Artwork) {
    val previousIndex = allSavedArtworks.indexOfFirst { it.uid == artwork.uid }
    if (previousIndex >= 0) {
      pendingUndoBatch += PendingUnsave(artwork, previousIndex)
    }
    // Removing the card before the repository call prevents the user from tapping it twice.
    allSavedArtworks = allSavedArtworks.filterNot { it.uid == artwork.uid }
    updateDisplayedArtworks()
    val previousMutation = artworkMutationJobs[artwork.uid]
    val removalJob =
        viewModelScope.launchCatching(
            tag = TAG,
            onError = { error ->
              pendingUndoBatch.removeAll { it.artwork.uid == artwork.uid }
              if (previousIndex >= 0) {
                allSavedArtworks = allSavedArtworks.restore(artwork, previousIndex)
              }
              _uiState.update { state ->
                state.copy(
                    unsaveErrorMessageResId = error.toMessageRes(),
                )
              }
              updateDisplayedArtworks()
            },
        ) {
          previousMutation?.join()
          try {
            savedArtworksRepository.removeArtworkFromSaved(artwork.uid)
          } catch (_: AppException.NotFound) {
            // The artwork is already absent from storage, which is the outcome the user asked for.
            // Caught here because launchCatching would log it as a failure and call onError.
          }
        }
    trackArtworkMutation(artwork.uid, removalJob)
  }

  /**
   * Re-saves all artworks in the current undo batch and restores their positions in the list.
   *
   * @author patrickmcdan
   */
  fun undoPendingUnsave() {
    val batch = pendingUndoBatch.toList()
    if (batch.isEmpty()) return

    pendingUndoBatch.clear()
    // Reverse order of removal: each index was recorded against the list as it was at that unsave.
    batch.asReversed().forEach { removed ->
      allSavedArtworks = allSavedArtworks.restore(removed.artwork, removed.index)
    }
    updateDisplayedArtworks()

    batch.forEach { removed ->
      val previousMutation = artworkMutationJobs[removed.artwork.uid]
      val saveJob =
          viewModelScope.launchCatching(
              tag = TAG,
              onError = { error ->
                allSavedArtworks = allSavedArtworks.filterNot { it.uid == removed.artwork.uid }
                updateDisplayedArtworks()
                _uiState.update { it.copy(unsaveErrorMessageResId = error.toMessageRes()) }
              },
          ) {
            previousMutation?.join()
            savedArtworksRepository.saveArtwork(removed.artwork)
          }
      trackArtworkMutation(removed.artwork.uid, saveJob)
    }
  }

  /** Tracks a mutation and removes its job once no later mutation depends on it. */
  private fun trackArtworkMutation(uid: ArtworkId, job: Job) {
    artworkMutationJobs[uid] = job
    job.invokeOnCompletion { artworkMutationJobs.remove(uid, job) }
  }

  /**
   * Forgets the pending undo batch when its snackbar is dismissed or the screen leaves.
   *
   * @author patrickmcdan
   */
  fun clearPendingUndo() {
    pendingUndoBatch.clear()
    updateDisplayedArtworks()
  }

  /** Synchronizes the displayed artworks, filter options, and undo count with their sources. */
  private fun updateDisplayedArtworks() {
    _uiState.update { state ->
      state.copy(
          artworks = allSavedArtworks.applyFilter(state.activeFilter),
          artistOptions = artistOptions(allSavedArtworks),
          museumOptions = museumOptions(allSavedArtworks),
          locationOptions = locationOptions(allSavedArtworks),
          pendingUndoCount = pendingUndoBatch.size,
      )
    }
  }

  /**
   * Puts back an artwork that was optimistically removed from the displayed list.
   *
   * @param artwork artwork to restore
   * @param index position the artwork occupied before its removal
   * @return the list containing the artwork at its previous position, clamped to the list bounds
   */
  private fun List<Artwork>.restore(artwork: Artwork, index: Int): List<Artwork> {
    // A concurrent refresh may already have brought the artwork back, so avoid duplicating it.
    if (any { it.uid == artwork.uid }) return this
    return toMutableList().apply { add(index.coerceIn(0, size), artwork) }
  }

  /**
   * Clears the loading error after the UI has displayed it.
   *
   * @author krfpn
   */
  fun clearLoadError() {
    _uiState.update { it.copy(loadErrorMessageResId = null) }
  }

  /**
   * Clears the unsave error after the UI has displayed it.
   *
   * @author krfpn
   */
  fun clearUnsaveError() {
    _uiState.update { it.copy(unsaveErrorMessageResId = null) }
  }

  /** Holds the log tag and the factory that creates [SavedArtworksViewModel]. */
  companion object {
    /** Log tag identifying messages emitted by [SavedArtworksViewModel]. */
    private const val TAG = "SavedArtworksViewModel"

    /**
     * Creates a factory for a saved-artworks ViewModel with its repository dependency.
     *
     * @param repository repository used to load and update saved artworks
     * @return factory that creates [SavedArtworksViewModel] instances
     * @author patrickmcdan
     */
    fun provideFactory(repository: SavedArtworksRepository): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(SavedArtworksViewModel::class.java)) {
              return SavedArtworksViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
          }
        }
  }
}
