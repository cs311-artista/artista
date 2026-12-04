// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import com.artista.artista.model.artwork.Dimension
import java.text.NumberFormat
import java.util.Locale

/**
 * Formats the size of an artwork for display, height first, as "77 × 53 cm".
 *
 * @param dimension the size of the artwork in centimeters
 * @param locale locale used for the decimal separator
 * @return the formatted dimensions
 * @author Timz3rr
 */
fun formatDimension(dimension: Dimension, locale: Locale): String {
  // A NumberFormat rather than "%.1f": it drops the trailing ".0" of whole sizes, and grouping is
  // off because "1,500" reads like a decimal in locales using a comma separator.
  val format =
      NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 1
        isGroupingUsed = false
      }
  return "${format.format(dimension.height)} × ${format.format(dimension.width)} cm"
}
