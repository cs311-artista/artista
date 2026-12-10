// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.ui.artwork.ArtworkImage
import com.artista.artista.ui.navigation.BackButton
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions

/**
 * Displays the artworks the user can use as their profile picture.
 *
 * The artworks, the current picture and the pick action come from [viewModel]. Navigation stays
 * with the caller through [onBackClick] and [onTabSelected]. Choosing an artwork writes it as the
 * picture and leaves the user on the screen, where the marker moves to the chosen tile: popping
 * back would hide the only confirmation the screen can give.
 *
 * @param onBackClick called when the user taps the back arrow
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @param modifier modifier applied to the screen scaffold
 * @param viewModel ViewModel providing the picker state and the pick action
 * @author timo-by
 */
@Composable
fun ProfilePicturePickerScreen(
    onBackClick: () -> Unit,
    onTabSelected: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfilePicturePickerViewModel,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  // A toast needs an Android context to be displayed.
  val context = LocalContext.current
  val loadErrorMessage = uiState.loadErrorMessageResId?.let { stringResource(it) }
  val errorMessage = uiState.errorMessageResId?.let { stringResource(it) }

  // The load failure is toasted like every other failure of the app; the error state keeps its
  // Retry button for once the toast is gone. The message is cleared when a load starts, so the
  // effect shows it once per failed load unless the screen is recreated while it is still set.
  LaunchedEffect(loadErrorMessage) {
    loadErrorMessage?.let { message -> Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
  }

  // A failed write is reported the same way, and cleared once shown, so that recomposing the
  // screen does not display it again.
  LaunchedEffect(errorMessage) {
    errorMessage?.let { message ->
      Toast.makeText(context, message, Toast.LENGTH_LONG).show()
      viewModel.clearErrorMessage()
    }
  }

  ProfilePicturePickerContent(
      uiState = uiState,
      onArtworkClick = viewModel::selectArtwork,
      onRetry = viewModel::refresh,
      onBackClick = onBackClick,
      onTabSelected = onTabSelected,
      modifier = modifier,
  )
}

/**
 * Renders the picker from an immutable state snapshot.
 *
 * Keeping this layout independent of the ViewModel makes the preview deterministic and leaves state
 * management outside the visual hierarchy, as the saved-artworks screen does.
 *
 * @param uiState state snapshot used to render the screen
 * @param onArtworkClick called with the artwork the user wants as their picture
 * @param onRetry called when the user asks for another loading attempt
 * @param onBackClick called when the user taps the back arrow
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @param modifier modifier applied to the screen scaffold
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfilePicturePickerContent(
    uiState: ProfilePicturePickerUiState,
    onArtworkClick: (Artwork) -> Unit,
    onRetry: () -> Unit,
    onBackClick: () -> Unit,
    onTabSelected: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
  // Popping the destination clears its ViewModel, which cancels the write in flight: the user would
  // leave without the picture they just picked, and without knowing. The bottom bar still
  // navigates away, so this guards the accidental tap rather than locking the screen.
  BackHandler(enabled = uiState.isSaving) {}
  Scaffold(
      modifier = modifier.fillMaxSize().testTag(ProfilePicturePickerTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = { PickerTopBar(onBackClick = onBackClick, isSaving = uiState.isSaving) },
      // Shared bottom navigation, with no tab selected: picking a picture belongs to the profile.
      bottomBar = { BottomNavigationMenu(selectedTab = null, onTabSelected = onTabSelected) },
  ) { innerPadding ->
    val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
    when {
      uiState.isLoading -> PickerLoadingState(modifier = contentModifier)
      uiState.hasLoadFailed -> PickerLoadErrorState(onRetry = onRetry, modifier = contentModifier)
      uiState.isEmpty -> PickerEmptyState(modifier = contentModifier)
      else ->
          ArtworkGrid(
              uiState = uiState,
              onArtworkClick = onArtworkClick,
              modifier = contentModifier,
          )
    }
  }
}

/**
 * Top bar of the picker, holding the title and the way back to the profile.
 *
 * @param onBackClick called when the user taps the back arrow
 * @param isSaving whether a picture is being written, which the arrow must not interrupt
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerTopBar(onBackClick: () -> Unit, isSaving: Boolean) {
  CenterAlignedTopAppBar(
      // Blends the bar with the screen background, as on the other profile sub-screens.
      colors =
          TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
      title = {
        Surface(
            shape = RoundedCornerShape(Dimensions.cornerRadiusPill),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
          Text(
              text = stringResource(R.string.profile_picture_picker_title),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              // The tag sits on the text, not on the pill around it: the assertion reads the text,
              // and a container node carries none.
              modifier =
                  Modifier.testTag(ProfilePicturePickerTestTags.TITLE)
                      .padding(
                          horizontal = Dimensions.profilePicturePickerTitleHorizontalPadding,
                          vertical = Dimensions.profilePicturePickerTitleVerticalPadding,
                      ),
          )
        }
      },
      navigationIcon = {
        // Ignoring the tap, rather than rendering the arrow disabled, keeps the icon unchanged
        // while the tile's spinner explains why nothing happens.
        BackButton(
            onClick = { if (!isSaving) onBackClick() },
            modifier = Modifier.testTag(ProfilePicturePickerTestTags.BACK_BUTTON),
        )
      },
  )
}

/**
 * Displays the grid of artworks the user can use as their picture.
 *
 * @param uiState state snapshot holding the artworks and the current picture
 * @param onArtworkClick called with the artwork the user taps
 * @param modifier modifier applied to the grid
 */
@Composable
private fun ArtworkGrid(
    uiState: ProfilePicturePickerUiState,
    onArtworkClick: (Artwork) -> Unit,
    modifier: Modifier = Modifier,
) {
  LazyVerticalGrid(
      columns = GridCells.Fixed(Dimensions.PROFILE_PICTURE_PICKER_COLUMNS),
      modifier = modifier.testTag(ProfilePicturePickerTestTags.GRID),
      contentPadding =
          PaddingValues(
              horizontal = Dimensions.profilePicturePickerGridHorizontalPadding,
              vertical = Dimensions.profilePicturePickerGridVerticalPadding,
          ),
      horizontalArrangement = Arrangement.spacedBy(Dimensions.profilePicturePickerItemSpacing),
      verticalArrangement = Arrangement.spacedBy(Dimensions.profilePicturePickerItemSpacing),
  ) {
    items(uiState.artworks, key = { it.uid }) { artwork ->
      ArtworkPictureTile(
          artwork = artwork,
          // Only an artwork-owned picture marks its tile: the same URL owned by the provider is a
          // picture the user did not choose. The null check keeps a profile with no picture from
          // matching an artwork that has no image, which would mark every such tile at once.
          isCurrent =
              uiState.currentPhotoUrl != null &&
                  uiState.currentPhotoSource == PhotoSource.ARTWORK &&
                  uiState.currentPhotoUrl == artwork.imageUrl,
          isSaving = uiState.savingArtworkUid == artwork.uid,
          onClick = { onArtworkClick(artwork) },
      )
    }
  }
}

/**
 * Displays one artwork as a square tile, marked when it is already the picture of the user, and
 * spinning while its own picture is being written.
 *
 * @param artwork the artwork the tile offers
 * @param isCurrent whether this artwork is the current picture of the user
 * @param isSaving whether this artwork is being written as the picture right now
 * @param onClick called when the user taps the tile
 */
@Composable
private fun ArtworkPictureTile(
    artwork: Artwork,
    isCurrent: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit,
) {
  Box(
      modifier =
          Modifier.aspectRatio(1f)
              .clip(RoundedCornerShape(Dimensions.profilePicturePickerTileCornerRadius))
              .clickable(onClick = onClick)
              .testTag(ProfilePicturePickerTestTags.tile(artwork)),
  ) {
    ArtworkImage(
        imageUrl = artwork.imageUrl,
        // The tile is named by the artwork it offers, which is the choice the user makes; the
        // title is not drawn on the tile itself, so the description carries it.
        contentDescription =
            stringResource(
                R.string.artwork_card_image_description,
                artwork.name ?: stringResource(R.string.artwork_unknown_title),
            ),
        contentScale = ContentScale.Crop,
        imageTestTag = ProfilePicturePickerTestTags.TILE_IMAGE,
        fallbackTestTag = ProfilePicturePickerTestTags.TILE_FALLBACK,
        modifier = Modifier.fillMaxSize(),
    )
    if (isCurrent) {
      TileScrim()
      Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = stringResource(R.string.profile_change_photo_current),
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier =
              Modifier.align(Alignment.Center)
                  .size(Dimensions.profilePicturePickerCurrentMarkerSize)
                  .testTag(ProfilePicturePickerTestTags.currentMarker(artwork)),
      )
    }
    if (isSaving) {
      // Drawn where the marker will land, on the same veil, so the tile says which write is running
      // instead of looking inert until the marker moves.
      TileScrim()
      CircularProgressIndicator(
          color = MaterialTheme.colorScheme.onPrimary,
          modifier =
              Modifier.align(Alignment.Center)
                  .size(Dimensions.profilePicturePickerCurrentMarkerSize)
                  .testTag(ProfilePicturePickerTestTags.savingIndicator(artwork)),
      )
    }
  }
}

/**
 * Draws the theme's veil over the whole tile, under the marker or the spinner, so that either stays
 * legible on an arbitrary picture.
 */
@Composable
private fun BoxScope.TileScrim() {
  Box(
      modifier =
          Modifier.matchParentSize()
              .background(
                  MaterialTheme.colorScheme.primary.copy(
                      alpha = ArtistaColors.ProfilePicturePickerTileScrimAlpha
                  )
              )
  )
}

/**
 * Displays the app's spinner while the picker gathers the artworks, as the other screens do.
 *
 * @param modifier modifier applied to the loading container
 */
@Composable
private fun PickerLoadingState(modifier: Modifier = Modifier) {
  Box(modifier = modifier.testTag(ProfilePicturePickerTestTags.LOADING_STATE)) {
    CircularProgressIndicator(
        modifier =
            Modifier.align(Alignment.Center).testTag(ProfilePicturePickerTestTags.LOADING_INDICATOR)
    )
  }
}

/**
 * Displays the load error with a Retry button, so the user can recover without leaving the screen.
 *
 * @param onRetry called when the user taps Retry
 * @param modifier modifier applied to the error container
 */
@Composable
private fun PickerLoadErrorState(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  Column(
      modifier =
          modifier
              .padding(horizontal = Dimensions.profilePicturePickerErrorHorizontalPadding)
              .testTag(ProfilePicturePickerTestTags.LOAD_ERROR_STATE),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        text = stringResource(R.string.profile_picture_picker_load_error),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(Dimensions.profilePicturePickerRetryButtonSpacing))
    Button(
        onClick = onRetry,
        modifier = Modifier.testTag(ProfilePicturePickerTestTags.RETRY_BUTTON),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
            ),
    ) {
      Text(text = stringResource(R.string.try_again))
    }
  }
}

/**
 * Displays a message when the user has no saved artwork to use as a picture.
 *
 * @param modifier modifier applied to the empty-state container
 */
@Composable
private fun PickerEmptyState(modifier: Modifier = Modifier) {
  Box(modifier = modifier.testTag(ProfilePicturePickerTestTags.EMPTY_STATE)) {
    Text(
        text = stringResource(R.string.profile_picture_picker_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.Center),
    )
  }
}

/**
 * Displays the picker with sample artworks, one of them marked as the current picture.
 *
 * The loading, empty and error states are covered by UI tests, in keeping with the one preview per
 * screen rule.
 *
 * @author timo-by
 */
@Preview(showBackground = true)
@Composable
internal fun ProfilePicturePickerScreenPreview() {
  // The mock artworks carry no image, so the preview gives them one: without it the current-picture
  // comparison has nothing to match and no tile is marked. The links point at example.test, which
  // Coil cannot load, so the tiles show their fallback while the marker still renders on top — a
  // preview never has network access (see ArtistPreferencesScreen's preview).
  val artworks =
      mockArtworks.take(6).mapIndexed { index, artwork ->
        artwork.copy(imageUrl = "https://example.test/picker-preview-$index.jpg")
      }
  ArtistaTheme {
    ProfilePicturePickerContent(
        uiState =
            ProfilePicturePickerUiState(
                artworks = artworks,
                currentPhotoUrl = artworks.first().imageUrl,
                currentPhotoSource = PhotoSource.ARTWORK,
                isLoading = false,
            ),
        onArtworkClick = {},
        onRetry = {},
        onBackClick = {},
        onTabSelected = {},
    )
  }
}
