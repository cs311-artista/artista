// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.ui.components.ImageTile
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.Dimensions

/**
 * Provides stable semantics test tags for [ArtworkTile].
 *
 * Tags contain the artwork uid so that tests can target one tile among many.
 *
 * @author Timz3rr, hixeum
 */
object ArtworkTileTestTags {
  /** Start of every bookmark button tag, to match a tile's button without knowing its artwork. */
  const val SAVE_BUTTON_PREFIX = "artwork_tile_save_button_"

  /** Start of every map button tag, to match a tile's button without knowing its artwork. */
  const val MAP_BUTTON_PREFIX = "artwork_tile_map_button_"

  /** Tag of the clickable tile showing [artwork]. */
  fun tile(artwork: Artwork): String = "artwork_tile_${artwork.uid}"

  /** Tag of the bookmark button that saves or unsaves [artwork]. */
  fun saveButton(artwork: Artwork): String = "$SAVE_BUTTON_PREFIX${artwork.uid}"

  /** Tag of the map button of [artwork]'s tile. */
  fun mapButton(artwork: Artwork): String = "$MAP_BUTTON_PREFIX${artwork.uid}"

  /** Tag of the title text of [artwork]'s tile. */
  fun title(artwork: Artwork): String = "artwork_tile_title_${artwork.uid}"

  /** Tag of the artist text of [artwork]'s tile. */
  fun artist(artwork: Artwork): String = "artwork_tile_artist_${artwork.uid}"

  /** Tag of the image of [artwork]'s tile. */
  fun image(artwork: Artwork): String = "artwork_tile_image_${artwork.uid}"

  /** Tag of the icon shown instead of [artwork]'s image while it is missing or loading. */
  fun imageFallback(artwork: Artwork): String = "artwork_tile_image_fallback_${artwork.uid}"
}

/**
 * Displays an artwork as a grid tile: its image, a bookmark button, a map button when the artwork
 * has a location, and its title and artist.
 *
 * Shared by every screen that shows artworks as a grid, such as the saved artworks and the overview
 * screens.
 *
 * @param artwork artwork shown by the tile
 * @param isSaved whether [artwork] is currently saved, which selects the bookmark icon and its
 *   description
 * @param isArtistSaved whether [artwork]'s artist is among the user's saved artists
 * @param onClick called with [artwork] when the user taps the tile to open its details
 * @param onSaveClick called with [artwork] when the user taps the bookmark to save or unsave it
 * @param onMapClick called with [artwork] when the user taps the map button
 * @param modifier modifier applied to the tile; a test tag set here replaces
 *   [ArtworkTileTestTags.tile]
 * @author Timz3rr, hixeum
 */
@Composable
fun ArtworkTile(
    artwork: Artwork,
    isSaved: Boolean,
    isArtistSaved: Boolean = false,
    onClick: (Artwork) -> Unit,
    onSaveClick: (Artwork) -> Unit,
    onMapClick: (Artwork) -> Unit,
    modifier: Modifier = Modifier,
) {
  // The title also names the artwork in the image and button descriptions, so they always match.
  val title = artwork.name ?: stringResource(R.string.artwork_unknown_title)

  ImageTile(
      imageUrl = artwork.imageUrl,
      imageDescription = stringResource(R.string.artwork_card_image_description, title),
      title = title,
      subtitle = artwork.artist?.name ?: stringResource(R.string.artwork_unknown_artist),
      subtitleColor =
          if (isArtistSaved && artwork.artist != null) ArtistaColors.InversePrimary
          else ArtistaColors.OnArtworkTile,
      onClick = { onClick(artwork) },
      titleTestTag = ArtworkTileTestTags.title(artwork),
      subtitleTestTag = ArtworkTileTestTags.artist(artwork),
      imageTestTag = ArtworkTileTestTags.image(artwork),
      fallbackTestTag = ArtworkTileTestTags.imageFallback(artwork),
      modifier = modifier.testTag(ArtworkTileTestTags.tile(artwork)),
  ) {
    // Same translucent circle as the map button: a bare white bookmark disappears on light images
    // and on the no-image fallback.
    ArtworkTileButton(
        icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
        contentDescription =
            stringResource(if (isSaved) R.string.artwork_unsave else R.string.artwork_save, title),
        onClick = { onSaveClick(artwork) },
        modifier =
            Modifier.align(Alignment.TopStart).testTag(ArtworkTileTestTags.saveButton(artwork)),
    )

    // Hidden rather than disabled: a greyed-out icon on top of an image is hard to see and looks
    // like a bug.
    if (artwork.location != null) {
      ArtworkTileButton(
          icon = Icons.Outlined.LocationOn,
          contentDescription = stringResource(R.string.artwork_show_on_map, title),
          onClick = { onMapClick(artwork) },
          modifier =
              Modifier.align(Alignment.TopEnd).testTag(ArtworkTileTestTags.mapButton(artwork)),
      )
    }
  }
}

/**
 * Displays a small white icon in a translucent circle, drawn over an artwork tile's image.
 *
 * @param icon icon shown in the button
 * @param contentDescription description of the action for accessibility services
 * @param onClick called when the user taps the button
 * @param modifier modifier applied to the button
 * @author Timz3rr
 */
@Composable
private fun ArtworkTileButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
  IconButton(
      onClick = onClick,
      modifier =
          modifier
              .padding(Dimensions.artworkTileButtonPadding)
              .size(Dimensions.artworkTileButtonSize),
      colors =
          IconButtonDefaults.iconButtonColors(
              containerColor = ArtistaColors.ArtworkTileButtonScrim,
              contentColor = ArtistaColors.OnArtworkTile,
          ),
  ) {
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(Dimensions.artworkTileIconSize),
    )
  }
}
