// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
package com.artista.artista.ui.profile

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.artista.artista.R
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.UsernameCacheInMemory
import com.artista.artista.model.user.UsernameSyncSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/**
 * Tests how the profile screen reports a failure to the user.
 *
 * It runs on Robolectric rather than with the instrumented profile tests because the fake that
 * simulates failures, [FakeUserRepository], belongs to the unit test sources.
 *
 * @author Timz3rr
 */
@RunWith(RobolectricTestRunner::class)
class UserProfileScreenErrorTest {

  @get:Rule val composeTestRule = createComposeRule()

  /**
   * Checks that a failed load is shown in a toast, then cleared so that it is not shown again when
   * the screen is recomposed.
   */
  @Test
  fun userProfileScreen_whenLoadFails_showsErrorToastOnce() {
    val userRepository = FakeUserRepository().apply { readFailure = AppException.Network() }
    val viewModel =
        UserProfileViewModel(
            FakeAuthRepository(FakeAuthUser("uid-1")),
            userRepository,
            UsernameCacheInMemory(),
        )

    composeTestRule.setContent {
      MaterialTheme { UserProfileScreen(onLogoutClick = {}, userProfileViewModel = viewModel) }
    }
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(context.getString(R.string.error_network), ShadowToast.getTextOfLatestToast())
    assertNull(viewModel.uiState.value.errorMessageResId)
  }

  /** Checks that a refused pending rename after restart is restored and shown in a toast. */
  @Test
  fun userProfileScreen_whenPendingRenameIsRefusedAfterRestart_showsErrorToast() {
    val userRepository = FakeUserRepository()
    userRepository.publishUsernameSnapshot(
        "uid-1",
        UsernameSyncSnapshot(userName = "Alice", isFromCache = false, hasPendingWrites = false),
    )
    val usernameCache = UsernameCacheInMemory()
    runBlocking { usernameCache.savePendingRename("uid-1", "Alice", "Bob") }
    val viewModel =
        UserProfileViewModel(
            FakeAuthRepository(FakeAuthUser("uid-1")),
            userRepository,
            usernameCache,
        )

    composeTestRule.setContent {
      MaterialTheme { UserProfileScreen(onLogoutClick = {}, userProfileViewModel = viewModel) }
    }
    composeTestRule.waitForIdle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(
        context.getString(R.string.error_username_sync_failed),
        ShadowToast.getTextOfLatestToast(),
    )
    assertEquals("Alice", viewModel.uiState.value.username)
    assertEquals("Alice", runBlocking { usernameCache.getUsername("uid-1") })
  }
}
