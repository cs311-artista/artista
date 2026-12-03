package com.artista.artista.ui.map

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests [MAP_STYLE_JSON]. Google Maps rejects an invalid style silently at runtime, so the JSON is
 * parsed here. Robolectric provides the real `org.json` implementation instead of the stubbed one.
 */
@RunWith(RobolectricTestRunner::class)
class MapStyleJsonTest {

  @Test
  fun mapStyleJson_isAValidJsonArray() {
    val style = JSONArray(MAP_STYLE_JSON)

    assertFalse(style.length() == 0)
  }

  @Test
  fun mapStyleJson_hidesPointsOfInterest() {
    val rule = JSONArray(MAP_STYLE_JSON).getJSONObject(0)

    assertEquals("poi", rule.getString("featureType"))
    assertEquals("off", rule.getJSONArray("stylers").getJSONObject(0).getString("visibility"))
  }

  @Test
  fun mapStyleJson_onlyStylesPointsOfInterest() {
    val style = JSONArray(MAP_STYLE_JSON)

    // Roads, water and labels must stay visible so the user can still find their way.
    assertEquals(1, style.length())
  }
}
