// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.artista.artista.model.error.AppException
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotifyingArtworksCacheDataStoreTest {
  @get:Rule val temporaryFolder = TemporaryFolder()

  private val storeScope = CoroutineScope(Dispatchers.IO + Job())
  private val store: DataStore<Preferences> by lazy {
    PreferenceDataStoreFactory.create(scope = storeScope) {
      File(temporaryFolder.root, "notifying_artworks.preferences_pb")
    }
  }
  private val cache by lazy { NotifyingArtworksCacheDataStore(store) }

  @After
  fun tearDown() {
    storeScope.cancel()
  }

  @Test
  fun writeThenRead_roundTripsSnapshot() = runBlocking {
    val snapshot =
        NotifyingArtworksSnapshot(
            userId = "user-1",
            artworks =
                listOf(
                    NotifyingArtwork(
                        id = "art-1",
                        name = "Mona Lisa",
                        latitude = 48.8606,
                        longitude = 2.3376,
                    )
                ),
        )

    cache.write(snapshot)

    assertEquals(snapshot, cache.read())
  }

  @Test
  fun write_deduplicatesArtworkIds() = runBlocking {
    val artwork = NotifyingArtwork("art-1", "Mona Lisa", 48.8606, 2.3376)
    cache.write(NotifyingArtworksSnapshot("user-1", listOf(artwork, artwork)))

    assertEquals(listOf(artwork), cache.read()?.artworks)
  }

  @Test
  fun clear_removesSnapshot() = runBlocking {
    cache.write(NotifyingArtworksSnapshot("user-1", emptyList()))

    cache.clear()

    assertNull(cache.read())
  }

  @Test
  fun read_malformedSnapshotThrowsInvalidData() {
    runBlocking { store.edit { it[stringPreferencesKey("snapshot")] = "{" } }

    val error = assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }
    assertTrue(error.message.orEmpty().contains("Malformed"))
  }

  /** Checks that missing or blank snapshot metadata is rejected. */
  @Test
  fun read_snapshotWithInvalidMetadataThrowsInvalidData() {
    listOf(
            "{\"userId\":\" \",\"artworks\":[]}" to "Invalid notifying-artworks cache",
            "{\"userId\":\"user-1\"}" to "Invalid notifying-artworks cache",
        )
        .forEach { (rawSnapshot, expectedMessage) ->
          writeRawSnapshot(rawSnapshot)

          val error =
              assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }

          assertEquals(expectedMessage, error.message)
        }
  }

  /** Checks that an artwork entry that is not a JSON object is rejected. */
  @Test
  fun read_snapshotWithNonObjectArtworkThrowsInvalidData() {
    writeRawSnapshot("{\"userId\":\"user-1\",\"artworks\":[null]}")

    val error = assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }

    assertEquals("Invalid artwork in notifying-artworks cache", error.message)
  }

  /** Checks that a non-string artwork name is rejected. */
  @Test
  fun read_snapshotWithInvalidArtworkNameThrowsInvalidData() {
    writeRawSnapshot(
        """
        {"userId":"user-1","artworks":[{"id":"art-1","name":42,"latitude":1,"longitude":2}]}
        """
            .trimIndent()
    )

    val error = assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }

    assertEquals("Invalid artwork name in cache", error.message)
  }

  /** Checks that blank IDs and missing or non-numeric coordinates are rejected. */
  @Test
  fun read_snapshotWithInvalidArtworkFieldsThrowsInvalidData() {
    listOf(
            "{\"id\":\" \",\"latitude\":1,\"longitude\":2}",
            "{\"id\":\"art-1\",\"latitude\":\"north\",\"longitude\":2}",
            "{\"id\":\"art-1\",\"latitude\":1}",
        )
        .forEach { artworkJson ->
          writeRawSnapshot("{\"userId\":\"user-1\",\"artworks\":[$artworkJson]}")

          val error =
              assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }

          assertEquals("Invalid artwork in notifying-artworks cache", error.message)
        }
  }

  @Test
  fun read_snapshotWithInvalidArtworkCoordinatesThrowsInvalidData() {
    listOf(
            "{\"id\":\"art-1\",\"latitude\":90.1,\"longitude\":0}",
            "{\"id\":\"art-1\",\"latitude\":0,\"longitude\":-180.1}",
        )
        .forEach { artworkJson ->
          writeRawSnapshot("{\"userId\":\"user-1\",\"artworks\":[$artworkJson]}")

          val error =
              assertThrows(AppException.InvalidData::class.java) { runBlocking { cache.read() } }

          assertEquals("Invalid artwork in notifying-artworks cache", error.message)
        }
  }

  @Test
  fun read_storeFailureIsNotTreatedAsEmptyCache() {
    val failingStore = FailingDataStore(IllegalStateException("store unavailable"))
    val failingCache = NotifyingArtworksCacheDataStore(failingStore)

    assertThrows(IllegalStateException::class.java) { runBlocking { failingCache.read() } }
  }

  private fun writeRawSnapshot(value: String) {
    runBlocking { store.edit { it[stringPreferencesKey("snapshot")] = value } }
  }

  private class FailingDataStore(private val failure: Throwable) : DataStore<Preferences> {
    override val data: Flow<Preferences> = flow { throw failure }

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences
    ): Preferences = throw failure
  }
}
