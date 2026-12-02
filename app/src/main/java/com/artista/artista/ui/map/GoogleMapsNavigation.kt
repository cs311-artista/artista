// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.map

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.artista.artista.R
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.walking.WalkingRoute
import kotlin.time.Duration.Companion.hours

/** Walking routes at or above this duration should offer Google Maps travel options. */
internal val GOOGLE_MAPS_WALK_DURATION_THRESHOLD = 2.hours

/** Walking routes at or above this distance should offer Google Maps travel options. */
internal const val GOOGLE_MAPS_WALK_DISTANCE_THRESHOLD_METERS = 10_000

/**
 * Determines whether a walking route is long enough to suggest other travel options.
 *
 * @param route walking route to evaluate
 * @return whether the route meets either long-walk threshold
 * @author patrickmcdan
 */
internal fun shouldSuggestGoogleMaps(route: WalkingRoute): Boolean =
    route.duration >= GOOGLE_MAPS_WALK_DURATION_THRESHOLD ||
        route.distanceMeters >= GOOGLE_MAPS_WALK_DISTANCE_THRESHOLD_METERS

/**
 * Creates a Google Maps directions URL for an artwork destination.
 *
 * Leaving the travel mode unspecified lets Google Maps present the available options.
 *
 * @param destination destination coordinate
 * @return URL that opens in Google Maps or a browser
 * @author patrickmcdan
 */
internal fun googleMapsDirectionsUrl(destination: Coordinate): String =
    "https://www.google.com/maps/dir/?api=1&destination=${destination.latitude},${destination.longitude}"

/**
 * Opens Google Maps directions to an artwork, falling back to a browser.
 *
 * The HTTPS directions URL lets Android pick the Google Maps app when it is installed and a browser
 * otherwise. A toast is shown only when no app on the device can open the URL.
 *
 * @param context context used to start the activity and show the toast
 * @param destination coordinate of the artwork to get directions to
 * @author patrickmcdan
 */
internal fun openGoogleMaps(context: Context, destination: Coordinate) {
  try {
    context.startActivity(Intent(Intent.ACTION_VIEW, googleMapsDirectionsUrl(destination).toUri()))
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(
            context,
            context.getString(R.string.map_route_google_maps_unavailable),
            Toast.LENGTH_LONG,
        )
        .show()
  }
}
