// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.friends

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.artista.artista.R
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.ui.navigation.BackButton
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaColors
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import com.artista.artista.ui.theme.SearchBarPalette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Scale a found user's card shrinks to for a moment once they are added. */
internal const val ADDED_PULSE_SCALE = 0.94f

/** Time the card takes to shrink once the user is added, before springing back. */
internal const val ADDED_PULSE_SHRINK_MS = 120

/** Shape of the removal dialog's buttons: fully rounded at both ends. */
private val DialogButtonShape = RoundedCornerShape(percent = 50)

/** Opacity of a disabled button's outline and label, as Material fades disabled content. */
internal const val DISABLED_CONTENT_ALPHA = 0.38f

/** Largest angle a friend card tilts to while it wiggles in edit mode, in degrees. */
internal const val WIGGLE_DEGREES = 1.5f

/** Time a wiggling card takes to swing from one side to the other. */
internal const val WIGGLE_PERIOD_MS = 250

/** Added to the swing of every second and third card, so that cards do not wiggle in step. */
internal const val WIGGLE_PERIOD_STEP_MS = 30

/** Time the wiggle takes to grow when edit mode starts, and to settle down when it ends. */
internal const val WIGGLE_SETTLE_MS = 250

/**
 * Longest wait for the keyboard to close before the back arrow leaves anyway, so that the arrow
 * never feels stuck, e.g. with a floating keyboard that reports no height.
 */
internal const val KEYBOARD_HIDE_TIMEOUT_MS = 500L

/**
 * Displays the friend list of the user, below a search bar that is always visible.
 *
 * In the search bar, the user submits a friend code shared with them. The result of that code takes
 * the place of the friends until the field is emptied.
 *
 * @param modifier Modifier applied to the screen container.
 * @param onBackClick Callback invoked when the user taps the back arrow.
 * @param friendListViewModel ViewModel looking up friend codes and adding friends; its failures are
 *   shown in a toast.
 * @param onTabSelected Callback invoked with the destination selected in the bottom navigation.
 * @param onFriendClick Callback invoked with the friend whose card the user tapped, outside edit
 *   mode.
 * @author hixeum
 */
@Composable
fun FriendListScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
    friendListViewModel: FriendListViewModel,
    onTabSelected: (Tab) -> Unit = {},
    onFriendClick: (User) -> Unit = {},
) {
  val uiState by friendListViewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  // The ViewModel only exposes a string resource id, so it stays free of Android resources.
  val errorMessage = uiState.errorMessageResId?.let { stringResource(it) }

  // Shown once per error, as on the profile screen: cleared once shown, so a recomposition or a
  // return to the screen does not show it again.
  LaunchedEffect(errorMessage) {
    errorMessage?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      friendListViewModel.clearErrorMessage()
    }
  }

  FriendListScreenContent(
      uiState = uiState,
      onBackClick = onBackClick,
      onSubmitCode = friendListViewModel::submitCode,
      onClearCode = friendListViewModel::clearCode,
      onAddClick = friendListViewModel::addFoundUser,
      onRetryFriends = friendListViewModel::loadFriends,
      onStartEditing = friendListViewModel::startEditing,
      onStopEditing = friendListViewModel::stopEditing,
      onRequestRemoval = friendListViewModel::requestRemoval,
      onCancelRemoval = friendListViewModel::cancelRemoval,
      onConfirmRemoval = friendListViewModel::confirmRemoval,
      modifier = modifier,
      onTabSelected = onTabSelected,
      onFriendClick = onFriendClick,
  )
}

/**
 * Friend list screen drawn from its state, without a ViewModel, so that previews and UI tests can
 * show any state.
 *
 * @param modifier Modifier applied to the screen container.
 * @param uiState state to display
 * @param onBackClick Callback invoked when the user taps the back arrow.
 * @param onSubmitCode Callback invoked with the code submitted with the keyboard's search key.
 * @param onClearCode Callback invoked once the field is emptied, so the last result is forgotten.
 * @param onAddClick Callback invoked when the user taps the add button of the user found.
 * @param onRetryFriends Callback invoked when the user asks to load the friends again.
 * @param onStartEditing Callback invoked when the user taps the edit button.
 * @param onStopEditing Callback invoked when edit mode ends: the done button, the system back, or a
 *   code being submitted.
 * @param onRequestRemoval Callback invoked with the friend whose remove button the user tapped.
 * @param onCancelRemoval Callback invoked when the user keeps the friend in the confirmation.
 * @param onConfirmRemoval Callback invoked when the user confirms the removal.
 * @param onTabSelected Callback invoked with the destination selected in the bottom navigation.
 * @param onFriendClick Callback invoked with the friend whose card the user tapped, outside edit
 *   mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FriendListScreenContent(
    modifier: Modifier = Modifier,
    uiState: FriendListUiState,
    onBackClick: () -> Unit,
    onSubmitCode: (String) -> Unit = {},
    onClearCode: () -> Unit = {},
    onAddClick: () -> Unit = {},
    onRetryFriends: () -> Unit = {},
    onStartEditing: () -> Unit = {},
    onStopEditing: () -> Unit = {},
    onRequestRemoval: (User) -> Unit = {},
    onCancelRemoval: () -> Unit = {},
    onConfirmRemoval: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
    onFriendClick: (User) -> Unit = {},
) {
  // The result replaces the friends only once a code is submitted, not on focus or typing: hiding
  // them earlier would leave an empty page until the search key is pressed.
  val isSearching = uiState.codeResult != FriendCodeResult.None
  val hasFriends = (uiState.friendsList as? FriendsList.Loaded)?.friends?.isNotEmpty() == true

  // The code result takes the place of the friends, so editing them ends.
  LaunchedEffect(isSearching) { if (isSearching) onStopEditing() }

  // Back ends edit mode before leaving the screen, as users expect from a mode. Only enabled while
  // editing: otherwise back must keep leaving the screen.
  BackHandler(enabled = uiState.isEditing) { onStopEditing() }

  uiState.pendingRemoval?.let { friend ->
    RemoveFriendDialog(
        friend = friend,
        isRemoving = uiState.isRemoving,
        onConfirm = onConfirmRemoval,
        onCancel = onCancelRemoval,
    )
  }

  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val density = LocalDensity.current
  val imeInsets = WindowInsets.ime
  val scope = rememberCoroutineScope()
  var isLeaving by remember { mutableStateOf(false) }

  // Leaving right away with the search focused would close the keyboard only once the profile
  // screen is shown, so the keyboard is hidden first and the screen left once it is down.
  fun leave() {
    // A second tap while waiting must not go back twice.
    if (isLeaving) return
    isLeaving = true
    focusManager.clearFocus()
    keyboardController?.hide()
    scope.launch {
      withTimeoutOrNull(KEYBOARD_HIDE_TIMEOUT_MS) {
        snapshotFlow { imeInsets.getBottom(density) }.first { it == 0 }
      }
      onBackClick()
    }
  }

  Scaffold(
      modifier = modifier.fillMaxSize().testTag(FriendListTestTags.SCREEN),
      containerColor = MaterialTheme.colorScheme.background,
      topBar = {
        CenterAlignedTopAppBar(
            title = {
              Text(
                  text = stringResource(R.string.friends_title),
                  style = MaterialTheme.typography.headlineSmall,
                  fontWeight = FontWeight.SemiBold,
                  modifier = Modifier.testTag(FriendListTestTags.TITLE),
              )
            },
            navigationIcon = {
              BackButton(
                  onClick = ::leave,
                  modifier = Modifier.testTag(FriendListTestTags.BACK_BUTTON),
              )
            },
            actions = {
              EditFriendsButton(
                  visible = uiState.isEditing || (hasFriends && !isSearching),
                  isEditing = uiState.isEditing,
                  onStartEditing = onStartEditing,
                  onStopEditing = onStopEditing,
              )
            },
            // Blends the bar with the screen background, as on the other profile sub-screens.
            colors =
                TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
        )
      },
      // Friends are reached from the profile, so the Profile tab stays selected.
      bottomBar = {
        BottomNavigationMenu(selectedTab = Tab.Profile, onTabSelected = onTabSelected)
      },
  ) { innerPadding ->
    FriendListContent(
        uiState = uiState,
        onSubmitCode = onSubmitCode,
        onClearCode = onClearCode,
        onAddClick = onAddClick,
        onRetryFriends = onRetryFriends,
        isSearching = isSearching,
        onRequestRemoval = onRequestRemoval,
        onFriendClick = onFriendClick,
        modifier = Modifier.padding(innerPadding),
    )
  }
}

/**
 * Content of the friend list: the search bar, above the friends or the result of the code
 * submitted.
 *
 * @param modifier Modifier applied to the content, used to apply the padding of the Scaffold.
 * @param uiState state holding the friends and the result of the code submitted
 * @param onSubmitCode Callback invoked with the code submitted with the keyboard's search key.
 * @param onClearCode Callback invoked once the field is emptied.
 * @param onAddClick Callback invoked when the user taps the add button of the user found.
 * @param onRetryFriends Callback invoked when the user asks to load the friends again.
 * @param isSearching whether the result of a code is shown instead of the friends
 * @param onRequestRemoval Callback invoked with the friend whose remove button the user tapped.
 * @param onFriendClick Callback invoked with the friend whose card the user tapped.
 */
@Composable
private fun FriendListContent(
    modifier: Modifier = Modifier,
    uiState: FriendListUiState,
    onSubmitCode: (String) -> Unit,
    onClearCode: () -> Unit,
    onAddClick: () -> Unit,
    onRetryFriends: () -> Unit,
    isSearching: Boolean,
    onRequestRemoval: (User) -> Unit,
    onFriendClick: (User) -> Unit,
) {
  val focusManager = LocalFocusManager.current
  val queryState = rememberTextFieldState()

  // Back brings the friends back before leaving the screen. Only enabled while a result is shown:
  // otherwise back must keep leaving the screen. The result is forgotten here too, not only through
  // the emptied field: a field already empty, e.g. under a lookup answering late, would not clear
  // it, and back would be stuck on it. Forgetting it twice is harmless.
  BackHandler(enabled = isSearching) {
    queryState.clearText()
    onClearCode()
  }

  // An emptied field, by the cross or by deleting the code, leaves a result for a code no longer
  // shown, so it is forgotten.
  LaunchedEffect(queryState) {
    snapshotFlow { queryState.text.isEmpty() }.collect { isEmpty -> if (isEmpty) onClearCode() }
  }

  Column(modifier = modifier.fillMaxSize().testTag(FriendListTestTags.CONTENT)) {
    FriendSearchField(
        state = queryState,
        onSearch = { code ->
          // Hides the keyboard, so the result below the bar is not covered by it.
          focusManager.clearFocus()
          onSubmitCode(code)
        },
        modifier =
            Modifier.padding(
                horizontal = Dimensions.friendSearchHorizontalPadding,
                vertical = Dimensions.friendSearchVerticalPadding,
            ),
    )
    // The friends and the result fade into each other, rather than one vanishing at once.
    Crossfade(
        targetState = isSearching,
        modifier = Modifier.fillMaxWidth().weight(1f),
        label = "friendListContent",
    ) { showResult ->
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (showResult) {
          FriendCodeResultContent(
              codeResult = uiState.codeResult,
              onAddClick = onAddClick,
          )
        } else {
          FriendsListContent(
              friendsList = uiState.friendsList,
              isEditing = uiState.isEditing,
              onRetry = onRetryFriends,
              onRequestRemoval = onRequestRemoval,
              onFriendClick = onFriendClick,
          )
        }
      }
    }
  }
}

/**
 * The signed-in user's friends, shown while there is no code result: a loading indicator, the list
 * of friends, a message inviting the user to connect when they have none, or an error with a retry
 * button.
 *
 * In edit mode, every card wiggles and shows a remove button.
 *
 * @param friendsList the friends to display
 * @param isEditing whether the list is in edit mode
 * @param onRetry Callback invoked when the user asks to load the friends again.
 * @param onRequestRemoval Callback invoked with the friend whose remove button the user tapped.
 * @param onFriendClick Callback invoked with the friend whose card the user tapped, outside edit
 *   mode.
 */
@Composable
private fun FriendsListContent(
    friendsList: FriendsList,
    isEditing: Boolean,
    onRetry: () -> Unit,
    onRequestRemoval: (User) -> Unit,
    onFriendClick: (User) -> Unit,
) {
  when (friendsList) {
    FriendsList.Loading ->
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(
              modifier =
                  Modifier.size(Dimensions.friendCodeLoadingSize)
                      .testTag(FriendListTestTags.FRIENDS_LOADING)
          )
        }
    FriendsList.Error ->
        Column(
            modifier = Modifier.fillMaxSize().testTag(FriendListTestTags.FRIENDS_ERROR),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
          Text(
              text = stringResource(R.string.friends_load_error),
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center,
              color = MaterialTheme.colorScheme.onBackground,
              modifier = Modifier.padding(horizontal = Dimensions.friendCardListHorizontalPadding),
          )
          Spacer(modifier = Modifier.height(Dimensions.friendListRetryButtonSpacing))
          // Styled like the retry button of the saved artworks, the other list under the profile.
          Button(
              onClick = onRetry,
              modifier = Modifier.testTag(FriendListTestTags.FRIENDS_RETRY),
              colors =
                  ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.surface,
                      contentColor = MaterialTheme.colorScheme.primary,
                  ),
          ) {
            Text(text = stringResource(R.string.try_again))
          }
        }
    is FriendsList.Loaded ->
        if (friendsList.friends.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.friends_empty_message),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag(FriendListTestTags.EMPTY_MESSAGE),
            )
          }
        } else {
          LazyColumn(
              modifier = Modifier.fillMaxSize().testTag(FriendListTestTags.FRIENDS_LIST),
              contentPadding =
                  PaddingValues(
                      horizontal = Dimensions.friendCardListHorizontalPadding,
                      vertical = Dimensions.friendListVerticalPadding,
                  ),
              verticalArrangement = Arrangement.spacedBy(Dimensions.friendListItemSpacing),
          ) {
            // Keyed by user, so a friend added at the top does not make the others recompose as
            // if they had all changed.
            itemsIndexed(friendsList.friends, key = { _, friend -> friend.uid }) { index, friend ->
              Wiggling(
                  active = isEditing,
                  index = index,
                  // A removed friend fades out while the cards below slide up into the gap, and a
                  // friend added at the top pushes the others down, instead of the list jumping.
                  // This relies on the items being keyed by user above.
                  modifier = Modifier.animateItem(),
              ) {
                FriendCard(
                    name = friend.userName,
                    photoUrl = friend.photoUrl,
                    action =
                        if (isEditing)
                            FriendCardActions.remove(name = friend.userName) {
                              onRequestRemoval(friend)
                            }
                        else null,
                    // In edit mode a tap belongs to the remove button, so the cards stay inert.
                    onClick = if (isEditing) null else ({ onFriendClick(friend) }),
                )
              }
            }
          }
        }
  }
}

/**
 * Makes its content wiggle like a home screen icon about to be moved, while [active]: it tilts a
 * little to one side and the other, quickly. The wiggle grows when it starts and settles back to
 * straight when it stops, rather than starting or stopping at once.
 *
 * @param modifier Modifier applied to the wiggling container, e.g. the list's item animation.
 * @param active whether the content wiggles
 * @param index position of the content in its list: neighbours swing in opposite directions and at
 *   slightly different paces, so that a list does not wiggle as one block
 * @param content the content to wiggle
 */
@Composable
private fun Wiggling(
    modifier: Modifier = Modifier,
    active: Boolean,
    index: Int,
    content: @Composable () -> Unit,
) {
  // How strong the wiggle is, from 0 (straight) to 1, so that it eases in and out.
  val strength by
      animateFloatAsState(
          targetValue = if (active) 1f else 0f,
          animationSpec = tween(WIGGLE_SETTLE_MS),
          label = "wiggleStrength",
      )
  // The swing only runs while there is a wiggle to show, so a list at rest animates nothing.
  val swing =
      if (strength > 0f) {
        val period = WIGGLE_PERIOD_MS + (index % 3) * WIGGLE_PERIOD_STEP_MS
        rememberInfiniteTransition(label = "wiggle")
            .animateFloat(
                initialValue = -1f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(period), RepeatMode.Reverse),
                label = "wiggleSwing",
            )
      } else null
  val direction = if (index % 2 == 0) 1f else -1f
  Box(
      modifier =
          modifier.graphicsLayer {
            // Read here rather than above, so that each frame only redraws the card instead of
            // recomposing it.
            rotationZ = WIGGLE_DEGREES * strength * (swing?.value ?: 0f) * direction
          }
  ) {
    content()
  }
}

/**
 * Button of the top bar switching edit mode: a pen to start editing the friends, and a check to
 * stop. It fades in and out with the friend list it edits, and the pen and the check fade into each
 * other.
 *
 * @param visible whether the button is offered
 * @param isEditing whether edit mode is on, which shows the check instead of the pen
 * @param onStartEditing Callback invoked when the user taps the pen.
 * @param onStopEditing Callback invoked when the user taps the check.
 */
@Composable
private fun EditFriendsButton(
    visible: Boolean,
    isEditing: Boolean,
    onStartEditing: () -> Unit,
    onStopEditing: () -> Unit,
) {
  AnimatedVisibility(
      visible = visible,
      enter = fadeIn() + scaleIn(),
      exit = fadeOut() + scaleOut(),
  ) {
    Crossfade(targetState = isEditing, label = "editFriendsButton") { editing ->
      if (editing) {
        IconButton(
            onClick = onStopEditing,
            modifier = Modifier.testTag(FriendListTestTags.EDIT_DONE_BUTTON),
        ) {
          Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = stringResource(R.string.friends_edit_done),
              // Larger than the pen, as in the mocks, so the way out of edit mode stands out.
              modifier = Modifier.size(Dimensions.friendEditDoneIconSize),
              tint =
                  if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
                      ArtistaColors.FriendEditDoneDark
                  else ArtistaColors.FriendEditDone,
          )
        }
      } else {
        IconButton(
            onClick = onStartEditing,
            modifier = Modifier.testTag(FriendListTestTags.EDIT_BUTTON),
        ) {
          Icon(
              imageVector = Icons.Outlined.Edit,
              contentDescription = stringResource(R.string.friends_edit),
              tint = MaterialTheme.colorScheme.onBackground,
          )
        }
      }
    }
  }
}

/**
 * Asks the user to confirm the removal of a friend, so that a friend is never removed by a tap on
 * the wrong card.
 *
 * Laid out as in the removal mocks: the question centered, then Cancel and Remove side by side as
 * rounded buttons of equal width, Remove filled in red. The space between the buttons equals the
 * space on their sides, which Material's AlertDialog cannot do, as it pushes its buttons to the
 * end; so it is built on BasicAlertDialog, with the look of a Material dialog.
 *
 * @param friend the friend to remove
 * @param isRemoving whether the removal is running, which disables both buttons
 * @param onConfirm Callback invoked when the user confirms.
 * @param onCancel Callback invoked when the user keeps the friend, or dismisses the dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemoveFriendDialog(
    friend: User,
    isRemoving: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
  BasicAlertDialog(
      onDismissRequest = onCancel,
      modifier = Modifier.testTag(FriendListTestTags.REMOVE_DIALOG),
  ) {
    Surface(
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
      Column(
          modifier = Modifier.padding(Dimensions.friendRemoveDialogPadding),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
            text = stringResource(R.string.friends_remove_title, displayedName(friend.userName)),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            color = AlertDialogDefaults.titleContentColor,
        )
        Spacer(modifier = Modifier.height(Dimensions.friendRemoveDialogPadding))
        Row(
            // The same space as on the sides, so both buttons sit evenly in the dialog.
            horizontalArrangement = Arrangement.spacedBy(Dimensions.friendRemoveDialogPadding),
        ) {
          // Faded like Material's disabled buttons, which an outline set by hand would not do by
          // itself.
          val cancelColor =
              if (isRemoving)
                  MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA)
              else MaterialTheme.colorScheme.onSurface
          OutlinedButton(
              onClick = onCancel,
              enabled = !isRemoving,
              modifier = Modifier.weight(1f).testTag(FriendListTestTags.REMOVE_CANCEL),
              shape = DialogButtonShape,
              border = BorderStroke(Dimensions.standardStrokeWidth, cancelColor),
              colors =
                  ButtonDefaults.outlinedButtonColors(
                      contentColor = cancelColor,
                      disabledContentColor = cancelColor,
                  ),
          ) {
            Text(text = stringResource(R.string.friends_remove_cancel), maxLines = 1)
          }
          // Filled in red, as it is the action that cannot be undone, so it stands out from Cancel.
          Button(
              onClick = onConfirm,
              enabled = !isRemoving,
              modifier = Modifier.weight(1f).testTag(FriendListTestTags.REMOVE_CONFIRM),
              shape = DialogButtonShape,
              colors =
                  ButtonDefaults.buttonColors(
                      containerColor = MaterialTheme.colorScheme.error,
                      contentColor = MaterialTheme.colorScheme.onError,
                  ),
          ) {
            Text(text = stringResource(R.string.friends_remove_confirm), maxLines = 1)
          }
        }
      }
    }
  }
}

/**
 * Result of the code submitted in the search bar: a loading indicator, the user found, or a message
 * saying nobody has the code. Nothing is shown before a code is submitted.
 *
 * @param codeResult result to display
 * @param onAddClick Callback invoked when the user taps the add button of the user found.
 */
@Composable
private fun FriendCodeResultContent(codeResult: FriendCodeResult, onAddClick: () -> Unit) {
  when (codeResult) {
    FriendCodeResult.None -> Unit
    FriendCodeResult.Loading ->
        CircularProgressIndicator(
            modifier =
                Modifier.padding(top = Dimensions.friendCodeResultTopPadding)
                    .size(Dimensions.friendCodeLoadingSize)
                    .testTag(FriendListTestTags.CODE_LOADING)
        )
    FriendCodeResult.NotFound ->
        Text(
            text = stringResource(R.string.friends_code_not_found),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
            modifier =
                Modifier.padding(
                        top = Dimensions.friendCodeResultTopPadding,
                        start = Dimensions.friendCardListHorizontalPadding,
                        end = Dimensions.friendCardListHorizontalPadding,
                    )
                    .testTag(FriendListTestTags.CODE_NOT_FOUND),
        )
    is FriendCodeResult.Found -> {
      val scale = rememberAddedPulse(user = codeResult.user, canAdd = codeResult.canAdd)
      FriendCard(
          name = codeResult.user.userName,
          photoUrl = codeResult.user.photoUrl,
          modifier =
              Modifier.padding(
                      top = Dimensions.friendCodeResultTopPadding,
                      start = Dimensions.friendCardListHorizontalPadding,
                      end = Dimensions.friendCardListHorizontalPadding,
                  )
                  // After the padding, so that only the card itself shrinks and grows back.
                  .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                  }
                  .testTag(FriendListTestTags.CODE_RESULT_CARD),
          action =
              // No button for the user's own code or someone already a friend.
              if (codeResult.canAdd)
                  FriendCardActions.add(name = codeResult.user.userName, onClick = onAddClick)
              else null,
      )
    }
  }
}

/**
 * Scale of a found user's card, which pulses once when the user is added: it shrinks a little and
 * springs back, so the user sees their tap take effect. It only pulses when the add button goes
 * away for that user, not for a card shown without it from the start, such as the user's own code.
 *
 * @param user the user shown on the card; another user starts over, without a pulse
 * @param canAdd whether the card still offers the add button
 * @return the scale to apply to the card, 1 at rest
 */
@Composable
private fun rememberAddedPulse(user: User, canAdd: Boolean): State<Float> {
  val scale = remember(user.uid) { Animatable(1f) }
  // Remembers whether the button was shown, to tell an add apart from a card that never had it.
  var wasAddable by remember(user.uid) { mutableStateOf(canAdd) }
  LaunchedEffect(user.uid, canAdd) {
    val justAdded = wasAddable && !canAdd
    wasAddable = canAdd
    if (justAdded) {
      scale.animateTo(ADDED_PULSE_SCALE, tween(ADDED_PULSE_SHRINK_MS))
      scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
  }
  return scale.asState()
}

/**
 * Field in which the user pastes the code a friend shared with them, styled like the search bars of
 * the Overview and Search screens.
 *
 * @param modifier Modifier applied to the field.
 * @param state Text typed or pasted in the field.
 * @param onSearch Callback invoked with the code when the user taps the keyboard's search key.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FriendSearchField(
    modifier: Modifier = Modifier,
    state: TextFieldState,
    onSearch: (String) -> Unit,
) {
  val containerColor = CardDefaults.cardColors().containerColor
  SearchBarDefaults.InputField(
      state = state,
      onSearch = onSearch,
      expanded = false,
      onExpandedChange = {},
      modifier = modifier.fillMaxWidth().testTag(FriendListTestTags.SEARCH_FIELD),
      placeholder = { Text(stringResource(R.string.friends_search_placeholder)) },
      // Not announced: the placeholder already says what the field is for.
      leadingIcon = { Icon(imageVector = Icons.Outlined.PersonAdd, contentDescription = null) },
      trailingIcon = {
        // Only offered when there is something to clear, e.g. a wrong code to replace.
        if (state.text.isNotEmpty()) {
          IconButton(
              onClick = { state.clearText() },
              modifier = Modifier.testTag(FriendListTestTags.SEARCH_CLEAR_BUTTON),
          ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = stringResource(R.string.friends_search_clear),
            )
          }
        }
      },
      shape = MaterialTheme.shapes.extraLarge,
      colors =
          SearchBarDefaults.inputFieldColors(
              focusedContainerColor = containerColor,
              unfocusedContainerColor = containerColor,
              cursorColor = SearchBarPalette.cursor,
              focusedLeadingIconColor = SearchBarPalette.content,
              unfocusedLeadingIconColor = SearchBarPalette.content,
              focusedTrailingIconColor = SearchBarPalette.content,
              unfocusedTrailingIconColor = SearchBarPalette.content,
          ),
  )
}

/**
 * Provides stable semantics test tags for the friend list screen.
 *
 * @author hixeum
 */
object FriendListTestTags {
  const val SCREEN = "friend_list_screen"
  const val TITLE = "friend_list_title"
  const val BACK_BUTTON = "friend_list_back_button"
  const val CONTENT = "friend_list_content"
  const val SEARCH_FIELD = "friend_list_search_field"
  const val SEARCH_CLEAR_BUTTON = "friend_list_search_clear_button"
  const val EMPTY_MESSAGE = "friend_list_empty_message"
  const val CODE_LOADING = "friend_list_code_loading"
  const val CODE_NOT_FOUND = "friend_list_code_not_found"
  const val CODE_RESULT_CARD = "friend_list_code_result_card"
  const val FRIENDS_LOADING = "friend_list_friends_loading"
  const val FRIENDS_LIST = "friend_list_friends_list"
  const val FRIENDS_ERROR = "friend_list_friends_error"
  const val FRIENDS_RETRY = "friend_list_friends_retry"
  const val EDIT_BUTTON = "friend_list_edit_button"
  const val EDIT_DONE_BUTTON = "friend_list_edit_done_button"
  const val REMOVE_DIALOG = "friend_list_remove_dialog"
  const val REMOVE_CONFIRM = "friend_list_remove_confirm"
  const val REMOVE_CANCEL = "friend_list_remove_cancel"
}

/** Previews the friend list screen with a few friends in Android Studio. */
@Preview(showBackground = true)
@Composable
internal fun FriendListScreenPreview() {
  val friends =
      listOf("Ivan Shishkin", "Claude Monet", "Berthe Morisot").mapIndexed { index, name ->
        User(uid = "preview-$index", userName = name, preference = UserPreference())
      }
  ArtistaTheme {
    FriendListScreenContent(
        uiState = FriendListUiState(friendsList = FriendsList.Loaded(friends)),
        onBackClick = {},
    )
  }
}
