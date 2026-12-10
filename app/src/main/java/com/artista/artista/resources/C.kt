// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.resources

import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng

// Like R, but C
object C {
  object NotificationChannels {
    const val NEARBY_ARTWORKS = "nearby_artworks"
  }

  object Geofence {
    const val GEOFENCE_RADIUS = 500f
    const val MAX_NOTIFIABLE_ARTWORKS = 100

    const val LOITERING_MINUTES = 1
  }

  object Tag {
    const val auth_screen_container = "auth_screen_container"
    const val auth_hero_image = "auth_hero_image"
    const val auth_google_sign_in_button = "auth_google_sign_in_button"
    const val auth_loading_indicator = "auth_loading_indicator"
    const val auth_error_message = "auth_error_message"
    const val profile_initialization_warning = "profile_initialization_warning"
    const val username_onboarding_loading = "username_onboarding_loading"
  }

  /**
   * Default values used when screens and viewModels call
   * [com.artista.artista.model.artwork.RemoteArtworkRepository.getArtworksNearLocation]
   */
  object LocationBasedArtworkDefaults {
    const val SEARCH_RADIUS_KM = 15.0
    const val SEARCH_LIMIT = 100
    const val MIN_SEARCH_RADIUS_KM = 1.0
    const val MAX_SEARCH_RADIUS_KM = 25.0
  }

  object Constants {
    /**
     * Route of the nested graph holding the Overview tab and the screens opened from it.
     *
     * Named rather than repeated as a literal because it is both the route of that graph and the
     * destination the signed-in application starts on.
     */
    const val OVERVIEW_GRAPH_ROUTE = "overview_graph"

    /** Route of the nested graph holding the Map tab. */
    const val MAP_GRAPH_ROUTE = "map_graph"

    /** Route of the nested graph holding the Profile tab and the screens opened from it. */
    const val PROFILE_GRAPH_ROUTE = "profile_graph"

    // Map/Location related values.
    const val USER_LOCATION_ZOOM = 15f
    const val DEFAULT_MAP_ZOOM = 12f
    const val DEFAULT_MAP_LAT = 46.5197
    const val DEFAULT_MAP_LONG = 6.6323
    /** Firestore collection containing the user profiles. */
    const val USER_COLLECTION_PATH = "Users"
    /** Firestore subcollection containing a user's saved artworks. */
    const val SAVED_ARTWORKS_COLLECTION_PATH = "saved_artworks"
    /** Firestore subcollection containing the friends of a user. */
    const val FRIENDS_COLLECTION_PATH = "friends"
    val DEFAULT_MAP_POSITION =
        CameraPosition.fromLatLngZoom(LatLng(DEFAULT_MAP_LAT, DEFAULT_MAP_LONG), DEFAULT_MAP_ZOOM)
  }
}
