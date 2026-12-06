// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.artista.artista.model.error.AppException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The device store holding the cached notifying artworks. */
val Context.notifyingArtworksDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "notifying_artworks_cache")

/**
 * [NotifyingArtworksCache] backed by DataStore and encoded as one JSON value.
 *
 * A failed or malformed read is allowed to fail instead of looking like an empty cache: a receiver
 * must not unregister valid geofences because it could not read the cache.
 *
 * @param dataStore DataStore holding the cached snapshot
 * @author 5kyPhy
 */
class NotifyingArtworksCacheDataStore(private val dataStore: DataStore<Preferences>) :
    NotifyingArtworksCache {
  private val snapshotKey = stringPreferencesKey("snapshot")

  override val snapshots: Flow<NotifyingArtworksSnapshot?> =
      dataStore.data.map { preferences -> preferences[snapshotKey]?.let(::decode) }

  override suspend fun read(): NotifyingArtworksSnapshot? = snapshots.first()

  override suspend fun write(snapshot: NotifyingArtworksSnapshot) {
    val json = encode(snapshot)
    dataStore.edit { preferences -> preferences[snapshotKey] = json }
  }

  override suspend fun clear() {
    dataStore.edit { preferences -> preferences.remove(snapshotKey) }
  }

  private fun encode(snapshot: NotifyingArtworksSnapshot): String {
    val entries =
        JSONArray().apply {
          snapshot.artworks
              .distinctBy { it.id }
              .forEach { artwork ->
                put(
                    JSONObject()
                        .put("id", artwork.id)
                        .put("name", artwork.name ?: JSONObject.NULL)
                        .put("latitude", artwork.latitude)
                        .put("longitude", artwork.longitude)
                )
              }
        }
    return JSONObject().put("userId", snapshot.userId).put("artworks", entries).toString()
  }

  private fun decode(value: String): NotifyingArtworksSnapshot =
      try {
        val json = JSONObject(value)
        val userId = json.opt("userId") as? String
        val entries = json.opt("artworks") as? JSONArray
        if (userId.isNullOrBlank() || entries == null) {
          throw AppException.InvalidData("Invalid notifying-artworks cache")
        }
        val artworks = buildList {
          for (index in 0 until entries.length()) {
            val entry =
                entries.opt(index) as? JSONObject
                    ?: throw AppException.InvalidData("Invalid artwork in notifying-artworks cache")
            val id = entry.opt("id") as? String
            val name =
                when (val item = entry.opt("name")) {
                  null,
                  JSONObject.NULL -> null
                  is String -> item
                  else -> throw AppException.InvalidData("Invalid artwork name in cache")
                }
            val latitude = (entry.opt("latitude") as? Number)?.toDouble()
            val longitude = (entry.opt("longitude") as? Number)?.toDouble()
            if (
                id.isNullOrBlank() ||
                    latitude == null ||
                    longitude == null ||
                    !hasValidCoordinates(latitude, longitude)
            ) {
              throw AppException.InvalidData("Invalid artwork in notifying-artworks cache")
            }
            add(NotifyingArtwork(id, name, latitude, longitude))
          }
        }
        NotifyingArtworksSnapshot(userId, artworks.distinctBy { it.id })
      } catch (exception: JSONException) {
        throw AppException.InvalidData("Malformed notifying-artworks cache", exception)
      }
}
