// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.friend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.artista.artista.R
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.ui.components.RemoteImage
import com.artista.artista.ui.navigation.BackButton
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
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
}

/**
 * Displays a friend's profile: their name and picture, their favourite artists and the artworks
 * they have saved.
 *
 * @param viewModel ViewModel loading the friend's profile
 * @param onBackClick called when the user taps the back arrow
 * @param onArtworkClick called when the user opens one of the friend's saved artworks
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @param modifier modifier applied to the screen scaffold
 * @author krfpn
 */
@Composable
fun FriendScreen(
    viewModel: FriendScreenViewModel,
    onBackClick: () -> Unit,
    onArtworkClick: (Artwork) -> Unit,
    onTabSelected: (Tab) -> Unit,
    modifier: Modifier = Modifier,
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
 * @param uiState state of the friend's profile to display
 * @param onBackClick called when the user taps the back arrow
 * @param onRetry called when the user taps Try again after a failed load
 * @param onArtworkClick called when the user opens one of the friend's saved artworks
 * @param onTabSelected called when the user selects a bottom-navigation destination
 * @param modifier modifier applied to the screen scaffold
 * @author krfpn
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FriendScreenContent(
    uiState: FriendScreenUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onArtworkClick: (Artwork) -> Unit,
    onTabSelected: (Tab) -> Unit,
    modifier: Modifier = Modifier,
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
      uiState.errorMessageResId != null -> FriendLoadErrorState(onRetry, stateModifier)
      uiState.isLoading ->
          Box(
              modifier = stateModifier.testTag(FriendScreenTestTags.LOADING_STATE),
              contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
      else -> Unit
    }
  }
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
 * @param onRetry called when the user taps Try again
 * @param modifier modifier applied to the error-state container
 */
@Composable
private fun FriendLoadErrorState(onRetry: () -> Unit, modifier: Modifier = Modifier) {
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
