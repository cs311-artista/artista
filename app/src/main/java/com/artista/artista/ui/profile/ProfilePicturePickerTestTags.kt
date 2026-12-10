// Co-authored-by: DeepSeek Flash <noreply@deepseek.com>
package com.artista.artista.ui.profile

import com.artista.artista.model.artwork.Artwork

/**
 * Provides stable semantics tags for the profile picture picker UI tests.
 *
 * @author timo-by
 */
object ProfilePicturePickerTestTags {

  /** Tag identifying the root container of the picker. */
  const val SCREEN = "profile_picture_picker_screen"

  /** Tag identifying the pill holding the title of the screen. */
  const val TITLE = "profile_picture_picker_title"

  /** Tag identifying the button returning to the profile. */
  const val BACK_BUTTON = "profile_picture_picker_back_button"

  /** Tag identifying the grid of artworks the user can use as a picture. */
  const val GRID = "profile_picture_picker_grid"

  /** Tag identifying the state shown while the picker gathers the artworks. */
  const val LOADING_STATE = "profile_picture_picker_loading_state"

  /** Tag identifying the spinner drawn inside [LOADING_STATE] while the artworks are gathered. */
  const val LOADING_INDICATOR = "profile_picture_picker_loading_indicator"

  /** Tag identifying the state shown when the user has no saved artwork to pick from. */
  const val EMPTY_STATE = "profile_picture_picker_empty_state"

  /** Tag identifying the state shown when the artworks could not be gathered. */
  const val LOAD_ERROR_STATE = "profile_picture_picker_load_error_state"

  /** Tag identifying the button retrying a failed load. */
  const val RETRY_BUTTON = "profile_picture_picker_retry_button"

  /** Tag identifying the picture of an artwork inside its tile. */
  const val TILE_IMAGE = "profile_picture_picker_tile_image"

  /** Tag identifying the placeholder of a tile whose artwork has no picture to display. */
  const val TILE_FALLBACK = "profile_picture_picker_tile_fallback"

  /**
   * Tag of the tile offering [artwork] as a picture.
   *
   * @param artwork the artwork offered by the tile
   * @return the tag identifying that tile
   */
  fun tile(artwork: Artwork): String = "profile_picture_picker_tile_${artwork.uid}"

  /**
   * Tag of the marker shown on the tile of the artwork that is already the picture.
   *
   * @param artwork the artwork the marker belongs to
   * @return the tag identifying that marker
   */
  fun currentMarker(artwork: Artwork): String = "profile_picture_picker_current_${artwork.uid}"

  /**
   * Tag of the spinner shown on the tile whose artwork is being written as the picture.
   *
   * @param artwork the artwork the tile belongs to
   * @return the tag identifying that spinner
   */
  fun savingIndicator(artwork: Artwork): String = "profile_picture_picker_saving_${artwork.uid}"
}
