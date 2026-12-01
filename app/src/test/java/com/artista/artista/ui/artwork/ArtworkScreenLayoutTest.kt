// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.artwork

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.Dimension
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.walking.distanceMeters
import com.artista.artista.resources.C
import com.artista.artista.ui.map.formatDistance
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for the layout of [ArtworkScreen]: top bar title, order of the sections and the way
 * known and missing information is displayed.
 *
 * @author Timz3rr
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class ArtworkScreenLayoutTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val sampleArtwork =
      Artwork(
          uid = "monaLisa",
          name = "Mona Lisa",
          artist = Artist("test-da-vinci", "Leonardo da Vinci"),
          description = null,
          conceptionDate = null,
          museum = null,
          location = null,
          dimension = null,
      )

  private val parisLocation = Location(48.86, 2.34, "Paris")

  /** Checks that the top bar shows the artwork name once the artwork is loaded. */
  @Test
  fun artworkScreen_topBar_displaysArtworkName() {
    setScreenContent(sampleArtwork)

    assertTopBarTitle("Mona Lisa")
  }

  /** Checks that the top bar shows the fallback title when the artwork has no name. */
  @Test
  fun artworkScreen_topBar_withoutName_displaysUnknownTitle() {
    setScreenContent(sampleArtwork.copy(name = null))

    assertTopBarTitle(string(R.string.artwork_unknown_title))
  }

  /** Checks that the map shows a recenter button that has no click action yet. */
  @Test
  fun artworkScreen_withLocation_displaysNonClickableRecenterButton() {
    setScreenContent(sampleArtwork.copy(location = parisLocation))

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON)
        .assertExists()
        .assertHasNoClickAction() // flip when #351 lands
  }

  /** Checks that no recenter button exists when the artwork has no location, hence no map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoRecenterButton() {
    setScreenContent(sampleArtwork)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_RECENTER_BUTTON).assertDoesNotExist()
  }

  /** Checks that a "Map" section title is shown above the map when the artwork has a location. */
  @Test
  fun artworkScreen_withLocation_displaysMapHeader() {
    setScreenContent(sampleArtwork.copy(location = parisLocation))

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_HEADER, useUnmergedTree = true)
        .assertTextEquals("Map")
  }

  /** Checks that no map section title exists when the artwork has no location, hence no map. */
  @Test
  fun artworkScreen_withoutLocation_hasNoMapHeader() {
    setScreenContent(sampleArtwork)

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_MAP_HEADER).assertDoesNotExist()
  }

  /** Checks that the map is the first section after the image, above the location field. */
  @Test
  fun artworkScreen_withLocation_displaysMapAboveLocationField() {
    setScreenContent(sampleArtwork.copy(location = parisLocation))

    assertAbove(ArtworkTestTags.ARTWORK_MAP_HEADER, ArtworkTestTags.ARTWORK_MAP_TILE)
    assertAbove(ArtworkTestTags.ARTWORK_MAP_TILE, ArtworkTestTags.ARTWORK_ADDRESS)
    assertAbove(ArtworkTestTags.ARTWORK_MAP_HEADER, ArtworkTestTags.ARTWORK_ARTIST)
  }

  /**
   * Checks the order of the fields: location, distance, artist, conception date, dimensions, museum
   * and description.
   */
  @Test
  fun artworkScreen_displaysFieldsInOrder() {
    setScreenContent(sampleArtwork.copy(location = parisLocation))

    val orderedTags =
        listOf(
            ArtworkTestTags.ARTWORK_ADDRESS,
            ArtworkTestTags.ARTWORK_DISTANCE,
            ArtworkTestTags.ARTWORK_ARTIST,
            ArtworkTestTags.ARTWORK_CONCEPTION_DATE,
            ArtworkTestTags.ARTWORK_DIMENSIONS,
            ArtworkTestTags.ARTWORK_MUSEUM,
            ArtworkTestTags.ARTWORK_DESCRIPTION,
        )
    orderedTags.zipWithNext().forEach { (upper, lower) -> assertAbove(upper, lower) }
  }

  /** Checks that the dimensions are written height first, in centimeters. */
  @Test
  fun artworkScreen_withDimension_displaysFormattedDimensions() {
    setScreenContent(sampleArtwork.copy(dimension = Dimension(width = 53.0, height = 77.0)))

    field(ArtworkTestTags.ARTWORK_DIMENSIONS).assert(hasTextInside("77 × 53 cm"))
    field(ArtworkTestTags.ARTWORK_DIMENSIONS).assert(hasFieldCard())
  }

  /** Checks that a known museum is displayed in a card, under its label. */
  @Test
  fun artworkScreen_withMuseum_displaysMuseumInCard() {
    setScreenContent(sampleArtwork.copy(museum = "Musée du Louvre"))

    field(ArtworkTestTags.ARTWORK_MUSEUM)
        .assert(hasTextInside(string(R.string.artwork_label_museum)))
    field(ArtworkTestTags.ARTWORK_MUSEUM).assert(hasTextInside("Musée du Louvre"))
    field(ArtworkTestTags.ARTWORK_MUSEUM).assert(hasFieldCard())
  }

  /** Checks that a missing museum is a single line saying so, without card nor label. */
  @Test
  fun artworkScreen_withoutMuseum_displaysCompactUnavailableText() {
    setScreenContent(sampleArtwork)

    assertCompactField(
        ArtworkTestTags.ARTWORK_MUSEUM,
        R.string.artwork_no_museum,
        R.string.artwork_label_museum,
    )
  }

  /** Checks that a missing artist is a single line saying so, without card nor label. */
  @Test
  fun artworkScreen_withoutArtist_displaysCompactUnavailableText() {
    setScreenContent(sampleArtwork.copy(artist = null))

    assertCompactField(
        ArtworkTestTags.ARTWORK_ARTIST,
        R.string.artwork_no_artist,
        R.string.artwork_label_artist,
    )
  }

  /** Checks that a missing conception date is a single line saying so, without card nor label. */
  @Test
  fun artworkScreen_withoutConceptionDate_displaysCompactUnavailableText() {
    setScreenContent(sampleArtwork)

    assertCompactField(
        ArtworkTestTags.ARTWORK_CONCEPTION_DATE,
        R.string.artwork_no_date,
        R.string.artwork_label_conception_date,
    )
  }

  /** Checks that missing dimensions are a single line saying so, without card nor label. */
  @Test
  fun artworkScreen_withoutDimension_displaysCompactUnavailableText() {
    setScreenContent(sampleArtwork)

    assertCompactField(
        ArtworkTestTags.ARTWORK_DIMENSIONS,
        R.string.artwork_no_dimensions,
        R.string.artwork_label_dimensions,
    )
  }

  /** Checks that a missing description is a single line saying so, without card nor label. */
  @Test
  fun artworkScreen_withoutDescription_displaysCompactUnavailableText() {
    setScreenContent(sampleArtwork)

    assertCompactField(
        ArtworkTestTags.ARTWORK_DESCRIPTION,
        R.string.artwork_no_description,
        R.string.artwork_label_description,
    )
  }

  /** Checks that the distance from the user to a located artwork is displayed in a card. */
  @Test
  fun artworkScreen_withLocationAndUserLocation_displaysDistance() {
    val artwork = sampleArtwork.copy(location = parisLocation)
    // The default fake answers the default map position, in Lausanne.
    val expectedMeters =
        distanceMeters(
            Coordinate(C.Constants.DEFAULT_MAP_LAT, C.Constants.DEFAULT_MAP_LONG),
            Coordinate(parisLocation.latitude, parisLocation.longitude),
        )
    val expectedText = formatDistance(expectedMeters.roundToInt(), Locale.getDefault())
    setScreenContent(artwork, FakeLocationProvider())

    waitForField(ArtworkTestTags.ARTWORK_DISTANCE, expectedText)

    field(ArtworkTestTags.ARTWORK_DISTANCE)
        .assert(hasTextInside(string(R.string.artwork_label_distance)))
    field(ArtworkTestTags.ARTWORK_DISTANCE).assert(hasFieldCard())
  }

  /** Checks that the distance is a single line saying so when the user location is unknown. */
  @Test
  fun artworkScreen_whenUserLocationFails_displaysCompactNoDistanceText() {
    setScreenContent(
        sampleArtwork.copy(location = parisLocation),
        FakeLocationProvider(errorType = AppException.PermissionsError()),
    )

    assertCompactField(
        ArtworkTestTags.ARTWORK_DISTANCE,
        R.string.artwork_no_distance,
        R.string.artwork_label_distance,
    )
  }

  /**
   * Checks that no distance field exists when the artwork has no location, since "No location
   * available" already explains why there is no distance.
   */
  @Test
  fun artworkScreen_withoutLocation_hasNoDistanceField() {
    setScreenContent(sampleArtwork)

    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_DISTANCE, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  /**
   * Checks that the distance field shows its label and a computing message in a card while the user
   * location is still being read, instead of claiming there is no distance.
   */
  @Test
  fun artworkScreen_whileUserLocationIsPending_displaysComputingDistanceInCard() {
    // Never completed: the user location stays pending for the whole test.
    val pendingUser = CompletableDeferred<UserLocation>()
    setScreenContent(
        sampleArtwork.copy(location = parisLocation),
        object : LocationProvider by FakeLocationProvider() {
          override suspend fun getUserLocation(): UserLocation = pendingUser.await()
        },
    )
    composeTestRule.waitForIdle()

    field(ArtworkTestTags.ARTWORK_DISTANCE)
        .assert(hasTextInside(string(R.string.artwork_label_distance)))
    field(ArtworkTestTags.ARTWORK_DISTANCE)
        .assert(hasTextInside(string(R.string.artwork_distance_loading)))
    field(ArtworkTestTags.ARTWORK_DISTANCE).assert(hasFieldCard())
  }

  private fun setScreenContent(
      artwork: Artwork,
      locationProvider: LocationProvider = FakeLocationProvider(),
  ) {
    val wikiDataRepository =
        ArtworkRepositoryLocal().apply { putArtworkInRepositoryUnsavedSection(artwork) }
    val viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            wikiDataRepository,
            ArtworkRepositoryLocal(),
            FakeAddressRepository(),
            locationProvider,
        )
    composeTestRule.setContent {
      MaterialTheme { ArtworkScreen(artworkScreenViewModel = viewModel, onBackClick = {}) }
    }
    // Before the artwork is loaded, the loading indicator replaces the whole content.
    composeTestRule.waitUntilDoesNotExist(
        hasTestTag(ArtworkTestTags.ARTWORK_LOADING_INDICATOR),
        IMAGE_TIMEOUT_MS,
    )
  }

  // The unmerged tree keeps the label and value as separate children of the field.
  private fun field(tag: String) = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)

  private fun hasFieldCard(): SemanticsMatcher =
      hasAnyDescendant(hasTestTag(ArtworkTestTags.ARTWORK_FIELD_CARD))

  private fun assertTopBarTitle(expected: String) {
    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE, useUnmergedTree = true)
        .assertTextEquals(expected)
    // The top bar sits outside the scrolled details, unlike the former title under the image.
    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_DETAILS_COLUMN, useUnmergedTree = true)
        .assert(!hasAnyDescendant(hasTestTag(ArtworkTestTags.ARTWORK_TITLE)))
  }

  private fun assertCompactField(tag: String, unavailableTextResId: Int, labelResId: Int) {
    field(tag).assert(hasTextInside(string(unavailableTextResId)))
    field(tag).assert(!hasTextInside(string(labelResId)))
    field(tag).assert(!hasTestTag(ArtworkTestTags.ARTWORK_FIELD_CARD))
    field(tag).assert(!hasFieldCard())
  }

  // Elements are found by test tag, and only their relative vertical order is compared: the order
  // of the fields is an acceptance criterion of #418. No absolute pixel position is asserted.
  private fun assertAbove(upperTag: String, lowerTag: String) {
    val upperTop = field(upperTag).topInRoot()
    val lowerTop = field(lowerTag).topInRoot()
    assertTrue(
        "Expected '$upperTag' (top $upperTop) above '$lowerTag' (top $lowerTop)",
        upperTop < lowerTop,
    )
  }

  private fun waitForField(tag: String, text: String) {
    composeTestRule.waitUntil(IMAGE_TIMEOUT_MS) {
      composeTestRule
          .onAllNodes(hasTestTag(tag) and hasTextInside(text), useUnmergedTree = true)
          .fetchSemanticsNodes()
          .isNotEmpty()
    }
  }
}
