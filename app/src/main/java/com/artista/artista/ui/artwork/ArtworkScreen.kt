// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Gemini <gemini@google.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.artista.artista.R
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.authentication.AuthRepository
import com.artista.artista.model.authentication.AuthUser
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.AddressRepository
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.user.UserRepositoryLocal
import com.artista.artista.resources.C
import com.artista.artista.ui.location.NearbyAlertsPermission
import com.artista.artista.ui.map.MAP_STYLE_JSON
import com.artista.artista.ui.map.formatDistance
import com.artista.artista.ui.navigation.BackButton
import com.artista.artista.ui.shared.ArtworkMarker
import com.artista.artista.ui.shared.animateOrMoveTo
import com.artista.artista.ui.theme.ArtistaTheme
import com.artista.artista.ui.theme.Dimensions
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.text.DateFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Provides stable semantics test tags for ArtworkScreen UI tests.
 *
 * @author hixeum
 */
object ArtworkTestTags {
  const val ARTWORK_SCREEN = "artwork_screen"
  const val ARTWORK_DETAILS_COLUMN = "artwork_details_column"
  const val SAVE_BUTTON = "artwork_save_button"
  const val ARTWORK_NOTIFICATION_BELL = "artwork_notification_bell"
  const val BACK_BUTTON = "artwork_back_button"
  const val ARTWORK_TITLE = "artwork_title"
  const val ARTWORK_MAP_ACTIONS_COLUMN = "artwork_map_actions_column"
  const val ARTWORK_MAP_RECENTER_BUTTON = "artwork_map_recenter_button"
  const val ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON = "artwork_map_show_on_mapscreen_button"
  const val ARTWORK_MAP_HEADER = "artwork_map_header"
  const val ARTWORK_MAP_TILE = "artwork_map_tile"
  const val ARTWORK_MAP_MARKER = "artwork_map_marker"
  const val ARTWORK_IMAGE = "artwork_image"
  const val ARTWORK_IMAGE_FALLBACK = "artwork_image_fallback"
  const val ARTWORK_LOADING_INDICATOR = "artwork_loading_indicator"
  const val ARTWORK_ERROR_MESSAGE = "artwork_error_message"
  const val ARTWORK_RETRY_BUTTON = "artwork_retry_button"

  const val ARTWORK_ADDRESS = "artwork_address"
  const val ARTWORK_DISTANCE = "artwork_distance"
  const val ARTWORK_ARTIST = "artwork_artist"
  const val ARTIST_SAVE_BUTTON = "artwork_artist_save_button"
  const val ARTWORK_CONCEPTION_DATE = "artwork_conception_date"
  const val ARTWORK_DIMENSIONS = "artwork_dimensions"
  const val ARTWORK_MUSEUM = "artwork_museum"
  const val ARTWORK_DESCRIPTION = "artwork_description"
  const val ARTWORK_FIELD_CARD = "artwork_field_card"
}

/**
 * Displays the detailed view for an artwork, allowing the user to view its image and metadata and
 * bookmark it.
 *
 * @param modifier optional layout modifier for the root container
 * @param artworkScreenViewModel ViewModel managing screen state and persistence actions
 * @param onBackClick callback triggered when navigating back to the previous screen
 * @author hixeum
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtworkScreen(
    modifier: Modifier = Modifier,
    artworkScreenViewModel: ArtworkScreenViewModel,
    onBackClick: () -> Unit,
    onShowOnMapClick: (Artwork) -> Unit,
) {
  val uiState by artworkScreenViewModel.uiState.collectAsState()
  val isSaved = uiState.isSaved
  val artwork = uiState.artwork
  val isNotificationActive = uiState.isNotificationActive
  val hasLoadFailed = uiState.hasLoadFailed
  val context = LocalContext.current
  val errorMessage = uiState.errorMessageResId?.let { stringResource(it) }
  val loadErrorMessage = uiState.loadErrorMessageResId?.let { stringResource(it) }
  var requestingNearbyAlertPermissions by remember { mutableStateOf(false) }
  var notificationEnablePending by remember { mutableStateOf(false) }
  var permissionRequestKey by remember { mutableIntStateOf(0) }
  var mapTileRecenterClicked by remember { mutableStateOf(false) }

  LaunchedEffect(errorMessage) {
    errorMessage?.let { message ->
      Toast.makeText(context, message, Toast.LENGTH_LONG).show()
      artworkScreenViewModel.clearErrorMessage()
    }
  }

  key(permissionRequestKey) {
    NearbyAlertsPermission(requestingNearbyAlertPermissions) { granted ->
      if (granted && notificationEnablePending) {
        notificationEnablePending = false
        requestingNearbyAlertPermissions = false
        artworkScreenViewModel.toggleNotification()
      }
    }
  }

  val locale = LocalLocale.current.platformLocale
  // Cache the formatter to prevent re-instantiation across recompositions
  val dateFormatter = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
  var isMapPressed by remember { mutableStateOf(false) }

  Scaffold(
      modifier = modifier.testTag(ArtworkTestTags.ARTWORK_SCREEN),
      topBar = {
        CenterAlignedTopAppBar(
            title = {
              // The artwork name replaces the title under the image, so the image is followed
              // directly by the details. A stale artwork kept during a retry is not named.
              val title =
                  if (uiState.isLoading || artwork == null) {
                    stringResource(R.string.artwork_screen_title)
                  } else {
                    artwork.name ?: stringResource(R.string.artwork_unknown_title)
                  }
              Text(
                  text = title,
                  style = MaterialTheme.typography.titleMedium,
                  // The name is shown nowhere else on the screen, so one line would hide most of a
                  // long one; two lines still fit in the top bar height.
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_TITLE),
              )
            },
            navigationIcon = {
              BackButton(
                  onClick = onBackClick,
                  modifier = Modifier.testTag(ArtworkTestTags.BACK_BUTTON),
              )
            },
            actions = {
              if (!hasLoadFailed) {
                if (artwork?.location != null) {
                  IconButton(
                      onClick = {
                        if (isNotificationActive) {
                          artworkScreenViewModel.toggleNotification()
                        } else {
                          notificationEnablePending = true
                          requestingNearbyAlertPermissions = true
                          permissionRequestKey++
                        }
                      },
                      enabled = !uiState.isToggleInProgress(),
                      modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_NOTIFICATION_BELL),
                  ) {
                    Icon(
                        imageVector =
                            if (isNotificationActive) Icons.Filled.NotificationsActive
                            else Icons.Outlined.Notifications,
                        contentDescription = stringResource(R.string.artwork_notification_bell),
                        tint =
                            if (isNotificationActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
                IconButton(
                    onClick = { artworkScreenViewModel.toggleSaveArtwork() },
                    enabled = !uiState.isToggleInProgress() && (artwork != null),
                    modifier = Modifier.testTag(ArtworkTestTags.SAVE_BUTTON),
                ) {
                  Icon(
                      imageVector =
                          if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                      contentDescription = null,
                      tint =
                          if (isSaved) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            },
            colors =
                TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
        )
      },
  ) { innerPadding ->
    if (hasLoadFailed) {
      ArtworkLoadErrorState(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          onRetry = artworkScreenViewModel::retryArtwork,
      )
      return@Scaffold
    }

    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(innerPadding)
                .testTag(ArtworkTestTags.ARTWORK_DETAILS_COLUMN)
                .verticalScroll(rememberScrollState(), enabled = !isMapPressed)
    ) {
      if (uiState.isLoading) {
        CircularProgressIndicator(
            modifier =
                Modifier.align(Alignment.CenterHorizontally)
                    .padding(top = Dimensions.artworkDetailsContentVerticalPadding)
                    .testTag(ArtworkTestTags.ARTWORK_LOADING_INDICATOR)
        )
        return@Column
      }

      // Never true here (the error state returned above); it only lets artwork smart-cast.
      if (artwork == null) return@Column

      val title = artwork.name ?: stringResource(R.string.artwork_unknown_title)

      // Same background as the artwork cards, so the bars around a fitted image look intentional.
      Surface(
          modifier = Modifier.fillMaxWidth().height(Dimensions.artworkDetailsImageHeight),
          color = MaterialTheme.colorScheme.surfaceVariant,
      ) {
        // Fit keeps the whole painting visible, never cropped: unlike the cropped list cards, this
        // details screen is where the user looks at the whole artwork.
        ArtworkImage(
            imageUrl = artwork.imageUrl,
            contentDescription = stringResource(R.string.artwork_card_image_description, title),
            contentScale = ContentScale.Fit,
            imageTestTag = ArtworkTestTags.ARTWORK_IMAGE,
            fallbackTestTag = ArtworkTestTags.ARTWORK_IMAGE_FALLBACK,
            modifier = Modifier.fillMaxSize(),
        )
      }

      Column(
          modifier =
              Modifier.fillMaxWidth()
                  .padding(
                      horizontal = Dimensions.artworkDetailsContentHorizontalPadding,
                      vertical = Dimensions.artworkDetailsContentVerticalPadding,
                  ),
          verticalArrangement = Arrangement.spacedBy(Dimensions.artworkDetailsSectionSpacing),
      ) {
        // Only show the map-tile if the location of the artwork is actually specified
        if (artwork.location != null) {
          // Set the camera position and marker position of the artwork, if the [artwork.location]
          // is provided
          val mapTileCameraPositionState = rememberCameraPositionState {
            position =
                artwork.location.let {
                  CameraPosition.fromLatLngZoom(
                      LatLng(it.latitude, it.longitude),
                      C.Constants.DEFAULT_MAP_ZOOM,
                  )
                }
          }
          val mapStyle = remember { MapStyleOptions(MAP_STYLE_JSON) }
          LaunchedEffect(mapTileRecenterClicked) {
            if (!mapTileRecenterClicked) return@LaunchedEffect

            mapTileCameraPositionState.animateOrMoveTo(
                CameraPosition.fromLatLngZoom(
                    LatLng(artwork.location.latitude, artwork.location.longitude),
                    C.Constants.DEFAULT_MAP_ZOOM,
                )
            ) {
              mapTileRecenterClicked = false
            }
          }
          val mapTileMarkerState =
              remember(key1 = artwork.uid) {
                MarkerState(position = artwork.location.let { LatLng(it.latitude, it.longitude) })
              }

          // "Map" rather than "Location": the address field just below already carries the
          // "Location" label, and the same word twice in a row read as a duplicate.
          Text(
              text = stringResource(R.string.artwork_map_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_MAP_HEADER),
          )

          MapTile(
              mapTileCameraPositionState,
              mapTileMarkerState,
              artwork.name,
              onMapPressChanged = { isMapPressed = it },
              onShowOnMapClick = { onShowOnMapClick(artwork) },
              onRecenterMapClick = { mapTileRecenterClicked = true },
              mapStyle = mapStyle,
          )
        }

        ArtworkLocationField(addressState = uiState.addressState)

        ArtworkDistanceField(distanceState = uiState.distanceState, locale = locale)

        ArtworkFieldItem(
            label = stringResource(R.string.artwork_label_artist),
            value = artwork.artist?.name,
            unavailableText = stringResource(R.string.artwork_no_artist),
            trailingContent =
                if (artwork.artist != null && uiState.isSignedIn) {
                  {
                    IconButton(
                        onClick = artworkScreenViewModel::toggleSaveArtist,
                        enabled =
                            !uiState.isArtistPreferencesLoading &&
                                !uiState.hasArtistPreferencesLoadFailed &&
                                !uiState.isArtistSaveInProgress,
                        modifier = Modifier.testTag(ArtworkTestTags.ARTIST_SAVE_BUTTON),
                    ) {
                      Icon(
                          imageVector =
                              if (uiState.isArtistSaved) Icons.Filled.Favorite
                              else Icons.Outlined.FavoriteBorder,
                          contentDescription =
                              stringResource(
                                  if (uiState.isArtistSaved) R.string.artist_unsave
                                  else R.string.artist_save,
                                  artwork.artist.name,
                              ),
                          tint =
                              if (uiState.isArtistSaved) MaterialTheme.colorScheme.primary
                              else MaterialTheme.colorScheme.onSurface,
                      )
                    }
                  }
                } else null,
            modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_ARTIST),
        )

        ArtworkFieldItem(
            label = stringResource(R.string.artwork_label_conception_date),
            value = artwork.conceptionDate?.let { date -> dateFormatter.format(date) },
            unavailableText = stringResource(R.string.artwork_no_date),
            modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_CONCEPTION_DATE),
        )

        ArtworkFieldItem(
            label = stringResource(R.string.artwork_label_dimensions),
            value = artwork.dimension?.let { dimension -> formatDimension(dimension, locale) },
            unavailableText = stringResource(R.string.artwork_no_dimensions),
            modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_DIMENSIONS),
        )

        ArtworkFieldItem(
            label = stringResource(R.string.artwork_label_museum),
            value = artwork.museum,
            unavailableText = stringResource(R.string.artwork_no_museum),
            modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_MUSEUM),
        )

        ArtworkFieldItem(
            label = stringResource(R.string.artwork_label_description),
            value = artwork.description,
            unavailableText = stringResource(R.string.artwork_no_description),
            modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_DESCRIPTION),
        )
      }
    }
  }
}

/**
 * Displays that the artwork could not be loaded, centered in the screen, with a Try again pill.
 *
 * @param modifier optional layout modifier for the error state container
 * @param onRetry called when the user taps Try again
 * @author krfpn
 */
@Composable
private fun ArtworkLoadErrorState(
    modifier: Modifier = Modifier,
    onRetry: () -> Unit,
) {
  Column(
      modifier = modifier.padding(horizontal = Dimensions.artworkDetailsContentHorizontalPadding),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
        // Generic on purpose: the toast shown on failure already gives the specific reason.
        text = stringResource(R.string.artwork_load_error),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_ERROR_MESSAGE),
    )
    Spacer(modifier = Modifier.height(Dimensions.artworkErrorRetryButtonSpacing))
    Button(
        onClick = onRetry,
        modifier = Modifier.testTag(ArtworkTestTags.ARTWORK_RETRY_BUTTON),
        shape = CircleShape,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
      Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(Dimensions.artworkErrorRetryIconSpacing),
      ) {
        // The text already says what the button does, so the icon is decorative.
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

/**
 * Displays the location of an artwork as a human-readable address, or a message when there is none.
 *
 * @param modifier optional layout modifier for the card container
 * @param addressState state of the address looked up from the artwork coordinates
 * @author Timz3rr
 */
@Composable
fun ArtworkLocationField(
    modifier: Modifier = Modifier,
    addressState: ArtworkAddressState,
) {
  // Loading keeps the card: the address is expected to appear in it, unlike the two states
  // where there is none to show.
  val value =
      when (addressState) {
        is ArtworkAddressState.Found -> addressState.address
        ArtworkAddressState.Loading -> stringResource(R.string.artwork_address_loading)
        ArtworkAddressState.Unavailable,
        ArtworkAddressState.NoLocation -> null
      }
  val unavailableText =
      if (addressState == ArtworkAddressState.NoLocation) {
        stringResource(R.string.artwork_no_location)
      } else {
        stringResource(R.string.artwork_address_unavailable)
      }
  ArtworkFieldItem(
      label = stringResource(R.string.artwork_label_location),
      value = value,
      unavailableText = unavailableText,
      modifier = modifier.testTag(ArtworkTestTags.ARTWORK_ADDRESS),
  )
}

/**
 * Displays the distance from the user to an artwork, or nothing when the artwork has no
 * coordinates.
 *
 * @param modifier optional layout modifier for the field container
 * @param distanceState state of the distance from the user to the artwork
 * @param locale locale used to format the distance
 * @author Timz3rr
 */
@Composable
fun ArtworkDistanceField(
    modifier: Modifier = Modifier,
    distanceState: ArtworkDistanceState,
    locale: Locale,
) {
  // Loading keeps the card: the distance is expected to appear in it, unlike when it is unknown.
  val value =
      when (distanceState) {
        // Without coordinates there cannot be a distance, and "No location available" just above
        // already says so: a second "unavailable" line would only repeat it.
        ArtworkDistanceState.NoLocation -> return
        is ArtworkDistanceState.Found -> formatDistance(distanceState.meters.roundToInt(), locale)
        ArtworkDistanceState.Loading -> stringResource(R.string.artwork_distance_loading)
        ArtworkDistanceState.Unavailable -> null
      }
  ArtworkFieldItem(
      label = stringResource(R.string.artwork_label_distance),
      value = value,
      unavailableText = stringResource(R.string.artwork_no_distance),
      modifier = modifier.testTag(ArtworkTestTags.ARTWORK_DISTANCE),
  )
}

/**
 * Displays a single property of an artwork: its label and value in a borderless card when the value
 * is known, or a single muted line saying it is unavailable otherwise.
 *
 * @param modifier optional layout modifier for the field container
 * @param label header label identifying the artwork property
 * @param value value text to display, or null if the artwork has none
 * @param unavailableText text displayed alone, without card nor label, when [value] is null
 * @param trailingContent optional action displayed next to the value
 * @author hixeum, Timz3rr
 */
@Composable
fun ArtworkFieldItem(
    modifier: Modifier = Modifier,
    label: String,
    value: String?,
    unavailableText: String,
    trailingContent: (@Composable () -> Unit)? = null,
) {
  if (value == null) {
    // Same horizontal padding as the card content, so the line aligns with the values above it.
    Text(
        text = unavailableText,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = Dimensions.artworkFieldContentPadding),
    )
    return
  }

  Card(
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(Dimensions.cornerRadiusSmall),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    // The card tag sits on the content column: a node keeps only one test tag, so tagging the Card
    // would replace the tag the caller gives to the whole field, and a wrapper would add a layout
    // node only for tests.
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(Dimensions.artworkFieldContentPadding)
                .testTag(ArtworkTestTags.ARTWORK_FIELD_CARD)
    ) {
      Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.Normal,
      )
      Spacer(modifier = Modifier.height(Dimensions.artworkFieldLabelValueSpacing))
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = if (trailingContent != null) Modifier.weight(1f) else Modifier,
        )
        trailingContent?.invoke()
      }
    }
  }
}

/**
 * Displays the Map Tile on the screen, with a recenter and show on map button over its bottom end
 * corner.
 *
 * @param cameraPositionState the state of the camera position on the map
 * @param markerState the state of the marker position on the map
 * @param artworkName the name of the artwork which is displayed on the map
 * @param onMapPressChanged callback invoked when a pointer starts or stops pressing the map
 * @param onShowOnMapClick callback invoked when the "Show on Map" button is clicked
 * @param onRecenterMapClick callback invoked when the recenter button is clicked
 * @param mapStyle the style of the map to be displayed
 * @author 5kyPhy
 * @author Timz3rr
 */
@Composable
fun MapTile(
    cameraPositionState: CameraPositionState,
    markerState: MarkerState,
    artworkName: String?,
    onMapPressChanged: (Boolean) -> Unit = {},
    onShowOnMapClick: () -> Unit,
    onRecenterMapClick: () -> Unit,
    mapStyle: MapStyleOptions,
) {
  Box(
      modifier =
          Modifier.fillMaxWidth()
              .height(Dimensions.artworkMapTileHeight)
              .clip(RoundedCornerShape(Dimensions.cornerRadiusSmall))
              .testTag(ArtworkTestTags.ARTWORK_MAP_TILE)
  ) {
    GoogleMap(
        modifier =
            Modifier.fillMaxSize().pointerInput(onMapPressChanged) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent(PointerEventPass.Initial)
                  onMapPressChanged(event.changes.any { it.pressed })
                }
              }
            },
        // No zoom buttons: they sat where the V2 mockup puts the recenter button, and pinch and
        // double-tap zoom still work on such a small map.
        properties = MapProperties(mapStyleOptions = mapStyle),
        uiSettings = MapUiSettings(mapToolbarEnabled = false, zoomControlsEnabled = false),
        cameraPositionState = cameraPositionState,
    ) {
      Marker(
          tag = ArtworkTestTags.ARTWORK_MAP_MARKER,
          state = markerState,
          title = artworkName,
          icon = ArtworkMarker.artworkMarkerIcon(),
      )
    }

    Column(
        modifier =
            Modifier.align(Alignment.BottomEnd)
                .padding(Dimensions.artworkMapRecenterButtonPadding)
                .testTag(ArtworkTestTags.ARTWORK_MAP_ACTIONS_COLUMN),
    ) {
      MapTileActionButton(
          testTag = ArtworkTestTags.ARTWORK_MAP_SHOW_ON_MAPSCREEN_BUTTON,
          onClick = onShowOnMapClick,
          imageVector = Icons.Outlined.Map,
          contentDescription = stringResource(R.string.artwork_map_show_on_mapscreen),
      )
      MapTileActionButton(
          testTag = ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON,
          onClick = onRecenterMapClick,
          imageVector = Icons.Outlined.Adjust,
          contentDescription = stringResource(R.string.artwork_map_recenter),
      )
    }
  }
}

@Composable
private fun MapTileActionButton(
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit,
    imageVector: ImageVector,
    contentDescription: String? = null,
) {
  SmallFloatingActionButton(
      modifier =
          modifier
              .testTag(testTag)
              .padding(Dimensions.artworkMapTileActionsPadding)
              .size(Dimensions.artworkMapRecenterButtonSize),
      onClick = onClick,
  ) {
    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(Dimensions.iconSizeMedium),
    )
  }
}

/** Previews [ArtworkScreen] with a representative artwork from [mockArtworks]. */
@Preview
@Composable
internal fun ArtworkPreview() {
  val sampleArtwork = mockArtworks.first()
  try {
    ArtworkRepositoryProvider.populateAPI()
  } catch (_: Exception) {
    // Ignore any exceptions during preview population
  }

  val previewAuthRepository =
      object : AuthRepository {
        override val authState: Flow<AuthUser?> = flowOf(null)

        override suspend fun signIn(idToken: String): Result<AuthUser> =
            Result.failure(UnsupportedOperationException("Sign-in is not available in previews"))

        override suspend fun signOut(): Result<Unit> = Result.success(Unit)
      }

  ArtistaTheme {
    ArtworkScreen(
        artworkScreenViewModel =
            remember {
              ArtworkScreenViewModel(
                  sampleArtwork.uid,
                  ArtworkRepositoryProvider.mockRepository,
                  ArtworkRepositoryProvider.mockRepository,
                  // FakeAddressRepository lives in sharedTest, which main code cannot see.
                  object : AddressRepository {
                    override suspend fun getAddress(coordinate: Coordinate) =
                        "77 Rue de Varenne, 75007 Paris, France"
                  },
                  // FakeLocationProvider lives in sharedTest, which main code cannot see.
                  object : LocationProvider {
                    override suspend fun getUserLocation() =
                        UserLocation(C.Constants.DEFAULT_MAP_LAT, C.Constants.DEFAULT_MAP_LONG)

                    override fun locationUpdates(): Flow<UserLocation> = emptyFlow()
                  },
                  previewAuthRepository,
                  SavedArtistsRepository(UserRepositoryLocal()),
              )
            },
        modifier = Modifier,
        onBackClick = {},
        onShowOnMapClick = {},
    )
  }
}
