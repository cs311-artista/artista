// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friend

import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference

/**
 * Test data shared by the friend screen tests, so its screen and ViewModel tests use the same
 * friend.
 *
 * @author krfpn
 */
internal object FriendTestData {
  const val FRIEND_UID = "friend-uid"
  const val FRIEND_NAME = "5kyPhy"

  /** A mock artist known by `ArtworkRepositoryLocal`, so its lookup succeeds. */
  val PICASSO = Artist(uid = "mock-artist-001", name = "Pablo Picasso")

  /** Identifier of another mock artist known by `ArtworkRepositoryLocal`. */
  const val MONET_ID = "mock-artist-004"

  /** An artwork the friend has saved, with no artist, to show the unknown artist fallback. */
  val ARTWORK =
      Artwork(
          uid = "artwork-1",
          name = "Le cri",
          artist = null,
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )

  /**
   * Builds the friend's profile.
   *
   * @param artistIds identifiers of the friend's favourite artists
   * @param photoUrl link of the friend's profile picture
   * @return the friend's profile, named [FRIEND_NAME]
   */
  fun friend(artistIds: List<String> = emptyList(), photoUrl: String? = null): User =
      User(
          uid = FRIEND_UID,
          userName = FRIEND_NAME,
          preference = UserPreference(artists = artistIds),
          photoUrl = photoUrl,
      )
}
