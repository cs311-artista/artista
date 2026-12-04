// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.map

import java.util.Locale
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests formatting of walking route metrics for display.
 *
 * @author patrickmcdan, Timz3rr
 */
class WalkingRouteFormatterTest {

  @Test
  fun durationUnderOneMinute_usesLessThanOneMinuteLabel() {
    assertEquals(
        "<1 min · 850 m",
        formatWalkingRouteSummary(59.seconds, 850, Locale.US),
    )
  }

  @Test
  fun exactlyOneThousandMeters_usesKilometers() {
    assertEquals(
        "12 min · 1.0 km",
        formatWalkingRouteSummary(12.minutes, 1000, Locale.US),
    )
  }

  @Test
  fun kilometerDistance_roundsToOneDecimalUsingLocale() {
    assertEquals(
        "12 min · 1,3 km",
        formatWalkingRouteSummary(12.minutes, 1250, Locale.GERMANY),
    )
  }

  @Test
  fun exactlyOneHour_usesHoursLabel() {
    assertEquals(
        "1 h · 2.0 km",
        formatWalkingRouteSummary(1.hours, 2000, Locale.US),
    )
  }

  @Test
  fun hoursWithRemainingMinutes_includesBothUnits() {
    assertEquals(
        "2 h 15 min · 850 m",
        formatWalkingRouteSummary(2.hours + 15.minutes, 850, Locale.US),
    )
  }

  /** Checks that a distance under one kilometer is shown in whole meters. */
  @Test
  fun formatDistance_underOneKilometer_usesMeters() {
    assertEquals("850 m", formatDistance(850, Locale.US))
  }

  /** Checks that a distance of zero is shown in meters. */
  @Test
  fun formatDistance_zero_usesMeters() {
    assertEquals("0 m", formatDistance(0, Locale.US))
  }

  /** Checks that the last distance under one kilometer still uses meters. */
  @Test
  fun formatDistance_justUnderOneKilometer_usesMeters() {
    assertEquals("999 m", formatDistance(999, Locale.US))
  }

  /** Checks that exactly one kilometer switches to kilometers with one decimal. */
  @Test
  fun formatDistance_exactlyOneThousandMeters_usesKilometers() {
    assertEquals("1.0 km", formatDistance(1000, Locale.US))
  }

  /** Checks that kilometers are rounded to one decimal with the locale decimal separator. */
  @Test
  fun formatDistance_kilometers_usesLocaleDecimalSeparator() {
    assertEquals("1,3 km", formatDistance(1250, Locale.FRANCE))
  }

  /** Checks that long distances are rounded to one decimal of a kilometer. */
  @Test
  fun formatDistance_longDistance_roundsToOneDecimal() {
    assertEquals("412.4 km", formatDistance(412_380, Locale.US))
  }

  /** Checks that the route summary uses the same distance text as [formatDistance]. */
  @Test
  fun formatWalkingRouteSummary_usesFormattedDistance() {
    assertEquals(
        "12 min · ${formatDistance(1250, Locale.GERMANY)}",
        formatWalkingRouteSummary(12.minutes, 1250, Locale.GERMANY),
    )
  }
}
