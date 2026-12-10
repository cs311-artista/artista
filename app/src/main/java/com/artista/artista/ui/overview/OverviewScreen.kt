// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.artista.artista.R
import com.artista.artista.model.artist.ArtistId
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.location.UserLocationProvider
import com.artista.artista.model.user.UserRepositoryLocal
import com.artista.artista.ui.artwork.ArtworkFilterDialog
import com.artista.artista.ui.artwork.ArtworkListCard
import com.artista.artista.ui.artwork.ArtworkTile
import com.artista.artista.ui.location.UserLocationPermission
import com.artista.artista.ui.location.hasUserLocationPermissions
import com.artista.artista.ui.navigation.BottomNavigationMenu
import com.artista.artista.ui.navigation.Tab
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import com.artista.artista.ui.theme.OverviewPalette
import com.artista.artista.ui.theme.SearchBarPalette
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Provides stable semantics tags for Overview screen UI tests.
 *
 * @author patrickmcdan
 */
object OverviewTestTags {
  const val SCREEN = "overview_screen"
  const val ARTWORK_LIST = "overview_artwork_list"
  const val ARTWORK_ITEM = "overview_artwork_item"
  const val ERROR_MESSAGE = "overview_error_message"
  const val SAVED_ARTWORKS_BUTTON = "overview_saved_artworks_button"
  const val SEARCH_BAR = "overview_search_bar"
  const val FILTER_BUTTON = "overview_filter_button"
  const val FILTER_ACTIVE = "overview_filter_active"
  const val EMPTY_FILTER_RESULTS = "overview_empty_filter_results"
  const val EMPTY_NEARBY_ARTWORKS = "overview_empty_nearby_artworks"
  const val CLEAR_FILTERS_BUTTON = "overview_clear_filters_button"
  const val CLOSE_SAVED_ARTWORKS = "overview_close_saved_artworks"
  const val CLOSE_SAVED_ARTWORK_ITEM = "overview_close_saved_artwork_item"
  const val NEARBY_ARTWORKS_TITLE = "overview_nearby_artworks_title"
  const val DISPLAY_MODE_BUTTON = "overview_display_mode_button"
  const val LOADING_INDICATOR = "overview_loading_indicator"
  const val PULL_TO_REFRESH = "overview_pull_to_refresh"
  const val PULL_TO_REFRESH_HINT = "overview_pull_to_refresh_hint"
}

/**
 * Displays the artwork overview using the state supplied by its ViewModel.
 *
 * @param onTabSelected callback invoked when a bottom-navigation destination is selected
 * @param onArtworkClick callback invoked when an artwork is selected to open its details
 * @param onSavedArtworksClick callback invoked when the user chooses saved artworks after an
 *   overview loading error or when no artwork is nearby
 * @param onMapClick callback invoked when the user selects the map action for an artwork
 * @param viewModel ViewModel supplying the artwork entries
 * @param onSearchClick callback invoked when the search control is selected
 * @param hasLocationPermissions checks whether the location permissions are granted
 * @author patrickmcdan, hixeum, Timz3rr, krfpn
 */
@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onTabSelected: (Tab) -> Unit = {},
    onArtworkClick: (Artwork) -> Unit = {},
    onSavedArtworksClick: () -> Unit = {},
    onSearchClick: () -> Unit = {},
    onMapClick: (Artwork) -> Unit = {},
    hasLocationPermissions: (Context) -> Boolean = ::hasUserLocationPermissions,
) {
  val uiState by viewModel.uiState.collectAsState()
  val lifecycleOwner = LocalLifecycleOwner.current
  var filterDialogVisible by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val errorMessage = uiState.errorMessageRes?.let { stringResource(it) }
  val saveErrorMessage = uiState.saveErrorMessageRes?.let { stringResource(it) }
  val artistPreferenceErrorMessage =
      uiState.artistPreferenceErrorMessageRes?.let { stringResource(it) }
  val refreshErrorMessage = uiState.refreshErrorMessageRes?.let { stringResource(it) }
  var locationAcquisitionRequested by remember { mutableStateOf(false) }

  // Overview may stay in memory while other screens change saved artworks or artist preferences.
  // Reload both sets whenever Overview resumes so the displayed state reflects those changes.
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSavedArtworkIds()
        viewModel.refreshSavedArtistIds()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // The explanation before the request belongs to the location permission route, so Overview only
  // observes the resulting state: it reloads once access becomes available, and keeps showing its
  // load error when the user chose to continue without location.
  UserLocationPermission(
      onPermissionResult = { granted ->
        viewModel.handleLocationPermissionResult(granted)
        if (granted && (!locationAcquisitionRequested || uiState.userLocation == null)) {
          locationAcquisitionRequested = true
          viewModel.refreshUiState()
        }
      },
      hasPermissions = hasLocationPermissions,
      requestOnStart = false,
  )

  LaunchedEffect(errorMessage) {
    errorMessage?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
  }

  LaunchedEffect(saveErrorMessage) {
    saveErrorMessage?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      viewModel.clearSaveErrorMessage()
    }
  }

  LaunchedEffect(refreshErrorMessage) {
    refreshErrorMessage?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      viewModel.clearRefreshErrorMessage()
    }
  }

  LaunchedEffect(artistPreferenceErrorMessage) {
    artistPreferenceErrorMessage?.let {
      Toast.makeText(context, it, Toast.LENGTH_LONG).show()
      viewModel.clearArtistPreferenceError()
    }
  }

  Scaffold(
      modifier = Modifier.fillMaxSize().testTag(OverviewTestTags.SCREEN),
      topBar = {
        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .padding(
                          horizontal = Dimensions.overviewSearchBarHorizontalPadding,
                          vertical = Dimensions.overviewSearchBarVerticalPadding,
                      ),
              horizontalArrangement =
                  Arrangement.spacedBy(Dimensions.overviewSearchBarFilterSpacing),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            OverviewSearchBar(
                onClick = onSearchClick,
                modifier = Modifier.weight(1f),
            )
            // Same container as the artwork cards, so the controls read as distinct shapes on the
            // screen background instead of blending into it.
            FilledIconButton(
                onClick = { filterDialogVisible = true },
                modifier =
                    Modifier.size(Dimensions.overviewFilterButtonSize)
                        .testTag(OverviewTestTags.FILTER_BUTTON),
                shape = CircleShape,
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = CardDefaults.cardColors().containerColor,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
              BadgedBox(
                  badge = {
                    if (uiState.activeFilter.isActive()) {
                      Badge(modifier = Modifier.testTag(OverviewTestTags.FILTER_ACTIVE))
                    }
                  }
              ) {
                Icon(
                    imageVector = Icons.Outlined.FilterList,
                    contentDescription = stringResource(R.string.artwork_filter_open),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
          // The first load cannot be pulled, so the hint only shows once it is over.
          if (!uiState.isLoading) {
            PullToRefreshHint(modifier = Modifier.align(Alignment.CenterHorizontally))
          }
        }
      },
      bottomBar = {
        BottomNavigationMenu(selectedTab = Tab.Overview, onTabSelected = onTabSelected)
      },
  ) { innerPadding ->
    if (filterDialogVisible) {
      ArtworkFilterDialog(
          filter = uiState.activeFilter,
          onApply = {
            viewModel.applyFilter(it)
            filterDialogVisible = false
          },
          onClear = {
            viewModel.clearFilter()
            filterDialogVisible = false
          },
          onDismiss = { filterDialogVisible = false },
          artistOptions = uiState.artistOptions,
          museumOptions = uiState.museumOptions,
          locationOptions = uiState.locationOptions,
      )
    }
    val contentModifier = Modifier.fillMaxSize().padding(innerPadding)
    // Loading comes before the error so that a retry after granting the location permission shows
    // the spinner instead of the stale error.
    if (uiState.isLoading) {
      Box(
          modifier = contentModifier.testTag(OverviewTestTags.LOADING_INDICATOR),
          contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
    } else {
      PullToRefreshBox(
          isRefreshing = uiState.isRefreshing,
          onRefresh = viewModel::refresh,
          modifier = contentModifier.testTag(OverviewTestTags.PULL_TO_REFRESH),
      ) {
        if (errorMessage != null) {
          PullableMessage { messageModifier ->
            OverviewMessageWithAction(
                message = stringResource(R.string.overview_load_error),
                actionLabel = stringResource(R.string.overview_saved_artworks_action),
                onActionClick = onSavedArtworksClick,
                actionTestTag = OverviewTestTags.SAVED_ARTWORKS_BUTTON,
                modifier = messageModifier.testTag(OverviewTestTags.ERROR_MESSAGE),
            )
          }
        } else if (
            uiState.artworks.isEmpty() &&
                uiState.closeSavedArtworks.isEmpty() &&
                uiState.activeFilter.isActive()
        ) {
          PullableMessage { messageModifier ->
            OverviewMessageWithAction(
                message = stringResource(R.string.overview_empty_filter_results),
                actionLabel = stringResource(R.string.overview_clear_filters),
                onActionClick = viewModel::clearFilter,
                actionTestTag = OverviewTestTags.CLEAR_FILTERS_BUTTON,
                modifier = messageModifier.testTag(OverviewTestTags.EMPTY_FILTER_RESULTS),
            )
          }
        } else if (uiState.artworks.isEmpty() && uiState.closeSavedArtworks.isEmpty()) {
          // A filter hiding everything was handled above, so no filter is active here.
          PullableMessage { messageModifier ->
            NoNearbyArtworksMessage(messageModifier, onSavedArtworksClick)
          }
        } else {
          OverviewArtworks(
              uiState = uiState,
              onArtworkClick = onArtworkClick,
              onSaveClick = viewModel::toggleSavedArtwork,
              onMapClick = onMapClick,
              onSavedArtworksClick = onSavedArtworksClick,
              onDisplayModeClick = viewModel::toggleDisplayMode,
              onClearFilters = viewModel::clearFilter,
              modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

/**
 * Tells the user that the overview can be pulled down to refresh it.
 *
 * @param modifier modifier applied to the hint
 * @author krfpn
 */
@Composable
private fun PullToRefreshHint(modifier: Modifier = Modifier) {
  Row(
      modifier =
          modifier
              .padding(bottom = Dimensions.overviewRefreshHintBottomPadding)
              .testTag(OverviewTestTags.PULL_TO_REFRESH_HINT),
      horizontalArrangement = Arrangement.spacedBy(Dimensions.overviewRefreshHintIconSpacing),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // Decorative: the text next to it already says the same.
    Icon(
        imageVector = Icons.Outlined.ArrowDownward,
        contentDescription = null,
        modifier = Modifier.size(Dimensions.overviewRefreshHintIconSize),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = stringResource(R.string.overview_pull_to_refresh_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/**
 * Displays a full-screen message that can still be scrolled, because a pull to refresh only starts
 * from a scrolling container.
 *
 * @param content the message, given the modifier that makes it fill the screen
 * @author krfpn
 */
@Composable
private fun PullableMessage(content: @Composable (Modifier) -> Unit) {
  LazyColumn(modifier = Modifier.fillMaxSize()) { item { content(Modifier.fillParentMaxSize()) } }
}

/**
 * Displays the scrolling content of the overview: the saved artworks close to the user in a
 * horizontal row, followed by the nearby artworks as a grid or as a list.
 *
 * Both sections live in one lazy grid so that the whole screen scrolls together, the full-width
 * header spanning every column.
 *
 * @param modifier modifier applied to the lazy grid
 * @param uiState state providing the artworks, their saved status and the display mode
 * @param onArtworkClick called when an artwork is selected to open its details
 * @param onSaveClick called when an artwork's bookmark is selected
 * @param onMapClick called when an artwork's map action is selected
 * @param onSavedArtworksClick called when the user opens the saved artworks from the message shown
 *   when no artwork is nearby
 * @param onDisplayModeClick called when the user switches between the grid and the list
 * @param onClearFilters called when the user clears the active filters
 * @author hixeum
 */
@Composable
private fun OverviewArtworks(
    modifier: Modifier = Modifier,
    uiState: OverviewUiState,
    onArtworkClick: (Artwork) -> Unit,
    onSaveClick: (Artwork) -> Unit,
    onMapClick: (Artwork) -> Unit,
    onSavedArtworksClick: () -> Unit,
    onDisplayModeClick: () -> Unit,
    onClearFilters: () -> Unit,
) {
  val isGrid = uiState.displayMode == OverviewDisplayMode.GRID
  LazyVerticalGrid(
      columns = GridCells.Fixed(if (isGrid) GRID_COLUMNS else LIST_COLUMNS),
      modifier = modifier.testTag(OverviewTestTags.ARTWORK_LIST),
      contentPadding =
          PaddingValues(
              horizontal = Dimensions.overviewListHorizontalPadding,
              vertical = Dimensions.overviewListVerticalPadding,
          ),
      horizontalArrangement = Arrangement.spacedBy(Dimensions.overviewGridItemSpacing),
      verticalArrangement = Arrangement.spacedBy(Dimensions.overviewGridItemSpacing),
  ) {
    // Always the first item, even without close saved artworks: when the user
    // returns to Overview, saved artworks can arrive after the nearby ones are
    // displayed, and a lazy grid keeps its first visible item anchored. Growing
    // this item instead of inserting new ones above it keeps a user at the top on
    // the close row, and leaves a user who scrolled down where they are.
    item(key = HEADER_KEY, span = { GridItemSpan(maxLineSpan) }) {
      OverviewArtworksHeader(
          uiState = uiState,
          onArtworkClick = onArtworkClick,
          onSaveClick = onSaveClick,
          onMapClick = onMapClick,
          onDisplayModeClick = onDisplayModeClick,
      )
    }
    if (uiState.artworks.isEmpty()) {
      item(key = EMPTY_NEARBY_KEY, span = { GridItemSpan(maxLineSpan) }) {
        val emptyMessageModifier =
            Modifier.fillMaxWidth().padding(top = Dimensions.overviewSectionSpacing)
        if (uiState.activeFilter.isActive()) {
          OverviewMessageWithAction(
              message = stringResource(R.string.overview_no_other_nearby_artworks_match_filters),
              actionLabel = stringResource(R.string.overview_clear_filters),
              onActionClick = onClearFilters,
              actionTestTag = OverviewTestTags.CLEAR_FILTERS_BUTTON,
              modifier = emptyMessageModifier,
          )
        } else {
          NoNearbyArtworksMessage(emptyMessageModifier, onSavedArtworksClick)
        }
      }
    }
    items(uiState.artworks, key = { it.uid }) { artwork ->
      val isSaved = artwork.uid in uiState.savedArtworkIds
      val itemModifier = Modifier.testTag(OverviewTestTags.ARTWORK_ITEM)
      if (isGrid) {
        ArtworkTile(
            artwork = artwork,
            isSaved = isSaved,
            isArtistSaved = artwork.artist?.uid in uiState.savedArtistIds,
            onClick = onArtworkClick,
            onSaveClick = onSaveClick,
            onMapClick = onMapClick,
            modifier = itemModifier,
        )
      } else {
        ArtworkListCard(
            artwork = artwork,
            isSaved = isSaved,
            isArtistSaved = artwork.artist?.uid in uiState.savedArtistIds,
            onClick = onArtworkClick,
            onSaveClick = onSaveClick,
            onMapClick = onMapClick,
            modifier = itemModifier,
        )
      }
    }
  }
}

/**
 * Displays the top of the overview list: the saved artworks close to the user with their title,
 * when there are any, followed by the title of the nearby artworks and the layout button when
 * artworks match the active filter.
 *
 * @param uiState state providing the close saved artworks, their saved status and the display mode
 * @param onArtworkClick called when a close saved artwork is selected to open its details
 * @param onSaveClick called when a close saved artwork's bookmark is selected
 * @param onMapClick called when a close saved artwork's map action is selected
 * @param onDisplayModeClick called when the user switches between the grid and the list
 * @author hixeum
 */
@Composable
private fun OverviewArtworksHeader(
    uiState: OverviewUiState,
    onArtworkClick: (Artwork) -> Unit,
    onSaveClick: (Artwork) -> Unit,
    onMapClick: (Artwork) -> Unit,
    onDisplayModeClick: () -> Unit,
) {
  val hasCloseSavedArtworks = uiState.closeSavedArtworks.isNotEmpty()
  // Same spacing as between grid rows, so the header looks like the rest of the list.
  Column(verticalArrangement = Arrangement.spacedBy(Dimensions.overviewGridItemSpacing)) {
    if (hasCloseSavedArtworks) {
      OverviewSectionTitle(
          text =
              pluralStringResource(
                  R.plurals.overview_close_saved_artworks_title,
                  uiState.closeSavedArtworks.size,
              )
      )
      CloseSavedArtworksRow(
          artworks = uiState.closeSavedArtworks,
          savedArtworkIds = uiState.savedArtworkIds,
          savedArtistIds = uiState.savedArtistIds,
          onArtworkClick = onArtworkClick,
          onSaveClick = onSaveClick,
          onMapClick = onMapClick,
      )
    }
    if (uiState.artworks.isNotEmpty()) {
      NearbyArtworksHeader(
          displayMode = uiState.displayMode,
          onDisplayModeClick = onDisplayModeClick,
          // Separates the two sections more than two rows of the same section.
          modifier =
              if (hasCloseSavedArtworks) Modifier.padding(top = Dimensions.overviewSectionSpacing)
              else Modifier,
      )
    }
  }
}

/**
 * Displays the saved artworks close to the user as a horizontally scrolling row of tiles.
 *
 * @param artworks saved artworks close to the user
 * @param savedArtworkIds identifiers of the artworks currently saved, to show each bookmark state
 * @param savedArtistIds identifiers of artists saved by the user
 * @param onArtworkClick called when a tile is selected to open its details
 * @param onSaveClick called when a tile's bookmark is selected
 * @param onMapClick called when a tile's map action is selected
 * @author hixeum
 */
@Composable
private fun CloseSavedArtworksRow(
    artworks: List<Artwork>,
    savedArtworkIds: Set<ArtworkId>,
    savedArtistIds: Set<ArtistId>,
    onArtworkClick: (Artwork) -> Unit,
    onSaveClick: (Artwork) -> Unit,
    onMapClick: (Artwork) -> Unit,
) {
  LazyRow(
      modifier = Modifier.fillMaxWidth().testTag(OverviewTestTags.CLOSE_SAVED_ARTWORKS),
      horizontalArrangement = Arrangement.spacedBy(Dimensions.overviewGridItemSpacing),
  ) {
    items(artworks, key = { it.uid }) { artwork ->
      ArtworkTile(
          artwork = artwork,
          isSaved = artwork.uid in savedArtworkIds,
          isArtistSaved = artwork.artist?.uid in savedArtistIds,
          onClick = onArtworkClick,
          onSaveClick = onSaveClick,
          onMapClick = onMapClick,
          modifier =
              Modifier.width(Dimensions.overviewCloseSavedTileWidth)
                  .testTag(OverviewTestTags.CLOSE_SAVED_ARTWORK_ITEM),
      )
    }
  }
}

/**
 * Displays the title of the nearby artworks section and the button switching its layout.
 *
 * The button shows the icon of the current layout, as in the V2 mockup, and its description names
 * the layout it switches to.
 *
 * @param modifier modifier applied to the header row
 * @param displayMode layout currently used by the nearby artworks
 * @param onDisplayModeClick called when the user taps the layout button
 * @author hixeum
 */
@Composable
private fun NearbyArtworksHeader(
    modifier: Modifier = Modifier,
    displayMode: OverviewDisplayMode,
    onDisplayModeClick: () -> Unit,
) {
  Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    OverviewSectionTitle(
        text = stringResource(R.string.overview_nearby_artworks_title),
        modifier = Modifier.weight(1f).testTag(OverviewTestTags.NEARBY_ARTWORKS_TITLE),
    )
    IconButton(
        onClick = onDisplayModeClick,
        modifier = Modifier.testTag(OverviewTestTags.DISPLAY_MODE_BUTTON),
    ) {
      when (displayMode) {
        OverviewDisplayMode.GRID ->
            Icon(
                imageVector = Icons.Outlined.GridView,
                contentDescription = stringResource(R.string.overview_show_as_list),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        OverviewDisplayMode.LIST ->
            Icon(
                imageVector = Icons.Outlined.ViewAgenda,
                contentDescription = stringResource(R.string.overview_show_as_grid),
                tint = MaterialTheme.colorScheme.onSurface,
            )
      }
    }
  }
}

/**
 * Displays the title of an overview section.
 *
 * @param modifier modifier applied to the text
 * @param text title to display
 * @author hixeum
 */
@Composable
private fun OverviewSectionTitle(modifier: Modifier = Modifier, text: String) {
  Text(
      text = text,
      style = MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = modifier.padding(top = Dimensions.overviewSectionTitleTopPadding),
  )
}

/**
 * Displays a non-editable search control that delegates search navigation to its caller.
 *
 * @param modifier modifier applied to the search control
 * @param onClick callback invoked when the search control is selected
 * @author patrickmcdan
 */
@Composable
private fun OverviewSearchBar(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
  Surface(
      modifier =
          modifier
              .fillMaxWidth()
              .height(Dimensions.overviewSearchBarHeight)
              .clickable(role = Role.Button, onClick = onClick)
              .semantics(mergeDescendants = true) {}
              .testTag(OverviewTestTags.SEARCH_BAR),
      // Same fill as the artwork cards, but fully rounded to pair with the round filter button.
      // No tonal elevation: it tinted the white towards the purple surface tint, which made the
      // bar blend into the background.
      shape = MaterialTheme.shapes.extraLarge,
      color = CardDefaults.cardColors().containerColor,
  ) {
    Row(
        modifier =
            Modifier.fillMaxSize()
                .padding(horizontal = Dimensions.overviewSearchBarContentHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Outlined.Search,
          contentDescription = null,
          tint = SearchBarPalette.content,
      )
      Text(
          text = stringResource(R.string.overview_search_placeholder),
          modifier = Modifier.padding(start = Dimensions.overviewSearchBarIconTextSpacing),
          color = SearchBarPalette.content,
      )
    }
  }
}

/**
 * Displays a centered message with a single grey action button below it, used by the overview
 * states that replace the artworks: the loading error and the empty filter result.
 *
 * @param modifier modifier applied to the container
 * @param message text explaining the state
 * @param actionLabel label of the action button
 * @param onActionClick called when the action button is selected
 * @param actionTestTag test tag applied to the action button
 * @author patrickmcdan, hixeum
 */
@Composable
private fun OverviewMessageWithAction(
    modifier: Modifier = Modifier,
    message: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    actionTestTag: String,
) {
  Column(
      modifier = modifier.padding(horizontal = Dimensions.overviewEmptyStateHorizontalPadding),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement =
          Arrangement.spacedBy(Dimensions.overviewErrorActionSpacing, Alignment.CenterVertically),
  ) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = TextAlign.Center,
    )
    Button(
        onClick = onActionClick,
        modifier = Modifier.testTag(actionTestTag),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = OverviewPalette.container,
                contentColor = OverviewPalette.content,
            ),
    ) {
      Text(text = actionLabel)
    }
  }
}

/**
 * Displays the message shown when no artwork is nearby, with an action opening the saved artworks.
 *
 * @param onSavedArtworksClick called when the action button is selected
 * @param modifier modifier applied to the message container
 * @author patrickmcdan
 */
@Composable
private fun NoNearbyArtworksMessage(
    modifier: Modifier = Modifier,
    onSavedArtworksClick: () -> Unit,
) {
  OverviewMessageWithAction(
      message = stringResource(R.string.overview_no_nearby_artworks),
      actionLabel = stringResource(R.string.overview_saved_artworks_action),
      onActionClick = onSavedArtworksClick,
      actionTestTag = OverviewTestTags.SAVED_ARTWORKS_BUTTON,
      modifier = modifier.testTag(OverviewTestTags.EMPTY_NEARBY_ARTWORKS),
  )
}

private const val GRID_COLUMNS = 2
private const val LIST_COLUMNS = 1
private const val HEADER_KEY = "overview_header"
private const val EMPTY_NEARBY_KEY = "overview_empty_nearby"

/** Previews the overview screen with a sample set of artworks in Android Studio. */
@Preview(showBackground = true)
@Composable
internal fun OverviewScreenPreview() {
  val locationClient = LocationServices.getFusedLocationProviderClient(LocalContext.current)
  val previewAuthRepository =
      object : AuthRepository {
        override val authState: Flow<AuthUser?> = flowOf(null)

        override suspend fun signIn(idToken: String): Result<AuthUser> =
            Result.failure(UnsupportedOperationException("Sign-in is not available in previews"))

        override suspend fun signOut(): Result<Unit> = Result.success(Unit)
      }

  val viewModel = remember {
    val repository = ArtworkRepositoryLocal()
    mockArtworks.forEach { repository.putArtworkInRepositoryUnsavedSection(it) }
    OverviewViewModel(
        repository,
        repository,
        UserLocationProvider(locationClient),
        previewAuthRepository,
        SavedArtistsRepository(UserRepositoryLocal()),
    )
  }
  ArtistaTheme { OverviewScreen(viewModel = viewModel) }
}
