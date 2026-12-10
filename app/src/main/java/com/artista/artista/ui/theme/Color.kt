// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>

package com.artista.artista.ui.theme

import androidx.compose.ui.graphics.Color

/** Shared Artista colors for light and dark Material color schemes. */
internal object ArtistaColors {
  val Primary = Color(0xFF6650A4)
  val OnPrimary = Color.White
  val PrimaryContainer = Color(0xFFEADDFF)
  val OnPrimaryContainer = Color(0xFF21005D)
  val InversePrimary = Color(0xFFD0BCFF)

  val Secondary = Color(0xFF625B71)
  val OnSecondary = Color.White
  val SecondaryContainer = Color(0xFFE8DEF8)
  val OnSecondaryContainer = Color(0xFF1D192B)

  val Tertiary = Color(0xFF7D5260)
  val OnTertiary = Color.White
  val TertiaryContainer = Color(0xFFFFD8E4)
  val OnTertiaryContainer = Color(0xFF31101D)

  val Background = Color(0xFFF5F4F7)
  val OnBackground = Color(0xFF1C1B1F)
  val Surface = Color.White
  val OnSurface = Color(0xFF1C1B1F)
  val SurfaceVariant = Color(0xFFF1EFF4)
  val OnSurfaceVariant = Color(0xFF49454F)
  val InverseSurface = Color(0xFF313033)
  val InverseOnSurface = Color(0xFFF4EFF4)
  val SurfaceTint = Primary
  val SurfaceBright = Surface
  val SurfaceDim = Color(0xFFDAD9DE)
  val SurfaceContainerLowest = Surface
  val SurfaceContainerLow = Surface
  val SurfaceContainer = Surface
  val SurfaceContainerHigh = Surface
  val SurfaceContainerHighest = Surface

  val Error = Color(0xFFB3261E)
  val OnError = Color.White
  val ErrorContainer = Color(0xFFF9DEDC)
  val OnErrorContainer = Color(0xFF410E0B)
  val Outline = Color(0xFF79747E)
  val OutlineVariant = Color(0xFFCAC4D0)
  val Scrim = Color(0x52000000)
  val SavedArtworkMarker = Color(0xFF2196F3)
  val RemoteArtworkMarker = Color(0xFFF44336)
  val Warning = Color(0xFF8C5E00)
  val WarningDark = Color(0xFFFFC46B)

  /** Green of the add button on a friend card, as in the adding mocks. */
  val FriendAddAction = Color(0xFF2E7D32)
  val FriendAddActionDark = Color(0xFF81C784)

  /** Blue of the button ending edit mode on the friend list, as in the removal mocks. */
  val FriendEditDone = Color(0xFF1E88E5)
  val FriendEditDoneDark = Color(0xFF90CAF9)

  // Artwork tiles draw on top of arbitrary images, so these colors stay the same in both themes.
  /**
   * Light veil behind an artwork tile's title and artist: barely visible, as in the V2 mockup, but
   * enough to keep the white text readable on light images.
   */
  val ArtworkTileBand = Color(0x66000000)

  /**
   * Translucent circle behind an artwork tile's bookmark and map buttons, following the map button
   * shared with the overview screen in the Figma.
   */
  val ArtworkTileButtonScrim = Color(0x66000000)

  /**
   * Alpha of the primary color drawn over the profile picture picker's current tile, so the picture
   * stays visible behind its check mark. An alpha rather than a fixed color, so the dark theme
   * keeps tinting with its own primary.
   */
  val ProfilePicturePickerTileScrimAlpha = 0.35f

  /** Text and icons drawn over an artwork tile's image or band. */
  val OnArtworkTile = Color.White

  /** Grey of the overview list cards and action buttons in the V2 mockup. */
  val OverviewContainer = Color(0xFFE1E1E1)

  /** Grey of the avatar circle in an artwork list card header. */
  val OverviewAvatarContainer = Color(0xFFCCCCCC)

  val PrimaryDark = Color(0xFFD0BCFF)
  val OnPrimaryDark = Color(0xFF381E72)
  val PrimaryContainerDark = Color(0xFF4F378B)
  val OnPrimaryContainerDark = Color(0xFFEADDFF)
  val InversePrimaryDark = Primary

  val SecondaryDark = Color(0xFFCCC2DC)
  val OnSecondaryDark = Color(0xFF332D41)
  val SecondaryContainerDark = Color(0xFF4A4455)
  val OnSecondaryContainerDark = Color(0xFFE8DEF8)

  val TertiaryDark = Color(0xFFEFB8C8)
  val OnTertiaryDark = Color(0xFF492532)
  val TertiaryContainerDark = Color(0xFF633B48)
  val OnTertiaryContainerDark = Color(0xFFFFD8E4)

  val BackgroundDark = Color(0xFF121116)
  val OnBackgroundDark = Color(0xFFE6E1E9)
  val SurfaceDark = Color(0xFF1C1B20)
  val OnSurfaceDark = Color(0xFFE6E1E9)
  val SurfaceVariantDark = Color(0xFF302E35)
  val OnSurfaceVariantDark = Color(0xFFCAC4D0)
  val InverseSurfaceDark = Color(0xFFE6E1E9)
  val InverseOnSurfaceDark = Color(0xFF313033)
  val SurfaceTintDark = PrimaryDark
  val SurfaceBrightDark = Color(0xFF3A383E)
  val SurfaceDimDark = Color(0xFF121116)
  val SurfaceContainerLowestDark = Color(0xFF17161B)
  val SurfaceContainerLowDark = Color(0xFF1F1E23)
  val SurfaceContainerDark = Color(0xFF232227)
  val SurfaceContainerHighDark = Color(0xFF2D2C32)
  val SurfaceContainerHighestDark = Color(0xFF38373D)

  val ErrorDark = Color(0xFFF2B8B5)
  val OnErrorDark = Color(0xFF601410)
  val ErrorContainerDark = Color(0xFF8C1D18)
  val OnErrorContainerDark = Color(0xFFF9DEDC)
  val OutlineDark = Color(0xFF938F99)
  val OutlineVariantDark = Color(0xFF49454F)
  val ScrimDark = Color(0x52000000)
  val OverviewContainerDark = Color(0xFF2D2C32)
  val OverviewAvatarContainerDark = Color(0xFF49454F)

  val Transparent = Color.Transparent
  val TransparentSearchCircleFill = Primary.copy(alpha = 0.08f)
  val TransparentSearchCircleStroke = Primary.copy(alpha = 0.45f)
}
