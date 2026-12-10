// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.geofence

import com.artista.artista.model.notifications.NotifyingArtworksCache
import com.artista.artista.model.notifications.NotifyingArtworksSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeNotifyingArtworksCache(
    initialSnapshot: NotifyingArtworksSnapshot? = null,
    var readFailure: Exception? = null,
) : NotifyingArtworksCache {
  private val state = MutableStateFlow(initialSnapshot)

  override val snapshots: Flow<NotifyingArtworksSnapshot?> = state

  override suspend fun read(): NotifyingArtworksSnapshot? {
    readFailure?.let { throw it }
    return state.value
  }

  override suspend fun write(snapshot: NotifyingArtworksSnapshot) {
    state.value = snapshot
  }

  override suspend fun clear() {
    state.value = null
  }
}
