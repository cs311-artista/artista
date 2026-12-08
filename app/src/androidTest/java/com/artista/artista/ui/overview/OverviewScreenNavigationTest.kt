// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.overview

import android.app.Instrumentation
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.artista.artista.ArtistaNavHost
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.mockArtworks
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.walking.WalkingRouteRepositoryRemote
import com.artista.artista.resources.C
import com.artista.artista.ui.artwork.ArtworkTestTags
import com.artista.artista.ui.artwork.ArtworkTileTestTags
import com.artista.artista.ui.hasTestTagStartingWith
import com.artista.artista.ui.location.USER_LOCATION_PERMISSIONS
import com.artista.artista.ui.map.MapScreenTestTags
import com.artista.artista.ui.navigation.Screen
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: DeepSeek Flash
/**
 * Verifies navigation actions originating from the Overview screen.
 *
 * @author hixeum, patrickmcdan
 */
@RunWith(AndroidJUnit4::class)
class OverviewScreenNavigationTest {
  private lateinit var repository: ArtworkRepositoryLocal
  private final val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()

  private companion object {
    const val TEST_IMAGE_URL = "https://example.com/image.jpg"
  }

  /**
   * Gives each test its own seeded repository, so results do not depend on test order or on state
   * left in the shared provider by other test classes.
   *
   * @author patrickmcdan
   */
  @Before
  fun setUp() {
    repository =
        ArtworkRepositoryLocal().also { localRepository ->
          mockArtworks
              .map { it.copy(imageUrl = TEST_IMAGE_URL) }
              .forEach { localRepository.putArtworkInRepositoryUnsavedSection(it) }
        }
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_COARSE_LOCATION,
    )
    instrumentation.uiAutomation.dropShellPermissionIdentity()
  }

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /**
   * Verifies that selecting the Overview search bar opens the Search screen.
   *
   * @author hixeum
   */
  @Test
  fun searchBarClick_navigatesToSearchScreen() {
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = {},
          navController = navController,
          startDestination = C.Constants.OVERVIEW_GRAPH_ROUTE,
          wikiDataRepository = repository,
          savedArtworksRepository = repository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
      )
    }

    composeTestRule.onNodeWithTag(OverviewTestTags.SEARCH_BAR).performClick()

    composeTestRule.onNodeWithTag("search_input").assertIsDisplayed()
    composeTestRule.runOnIdle {
      assertEquals(Screen.Search.route, navController.currentDestination?.route)
    }
  }

  /**
   * Verifies that an artwork card's map button opens the map destination.
   *
   * @author hixeum
   */
  @Test
  fun artworkMapButtonClick_navigatesToMapScreen() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.adoptShellPermissionIdentity()
    try {
      USER_LOCATION_PERMISSIONS.forEach { permission ->
        instrumentation.uiAutomation.grantRuntimePermission(
            instrumentation.targetContext.packageName,
            permission,
        )
      }

      lateinit var navController: NavHostController
      composeTestRule.setContent {
        navController = rememberNavController()
        ArtistaNavHost(
            onLogout = {},
            navController = navController,
            startDestination = C.Constants.OVERVIEW_GRAPH_ROUTE,
            wikiDataRepository = repository,
            savedArtworksRepository = repository,
            walkingRouteRepository = WalkingRouteRepositoryRemote(),
            addressRepository = FakeAddressRepository(),
            locationProvider = FakeLocationProvider(),
        )
      }

      composeTestRule
          .onNodeWithTag(OverviewTestTags.ARTWORK_LIST)
          .performScrollToNode(hasTestTagStartingWith(ArtworkTileTestTags.MAP_BUTTON_PREFIX))
      composeTestRule
          .onAllNodes(hasTestTagStartingWith(ArtworkTileTestTags.MAP_BUTTON_PREFIX))[0]
          .performClick()

      composeTestRule.onNodeWithTag(MapScreenTestTags.MAP).assertIsDisplayed()
      composeTestRule.runOnIdle {
        assertEquals(Screen.Map.route, navController.currentDestination?.route)
      }
    } finally {
      instrumentation.uiAutomation.dropShellPermissionIdentity()
    }
  }

  /**
   * Verifies that selecting an artwork card opens details for that artwork.
   *
   * @author hixeum
   */
  @Test
  fun artworkCardClick_navigatesToMatchingArtworkScreen() {
    val artwork = mockArtworks.first()
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      ArtistaNavHost(
          onLogout = {},
          navController = navController,
          startDestination = C.Constants.OVERVIEW_GRAPH_ROUTE,
          wikiDataRepository = repository,
          savedArtworksRepository = repository,
          walkingRouteRepository = WalkingRouteRepositoryRemote(),
          addressRepository = FakeAddressRepository(),
          locationProvider = FakeLocationProvider(),
      )
    }

    val artworkCard = hasTestTag(OverviewTestTags.ARTWORK_ITEM) and hasText(artwork.name.orEmpty())
    composeTestRule.onNodeWithTag(OverviewTestTags.ARTWORK_LIST).performScrollToNode(artworkCard)
    composeTestRule.onNode(artworkCard).performClick()

    composeTestRule.onNodeWithTag(ArtworkTestTags.ARTWORK_SCREEN).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(ArtworkTestTags.ARTWORK_TITLE)
        .assertTextEquals(checkNotNull(artwork.name))
    composeTestRule.runOnIdle {
      assertEquals(Screen.ArtworkDetails.route, navController.currentDestination?.route)
      assertEquals(
          artwork.uid,
          navController.currentBackStackEntry?.arguments?.getString("artworkId"),
      )
    }
  }
}
