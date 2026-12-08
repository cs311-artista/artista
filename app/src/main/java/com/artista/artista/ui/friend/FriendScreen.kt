// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.friend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.artwork.mockPopularArtists
import com.artista.artista.ui.components.ImageTile
import com.artista.artista.ui.components.RemoteImage
import com.artista.artista.ui.navigation.BackButton
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions

/**
 * Provides stable semantics test tags for [FriendScreen].
 *
 * @author krfpn
 */
object FriendScreenTestTags {
  const val SCREEN = "friend_screen"
  const val TITLE = "friend_screen_title"
  const val BACK_BUTTON = "friend_screen_back_button"
  const val PROFILE_PICTURE = "friend_screen_profile_picture"
  const val PROFILE_PICTURE_PLACEHOLDER = "friend_screen_profile_picture_placeholder"
  const val LOADING_STATE = "friend_screen_loading_state"
  const val LOAD_ERROR_STATE = "friend_screen_load_error_state"
  const val RETRY_BUTTON = "friend_screen_retry_button"
  const val SECTIONS = "friend_screen_sections"
  const val NO_ARTISTS = "friend_screen_no_artists"
  const val NO_SAVED_ARTWORKS = "friend_screen_no_saved_artworks"

  /** Tag of the tile of the artist with identifier [uid]; its texts use it as a prefix. */
  fun artistTile(uid: String): String = "friend_screen_artist_$uid"

  /** Tag of the tile of the saved artwork with identifier [uid]; its texts use it as a prefix. */
  fun artworkTile(uid: String): String = "friend_screen_artwork_$uid"

  /** Tag of the title of the tile tagged [tileTag], from [artistTile] or [artworkTile]. */
  fun tileTitle(tileTag: String): String = "${tileTag}_title"

  /** Tag of the subtitle of the tile tagged [tileTag], from [artistTile] or [artworkTile]. */
  fun tileSubtitle(tileTag: String): String = "${tileTag}_subtitle"

  /** Tag of the picture of the tile tagged [tileTag], from [artistTile] or [artworkTile]. */
  fun tileImage(tileTag: String): String = "${tileTag}_image"

  /**
   * Tag of the picture fallback of the tile tagged [tileTag], from [artistTile] or [artworkTile].
   */
  fun tileFallback(tileTag: String): String = "${tileTag}_fallback"
}

/**
 * Displays a friend's profile: their name and picture, their favourite artists and the artworks
 * they have saved.
 *
 * @param modifier modifier applied to the screen scaffold
 * @param viewModel ViewModel loading the friend's profile
 * @param onBackClick called when the user taps the back arrow
 * @param onArtworkClick called when the user opens one of the friend's saved artworks
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @author krfpn
 */
@Composable
fun FriendScreen(
    modifier: Modifier = Modifier,
    viewModel: FriendScreenViewModel,
    onBackClick: () -> Unit,
    onArtworkClick: (Artwork) -> Unit,
    onTabSelected: (Tab) -> Unit,
) {
  val uiState by viewModel.uiState.collectAsState()

  FriendScreenContent(
      uiState = uiState,
      onBackClick = onBackClick,
      onRetry = viewModel::retry,
      onArtworkClick = onArtworkClick,
      onTabSelected = onTabSelected,
      modifier = modifier,
  )
}

/**
 * Renders the friend screen from an immutable state, so previews and tests need no ViewModel.
 *
 * @param modifier modifier applied to the screen scaffold
 * @param uiState state of the friend's profile to display
 * @param onBackClick called when the user taps the back arrow
 * @param onRetry called when the user taps Try again after a failed load
 * @param onArtworkClick called when the user opens one of the friend's saved artworks
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @author krfpn
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FriendScreenContent(
    modifier: Modifier = Modifier,
    uiState: FriendScreenUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onArtworkClick: (Artwork) -> Unit,
    onTabSelected: (Tab) -> Unit,
) {
  // A friend without a username, or whose profile is not read yet, is still named in the texts.
  val friendName = uiState.userName ?: stringResource(R.string.friend_screen_unknown_name)

  Scaffold(
      modifier = modifier.testTag(FriendScreenTestTags.SCREEN),
      topBar = {
        CenterAlignedTopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.friend_screen_title, friendName),
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.SemiBold,
                  // A long username would otherwise wrap between the back arrow and the picture.
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag(FriendScreenTestTags.TITLE),
              )
            },
            navigationIcon = {
              BackButton(
                  onClick = onBackClick,
                  modifier = Modifier.testTag(FriendScreenTestTags.BACK_BUTTON),
              )
            },
            actions = { FriendPicture(photoUrl = uiState.photoUrl) },
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
        )
      },
      bottomBar = {
        BottomNavigationMenu(selectedTab = Tab.Profile, onTabSelected = onTabSelected)
      },
  ) { innerPadding ->
    val stateModifier = Modifier.fillMaxSize().padding(innerPadding)
    when {
      uiState.errorMessageResId != null ->
          FriendLoadErrorState(modifier = stateModifier, onRetry = onRetry)
      uiState.isLoading ->
          Box(
              modifier = stateModifier.testTag(FriendScreenTestTags.LOADING_STATE),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
      else ->
          FriendSections(
              friendName = friendName,
              artists = uiState.artists,
              savedArtworks = uiState.savedArtworks,
              onArtworkClick = onArtworkClick,
              modifier = stateModifier,
          )
    }
  }
}

/**
 * Displays the friend's artists in a row, then their saved artworks in a two-column grid, both
 * scrolling as one page.
 *
 * @param modifier modifier applied to the grid
 * @param friendName name of the friend, used in the empty messages
 * @param artists the friend's favourite artists
 * @param savedArtworks the artworks the friend has saved
 * @param onArtworkClick called when the user taps a saved artwork
 */
@Composable
private fun FriendSections(
    modifier: Modifier = Modifier,
    friendName: String,
    artists: List<Artist>,
    savedArtworks: List<Artwork>,
    onArtworkClick: (Artwork) -> Unit,
) {
  LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      modifier = modifier.testTag(FriendScreenTestTags.SECTIONS),
      contentPadding = PaddingValues(horizontal = Dimensions.friendScreenHorizontalPadding),
      horizontalArrangement = Arrangement.spacedBy(Dimensions.friendScreenItemSpacing),
      verticalArrangement = Arrangement.spacedBy(Dimensions.friendScreenItemSpacing),
  ) {
    fullWidthItem { SectionTitle(stringResource(R.string.friend_screen_artists_title)) }
    fullWidthItem {
      if (artists.isEmpty()) {
        EmptySectionMessage(
            text = stringResource(R.string.friend_screen_no_artists, friendName),
            testTag = FriendScreenTestTags.NO_ARTISTS,
        )
      } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimensions.friendScreenItemSpacing)) {
          items(artists, key = { it.uid }) { artist ->
            val tileTag = FriendScreenTestTags.artistTile(artist.uid)
            ImageTile(
                imageUrl = artist.imageUrl,
                imageDescription =
                    stringResource(R.string.artist_card_picture_description, artist.name),
                title = artist.name,
                subtitle = stringResource(R.string.friend_screen_artist_label),
                onClick = null,
                titleTestTag = FriendScreenTestTags.tileTitle(tileTag),
                subtitleTestTag = FriendScreenTestTags.tileSubtitle(tileTag),
                imageTestTag = FriendScreenTestTags.tileImage(tileTag),
                fallbackTestTag = FriendScreenTestTags.tileFallback(tileTag),
                modifier = Modifier.width(Dimensions.friendScreenArtistTileWidth).testTag(tileTag),
            )
          }
        }
      }
    }
    fullWidthItem { SectionTitle(stringResource(R.string.friend_screen_saved_artworks_title)) }
    if (savedArtworks.isEmpty()) {
      fullWidthItem {
        EmptySectionMessage(
            text = stringResource(R.string.friend_screen_no_saved_artworks, friendName),
            testTag = FriendScreenTestTags.NO_SAVED_ARTWORKS,
        )
      }
    } else {
      items(savedArtworks, key = { it.uid }) { artwork ->
        val title = artwork.name ?: stringResource(R.string.artwork_unknown_title)
        val tileTag = FriendScreenTestTags.artworkTile(artwork.uid)
        ImageTile(
            imageUrl = artwork.imageUrl,
            imageDescription = stringResource(R.string.artwork_card_image_description, title),
            title = title,
            subtitle = artwork.artist?.name ?: stringResource(R.string.artwork_unknown_artist),
            onClick = { onArtworkClick(artwork) },
            titleTestTag = FriendScreenTestTags.tileTitle(tileTag),
            subtitleTestTag = FriendScreenTestTags.tileSubtitle(tileTag),
            imageTestTag = FriendScreenTestTags.tileImage(tileTag),
            fallbackTestTag = FriendScreenTestTags.tileFallback(tileTag),
            modifier = Modifier.testTag(tileTag),
        )
      }
    }
  }
}

/** Adds an item spanning both columns of the grid, such as a section title or the artists row. */
private fun LazyGridScope.fullWidthItem(content: @Composable () -> Unit) {
  item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

/**
 * Displays the title of a section, in the style of the overview's section titles.
 *
 * @param text title of the section
 */
@Composable
private fun SectionTitle(text: String) {
  Text(
      text = text,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(top = Dimensions.friendScreenSectionSpacing),
  )
}

/**
 * Displays the message shown in place of an empty section.
 *
 * @param text message telling the user the section is empty
 * @param testTag test tag of the message
 */
@Composable
private fun EmptySectionMessage(text: String, testTag: String) {
  Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier =
          Modifier.fillMaxWidth()
              .padding(vertical = Dimensions.friendScreenEmptyMessagePadding)
              .testTag(testTag),
  )
}

/**
 * Displays the friend's picture in a small circle, or a person icon when they have none or while it
 * loads.
 *
 * @param photoUrl link of the friend's picture, or null when they have none
 */
@Composable
private fun FriendPicture(photoUrl: String?) {
  RemoteImage(
      imageUrl = photoUrl,
      contentDescription = stringResource(R.string.profile_picture_description),
      contentScale = ContentScale.Crop,
      imageTestTag = FriendScreenTestTags.PROFILE_PICTURE,
      fallbackTestTag = FriendScreenTestTags.PROFILE_PICTURE_PLACEHOLDER,
      modifier =
          Modifier.padding(end = Dimensions.friendScreenPictureEndPadding)
              .size(Dimensions.friendScreenPictureSize)
              .clip(CircleShape),
      fallback = { fallbackModifier ->
        Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = null,
            modifier = fallbackModifier,
        )
      },
  )
}

/**
 * Displays the failed load of the friend's profile, with a Try again pill.
 *
 * @param modifier modifier applied to the error-state container
 * @param onRetry called when the user taps Try again
 */
@Composable
private fun FriendLoadErrorState(modifier: Modifier = Modifier, onRetry: () -> Unit) {
  Column(
      modifier =
          modifier
              .padding(horizontal = Dimensions.friendScreenHorizontalPadding)
              .testTag(FriendScreenTestTags.LOAD_ERROR_STATE),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        text = stringResource(R.string.friend_screen_load_error),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(Dimensions.friendScreenRetryButtonSpacing))
    Button(
        onClick = onRetry,
        modifier = Modifier.testTag(FriendScreenTestTags.RETRY_BUTTON),
        shape = RoundedCornerShape(percent = 50),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(Dimensions.friendScreenRetryIconSpacing),
      ) {
        Icon(
            imageVector = Icons.Filled.Refresh,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.iconSizeMedium),
        )
        Text(text = stringResource(R.string.try_again))
      }
    }
  }
}

/** Previews the friend screen with a few artists and saved artworks from the mock data. */
@Preview(showBackground = true)
@Composable
internal fun FriendScreenPreview() {
  ArtistaTheme {
    FriendScreenContent(
        uiState =
            FriendScreenUiState(
                userName = "5kyPhy",
                artists = mockPopularArtists.take(4),
                savedArtworks = mockArtworks.take(4),
                isLoading = false,
            ),
        onBackClick = {},
        onRetry = {},
        onArtworkClick = {},
        onTabSelected = {},
    )
  }
}
