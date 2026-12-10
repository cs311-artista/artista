// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.theme

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared spacing, shape and component dimensions for app screens.
 *
 * @author hixeum
 */
internal object Dimensions {

  // Shared shapes and control dimensions.
  val cornerRadiusSmall = 12.dp
  val cornerRadiusMedium = 20.dp
  val cornerRadiusLarge = 30.dp
  val cornerRadiusPill = 32.dp

  /** Shared 48 dp size for the authentication button and preferences back-button touch target. */
  val standardTouchTargetSize = 48.dp
  val iconSizeSmall = 16.dp
  val iconSizeMedium = 22.dp
  val iconSizeLarge = 24.dp

  /** Shared stroke width for selected card borders and progress indicators. */
  val standardStrokeWidth = 2.dp

  private val standardControlHeight = 56.dp

  // Authentication screen.
  val authenticationScreenHorizontalPadding = 24.dp
  val authenticationScreenVerticalPadding = 32.dp
  val authenticationHeroTopSpacing = 48.dp
  val authenticationHeroTitleSpacing = 16.dp
  val authenticationTitleTaglineSpacing = 8.dp
  val authenticationButtonHorizontalPadding = 20.dp
  val authenticationButtonVerticalPadding = 0.dp
  val authenticationButtonCornerRadiusPercent = 50
  val authenticationButtonIconLabelSpacing = 10.dp
  val authenticationErrorMessageTopSpacing = 12.dp
  val authenticationScreenBottomSpacing = 24.dp

  // Artwork cards and artwork details.
  val artworkCardContentPadding = 12.dp
  val artworkCardSectionSpacing = 16.dp
  val artworkCardTextHorizontalPadding = 8.dp
  val artworkCardTextSpacing = 4.dp
  val artworkCardPreviewPadding = 16.dp
  val artworkDetailsContentHorizontalPadding = 20.dp
  val artworkDetailsContentVerticalPadding = 20.dp
  val artworkDetailsSectionSpacing = 12.dp
  val artworkFieldContentPadding = 14.dp
  val artworkFieldLabelValueSpacing = 8.dp
  val artworkMapTileHeight = 284.dp
  val artworkMapRecenterButtonPadding = 12.dp
  val artworkMapRecenterButtonSize = 44.dp
  val artworkErrorRetryButtonSpacing = 16.dp
  val artworkErrorRetryIconSpacing = 8.dp

  /** Height of artwork images in artwork cards. */
  val artworkCardImageHeight = 160.dp

  /** Size of the icon shown while an artwork image is missing or loading, on cards and details. */
  val artworkImageFallbackIconSize = 48.dp

  /** Height of the artwork image on the artwork details screen. */
  val artworkDetailsImageHeight = 220.dp

  // Friend screen.
  val friendScreenHorizontalPadding = 16.dp
  val friendScreenPictureSize = 32.dp
  val friendScreenPictureEndPadding = 12.dp
  val friendScreenRetryButtonSpacing = 16.dp
  val friendScreenRetryIconSpacing = 8.dp
  val friendScreenItemSpacing = 12.dp
  val friendScreenSectionSpacing = 8.dp
  val friendScreenEmptyMessagePadding = 24.dp
  val friendScreenArtistTileWidth = 160.dp

  // Saved artworks screen.
  val savedArtworksErrorHorizontalPadding = 24.dp
  val savedArtworksRetryButtonSpacing = 16.dp
  val savedArtworksListHorizontalPadding = 16.dp
  val savedArtworksListVerticalPadding = 12.dp
  val savedArtworksItemSpacing = 12.dp
  val snackbarHorizontalPadding = 32.dp

  // Artwork tiles, shared by the saved artworks grid and the overview grid.
  /** Width over height of an artwork tile, slightly taller than wide like most paintings. */
  const val ARTWORK_TILE_ASPECT_RATIO = 5f / 6f
  val artworkTileCornerRadius = 4.dp
  val artworkTileBandHorizontalPadding = 8.dp
  val artworkTileBandVerticalPadding = 4.dp
  val artworkTileButtonPadding = 6.dp
  val artworkTileButtonSize = 36.dp
  val artworkTileIconSize = 20.dp

  // Location permission onboarding screen.
  val locationPermissionHorizontalPadding = 32.dp
  val locationPermissionVerticalPadding = 32.dp
  val locationPermissionIconContainerSize = 88.dp
  val locationPermissionIconSize = 44.dp
  val locationPermissionIconTitleSpacing = 24.dp
  val locationPermissionTitleBodySpacing = 12.dp
  val locationPermissionDeniedMessageSpacing = 16.dp
  val locationPermissionActionTopSpacing = 32.dp
  val locationPermissionActionSpacing = 12.dp
  val locationPermissionBackButtonTopPadding = 8.dp

  // Overview screen.
  val overviewListHorizontalPadding = 16.dp
  val overviewListVerticalPadding = 8.dp
  val overviewListItemSpacing = 8.dp
  val overviewSearchBarHorizontalPadding = 16.dp
  val overviewSearchBarVerticalPadding = 8.dp
  val overviewSearchBarContentHorizontalPadding = 16.dp
  val overviewSearchBarIconTextSpacing = 12.dp
  val overviewErrorActionSpacing = 12.dp
  val overviewFilterFieldSpacing = 8.dp
  val artworkFilterContentVerticalPadding = 4.dp
  val artworkFilterSuggestionsMaxHeight = 160.dp
  val overviewSearchBarHeight = standardControlHeight
  val overviewSearchBarElevation = 2.dp
  val overviewFilterButtonSize = standardControlHeight
  val overviewSearchBarFilterSpacing = 12.dp
  val overviewSectionTitleTopPadding = 8.dp
  val overviewSectionSpacing = 24.dp
  val overviewGridItemSpacing = 12.dp

  /** Width of a tile in the row of saved artworks close to the user. */
  val overviewCloseSavedTileWidth = 160.dp
  val overviewEmptyStateHorizontalPadding = 24.dp
  val overviewRefreshHintIconSize = 12.dp
  val overviewRefreshHintIconSpacing = 4.dp
  val overviewRefreshHintBottomPadding = 4.dp

  // Artwork list cards, used by the overview list mode.
  val artworkListCardCornerRadius = 4.dp
  val artworkListCardHeaderHorizontalPadding = 16.dp
  val artworkListCardHeaderVerticalPadding = 12.dp
  val artworkListCardAvatarSize = 40.dp
  val artworkListCardAvatarIconSize = 24.dp
  val artworkListCardHeaderSpacing = 12.dp
  val artworkListCardFooterHorizontalPadding = 16.dp
  val artworkListCardFooterVerticalPadding = 12.dp
  val artworkListCardFooterTextSpacing = 4.dp
  val artworkMapTileActionsPadding = 4.dp

  /** Width over height of the image in an artwork list card, close to the V2 mockup. */
  const val ARTWORK_LIST_CARD_IMAGE_ASPECT_RATIO = 1f

  // Search screen.
  val searchRecommendationVerticalPadding = 8.dp
  val searchRecommendationHorizontalPadding = 8.dp
  val searchRecommendationIconContainerSize = 40.dp
  val searchRecommendationsMaxHeight = 320.dp
  val searchTypeFilterMaxHeight = 400.dp
  val searchTypeFilterHorizontalPadding = 16.dp
  val searchTypeFilterTitleVerticalPadding = 8.dp
  val searchResultsHorizontalPadding = 16.dp
  val searchResultsVerticalPadding = 8.dp
  val searchResultItemSpacing = 8.dp
  val searchEmptyStateHorizontalPadding = 32.dp
  val searchEmptyStateSpacing = 12.dp
  val searchEmptyStateIconContainerSize = 64.dp
  val searchEmptyStateMessageMaxWidth = 280.dp

  // Artist preferences screen.
  val artistPreferencesScreenHorizontalPadding = 24.dp
  val artistPreferencesScreenVerticalPadding = 16.dp
  val artistPreferencesSectionSpacing = 16.dp
  val artistPreferencesGridHorizontalSpacing = 12.dp
  val artistPreferencesGridVerticalSpacing = 12.dp
  val artistPreferencesRetryButtonSpacing = 16.dp
  val artistPreferencesRetryIconSpacing = 8.dp
  val artistPreferencesErrorHorizontalPadding = 24.dp
  val artistCardContentPadding = 8.dp
  val artistCardSelectionIndicatorPadding = 4.dp
  val artistCardNameTopSpacing = 8.dp

  /** Width over height of the picture in an artist card, a landscape frame for portraits. */
  const val ARTIST_CARD_IMAGE_ASPECT_RATIO = 4f / 3f

  /**
   * Lines given to an artist's name in an artist card, both as minimum and maximum, so every card
   * of a grid row has the same height.
   */
  const val ARTIST_CARD_NAME_LINES = 2
  val preferencesSaveButtonHeight = standardControlHeight

  // Profile picture picker.
  /** Number of artwork tiles per row in the picker grid. */
  const val PROFILE_PICTURE_PICKER_COLUMNS = 3
  val profilePicturePickerTitleHorizontalPadding = 20.dp
  val profilePicturePickerTitleVerticalPadding = 8.dp
  val profilePicturePickerGridHorizontalPadding = 16.dp
  val profilePicturePickerGridVerticalPadding = 12.dp
  val profilePicturePickerItemSpacing = 8.dp
  val profilePicturePickerTileCornerRadius = 8.dp
  val profilePicturePickerCurrentMarkerSize = 24.dp
  val profilePicturePickerErrorHorizontalPadding = 24.dp
  val profilePicturePickerRetryButtonSpacing = 16.dp

  // Profile screen.
  val profileContentHorizontalPadding = 20.dp
  val profileContentTopPadding = 24.dp
  val profileContentBottomPadding = 24.dp
  val profileTitleSubtitleSpacing = 4.dp
  val profileHeaderBannerSpacing = 24.dp
  /** Diameter of the circular profile picture. */
  val profilePictureDiameter = 212.dp
  val profileBannerSectionSpacing = 20.dp
  val profileSectionLabelCardsSpacing = 12.dp
  val profileOptionCardSpacing = 10.dp
  val profileOptionCardHorizontalPadding = 14.dp
  val profileOptionCardVerticalPadding = 12.dp
  val profileOptionIconTextSpacing = 14.dp
  val profileOptionTitleSubtitleSpacing = 2.dp
  val profileOptionIconBoxSize = 40.dp
  /** Inset of the edit button inside the corner of the square the picture is inscribed in. */
  val profileEditPhotoPadding = 4.dp
  /** Diameter of the round edit button. */
  val profileEditPhotoButtonSize = 40.dp
  /** Size of the pencil drawn in the edit button. */
  val profileEditPhotoIconSize = 20.dp
  val profileLogoutTopSpacing = 24.dp
  val logoutButtonHorizontalPadding = 20.dp
  val logoutButtonVerticalPadding = 10.dp
  val logoutButtonIconLabelSpacing = 8.dp
  val profileSheetPadding = 20.dp
  val profileSheetSubtitleOptionsSpacing = 20.dp
  val profileSheetCancelTopSpacing = 16.dp
  val profileSheetCancelVerticalPadding = 14.dp
  val profileInitializationWarningPadding = 16.dp

  // Username onboarding screen.
  val usernameOnboardingHorizontalPadding = 24.dp
  val usernameOnboardingVerticalPadding = 32.dp
  val usernameOnboardingTitleSpacing = 8.dp
  val usernameOnboardingFieldSpacing = 24.dp
  val usernameOnboardingButtonSpacing = 16.dp

  // Friend list screen.
  val friendSearchHorizontalPadding = 16.dp
  val friendSearchVerticalPadding = 8.dp

  /** Space between the search bar and the result of the friend code below it. */
  val friendCodeResultTopPadding = 16.dp

  /** Size of the indicator shown while a friend code is looked up. */
  val friendCodeLoadingSize = 40.dp

  /** Space above the first and below the last card of the friend list. */
  val friendListVerticalPadding = 16.dp

  /**
   * Space between two cards of the friend list. Small, because every card already keeps room above
   * itself for its button sticking out of the top corner, about 13dp, which adds to this space.
   */
  val friendListItemSpacing = 4.dp

  /** Space between the loading error of the friend list and its retry button. */
  val friendListRetryButtonSpacing = 16.dp

  /** Size of the check ending edit mode on the friend list, larger than the 24dp pen. */
  val friendEditDoneIconSize = 32.dp

  /**
   * Space around the content of the friend removal dialog, also used between its two buttons, so
   * that they sit at equal distances from each other and from the sides.
   */
  val friendRemoveDialogPadding = 24.dp

  // Friend card.
  val friendCardContentPadding = 12.dp
  val friendCardPictureSize = 56.dp
  val friendCardPictureNameSpacing = 16.dp
  /** Size of the slot holding the card's action button, centered on the card's top-end border. */
  val friendCardActionSize = 40.dp
  /**
   * Side margin of the friend cards in a list, larger than the search bar's so that the cards are
   * narrower than the bar above them, as in the mocks.
   */
  val friendCardListHorizontalPadding = friendSearchHorizontalPadding * 2

  // Bottom navigation.
  val navigationBarHorizontalPadding = 16.dp
  val navigationBarVerticalPadding = 16.dp

  // Map screen.
  val bottomMapToolBarPadding = 110.dp
  val topMapToolBarPadding = 24.dp
  val mapArtworkCardImageHeight = 160.dp
  val mapArtworkCardEmptyImageHeight = 64.dp
  val mapArtworkCardImageSpacing = 6.dp
  val mapArtworkCardCompactVerticalPadding = 4.dp

  /** Padding for the recenter button on the right side of the map. */
  val mapRecenterButtonEndPadding = 16.dp
  val mapRecenterButtonSpacing = 12.dp

  /** Keeps the recenter button above the map's bottom content padding. */
  val mapRecenterButtonBottomPadding = bottomMapToolBarPadding + mapRecenterButtonSpacing

  // Map route overlays.
  val mapRouteOverlayHorizontalPadding = 16.dp
  val mapRouteOverlayTopPadding = 60.dp
  val mapRouteOverlayContentPadding = 16.dp
  val mapRouteOverlaySpacing = 8.dp
  const val MAP_ROUTE_CAMERA_PADDING = 180
  const val POLY_LINE_WIDTH = 10f

  // MAP search overlays,
  val mapSearchCircleStrokeWidth = 1.5.dp
  val mapSearchAreaProgressHeight = 4.dp
  val mapSearchRadiusSliderThumbSize = DpSize(4.dp, 24.dp)
}

/**
 * Shared text dimensions used by the app's typography styles.
 *
 * @author hixeum
 */
internal object TypographyDimensions {
  val bodyLargeFontSize = 16.sp
  val bodyLargeLineHeight = 24.sp
  val bodyLargeLetterSpacing = 0.5.sp
}

/** Layout values for the new search UI. Move into [Dimensions] once the design is final. */
internal object SearchLayout {
  val TabSwitchHeight = 40.dp
  val TabSwitchBottomSpacing = 12.dp
  val AttributionVerticalPadding = 16.dp
}
