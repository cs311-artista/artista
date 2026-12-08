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
import androidx.compose.animation.core.animate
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
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Velocity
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Delay before the landing hint starts, so the user first sees the screen at rest. */
internal const val SEARCH_HINT_START_DELAY_MS = 600L

/** Time the landing hint stays pulled down before going back up. */
internal const val SEARCH_HINT_HOLD_MS = 500L

/** Duration of every reveal animation: the hint, and settling after a drag. */
internal const val SEARCH_REVEAL_ANIMATION_MS = 300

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
 * Displays the friend list of the user. For now it shows a message inviting the user to connect
 * with their friends, and a search bar hidden above it that the user opens by pulling the content
 * down. On the first visit, the content is pulled down a little and back up by itself, to hint
 * where the search bar is.
 *
 * In the search bar, the user submits a friend code shared with them. While the bar is open, the
 * content below only shows the result of that code; the friend list is shown while it is hidden.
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
 * @param onStopEditing Callback invoked when edit mode ends: the done button, the system back, or
 *   the bar opening.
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
  // Whether the search bar is open, kept here rather than next to the bar, because the top bar
  // needs it too: its edit button is only offered while the friend list is shown. Saveable so that
  // a rotation does not close the search.
  var isSearchOpen by rememberSaveable { mutableStateOf(false) }
  val hasFriends = (uiState.friendsList as? FriendsList.Loaded)?.friends?.isNotEmpty() == true

  // The friend list is hidden behind the code result while the bar is open, so editing it ends.
  LaunchedEffect(isSearchOpen) { if (isSearchOpen) onStopEditing() }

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
                  visible = uiState.isEditing || (hasFriends && !isSearchOpen),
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
        isSearchOpen = isSearchOpen,
        onSearchOpenChange = { isSearchOpen = it },
        onRequestRemoval = onRequestRemoval,
        onFriendClick = onFriendClick,
        modifier = Modifier.padding(innerPadding),
    )
  }
}

/**
 * Content of the friend list: the pull-down search bar above the message, or above the result of
 * the code submitted while the bar is open.
 *
 * The search bar is revealed by the distance the content is pulled down. Released past half of the
 * bar, it opens and takes the focus; otherwise it slides back up. Pulling up, or pressing back,
 * closes it again.
 *
 * @param modifier Modifier applied to the content, used to apply the padding of the Scaffold.
 * @param uiState state holding the result of the code submitted
 * @param onSubmitCode Callback invoked with the code submitted with the keyboard's search key.
 * @param onClearCode Callback invoked once the field is emptied.
 * @param onAddClick Callback invoked when the user taps the add button of the user found.
 * @param onRetryFriends Callback invoked when the user asks to load the friends again.
 * @param isSearchOpen whether the search bar is open, once settled
 * @param onSearchOpenChange Callback invoked when the search bar settles open or closed.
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
    isSearchOpen: Boolean,
    onSearchOpenChange: (Boolean) -> Unit,
    onRequestRemoval: (User) -> Unit,
    onFriendClick: (User) -> Unit,
) {
  val density = LocalDensity.current
  val revealHeightPx = with(density) { Dimensions.friendSearchRevealHeight.toPx() }
  val hintOffsetPx = with(density) { Dimensions.friendSearchHintOffset.toPx() }
  val focusManager = LocalFocusManager.current
  val scope = rememberCoroutineScope()

  // How the pull-down works: everything is driven by revealPx, the height in pixels of the strip
  // shown above the message. 0 means the bar is hidden, revealHeightPx means it is fully visible.
  // The finger (draggable below) and the animations (animateRevealTo) both only write revealPx, and
  // the layout only reads it, so the bar always follows whichever of them moved last.
  //
  // isSearchOpen is the settled state the bar rests in once nobody is moving it: it decides where
  // a released drag snaps to, whether back closes the search, and which accessibility action is
  // offered. While a drag or an animation runs, revealPx is between the two and isSearchOpen keeps
  // the last settled value.
  //
  // isSearchOpen is kept by the screen, see FriendListScreenContent. hasShownHint is saveable so
  // that a rotation does not replay the hint.
  var hasShownHint by rememberSaveable { mutableStateOf(false) }
  // Not saveable: it is rebuilt from isSearchOpen, so a rotation mid-drag lands on a settled state.
  var revealPx by remember { mutableFloatStateOf(if (isSearchOpen) revealHeightPx else 0f) }
  val queryState = rememberTextFieldState()
  val focusRequester = remember { FocusRequester() }
  // A new animation or a drag cancels the running one, so the hint never fights the user's finger.
  val animationMutex = remember { MutatorMutex() }

  // Animates revealPx towards target, without taking the mutex: only for callers already holding
  // it, since the mutex is not reentrant.
  suspend fun animateRevealUnlocked(target: Float) =
      animate(revealPx, target, animationSpec = tween(SEARCH_REVEAL_ANIMATION_MS)) { value, _ ->
        revealPx = value
      }

  // Animates revealPx towards target. Run inside the mutex, so starting it cancels the hint or a
  // previous settle, and a drag starting (see onDragStarted) cancels it in turn.
  suspend fun animateRevealTo(target: Float) = animationMutex.mutate {
    animateRevealUnlocked(target)
  }

  // Moves the bar by a pull of delta pixels, within its range, and returns the part of the pull
  // used, so a list handing over a pull knows how much is left for itself.
  fun moveReveal(delta: Float): Float {
    val before = revealPx
    revealPx = (revealPx + delta).coerceIn(0f, revealHeightPx)
    return revealPx - before
  }

  // Single entry point to open or close the search, shared by the end of a drag, the back press
  // and the accessibility actions, so they all behave the same way.
  fun setSearchOpen(open: Boolean) {
    onSearchOpenChange(open)
    // Cleared before the field leaves the composition, so the keyboard does not stay up.
    if (!open) focusManager.clearFocus()
    scope.launch {
      animateRevealTo(if (open) revealHeightPx else 0f)
      // Focused only once fully shown: focusing earlier would pop the keyboard up while the bar
      // is still sliding in. If a drag interrupts the animation, this line is never reached.
      if (open) focusRequester.requestFocus()
    }
  }

  // Landing hint: pulls the content down a little, holds it, and lets it go back up, like a user
  // starting a pull and giving up, so the user discovers the gesture without any extra text.
  LaunchedEffect(Unit) {
    if (hasShownHint || isSearchOpen) return@LaunchedEffect
    // Marked first: if the screen is rotated during the hint, it is not worth replaying.
    hasShownHint = true
    // The mutex is held for the whole hint, waits included, so a drag or an open or close at any
    // moment cancels what is left of it. Taken only around each animation, a hint still waiting
    // would wake up afterwards and pull a search the user just opened back out of sight.
    animationMutex.mutate {
      delay(SEARCH_HINT_START_DELAY_MS)
      animateRevealUnlocked(hintOffsetPx)
      delay(SEARCH_HINT_HOLD_MS)
      animateRevealUnlocked(0f)
    }
  }

  // Only enabled while the search is open: otherwise back must keep leaving the screen.
  BackHandler(enabled = isSearchOpen) { setSearchOpen(false) }

  // An emptied field, by the cross or by deleting the code, leaves a result for a code no longer
  // shown, so it is forgotten.
  LaunchedEffect(queryState) {
    snapshotFlow { queryState.text.isEmpty() }.collect { isEmpty -> if (isEmpty) onClearCode() }
  }

  val openLabel = stringResource(R.string.friends_search_placeholder)
  val closeLabel = stringResource(R.string.friends_search_close)
  // Offered on every item shown while the bar is hidden, since screen reader users cannot pull.
  val openAction =
      CustomAccessibilityAction(openLabel) {
        setSearchOpen(true)
        true
      }

  // The friend list scrolls by itself, so it takes the drags that would otherwise reach draggable
  // below. Through this connection, it hands back the pull it cannot use: once the list is at its
  // top, pulling further down reveals the bar, exactly as draggable does elsewhere.
  val listPullConnection = remember {
    object : NestedScrollConnection {
      // Before the list scrolls: pulling back up a partly revealed bar hides the bar first, so the
      // list only scrolls once the bar is gone.
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y >= 0f || revealPx <= 0f) {
          return Offset.Zero
        }
        return Offset(0f, moveReveal(available.y))
      }

      // After the list scrolls: a downward pull left over means the list is at its top, so it
      // reveals the bar instead.
      override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource,
      ): Offset {
        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
        // Cancels the hint or a settle still running, as a drag starting on draggable does.
        scope.launch { animationMutex.mutate {} }
        return Offset(0f, moveReveal(available.y))
      }

      // On release, a partly revealed bar snaps open or closed, as on draggable, and the list does
      // not fling meanwhile.
      override suspend fun onPreFling(available: Velocity): Velocity {
        if (revealPx <= 0f) return Velocity.Zero
        setSearchOpen(revealPx >= revealHeightPx / 2)
        return available
      }
    }
  }

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .testTag(FriendListTestTags.CONTENT)
              .nestedScroll(listPullConnection)
              // Placed on the whole content, not only on the bar, because the bar is hidden at
              // first: the user starts the pull anywhere below the top bar.
              .draggable(
                  orientation = Orientation.Vertical,
                  state =
                      rememberDraggableState { delta ->
                        // delta is positive when the finger moves down. Clamped so the bar
                        // neither goes above hidden nor stretches the strip past its full height.
                        moveReveal(delta)
                      },
                  // An empty mutation only cancels the hint or settle animation still running.
                  onDragStarted = { animationMutex.mutate {} },
                  // On release the bar snaps to whichever end is closer: past half it opens,
                  // otherwise it closes. This works the same whether the drag started from the
                  // hidden or the open state, so pulling up an open bar closes it.
                  onDragStopped = { setSearchOpen(revealPx >= revealHeightPx / 2) },
              )
  ) {
    // Not composed at all while hidden, so the empty field cannot be focused or announced.
    if (revealPx > 0f) {
      // The strip grows with revealPx and pushes the message down, which is what makes the content
      // look pulled. Clipped so that the bar seems to slide in from behind the top bar as it is
      // revealed.
      Box(
          modifier =
              Modifier.fillMaxWidth().height(with(density) { revealPx.toDp() }).clipToBounds(),
          contentAlignment = Alignment.BottomCenter,
      ) {
        FriendSearchField(
            state = queryState,
            onSearch = { code ->
              // Hides the keyboard, so the result below the bar is not covered by it.
              focusManager.clearFocus()
              onSubmitCode(code)
            },
            modifier =
                Modifier
                    // Keeps the bar at full size while only part of it is revealed. Without it,
                    // the strip would squash the bar instead of hiding its top part; aligned to the
                    // bottom so the part showing first is the lower edge, as if pulled from above.
                    .wrapContentHeight(align = Alignment.Bottom, unbounded = true)
                    .padding(
                        horizontal = Dimensions.friendSearchHorizontalPadding,
                        vertical = Dimensions.friendSearchVerticalPadding,
                    )
                    .focusRequester(focusRequester)
                    // Screen reader users cannot pull the bar back up, so it offers to close.
                    .semantics {
                      customActions =
                          listOf(
                              CustomAccessibilityAction(closeLabel) {
                                setSearchOpen(false)
                                true
                              }
                          )
                    },
        )
      }
    }
    // The result replaces the friend list while the bar is open, and only then: closing the bar
    // brings the list back. The two fade into each other while the bar slides, rather than the list
    // vanishing at once.
    Crossfade(
        targetState = isSearchOpen,
        modifier = Modifier.fillMaxWidth().weight(1f),
        animationSpec = tween(SEARCH_REVEAL_ANIMATION_MS),
        label = "friendListContent",
    ) { searchOpen ->
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (searchOpen) {
          FriendCodeResultContent(
              codeResult = uiState.codeResult,
              onAddClick = onAddClick,
          )
        } else {
          FriendsListContent(
              friendsList = uiState.friendsList,
              isEditing = uiState.isEditing,
              openSearchAction = openAction,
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
 * The signed-in user's friends, shown while the search bar is hidden: a loading indicator, the list
 * of friends, a message inviting the user to connect when they have none, or an error with a retry
 * button.
 *
 * Every item carries [openSearchAction], so that screen reader users, who cannot pull the content
 * down, can open the search bar from whichever item they are on.
 *
 * In edit mode, every card wiggles and shows a remove button.
 *
 * @param friendsList the friends to display
 * @param isEditing whether the list is in edit mode
 * @param openSearchAction accessibility action opening the search bar
 * @param onRetry Callback invoked when the user asks to load the friends again.
 * @param onRequestRemoval Callback invoked with the friend whose remove button the user tapped.
 * @param onFriendClick Callback invoked with the friend whose card the user tapped, outside edit
 *   mode.
 */
@Composable
private fun FriendsListContent(
    friendsList: FriendsList,
    isEditing: Boolean,
    openSearchAction: CustomAccessibilityAction,
    onRetry: () -> Unit,
    onRequestRemoval: (User) -> Unit,
    onFriendClick: (User) -> Unit,
) {
  when (friendsList) {
    FriendsList.Loading ->
        Box(
            modifier =
                Modifier.fillMaxSize().semantics(mergeDescendants = true) {
                  customActions = listOf(openSearchAction)
                },
            contentAlignment = Alignment.Center,
        ) {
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
              modifier =
                  Modifier.padding(horizontal = Dimensions.friendCardListHorizontalPadding)
                      .semantics { customActions = listOf(openSearchAction) },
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
          Box(
              modifier =
                  Modifier.fillMaxSize().testTag(FriendListTestTags.EMPTY_MESSAGE).semantics(
                      mergeDescendants = true
                  ) {
                    customActions = listOf(openSearchAction)
                  },
              contentAlignment = Alignment.Center,
          ) {
            Text(
                text = stringResource(R.string.friends_empty_message),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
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
                    cardSemantics = { customActions = listOf(openSearchAction) },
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
        // Only offered when there is something to clear, e.g. a wrong code to replace. It leaves
        // the bar open: closing stays the job of the pull up and the back press.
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
