// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import com.artista.artista.model.artwork.Dimension
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for [formatDimension].
 *
 * @author Timz3rr
 */
class ArtworkFormattersTest {

  /** Checks that whole dimensions are shown height first, without decimals, in centimeters. */
  @Test
  fun formatDimension_wholeNumbers_showsHeightTimesWidthWithoutDecimals() {
    assertEquals("77 × 53 cm", formatDimension(Dimension(width = 53.0, height = 77.0), Locale.US))
  }

  /** Checks that dimensions with a fraction keep one decimal. */
  @Test
  fun formatDimension_withFraction_keepsOneDecimal() {
    assertEquals(
        "76.8 × 53.5 cm",
        formatDimension(Dimension(width = 53.5, height = 76.8), Locale.US),
    )
  }

  /** Checks that the decimal separator follows the locale. */
  @Test
  fun formatDimension_usesLocaleDecimalSeparator() {
    assertEquals(
        "76,8 × 53,5 cm",
        formatDimension(Dimension(width = 53.5, height = 76.8), Locale.FRANCE),
    )
  }

  /** Checks that more than one decimal is rounded to a single one. */
  @Test
  fun formatDimension_withSeveralDecimals_roundsToOneDecimal() {
    assertEquals(
        "76.8 × 53.5 cm",
        formatDimension(Dimension(width = 53.46, height = 76.84), Locale.US),
    )
  }

  /** Checks that a value rounding to a whole number drops its trailing ".0". */
  @Test
  fun formatDimension_roundingToWholeNumber_dropsTrailingZero() {
    assertEquals(
        "77 × 53 cm",
        formatDimension(Dimension(width = 52.96, height = 77.04), Locale.US),
    )
  }

  /** Checks that large dimensions are written without a grouping separator. */
  @Test
  fun formatDimension_largeValues_hasNoGroupingSeparator() {
    assertEquals(
        "1500 × 1200 cm",
        formatDimension(Dimension(width = 1200.0, height = 1500.0), Locale.US),
    )
  }
}
