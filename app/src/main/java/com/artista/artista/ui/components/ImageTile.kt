// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.artista.artista.ui.artwork.ArtworkImage
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.Dimensions

/**
 * Displays a picture as a grid tile, with a dark band at the bottom holding a title and a subtitle.
 *
 * Shared by every tile showing a picture with two lines of text, such as an artwork (title and
 * artist) or an artist (name and "Artist"). Buttons drawn over the picture, if any, go in
 * [overlay].
 *
 * Tested through the screens using it: `ArtworkTileTest` covers the tile with buttons, and
 * `FriendScreenTest` covers it without buttons and without a click action.
 *
 * @param imageUrl link of the picture, or null to show the fallback icon
 * @param imageDescription description of the picture for accessibility services
 * @param title first line of the band
 * @param subtitle second line of the band
 * @param subtitleColor color of the subtitle
 * @param onClick called when the user taps the tile, or null for a tile that does nothing when
 *   tapped, so it is not announced as a button
 * @param titleTestTag test tag of the title text
 * @param subtitleTestTag test tag of the subtitle text
 * @param imageTestTag test tag of the picture
 * @param fallbackTestTag test tag of the icon shown while the picture is missing or loading
 * @param modifier modifier applied to the tile, e.g. its width or its test tag
 * @param overlay content drawn over the picture, such as buttons; nothing by default
 * @author krfpn
 */
@Composable
fun ImageTile(
    imageUrl: String?,
    imageDescription: String,
    title: String,
    subtitle: String,
    subtitleColor: Color = ArtistaColors.OnArtworkTile,
    onClick: (() -> Unit)?,
    titleTestTag: String,
    subtitleTestTag: String,
    imageTestTag: String,
    fallbackTestTag: String,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
  Box(
      modifier =
          modifier
              .aspectRatio(Dimensions.ARTWORK_TILE_ASPECT_RATIO)
              .clip(RoundedCornerShape(Dimensions.artworkTileCornerRadius))
              .background(MaterialTheme.colorScheme.surfaceVariant)
              .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
  ) {
    // Crop fills the whole tile: pictures come in many aspect ratios, and a grid should stay even.
    ArtworkImage(
        imageUrl = imageUrl,
        contentDescription = imageDescription,
        contentScale = ContentScale.Crop,
        imageTestTag = imageTestTag,
        fallbackTestTag = fallbackTestTag,
        modifier = Modifier.fillMaxSize(),
    )

    overlay()

    Column(
        modifier =
            Modifier.align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(ArtistaColors.ArtworkTileBand)
                .padding(
                    horizontal = Dimensions.artworkTileBandHorizontalPadding,
                    vertical = Dimensions.artworkTileBandVerticalPadding,
                )
    ) {
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = ArtistaColors.OnArtworkTile,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag(titleTestTag),
      )
      Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = subtitleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag(subtitleTestTag),
      )
    }
  }
}
