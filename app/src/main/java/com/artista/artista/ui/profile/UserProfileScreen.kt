// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.profile

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artista.artista.R
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.user.PhotoSource
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepositoryLocal
import com.artista.artista.model.user.UsernameCacheInMemory
import com.artista.artista.ui.components.RemoteImage
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

private val PillShape = RoundedCornerShape(percent = 50)
private val CardShape = RoundedCornerShape(Dimensions.cornerRadiusMedium)
private val IconBoxShape = RoundedCornerShape(Dimensions.cornerRadiusSmall)

/**
 * Displays the profile of the current user with access to their preferences, saved artworks and
 * friends.
 *
 * [onLogoutClick] has no default value, so that integrating the screen without wiring it fails to
 * compile instead of leaving a logout button that silently does nothing.
 *
 * @param onLogoutClick Callback invoked when the user asks to sign out.
 * @param userProfileViewModel ViewModel providing the profile state. It is built with an auth
 *   repository, to know who is signed in, and a user repository, to read and save their username;
 *   its failures are shown in a toast. The app builds it from the shared providers, in
 *   [com.artista.artista.ArtistaApp].
 * @param onPreferencesClick Callback invoked when the user opens their artist preferences.
 * @param onSavedArtworkClick Callback invoked when the user opens their saved artworks.
 * @param onPicturePickerClick Callback invoked when the change photo sheet asks for the picker.
 * @param onFriendsClick Callback invoked when the user opens their friend list.
 * @param onTabSelected Callback invoked with the destination selected in the bottom navigation.
 * @author Timz3rr, krfpn
 */
@Composable
fun UserProfileScreen(
    onLogoutClick: () -> Unit,
    userProfileViewModel: UserProfileViewModel,
    onPreferencesClick: () -> Unit = {},
    onSavedArtworkClick: () -> Unit = {},
    onPicturePickerClick: () -> Unit = {},
    onFriendsClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
) {
  val uiState by userProfileViewModel.uiState.collectAsStateWithLifecycle()
  // A toast needs an Android context to be displayed.
  val context = LocalContext.current
  // The ViewModel only exposes a string resource id, so it stays free of Android resources; the
  // text is resolved here, in the UI.
  val errorMessage = uiState.errorMessageResId?.let { stringResource(it) }

  // The picker writes the picture on another destination, behind this ViewModel's back, so the
  // banner reads it again on every entry. Only the picture is read, so the name never blanks.
  LaunchedEffect(Unit) { userProfileViewModel.refreshPicture() }

  // Errors are shown in a toast: a short message that disappears by itself and does not block the
  // screen. LaunchedEffect runs only when the message changes, not on every recomposition, so the
  // toast is shown once per error.
  LaunchedEffect(errorMessage) {
    errorMessage?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      // Cleared once shown, so a recomposition or a return to the screen does not show it again.
      userProfileViewModel.clearErrorMessage()
    }
  }

  Scaffold(
      modifier = Modifier.fillMaxSize().testTag(UserProfileTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      bottomBar = {
        BottomNavigationMenu(selectedTab = Tab.Profile, onTabSelected = onTabSelected)
      },
  ) { innerPadding ->
    ProfileContent(
        username = uiState.username,
        photoUrl = uiState.photoUrl,
        friendCode = uiState.friendCode,
        photoSource = uiState.photoSource,
        providerPhotoUrl = uiState.providerPhotoUrl,
        onUsernameSave = userProfileViewModel::updateUsername,
        onPreferencesClick = onPreferencesClick,
        onSavedArtworkClick = onSavedArtworkClick,
        onPicturePickerClick = onPicturePickerClick,
        onProviderPictureClick = userProfileViewModel::useProviderPicture,
        onFriendsClick = onFriendsClick,
        onLogoutClick = onLogoutClick,
        modifier = Modifier.padding(innerPadding),
    )
  }
}

/**
 * Header, picture banner, personal space cards and logout button of the profile screen, scrollable
 * when they do not fit on the screen.
 *
 * @param modifier Modifier applied to the content, used to apply the padding of the Scaffold.
 * @param username Name of the user, shown under the Name card title and used to prefill the edit
 *   dialog, or null when they have none.
 * @param photoUrl Link of the picture of the user, or null to display the placeholder.
 * @param friendCode Code other users enter to add the user as a friend, or null to hide the button
 *   sharing it.
 * @param photoSource What set [photoUrl], or null when there is no picture.
 * @param providerPhotoUrl Link of the picture the identity provider reports, or null when it has
 *   none.
 * @param onUsernameSave Callback invoked with the username saved from the edit dialog.
 * @param onPreferencesClick Callback invoked when the artist preferences card is clicked.
 * @param onSavedArtworkClick Callback invoked when the saved artwork card is clicked.
 * @param onPicturePickerClick Callback invoked when the sheet asks for the picture picker.
 * @param onProviderPictureClick Callback invoked when the sheet asks for the Google picture.
 * @param onFriendsClick Callback invoked when the friends card is clicked.
 * @param onLogoutClick Callback invoked when the logout button is clicked.
 */
@Composable
private fun ProfileContent(
    modifier: Modifier = Modifier,
    username: String?,
    photoUrl: String?,
    friendCode: String?,
    photoSource: PhotoSource?,
    providerPhotoUrl: String?,
    onUsernameSave: (String) -> Unit,
    onPreferencesClick: () -> Unit,
    onSavedArtworkClick: () -> Unit,
    onPicturePickerClick: () -> Unit,
    onProviderPictureClick: () -> Unit,
    onFriendsClick: () -> Unit,
    onLogoutClick: () -> Unit,
) {
  // Saveable so that the dialog and the sheet stay open when the screen is rotated.
  var isEditingUsername by rememberSaveable { mutableStateOf(false) }
  var isChangingPhoto by rememberSaveable { mutableStateOf(false) }

  if (isEditingUsername) {
    EditUsernameDialog(
        // The field starts empty when the user has no name yet.
        initialUsername = username.orEmpty(),
        onSave = { newName ->
          onUsernameSave(newName)
          isEditingUsername = false
        },
        onDismiss = { isEditingUsername = false },
    )
  }

  if (isChangingPhoto) {
    ChangePhotoSheet(
        providerPhotoUrl = providerPhotoUrl,
        currentPhotoUrl = photoUrl,
        currentPhotoSource = photoSource,
        onArtworkSourceClick = {
          // Closed before navigating: the profile stays on the back stack, so a sheet left open
          // would be restored over the banner when the user comes back.
          isChangingPhoto = false
          onPicturePickerClick()
        },
        onProviderPictureClick = onProviderPictureClick,
        onDismiss = { isChangingPhoto = false },
    )
  }

  Column(
      modifier =
          modifier
              .fillMaxSize()
              // On small screens, a non-scrollable column squashes its last items to a zero height,
              // which makes them invisible and unclickable.
              .verticalScroll(rememberScrollState())
              .padding(
                  start = Dimensions.profileContentHorizontalPadding,
                  top = Dimensions.profileContentTopPadding,
                  end = Dimensions.profileContentHorizontalPadding,
                  bottom = Dimensions.profileContentBottomPadding,
              ),
  ) {
    ProfileHeader(friendCode = friendCode)
    Spacer(modifier = Modifier.height(Dimensions.profileHeaderBannerSpacing))
    ProfileBanner(photoUrl = photoUrl, onEditPhotoClick = { isChangingPhoto = true })
    Spacer(modifier = Modifier.height(Dimensions.profileBannerSectionSpacing))
    Text(
        text = stringResource(R.string.profile_personal_space),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(Dimensions.profileSectionLabelCardsSpacing))
    Column(verticalArrangement = Arrangement.spacedBy(Dimensions.profileOptionCardSpacing)) {
      // Name button
      ProfileOptionCard(
          title = stringResource(R.string.profile_name),
          subtitle = username ?: stringResource(R.string.profile_name_subtitle),
          icon = Icons.Outlined.Person,
          onClick = { isEditingUsername = true },
          modifier = Modifier.testTag(UserProfileTestTags.USERNAME),
      )
      // Artist pref button
      ProfileOptionCard(
          title = stringResource(R.string.profile_preferences),
          subtitle = stringResource(R.string.profile_preferences_subtitle),
          icon = Icons.Outlined.ViewAgenda,
          onClick = onPreferencesClick,
          modifier = Modifier.testTag(UserProfileTestTags.PREFERENCES_BUTTON),
      )
      // Saved Artwork button
      ProfileOptionCard(
          title = stringResource(R.string.profile_saved_artwork),
          subtitle = stringResource(R.string.profile_saved_artwork_subtitle),
          icon = Icons.Filled.Bookmark,
          onClick = onSavedArtworkClick,
          modifier = Modifier.testTag(UserProfileTestTags.SAVED_ARTWORK_BUTTON),
      )
      // Friends button
      ProfileOptionCard(
          title = stringResource(R.string.profile_friends),
          subtitle = stringResource(R.string.profile_friends_subtitle),
          icon = Icons.Outlined.People,
          onClick = onFriendsClick,
          modifier = Modifier.testTag(UserProfileTestTags.FRIENDS_BUTTON),
      )
    }
    Spacer(modifier = Modifier.height(Dimensions.profileLogoutTopSpacing))
    LogoutButton(
        onClick = onLogoutClick,
        modifier = Modifier.align(Alignment.CenterHorizontally),
    )
  }
}

/**
 * Title and subtitle at the top of the profile screen, with the button sharing the friend code next
 * to the title.
 *
 * @param friendCode Code other users enter to add the user as a friend, or null to hide the button.
 */
@Composable
private fun ProfileHeader(friendCode: String?) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        text = stringResource(R.string.profile_title),
        style = MaterialTheme.typography.headlineLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.weight(1f),
    )
    // Hidden rather than disabled without a code: there is nothing the user could do to enable it.
    friendCode?.let { ShareFriendCodeButton(friendCode = it) }
  }
  Spacer(modifier = Modifier.height(Dimensions.profileTitleSubtitleSpacing))
  Text(
      text = stringResource(R.string.profile_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/**
 * Button copying the friend code to the clipboard, so that the user can paste it in any other app
 * to send it to a friend, who then enters it on their Friends screen. A toast confirms the copy.
 *
 * @param friendCode the code to copy
 */
@Composable
private fun ShareFriendCodeButton(friendCode: String) {
  val clipboard = LocalClipboard.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val clipLabel = stringResource(R.string.profile_friend_code_clip_label)
  val copiedMessage = stringResource(R.string.profile_friend_code_copied)

  IconButton(
      onClick = {
        scope.launch {
          clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(clipLabel, friendCode)))
          // Shown on every Android version, as the friend code story asks, even though Android 13
          // and later also show a small preview of what was copied.
          Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
        }
      },
      modifier = Modifier.testTag(UserProfileTestTags.SHARE_FRIEND_CODE_BUTTON),
  ) {
    Icon(
        imageVector = Icons.Outlined.Share,
        contentDescription = stringResource(R.string.profile_friend_code_share),
        tint = MaterialTheme.colorScheme.onBackground,
    )
  }
}

/**
 * Displays the picture of the user in a circle, with the placeholder while there is no picture to
 * show, and the button opening the change photo sheet in the corner of the square it is inscribed
 * in.
 *
 * A circle frames a face the way the identity providers do; the wide banner cut the top of one off.
 *
 * @param photoUrl link of the picture to download, or null when the user has none
 * @param onEditPhotoClick Callback invoked when the edit photo button is clicked.
 */
@Composable
private fun ProfileBanner(photoUrl: String?, onEditPhotoClick: () -> Unit) {
  Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    // The square the circle is inscribed in: the button sits in its corner, in the space the
    // circle's curvature leaves empty, so the header keeps the height of the picture alone.
    Box {
      RemoteImage(
          imageUrl = photoUrl,
          contentDescription = stringResource(R.string.profile_picture_description),
          // Crop fills the circle with the bitmap instead of letterboxing it inside.
          contentScale = ContentScale.Crop,
          imageTestTag = UserProfileTestTags.PROFILE_PICTURE_IMAGE,
          fallbackTestTag = UserProfileTestTags.PROFILE_PICTURE_PLACEHOLDER,
          // The area owns its size, its shape and its background: the picture and the placeholder
          // must fill the same circle so that loading never changes the outline.
          modifier =
              Modifier.size(Dimensions.profilePictureDiameter)
                  // Clipped before the background so the surface fills the circle.
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.surface)
                  .testTag(UserProfileTestTags.PROFILE_PICTURE),
          // The words stand in for the picture; the artwork screens pass an icon instead.
          fallback = { fallbackModifier ->
            Text(
                text = stringResource(R.string.profile_picture_placeholder),
                modifier = fallbackModifier,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.primary,
            )
          },
      )
      // In the corner of the square rather than under the circle: the gap the curvature leaves is
      // small, so the button is an icon rather than a labelled pill.
      Surface(
          onClick = onEditPhotoClick,
          modifier =
              Modifier.align(Alignment.BottomEnd)
                  .padding(Dimensions.profileEditPhotoPadding)
                  .size(Dimensions.profileEditPhotoButtonSize)
                  .testTag(UserProfileTestTags.EDIT_PHOTO_BUTTON),
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surface,
      ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Icon(
              imageVector = Icons.Filled.Edit,
              contentDescription = stringResource(R.string.profile_edit_photo),
              modifier = Modifier.size(Dimensions.profileEditPhotoIconSize),
              tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

/**
 * White rounded card with an optional icon, a title, a subtitle and a trailing icon, used both for
 * the personal space entries and for the change photo sheet options.
 *
 * @param modifier Modifier applied to the card container.
 * @param title Main text of the card.
 * @param subtitle Secondary text shown under the title.
 * @param icon Icon shown in a grey box before the texts, or null to show none.
 * @param onClick Callback invoked when the card is clicked, or null to make it not clickable.
 * @param trailingIcon Icon drawn at the end of the row, a chevron by default, or null to draw none.
 * @param trailingContentDescription Description of [trailingIcon], or null when the title already
 *   names it.
 * @param trailingTestTag Tag identifying [trailingIcon] in the UI tests, or null to tag it as the
 *   card's own icon.
 */
@Composable
private fun ProfileOptionCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingIcon: ImageVector? = Icons.AutoMirrored.Filled.KeyboardArrowRight,
    trailingContentDescription: String? = null,
    trailingTestTag: String? = null,
) {
  val content: @Composable () -> Unit = {
    ProfileOptionCardContent(
        title = title,
        subtitle = subtitle,
        icon = icon,
        trailingIcon = trailingIcon,
        trailingContentDescription = trailingContentDescription,
        trailingTestTag = trailingTestTag,
    )
  }
  // Surface has no overload with a nullable onClick, and a clickable modifier would draw its
  // ripple outside the rounded shape, so the two cases use their own Surface.
  if (onClick != null) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        content = content,
    )
  } else {
    Surface(
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        content = content,
    )
  }
}

/**
 * Row inside a [ProfileOptionCard]: the optional icon box, the texts and the trailing icon.
 *
 * @param title Main text of the card.
 * @param subtitle Secondary text shown under the title.
 * @param icon Icon shown in a grey box before the texts, or null to show none.
 * @param trailingIcon Icon drawn at the end of the row, or null to draw none.
 * @param trailingContentDescription Description of [trailingIcon], or null when the title names it.
 * @param trailingTestTag Tag identifying [trailingIcon] in the UI tests, or null to tag it as the
 *   card's own icon.
 */
@Composable
private fun ProfileOptionCardContent(
    title: String,
    subtitle: String,
    icon: ImageVector?,
    trailingIcon: ImageVector?,
    trailingContentDescription: String?,
    trailingTestTag: String?,
) {
  Row(
      modifier =
          Modifier.padding(
              horizontal = Dimensions.profileOptionCardHorizontalPadding,
              vertical = Dimensions.profileOptionCardVerticalPadding,
          ),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    if (icon != null) {
      Box(
          modifier =
              Modifier.size(Dimensions.profileOptionIconBoxSize)
                  .clip(IconBoxShape)
                  .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
      ) {
        // The title already names the entry, so describing the icon would make screen readers
        // announce it twice.
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
      }
      Spacer(modifier = Modifier.width(Dimensions.profileOptionIconTextSpacing))
    }
    Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(Dimensions.profileOptionTitleSubtitleSpacing),
    ) {
      Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
      Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }
    // A card with nothing to open draws no trailing icon: the chevron would promise a screen.
    trailingIcon?.let { picturedIcon ->
      Icon(
          imageVector = picturedIcon,
          contentDescription = trailingContentDescription,
          modifier = Modifier.testTag(trailingTestTag ?: UserProfileTestTags.CARD_TRAILING_ICON),
          tint = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

/**
 * Bottom sheet listing where the profile photo can come from.
 *
 * The device library was scrapped, so the sheet offers the saved artworks and the picture of the
 * Google account, and nothing else.
 *
 * @param providerPhotoUrl the picture the identity provider reports, or null when it has none
 * @param currentPhotoUrl the picture the profile holds right now, or null when it has none
 * @param currentPhotoSource what set [currentPhotoUrl], or null when there is no picture
 * @param onArtworkSourceClick Callback invoked when the user picks the saved-artwork source.
 * @param onProviderPictureClick Callback invoked when the user picks the Google source.
 * @param onDismiss Callback invoked when the sheet is closed, by Cancel, a swipe down or a tap on
 *   the scrim.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChangePhotoSheet(
    providerPhotoUrl: String?,
    currentPhotoUrl: String?,
    currentPhotoSource: PhotoSource?,
    onArtworkSourceClick: () -> Unit,
    onProviderPictureClick: () -> Unit,
    onDismiss: () -> Unit,
) {
  // The same URL owned by an artwork is not the Google picture, so the source is part of the test.
  val isProviderCurrent =
      providerPhotoUrl != null &&
          currentPhotoSource == PhotoSource.PROVIDER &&
          currentPhotoUrl == providerPhotoUrl
  ModalBottomSheet(
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(UserProfileTestTags.CHANGE_PHOTO_SHEET),
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
      containerColor = MaterialTheme.colorScheme.background,
  ) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(Dimensions.profileSheetPadding),
        verticalArrangement = Arrangement.spacedBy(Dimensions.profileOptionCardSpacing),
    ) {
      Column {
        Text(
            text = stringResource(R.string.profile_change_photo_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(Dimensions.profileTitleSubtitleSpacing))
        Text(
            text = stringResource(R.string.profile_change_photo_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(Dimensions.profileSheetSubtitleOptionsSpacing))
      }
      ProfileOptionCard(
          title = stringResource(R.string.profile_change_photo_saved_artwork),
          subtitle = stringResource(R.string.profile_change_photo_saved_artwork_subtitle),
          onClick = onArtworkSourceClick,
          modifier = Modifier.testTag(UserProfileTestTags.CHANGE_PHOTO_SAVED_ARTWORK_OPTION),
      )
      if (providerPhotoUrl == null) {
        // Nothing the user can do in the app adds a photo to their Google account, so the card
        // explains why it cannot be used instead of offering an action that would fail.
        ProfileOptionCard(
            title = stringResource(R.string.profile_change_photo_google),
            subtitle = stringResource(R.string.profile_change_photo_google_unavailable),
            // The card explains why it cannot be used and leads nowhere, so it keeps no chevron.
            trailingIcon = null,
            modifier = Modifier.testTag(UserProfileTestTags.CHANGE_PHOTO_GOOGLE_OPTION),
        )
      } else {
        ProfileOptionCard(
            title = stringResource(R.string.profile_change_photo_google),
            subtitle = stringResource(R.string.profile_change_photo_google_subtitle),
            // Already the picture: the card stays clickable, but there is nothing to write.
            onClick = if (isProviderCurrent) ({}) else onProviderPictureClick,
            trailingIcon =
                if (isProviderCurrent) Icons.Filled.CheckCircle
                else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            trailingContentDescription =
                if (isProviderCurrent) stringResource(R.string.profile_change_photo_current)
                else null,
            trailingTestTag =
                if (isProviderCurrent) UserProfileTestTags.CHANGE_PHOTO_GOOGLE_CURRENT else null,
            modifier = Modifier.testTag(UserProfileTestTags.CHANGE_PHOTO_GOOGLE_OPTION),
        )
      }
      Spacer(modifier = Modifier.height(Dimensions.profileSheetCancelTopSpacing))
      Surface(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth().testTag(UserProfileTestTags.CHANGE_PHOTO_CANCEL),
          shape = PillShape,
          color = MaterialTheme.colorScheme.surface,
      ) {
        Text(
            text = stringResource(R.string.profile_change_photo_cancel),
            // Full width so that the centered text sits in the middle of the pill.
            modifier =
                Modifier.fillMaxWidth()
                    .padding(vertical = Dimensions.profileSheetCancelVerticalPadding),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

/**
 * Pill-shaped button with an icon and a label, signing the user out.
 *
 * @param modifier Modifier applied to the button, used to center it in the content.
 * @param onClick Callback invoked when the button is clicked.
 */
@Composable
private fun LogoutButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
  Surface(
      onClick = onClick,
      modifier = modifier.testTag(UserProfileTestTags.LOGOUT_BUTTON),
      shape = PillShape,
      color = MaterialTheme.colorScheme.surface,
  ) {
    Row(
        modifier =
            Modifier.padding(
                horizontal = Dimensions.logoutButtonHorizontalPadding,
                vertical = Dimensions.logoutButtonVerticalPadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(Dimensions.logoutButtonIconLabelSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      // The label already names the action, so describing the icon would make screen readers
      // announce it twice.
      Icon(
          imageVector = Icons.AutoMirrored.Outlined.Logout,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
      )
      Text(
          text = stringResource(R.string.profile_logout),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

/**
 * Dialog letting the user enter a new username.
 *
 * The save button stays disabled while the entered name is rejected by [isValidUsername]. Under the
 * field, a hint states the allowed characters and turns into an error naming the broken rule, or
 * into a warning when trailing spaces alone exceed the limit, next to a counter of the characters
 * typed out of [MAX_USERNAME_LENGTH].
 *
 * @param initialUsername Text the field starts with.
 * @param onSave Callback invoked with the entered username when the user saves it.
 * @param onDismiss Callback invoked when the dialog is closed without saving.
 */
@Composable
private fun EditUsernameDialog(
    initialUsername: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
  // Kept in the dialog rather than in the ViewModel: it is only a draft, and the real username must
  // not change until the user saves. Saveable so that the text being typed survives a screen
  // rotation.
  var draft by rememberSaveable { mutableStateOf(initialUsername) }
  // Recomputed on each keystroke, so the hint, the counter and the save button react while the
  // user types.
  val issue = findUsernameIssue(draft)

  AlertDialog(
      // Also called on a tap outside the dialog or a back press, which behave like Cancel.
      onDismissRequest = onDismiss,
      modifier = Modifier.testTag(UserProfileTestTags.USERNAME_DIALOG),
      title = { Text(stringResource(R.string.profile_username_dialog_title)) },
      text = {
        OutlinedTextField(
            value = draft,
            // The field only displays draft, so each keystroke must be written back to it.
            onValueChange = { draft = it },
            modifier = Modifier.testTag(UserProfileTestTags.USERNAME_FIELD),
            label = { Text(stringResource(R.string.profile_username_label)) },
            placeholder = { Text(stringResource(R.string.profile_username_example)) },
            // Turns the outline, the label and the supporting texts to the error color.
            isError = issue != null,
            supportingText = { UsernameSupportingText(draft = draft, issue = issue) },
            // A username fits on one line, so Enter must not insert a line break.
            singleLine = true,
        )
      },
      confirmButton = {
        TextButton(
            onClick = { onSave(draft) },
            modifier = Modifier.testTag(UserProfileTestTags.USERNAME_SAVE),
            enabled = isValidUsername(draft),
        ) {
          Text(stringResource(R.string.profile_username_save))
        }
      },
      dismissButton = {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.testTag(UserProfileTestTags.USERNAME_CANCEL),
        ) {
          Text(stringResource(R.string.profile_username_cancel))
        }
      },
  )
}

/**
 * Line under the username field: the hint, the error naming the broken rule, or a warning about
 * trailing spaces on the left, and the character counter on the right.
 *
 * Shared with the username onboarding screen, so the dialog and the gate cannot describe the same
 * rule differently.
 *
 * @param draft Username typed so far.
 * @param issue Rule broken by [draft], or null when it breaks none.
 */
@Composable
internal fun UsernameSupportingText(draft: String, issue: UsernameIssue?) {
  val length = countUsernameCharacters(draft)
  // Only trailing spaces can push a valid name over the counter's limit. They are removed on save,
  // so the name stays valid, but the user is warned instead of seeing a silent "21 / 20".
  val isOverOnlyBySpaces = issue == null && length > MAX_USERNAME_LENGTH
  val message =
      when {
        isOverOnlyBySpaces -> stringResource(R.string.profile_username_warning_trailing_spaces)
        issue == null -> stringResource(R.string.profile_username_hint)
        issue == UsernameIssue.INVALID_CHARACTERS ->
            stringResource(R.string.profile_username_error_characters)
        else -> stringResource(R.string.profile_username_error_too_long, MAX_USERNAME_LENGTH)
      }
  val color = if (isOverOnlyBySpaces) warningColor() else Color.Unspecified
  Row(modifier = Modifier.fillMaxWidth()) {
    Text(
        text = message,
        modifier = Modifier.weight(1f).testTag(UserProfileTestTags.USERNAME_SUPPORTING_TEXT),
        color = color,
    )
    Text(
        text = stringResource(R.string.profile_username_counter, length, MAX_USERNAME_LENGTH),
        modifier = Modifier.testTag(UserProfileTestTags.USERNAME_COUNTER),
        color = color,
    )
  }
}

/**
 * Picks the warning color readable on the current theme.
 *
 * @return the warning color for a light or a dark background
 */
@Composable
private fun warningColor(): Color =
    // The background of the theme in use tells light from dark, even when the app overrides the
    // system setting.
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) ArtistaColors.WarningDark
    else ArtistaColors.Warning

/** Previews the user profile screen with a sample user in Android Studio. */
@Preview(showBackground = true)
@Composable
internal fun UserProfileScreenPreview() {
  val viewModel = remember {
    UserProfileViewModel(PreviewAuthRepository, UserRepositoryLocal(), UsernameCacheInMemory())
        .apply {
          setUser(User(uid = "preview", userName = "Artista Fan", preference = UserPreference()))
        }
  }
  ArtistaTheme { UserProfileScreen(onLogoutClick = {}, userProfileViewModel = viewModel) }
}

/**
 * Signed-out [AuthRepository] for the previews.
 *
 * [UserProfileViewModel] needs an [AuthRepository] to know who is signed in, but the previews
 * cannot reach Firebase. This one stands in for it and always answers that nobody is signed in, so
 * the ViewModel loads nothing and the preview shows the user given to
 * [UserProfileViewModel.setUser].
 */
private object PreviewAuthRepository : AuthRepository {
  override val authState: Flow<AuthUser?> = flowOf(null)

  override suspend fun signIn(idToken: String): Result<AuthUser> =
      Result.failure(UnsupportedOperationException("Sign-in is not available in previews"))

  override suspend fun signOut(): Result<Unit> = Result.success(Unit)
}

/** Previews the username edit dialog in Android Studio. */
@Preview(showBackground = true)
@Composable
internal fun EditUsernameDialogPreview() {
  ArtistaTheme { EditUsernameDialog(initialUsername = "Artista Fan", onSave = {}, onDismiss = {}) }
}
