// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.model.notifications

import com.artista.artista.model.artwork.SavedArtworksRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifySequence
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests removal and notification-cleanup behavior of the saved-artworks decorator. */
@RunWith(RobolectricTestRunner::class)
class NotificationAwareSavedArtworksRepositoryTest {
  private val delegate = mockk<SavedArtworksRepository>(relaxed = true)
  private val notificationManager = mockk<ArtworkNotificationManager>(relaxed = true)
  private val repository = NotificationAwareSavedArtworksRepository(delegate, notificationManager)

  @Test
  fun removeArtworkFromSaved_removesSavedArtworkBeforeDisablingItsNotification() = runTest {
    coEvery { notificationManager.isNotifying("artwork-1") } returns true

    repository.removeArtworkFromSaved("artwork-1")

    coVerifySequence {
      delegate.removeArtworkFromSaved("artwork-1")
      notificationManager.isNotifying("artwork-1")
      notificationManager.disable("artwork-1")
    }
  }

  @Test
  fun removeArtworkFromSaved_whenArtworkIsNotNotifying_doesNotDisableIt() = runTest {
    coEvery { notificationManager.isNotifying("artwork-1") } returns false

    repository.removeArtworkFromSaved("artwork-1")

    coVerifySequence {
      delegate.removeArtworkFromSaved("artwork-1")
      notificationManager.isNotifying("artwork-1")
    }
    coVerify(exactly = 0) { notificationManager.disable(any()) }
  }

  @Test
  fun removeArtworkFromSaved_whenDelegateFails_propagatesFailureWithoutNotificationCleanup() =
      runTest {
        val failure = IllegalStateException("Could not remove saved artwork")
        coEvery { delegate.removeArtworkFromSaved("artwork-1") } throws failure

        val thrown = runCatching {
          repository.removeArtworkFromSaved("artwork-1")
        }
            .exceptionOrNull()

        assertSame(failure, thrown)
        coVerify(exactly = 0) { notificationManager.isNotifying(any()) }
        coVerify(exactly = 0) { notificationManager.disable(any()) }
      }

  @Test
  fun removeArtworkFromSaved_whenNotificationCheckFails_swallowsCleanupFailure() = runTest {
    coEvery { notificationManager.isNotifying("artwork-1") } throws
        IllegalStateException("Could not check notification state")

    repository.removeArtworkFromSaved("artwork-1")

    coVerifySequence {
      delegate.removeArtworkFromSaved("artwork-1")
      notificationManager.isNotifying("artwork-1")
    }
    coVerify(exactly = 0) { notificationManager.disable(any()) }
  }

  @Test
  fun removeArtworkFromSaved_whenDisablingNotificationFails_swallowsCleanupFailure() = runTest {
    coEvery { notificationManager.isNotifying("artwork-1") } returns true
    coEvery { notificationManager.disable("artwork-1") } throws
        IllegalStateException("Could not disable notification")

    repository.removeArtworkFromSaved("artwork-1")

    coVerifySequence {
      delegate.removeArtworkFromSaved("artwork-1")
      notificationManager.isNotifying("artwork-1")
      notificationManager.disable("artwork-1")
    }
  }

  @Test
  fun removeArtworkFromSaved_whenNotificationCheckIsCancelled_rethrowsCancellation() = runTest {
    val cancellation = CancellationException("Notification check cancelled")
    coEvery { notificationManager.isNotifying("artwork-1") } throws cancellation

    val thrown = runCatching { repository.removeArtworkFromSaved("artwork-1") }.exceptionOrNull()

    assertSame(cancellation, thrown)
    coVerify(exactly = 1) { delegate.removeArtworkFromSaved("artwork-1") }
    coVerify(exactly = 0) { notificationManager.disable(any()) }
  }

  @Test
  fun removeArtworkFromSaved_whenDisablingNotificationIsCancelled_rethrowsCancellation() = runTest {
    val cancellation = CancellationException("Notification cleanup cancelled")
    coEvery { notificationManager.isNotifying("artwork-1") } returns true
    coEvery { notificationManager.disable("artwork-1") } throws cancellation

    val thrown = runCatching { repository.removeArtworkFromSaved("artwork-1") }.exceptionOrNull()

    assertSame(cancellation, thrown)
    coVerifySequence {
      delegate.removeArtworkFromSaved("artwork-1")
      notificationManager.isNotifying("artwork-1")
      notificationManager.disable("artwork-1")
    }
  }
}
