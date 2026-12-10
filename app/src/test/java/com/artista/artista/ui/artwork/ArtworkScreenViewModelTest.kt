// Co-authored-by: Gemini <gemini@google.com>
// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.artista.artista.ui.artwork

import com.artista.artista.R
import com.artista.artista.model.artist.Artist
import com.artista.artista.model.artist.SavedArtistsRepository
import com.artista.artista.model.artwork.Artwork
import com.artista.artista.model.artwork.ArtworkId
import com.artista.artista.model.artwork.ArtworkRepositoryLocal
import com.artista.artista.model.artwork.ArtworkRepositoryProvider
import com.artista.artista.model.artwork.SavedArtworksRepository
import com.artista.artista.model.artwork.WikiDataRepository
import com.artista.artista.model.authentication.FakeAuthRepository
import com.artista.artista.model.authentication.FakeAuthUser
import com.artista.artista.model.error.AppException
import com.artista.artista.model.location.FakeLocationProvider
import com.artista.artista.model.location.LocationProvider
import com.artista.artista.model.map.AddressRepository
import com.artista.artista.model.map.Coordinate
import com.artista.artista.model.map.FakeAddressRepository
import com.artista.artista.model.map.Location
import com.artista.artista.model.map.UserLocation
import com.artista.artista.model.notifications.ArtworkNotificationManager
import com.artista.artista.model.user.FakeUserRepository
import com.artista.artista.model.user.User
import com.artista.artista.model.user.UserPreference
import com.artista.artista.model.user.UserRepository
import com.artista.artista.model.walking.distanceMeters
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [ArtworkScreenViewModel].
 *
 * @author hixeum, Timz3rr
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArtworkScreenViewModelTest {

  private val testDispatcher = StandardTestDispatcher()
  private val savedRepository = ArtworkRepositoryProvider.mockRepository
  private val wikiDataRepository = ArtworkRepositoryProvider.mockRepository
  private val addressRepository = FakeAddressRepository()
  private lateinit var viewModel: ArtworkScreenViewModel

  private val sampleArtwork =
      Artwork(
          uid = "monaId",
          name = "Mona Lisa",
          artist = Artist("test-da-vinci", "Leonardo da Vinci"),
          description = "Portrait of Lisa Gherardini",
          conceptionDate = null,
          museum = "Louvre",
          location = null,
          dimension = null,
      )
  private val locatedArtwork =
      sampleArtwork.copy(
          uid = "thinkerId",
          name = "The Thinker",
          location = Location(longitude = 2.3158, latitude = 48.8553, name = "Musée Rodin"),
      )

  // Lausanne, a few hundred kilometers from the located artwork in Paris.
  private val userLocation = UserLocation(latitude = 46.5197, longitude = 6.6323)

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    savedRepository.clear()
    wikiDataRepository.clear()
    ArtworkRepositoryProvider.populateAPI(listOf(sampleArtwork))
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            wikiDataRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun setArtwork_updatesArtworkAndIsSavedFromRepository() = runTest {
    savedRepository.saveArtwork(sampleArtwork)

    viewModel.setArtwork(sampleArtwork.uid)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertTrue(state.isSaved)
  }

  @Test
  fun isArtistSaved_isDerivedFromArtworkAndSavedArtistIds() {
    val state =
        ArtworkScreenUIState(
            artwork = sampleArtwork,
            savedArtistIds = setOf(sampleArtwork.artist!!.uid),
        )

    assertTrue(state.isArtistSaved)
    assertFalse(state.copy(savedArtistIds = emptySet()).isArtistSaved)
    assertFalse(state.copy(artwork = sampleArtwork.copy(artist = null)).isArtistSaved)
  }

  @Test
  fun toggleSaveArtist_addsAndRemovesArtistFromUserPreferences() = runTest {
    val userId = "artwork-screen-artist-user"
    val userRepository =
        FakeUserRepository().apply { store(User(uid = userId, preference = UserPreference())) }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            wikiDataRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(FakeAuthUser(userId)),
            SavedArtistsRepository(userRepository),
        )
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isArtistSaved)
    viewModel.toggleSaveArtist()
    assertTrue(viewModel.uiState.value.isArtistSaved)
    assertTrue(viewModel.uiState.value.isArtistSaveInProgress)
    viewModel.toggleSaveArtist()
    assertTrue(viewModel.uiState.value.isArtistSaved)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertEquals(
        listOf(sampleArtwork.artist!!.uid),
        userRepository.getUser(userId).preference.artists,
    )

    viewModel.toggleSaveArtist()
    assertFalse(viewModel.uiState.value.isArtistSaved)
    advanceUntilIdle()
    assertTrue(userRepository.getUser(userId).preference.artists.isEmpty())
  }

  @Test
  fun toggleSaveArtist_whenPreferenceUpdateFails_revertsOptimisticState() = runTest {
    val userId = "artwork-screen-save-failure-user"
    val backingRepository =
        FakeUserRepository().apply { store(User(uid = userId, preference = UserPreference())) }
    val userRepository =
        object : UserRepository by backingRepository {
          override suspend fun updateUser(userId: String, newValue: User) {
            throw AppException.Network()
          }
        }
    viewModel =
        artistSaveViewModel(
            FakeAuthRepository(FakeAuthUser(userId)),
            userRepository,
        )
    advanceUntilIdle()
    viewModel.clearErrorMessage()

    viewModel.toggleSaveArtist()
    assertTrue(viewModel.uiState.value.isArtistSaved)
    assertTrue(viewModel.uiState.value.isArtistSaveInProgress)

    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleSaveArtist_whenUserChangesBeforeFailure_doesNotRestorePreviousUsersState() = runTest {
    val firstUserId = "artwork-screen-first-save-user"
    val secondUserId = "artwork-screen-second-save-user"
    val updateResult = CompletableDeferred<Unit>()
    val backingRepository =
        FakeUserRepository().apply {
          store(User(uid = firstUserId, preference = UserPreference()))
          store(User(uid = secondUserId, preference = UserPreference()))
        }
    val userRepository =
        object : UserRepository by backingRepository {
          override suspend fun updateUser(userId: String, newValue: User) {
            updateResult.await()
          }
        }
    val authRepository = FakeAuthRepository(FakeAuthUser(firstUserId))
    viewModel = artistSaveViewModel(authRepository, userRepository)
    advanceUntilIdle()

    viewModel.toggleSaveArtist()
    runCurrent()
    assertTrue(viewModel.uiState.value.isArtistSaved)

    authRepository.setAuthState(FakeAuthUser(secondUserId))
    runCurrent()
    assertTrue(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isArtistSaved)

    updateResult.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    assertEquals(emptySet<String>(), viewModel.uiState.value.savedArtistIds)
    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleSaveArtist_whenSignedOut_doesNothing() = runTest {
    val userId = "artwork-screen-signed-out-user"
    val userRepository =
        FakeUserRepository().apply { store(User(uid = userId, preference = UserPreference())) }
    viewModel = artistSaveViewModel(FakeAuthRepository(), userRepository)
    advanceUntilIdle()

    viewModel.toggleSaveArtist()

    assertFalse(viewModel.uiState.value.isSignedIn)
    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertTrue(userRepository.getUser(userId).preference.artists.isEmpty())
  }

  @Test
  fun toggleSaveArtist_whileArtistPreferencesAreLoading_doesNothing() = runTest {
    val userId = "artwork-screen-loading-user"
    val userResult = CompletableDeferred<User>()
    var profileReadCount = 0
    val userRepository =
        object : UserRepository by FakeUserRepository() {
          override suspend fun getUser(userId: String): User {
            profileReadCount++
            return userResult.await()
          }
        }
    viewModel =
        artistSaveViewModel(
            FakeAuthRepository(FakeAuthUser(userId)),
            userRepository,
        )
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertTrue(viewModel.uiState.value.isArtistPreferencesLoading)
    val readsBeforeToggle = profileReadCount
    viewModel.toggleSaveArtist()

    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertEquals(readsBeforeToggle, profileReadCount)

    userResult.complete(User(uid = userId, preference = UserPreference()))
    advanceUntilIdle()
    assertEquals(readsBeforeToggle, profileReadCount)
  }

  @Test
  fun toggleSaveArtist_whenArtistPreferencesFailedToLoad_doesNothing() = runTest {
    val userId = "artwork-screen-failed-load-user"
    var profileReadCount = 0
    val userRepository =
        object : UserRepository by FakeUserRepository() {
          override suspend fun getUser(userId: String): User {
            profileReadCount++
            throw AppException.Network()
          }
        }
    viewModel =
        artistSaveViewModel(
            FakeAuthRepository(FakeAuthUser(userId)),
            userRepository,
        )
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertTrue(viewModel.uiState.value.hasArtistPreferencesLoadFailed)
    val readsBeforeToggle = profileReadCount
    viewModel.toggleSaveArtist()

    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertEquals(readsBeforeToggle, profileReadCount)
  }

  @Test
  fun toggleSaveArtist_whenArtworkHasNoArtist_doesNothing() = runTest {
    val userId = "artwork-screen-no-artist-user"
    val userRepository =
        FakeUserRepository().apply { store(User(uid = userId, preference = UserPreference())) }
    val artistlessRepository =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(uid: ArtworkId): Artwork =
              sampleArtwork.copy(artist = null)
        }
    viewModel =
        artistSaveViewModel(
            FakeAuthRepository(FakeAuthUser(userId)),
            userRepository,
            artistlessRepository,
        )
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSignedIn)
    assertEquals(null, viewModel.uiState.value.artwork?.artist)
    viewModel.toggleSaveArtist()

    assertFalse(viewModel.uiState.value.isArtistSaved)
    assertFalse(viewModel.uiState.value.isArtistSaveInProgress)
    assertTrue(userRepository.getUser(userId).preference.artists.isEmpty())
  }

  @Test
  fun setArtwork_exposesLoadingUntilArtworkIsFetched() = runTest {
    val artworkResult = CompletableDeferred<Artwork>()
    val delayedRepository =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(uid: ArtworkId): Artwork = artworkResult.await()
        }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            delayedRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals(null, viewModel.uiState.value.artwork)

    artworkResult.complete(sampleArtwork)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(sampleArtwork, viewModel.uiState.value.artwork)
    assertFalse(viewModel.uiState.value.hasLoadFailed)
  }

  @Test
  fun init_loadsArtworkAndTracksNotificationIdsEmittedBeforeArtworkIsLoaded() = runTest {
    val artworkResult = CompletableDeferred<Artwork>()
    val delayedRepository =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(uid: ArtworkId): Artwork = artworkResult.await()
        }
    val notifyingArtworkIds = MutableStateFlow(setOf(sampleArtwork.uid))
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns notifyingArtworkIds
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            delayedRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )

    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.isNotificationActive)

    artworkResult.complete(sampleArtwork)
    advanceUntilIdle()

    assertEquals(sampleArtwork, viewModel.uiState.value.artwork)
    assertTrue(viewModel.uiState.value.isNotificationActive)

    notifyingArtworkIds.value = emptySet()
    runCurrent()

    assertFalse(viewModel.uiState.value.isNotificationActive)
  }

  @Test
  fun setArtwork_whenLoadingFails_clearsLoadingAndExposesLoadFailure() = runTest {
    val artworkResult = CompletableDeferred<Artwork>()
    val delayedRepository =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(uid: ArtworkId): Artwork = artworkResult.await()
        }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            delayedRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )

    assertTrue(viewModel.uiState.value.isLoading)
    artworkResult.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(viewModel.uiState.value.hasLoadFailed)
    assertEquals(R.string.error_network, viewModel.uiState.value.loadErrorMessageResId)
    assertEquals(null, viewModel.uiState.value.artwork)
  }

  @Test
  fun retryArtwork_restartsLoadingAndDisplaysTheArtworkAfterRetry() = runTest {
    val firstResult = CompletableDeferred<Artwork>()
    val secondResult = CompletableDeferred<Artwork>()
    var requestCount = 0
    val delayedRepository =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(uid: ArtworkId): Artwork {
            requestCount++
            return if (requestCount == 1) firstResult.await() else secondResult.await()
          }
        }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            delayedRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    firstResult.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    viewModel.retryArtwork()
    assertTrue(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.hasLoadFailed)

    secondResult.complete(sampleArtwork)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(sampleArtwork, viewModel.uiState.value.artwork)
    assertFalse(viewModel.uiState.value.hasLoadFailed)
  }

  @Test
  fun setArtwork_whenNotSavedInRepository_setsIsSavedToFalse() = runTest {
    viewModel.setArtwork(sampleArtwork.uid)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertFalse(state.isSaved)
  }

  @Test
  fun toggleSaveArtwork_whenArtworkNotSaved_savesArtworkInRepositoryAndUpdatesState() = runTest {
    viewModel.setArtwork(sampleArtwork.uid)
    advanceUntilIdle()
    viewModel.toggleSaveArtwork()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertTrue(savedRepository.isArtworkSaved(sampleArtwork.uid))
  }

  @Test
  fun toggleSaveArtwork_whenArtworkAlreadySaved_removesArtworkFromRepositoryAndUpdatesState() =
      runTest {
        savedRepository.saveArtwork(sampleArtwork)
        viewModel.setArtwork(sampleArtwork.uid)
        advanceUntilIdle()

        viewModel.toggleSaveArtwork()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSaved)
        assertFalse(savedRepository.isArtworkSaved(sampleArtwork.uid))
      }

  @Test
  fun toggleNotification_whenSavingArtworkFails_doesNotEnableNotifications() = runTest {
    val artwork = locatedArtwork
    var saveCalls = 0
    val failingSavedRepository =
        object : SavedArtworksRepository by ArtworkRepositoryLocal() {
          override suspend fun saveArtwork(artwork: Artwork) {
            saveCalls++
            throw AppException.Network()
          }
        }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } just Runs
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            failingSavedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertEquals(1, saveCalls)
    assertFalse(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isNotificationActive)
    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
    coVerify(exactly = 0) { notificationManager.enable(any()) }
  }

  @Test
  fun toggleNotification_whenLimitReached_doesNotSaveArtwork() = runTest {
    val artwork = locatedArtwork
    var saveCalls = 0
    val countingSavedRepository =
        object : SavedArtworksRepository by ArtworkRepositoryLocal() {
          override suspend fun saveArtwork(artwork: Artwork) {
            saveCalls++
          }
        }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } throws
        AppException.NotificationLimitReached(100)
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            countingSavedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertEquals(0, saveCalls)
    assertFalse(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isNotificationActive)
    coVerify(exactly = 0) { notificationManager.enable(any()) }
  }

  @Test
  fun toggleNotification_whenArtworkIsNotLoaded_returnsWithoutStartingRegistration() {
    viewModel.toggleNotification()

    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleNotification_whileRegistrationIsInProgress_ignoresFurtherToggles() = runTest {
    val artwork = locatedArtwork
    val ensureResult = CompletableDeferred<Unit>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } coAnswers { ensureResult.await() }
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    runCurrent()
    viewModel.toggleNotification()
    runCurrent()

    assertTrue(viewModel.uiState.value.isNotificationRegistrationInProgress)
    coVerify(exactly = 1) { notificationManager.ensureCanEnable(artwork.uid) }

    ensureResult.complete(Unit)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
  }

  @Test
  fun toggleNotification_whileSavingArtwork_ignoresToggle() = runTest {
    val artwork = locatedArtwork
    val saveResult = CompletableDeferred<Unit>()
    val baseRepository = ArtworkRepositoryLocal()
    val delayedSavedRepository =
        object : SavedArtworksRepository by baseRepository {
          override suspend fun saveArtwork(artwork: Artwork) {
            saveResult.await()
            baseRepository.saveArtwork(artwork)
          }
        }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            delayedSavedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleSaveArtwork()
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaveInProgress)

    viewModel.toggleNotification()
    runCurrent()

    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    coVerify(exactly = 0) { notificationManager.ensureCanEnable(any()) }
    coVerify(exactly = 0) { notificationManager.enable(any()) }

    saveResult.complete(Unit)
    advanceUntilIdle()
  }

  @Test
  fun toggleNotification_withoutManager_showsUnknownErrorAndResetsProgress() = runTest {
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(R.string.error_unknown, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleNotification_withoutArtworkLocation_showsLocationErrorWithoutEnabling() = runTest {
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            wikiDataRepository,
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(
        R.string.error_notification_location_unavailable,
        viewModel.uiState.value.errorMessageResId,
    )
    coVerify(exactly = 0) { notificationManager.ensureCanEnable(any()) }
    coVerify(exactly = 0) { notificationManager.enable(any()) }
  }

  @Test
  fun toggleNotification_whenInactive_savesArtworkThenEnablesNotifications() = runTest {
    val artwork = locatedArtwork
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } just Runs
    coEvery { notificationManager.enable(artwork) } just Runs
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertTrue(savedRepository.isArtworkSaved(artwork.uid))
    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
    coVerify(exactly = 1) { notificationManager.ensureCanEnable(artwork.uid) }
    coVerify(exactly = 1) { notificationManager.enable(artwork) }
  }

  @Test
  fun toggleNotification_whenArtworkIsAlreadySaved_doesNotSaveItAgain() = runTest {
    val artwork = locatedArtwork
    val baseRepository = ArtworkRepositoryLocal()
    baseRepository.saveArtwork(artwork)
    var saveCalls = 0
    val countingSavedRepository =
        object : SavedArtworksRepository by baseRepository {
          override suspend fun saveArtwork(artwork: Artwork) {
            saveCalls++
            baseRepository.saveArtwork(artwork)
          }
        }
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } just Runs
    coEvery { notificationManager.enable(artwork) } just Runs
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            countingSavedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertEquals(0, saveCalls)
    assertTrue(viewModel.uiState.value.isSaved)
    coVerify(exactly = 1) { notificationManager.enable(artwork) }
  }

  @Test
  fun toggleNotification_whenActive_disablesNotifications() = runTest {
    val artwork = locatedArtwork
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns flowOf(setOf(artwork.uid))
    coEvery { notificationManager.disable(artwork.uid) } just Runs
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isNotificationActive)

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
    coVerify(exactly = 1) { notificationManager.disable(artwork.uid) }
    coVerify(exactly = 0) { notificationManager.ensureCanEnable(any()) }
  }

  @Test
  fun toggleNotification_whenEnableFails_showsErrorAndKeepsArtworkSaved() = runTest {
    val artwork = locatedArtwork
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.ensureCanEnable(artwork.uid) } just Runs
    coEvery { notificationManager.enable(artwork) } throws AppException.Network()
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertTrue(savedRepository.isArtworkSaved(artwork.uid))
    assertTrue(viewModel.uiState.value.isSaved)
    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleNotification_whenDisableFails_showsErrorAndResetsProgress() = runTest {
    val artwork = locatedArtwork
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns flowOf(setOf(artwork.uid))
    coEvery { notificationManager.disable(artwork.uid) } throws AppException.Network()
    viewModel =
        ArtworkScreenViewModel(
            artwork.uid,
            object : WikiDataRepository by wikiDataRepository {
              override suspend fun getArtwork(uid: ArtworkId) = artwork
            },
            savedRepository,
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
            notificationManager,
        )
    advanceUntilIdle()

    viewModel.toggleNotification()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isNotificationActive)
    assertFalse(viewModel.uiState.value.isNotificationRegistrationInProgress)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun setArtwork_whenArtworkHasNoName_tracksSavedStateByUid() = runTest {
    val untitledArtwork = sampleArtwork.copy(name = null)
    savedRepository.saveArtwork(untitledArtwork)

    viewModel.setArtwork(untitledArtwork.uid)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isSaved)

    viewModel.toggleSaveArtwork()
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isSaved)
    assertFalse(savedRepository.isArtworkSaved(untitledArtwork.uid))
  }

  @Test
  fun toggleSaveArtwork_whenCurrentArtworkIsNull_doesNothing() {
    viewModel.toggleSaveArtwork()

    assertFalse(viewModel.uiState.value.isSaved)
  }

  @Test
  fun setArtwork_whenRepositoryThrowsAppException_showsMappedError() = runTest {
    val invalidArtwork = sampleArtwork.copy(uid = "")

    viewModel.setArtwork(invalidArtwork.uid)
    advanceUntilIdle()

    assertEquals(null, viewModel.uiState.value.artwork)
    assertFalse(viewModel.uiState.value.isSaved)
    assertEquals(R.string.error_invalid_input, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun toggleSaveArtwork_whileSaveIsPending_ignoresFurtherToggles() = runTest {
    viewModel.setArtwork(sampleArtwork.uid)
    advanceUntilIdle()

    viewModel.toggleSaveArtwork()
    assertTrue(viewModel.uiState.value.isSaveInProgress)
    assertTrue(viewModel.uiState.value.isSaved)

    viewModel.toggleSaveArtwork()

    assertTrue(viewModel.uiState.value.isSaveInProgress)
    assertTrue(viewModel.uiState.value.isSaved)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaveInProgress)
    assertTrue(viewModel.uiState.value.isSaved)
    assertTrue(savedRepository.isArtworkSaved(sampleArtwork.uid))
  }

  @Test
  fun toggleSaveArtwork_whenRepositoryThrowsAppException_revertsStateAndShowsMappedError() =
      runTest {
        val failingSavedRepository =
            object : SavedArtworksRepository {
              override suspend fun isArtworkSaved(uid: ArtworkId): Boolean = false

              override suspend fun saveArtwork(artwork: Artwork) {
                throw AppException.InvalidInput("Simulated invalid artwork")
              }

              override suspend fun removeArtworkFromSaved(uid: ArtworkId) = Unit

              override suspend fun getSavedArtworks(): List<Artwork> = emptyList()

              override suspend fun getSavedArtwork(uid: ArtworkId): Artwork? = null

              override suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork? = null

              override suspend fun getCachedSavedArtworks(): List<Artwork> = emptyList()

              override suspend fun getSavedArtworksOf(userId: String): List<Artwork> = emptyList()

              override suspend fun saveArtworkAddress(uid: ArtworkId, address: String) = Unit
            }
        viewModel =
            ArtworkScreenViewModel(
                sampleArtwork.uid,
                wikiDataRepository,
                failingSavedRepository,
                addressRepository,
                FakeLocationProvider(),
                FakeAuthRepository(),
                SavedArtistsRepository(FakeUserRepository()),
            )

        advanceUntilIdle()
        viewModel.clearErrorMessage()

        viewModel.toggleSaveArtwork()
        assertTrue(viewModel.uiState.value.isSaveInProgress)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isSaved)
        assertFalse(viewModel.uiState.value.isSaveInProgress)
        assertEquals(R.string.error_invalid_input, viewModel.uiState.value.errorMessageResId)
      }

  /** Checks that the address of a located artwork is looked up from its coordinates and exposed. */
  @Test
  fun setArtwork_withLocation_exposesFoundAddress() = runTest {
    viewModel = located(addressRepository)
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        viewModel.uiState.value.addressState,
    )
    assertEquals(
        listOf(Coordinate(latitude = 48.8553, longitude = 2.3158)),
        addressRepository.requestedCoordinates,
    )
  }

  /** Checks that the artwork is displayed while its address is still being looked up. */
  @Test
  fun setArtwork_withLocation_exposesArtworkBeforeAddressIsFound() = runTest {
    val addressResult = CompletableDeferred<String>()
    viewModel = located(deferredAddressRepository(addressResult))
    advanceUntilIdle()

    assertEquals(locatedArtwork, viewModel.uiState.value.artwork)
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(ArtworkAddressState.Loading, viewModel.uiState.value.addressState)

    addressResult.complete("Rue de Varenne, Paris")
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found("Rue de Varenne, Paris"),
        viewModel.uiState.value.addressState,
    )
  }

  /** Checks that a failed address lookup only marks the address unavailable, not the artwork. */
  @Test
  fun setArtwork_whenAddressLookupFails_exposesUnavailableAndKeepsArtwork() = runTest {
    viewModel = located(FakeAddressRepository(error = AppException.Network()))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(ArtworkAddressState.Unavailable, state.addressState)
    assertEquals(locatedArtwork, state.artwork)
    assertFalse(state.hasLoadFailed)
    assertEquals(null, state.errorMessageResId)
  }

  /** Checks that an artwork without coordinates triggers no lookup and exposes no location. */
  @Test
  fun setArtwork_withoutLocation_exposesNoLocationWithoutLookup() = runTest {
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.NoLocation, viewModel.uiState.value.addressState)
    assertTrue(addressRepository.requestedCoordinates.isEmpty())
  }

  /** Checks that a late answer from a replaced lookup cannot overwrite the newer address. */
  @Test
  fun retryArtwork_ignoresAddressOfReplacedLookup() = runTest {
    val firstAddress = CompletableDeferred<String>()
    val secondAddress = CompletableDeferred<String>()
    var lookupCount = 0
    viewModel =
        located(
            object : AddressRepository {
              override suspend fun getAddress(coordinate: Coordinate): String {
                lookupCount++
                return if (lookupCount == 1) firstAddress.await() else secondAddress.await()
              }
            }
        )
    advanceUntilIdle()

    viewModel.retryArtwork()
    advanceUntilIdle()
    secondAddress.complete("New address")
    firstAddress.complete("Old address")
    advanceUntilIdle()

    assertEquals(2, lookupCount)
    assertEquals(
        ArtworkAddressState.Found("New address"),
        viewModel.uiState.value.addressState,
    )
  }

  /** Checks that a cached saved artwork is displayed without waiting for the network. */
  @Test
  fun setArtwork_whenSavedArtworkIsCached_showsItWithoutWaitingForNetwork() = runTest {
    val neverAnswers = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = neverAnswers)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertFalse(state.isLoading)
    assertTrue(state.isSaved)
    assertFalse(state.hasLoadFailed)
    neverAnswers.cancel()
  }

  /** Checks that a cached saved artwork is replaced by its up-to-date data once it arrives. */
  @Test
  fun setArtwork_whenCachedArtworkIsRefreshed_showsUpToDateData() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val updatedArtwork = sampleArtwork.copy(description = "Updated description")
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.complete(updatedArtwork)
    advanceUntilIdle()

    assertEquals(updatedArtwork, viewModel.uiState.value.artwork)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  /** Checks that a refresh moving the artwork looks up the address of its new coordinates. */
  @Test
  fun setArtwork_whenRefreshChangesLocation_looksUpNewAddress() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()
    assertEquals(ArtworkAddressState.NoLocation, viewModel.uiState.value.addressState)

    fresh.complete(sampleArtwork.copy(location = locatedArtwork.location))
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        viewModel.uiState.value.addressState,
    )
  }

  /** Checks that a failed refresh, e.g. offline, keeps the cached artwork on screen. */
  @Test
  fun setArtwork_whenRefreshFails_keepsCachedArtwork() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.completeExceptionally(AppException.Network())
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertTrue(state.isSaved)
    assertFalse(state.hasLoadFailed)
    assertEquals(null, state.errorMessageResId)
  }

  /**
   * Checks that a refresh failing with an unexpected exception, not an AppException, also keeps the
   * cached artwork on screen.
   */
  @Test
  fun setArtwork_whenRefreshFailsUnexpectedly_keepsCachedArtwork() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.completeExceptionally(IllegalStateException("Simulated unexpected failure"))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertTrue(state.isSaved)
    assertFalse(state.hasLoadFailed)
    assertEquals(null, state.errorMessageResId)
  }

  /** Checks that cancellation during refresh propagates without discarding the cached artwork. */
  @Test
  fun setArtwork_whenRefreshIsCancelled_keepsCachedArtworkWithoutReportingLoadFailure() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.cancel(CancellationException("Refresh cancelled"))
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertTrue(state.isSaved)
    assertFalse(state.isLoading)
    assertFalse(state.hasLoadFailed)
    assertEquals(null, state.loadErrorMessageResId)
    assertEquals(null, state.errorMessageResId)
  }

  /**
   * Checks that a refresh finding the cached artwork no longer saved (e.g. unsaved on another
   * device) turns the bookmark off and keeps the artwork on screen.
   */
  @Test
  fun setArtwork_whenRefreshFindsArtworkUnsaved_turnsBookmarkOff() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(sampleArtwork, state.artwork)
    assertFalse(state.isSaved)
    assertFalse(state.hasLoadFailed)
  }

  @Test
  fun setArtwork_whenRefreshFindsArtworkUnsavedAndNotifying_disablesNotifications() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.isNotifying(sampleArtwork.uid) } returns true
    coEvery { notificationManager.disable(sampleArtwork.uid) } just Runs
    viewModel =
        cacheFirst(
            cached = sampleArtwork,
            fresh = fresh,
            notificationManager = notificationManager,
        )
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
    coVerify(exactly = 1) { notificationManager.isNotifying(sampleArtwork.uid) }
    coVerify(exactly = 1) { notificationManager.disable(sampleArtwork.uid) }
  }

  @Test
  fun setArtwork_whenDisablingNotificationsFailsWithAppException_reportsItsMessage() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.isNotifying(sampleArtwork.uid) } returns true
    coEvery { notificationManager.disable(sampleArtwork.uid) } throws AppException.Network()
    viewModel =
        cacheFirst(
            cached = sampleArtwork,
            fresh = fresh,
            notificationManager = notificationManager,
        )
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    assertEquals(R.string.error_network, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun setArtwork_whenDisablingNotificationsFailsUnexpectedly_reportsUnknownMessage() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.isNotifying(sampleArtwork.uid) } returns true
    coEvery { notificationManager.disable(sampleArtwork.uid) } throws
        IllegalStateException("Disable failed")
    viewModel =
        cacheFirst(
            cached = sampleArtwork,
            fresh = fresh,
            notificationManager = notificationManager,
        )
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    assertEquals(R.string.error_unknown, viewModel.uiState.value.errorMessageResId)
  }

  @Test
  fun setArtwork_whenNotificationStatusIsFalse_doesNotDisableNotifications() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.isNotifying(sampleArtwork.uid) } returns false
    viewModel =
        cacheFirst(
            cached = sampleArtwork,
            fresh = fresh,
            notificationManager = notificationManager,
        )
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isSaved)
    coVerify(exactly = 1) { notificationManager.isNotifying(sampleArtwork.uid) }
    coVerify(exactly = 0) { notificationManager.disable(any()) }
  }

  @Test
  fun setArtwork_whenDisablingNotificationsIsCancelled_doesNotReportFailure() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val notificationManager = mockk<ArtworkNotificationManager>()
    every { notificationManager.notifyingArtworkIds } returns emptyFlow()
    coEvery { notificationManager.isNotifying(sampleArtwork.uid) } returns true
    coEvery { notificationManager.disable(sampleArtwork.uid) } throws
        CancellationException("Disable cancelled")
    viewModel =
        cacheFirst(
            cached = sampleArtwork,
            fresh = fresh,
            notificationManager = notificationManager,
        )
    advanceUntilIdle()

    fresh.complete(null)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    assertEquals(null, viewModel.uiState.value.errorMessageResId)
    coVerify(exactly = 1) { notificationManager.disable(sampleArtwork.uid) }
  }

  /**
   * Checks that a refresh finding the artwork unsaved leaves the bookmark alone while the user is
   * saving it again, since the user's own change wins.
   */
  @Test
  fun setArtwork_whenRefreshFindsArtworkUnsavedDuringSave_leavesBookmarkOn() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val save = CompletableDeferred<Unit>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh, pendingSave = save)
    advanceUntilIdle()
    viewModel.toggleSaveArtwork() // Unsave, answers right away
    advanceUntilIdle()
    viewModel.toggleSaveArtwork() // Save again, still in progress
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isSaveInProgress)

    fresh.complete(null)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isSaved)
    save.complete(Unit)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isSaveInProgress)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  /** Checks that a saved artwork missing from the cache is loaded with a regular read. */
  @Test
  fun setArtwork_whenSavedArtworkIsNotCached_loadsItFromRepository() = runTest {
    viewModel = cacheFirst(cached = null, fresh = CompletableDeferred(sampleArtwork))
    advanceUntilIdle()

    assertEquals(sampleArtwork, viewModel.uiState.value.artwork)
    assertTrue(viewModel.uiState.value.isSaved)
  }

  /** Checks that a saved artwork neither cached nor reachable offline shows the load error. */
  @Test
  fun setArtwork_whenNotCachedAndOffline_showsLoadError() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    fresh.completeExceptionally(AppException.Network())
    viewModel = cacheFirst(cached = null, fresh = fresh)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(null, state.artwork)
    assertTrue(state.hasLoadFailed)
    assertEquals(R.string.error_network, state.loadErrorMessageResId)
  }

  /** Checks that an artwork that is not saved is still loaded from Wikidata. */
  @Test
  fun setArtwork_whenArtworkIsNotSaved_loadsItFromWikiData() = runTest {
    val wikiDataArtwork = sampleArtwork.copy(description = "From Wikidata")
    val countingWikiData =
        object : WikiDataRepository by wikiDataRepository {
          var requests = 0

          override suspend fun getArtwork(uid: ArtworkId): Artwork {
            requests++
            return wikiDataArtwork
          }
        }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            countingWikiData,
            // A bare CompletableDeferred(null) would pick the parent-job overload and never
            // complete, so the null answer is completed explicitly.
            CacheFirstSavedRepository(
                cached = null,
                fresh = CompletableDeferred<Artwork?>().apply { complete(null) },
            ),
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    assertEquals(1, countingWikiData.requests)
    assertEquals(wikiDataArtwork, viewModel.uiState.value.artwork)
    assertFalse(viewModel.uiState.value.isSaved)
  }

  /** Checks that an artwork neither saved nor found on Wikidata shows the not-found load error. */
  @Test
  fun setArtwork_whenWikiDataReturnsNull_showsNotFoundError() = runTest {
    val emptyWikiData =
        object : WikiDataRepository by wikiDataRepository {
          override suspend fun getArtwork(qid: ArtworkId): Artwork? = null
        }
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            emptyWikiData,
            CacheFirstSavedRepository(
                cached = null,
                fresh = CompletableDeferred<Artwork?>().apply { complete(null) },
            ),
            addressRepository,
            FakeLocationProvider(),
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(null, state.artwork)
    assertFalse(state.isLoading)
    assertTrue(state.hasLoadFailed)
    assertEquals(R.string.error_not_found, state.loadErrorMessageResId)
  }

  /**
   * Checks that the distance from the user to a located artwork is computed from both positions.
   */
  @Test
  fun setArtwork_withLocation_exposesDistanceFromUser() = runTest {
    viewModel = located(locationProvider = FakeLocationProvider(providedLocation = userLocation))
    advanceUntilIdle()

    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)
  }

  /**
   * Checks that the distance is exposed as loading, not as unavailable, while the user location is
   * still being read, and becomes found once it answers.
   */
  @Test
  fun setArtwork_withLocation_exposesLoadingDistanceUntilUserLocationAnswers() = runTest {
    val userResult = CompletableDeferred<UserLocation>()
    viewModel = located(locationProvider = DeferredLocationProvider(listOf(userResult)))
    advanceUntilIdle()

    assertEquals(locatedArtwork, viewModel.uiState.value.artwork)
    assertEquals(ArtworkDistanceState.Loading, viewModel.uiState.value.distanceState)

    userResult.complete(userLocation)
    advanceUntilIdle()

    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)
  }

  /** Checks that the user location is read once when a located artwork is displayed. */
  @Test
  fun setArtwork_withLocation_readsUserLocationOnce() = runTest {
    val countingProvider = CountingLocationProvider(userLocation)
    viewModel = located(locationProvider = countingProvider)
    advanceUntilIdle()

    assertEquals(1, countingProvider.requests)
  }

  /**
   * Checks that an artwork without coordinates exposes no location for the distance and does not
   * ask for the user location.
   */
  @Test
  fun setArtwork_withoutLocation_exposesNoLocationDistance() = runTest {
    val countingProvider = CountingLocationProvider(userLocation)
    viewModel =
        ArtworkScreenViewModel(
            sampleArtwork.uid,
            wikiDataRepository,
            savedRepository,
            addressRepository,
            countingProvider,
            FakeAuthRepository(),
            SavedArtistsRepository(FakeUserRepository()),
        )
    advanceUntilIdle()

    assertEquals(sampleArtwork, viewModel.uiState.value.artwork)
    assertEquals(ArtworkDistanceState.NoLocation, viewModel.uiState.value.distanceState)
    assertEquals(0, countingProvider.requests)
  }

  /**
   * Checks that a missing location permission marks the distance unavailable without failing the
   * screen, which still shows the artwork.
   */
  @Test
  fun setArtwork_whenLocationPermissionIsMissing_exposesUnavailableDistanceAndKeepsArtwork() =
      runTest {
        viewModel =
            located(
                locationProvider = FakeLocationProvider(errorType = AppException.PermissionsError())
            )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ArtworkDistanceState.Unavailable, state.distanceState)
        assertEquals(locatedArtwork, state.artwork)
        assertFalse(state.isLoading)
        assertFalse(state.hasLoadFailed)
        assertEquals(null, state.errorMessageResId)
      }

  /** Checks that an unavailable user location marks the distance unavailable without failing. */
  @Test
  fun setArtwork_whenUserLocationIsUnavailable_exposesUnavailableDistanceAndKeepsArtwork() =
      runTest {
        viewModel =
            located(
                locationProvider =
                    FakeLocationProvider(errorType = AppException.UserLocationError())
            )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ArtworkDistanceState.Unavailable, state.distanceState)
        assertEquals(locatedArtwork, state.artwork)
        assertFalse(state.hasLoadFailed)
        assertEquals(null, state.errorMessageResId)
      }

  /**
   * Checks that an unexpected failure reading the user location marks the distance unavailable
   * without failing the screen.
   */
  @Test
  fun setArtwork_whenUserLocationFailsUnexpectedly_exposesUnavailableDistanceAndKeepsArtwork() =
      runTest {
        viewModel =
            located(
                locationProvider =
                    FakeLocationProvider(errorType = IllegalStateException("Simulated failure"))
            )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ArtworkDistanceState.Unavailable, state.distanceState)
        assertEquals(locatedArtwork, state.artwork)
        assertFalse(state.hasLoadFailed)
        assertEquals(null, state.errorMessageResId)
      }

  /** Checks that a finite distance is exposed as found, with its value. */
  @Test
  fun distanceStateOf_withFiniteDistance_returnsFound() {
    assertEquals(ArtworkDistanceState.Found(413_336.0), distanceStateOf(413_336.0))
  }

  /**
   * Checks that a NaN distance, as some near-antipodal points give, is exposed as unavailable
   * instead of reaching the screen, which would crash rounding it. NaN is passed directly because
   * which coordinates give NaN depends on the floating-point results of the machine.
   */
  @Test
  fun distanceStateOf_withNaN_returnsUnavailable() {
    assertEquals(ArtworkDistanceState.Unavailable, distanceStateOf(Double.NaN))
  }

  /** Checks that an infinite distance is exposed as unavailable, since it cannot be rounded. */
  @Test
  fun distanceStateOf_withInfiniteDistance_returnsUnavailable() {
    assertEquals(ArtworkDistanceState.Unavailable, distanceStateOf(Double.POSITIVE_INFINITY))
  }

  /**
   * Checks that a slow user location from a replaced load, answering after the retry, cannot
   * overwrite the distance computed by the retry.
   */
  @Test
  fun retryArtwork_ignoresDistanceOfReplacedComputation() = runTest {
    val firstUser = CompletableDeferred<UserLocation>()
    val secondUser = CompletableDeferred(userLocation)
    // About 50 km from Lausanne, so its distance cannot be mistaken for the expected one.
    val staleUser = UserLocation(latitude = 46.2044, longitude = 6.1432)
    val provider = DeferredLocationProvider(listOf(firstUser, secondUser))
    viewModel = located(locationProvider = provider)
    advanceUntilIdle()

    viewModel.retryArtwork()
    advanceUntilIdle()
    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)

    firstUser.complete(staleUser)
    advanceUntilIdle()

    assertEquals(2, provider.requests)
    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)
  }

  /** Checks that a refresh moving the cached artwork recomputes its distance from the user. */
  @Test
  fun setArtwork_whenRefreshChangesLocation_recomputesDistance() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val provider = FakeLocationProvider(providedLocation = userLocation)
    viewModel = cacheFirst(cached = locatedArtwork, fresh = fresh, locationProvider = provider)
    advanceUntilIdle()
    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)

    val movedArtwork =
        locatedArtwork.copy(
            location = Location(longitude = 6.6323, latitude = 46.5300, name = null)
        )
    fresh.complete(movedArtwork)
    advanceUntilIdle()

    assertDistanceFound(expectedDistanceTo(movedArtwork), viewModel.uiState.value.distanceState)
  }

  /**
   * Checks that a refresh removing the location of the cached artwork exposes no location for the
   * distance.
   */
  @Test
  fun setArtwork_whenRefreshRemovesLocation_exposesNoLocationDistance() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val provider = FakeLocationProvider(providedLocation = userLocation)
    viewModel = cacheFirst(cached = locatedArtwork, fresh = fresh, locationProvider = provider)
    advanceUntilIdle()
    assertDistanceFound(expectedDistanceTo(locatedArtwork), viewModel.uiState.value.distanceState)

    fresh.complete(locatedArtwork.copy(location = null))
    advanceUntilIdle()

    assertEquals(ArtworkDistanceState.NoLocation, viewModel.uiState.value.distanceState)
  }

  /** Checks that a saved artwork with a stored address shows it without looking it up again. */
  @Test
  fun setArtwork_whenSavedArtworkHasStoredAddress_showsItWithoutLookup() = runTest {
    savedRepository.saveArtwork(locatedArtwork.copy(address = STORED_ADDRESS))
    viewModel = located(addressRepository)
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.Found(STORED_ADDRESS), viewModel.uiState.value.addressState)
    assertTrue(addressRepository.requestedCoordinates.isEmpty())
  }

  /**
   * Checks that the stored address of a saved artwork is shown offline, when neither the address
   * lookup nor the refresh of the saved artwork can answer.
   */
  @Test
  fun setArtwork_whenOffline_showsStoredAddressOfSavedArtwork() = runTest {
    val neverAnswers = CompletableDeferred<Artwork?>()
    viewModel =
        cacheFirst(
            cached = locatedArtwork.copy(address = STORED_ADDRESS),
            fresh = neverAnswers,
            addressRepository = FakeAddressRepository(error = AppException.Network()),
        )
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.Found(STORED_ADDRESS), viewModel.uiState.value.addressState)
    neverAnswers.cancel()
  }

  /**
   * Checks that a saved artwork without a stored address, e.g. saved before addresses were stored,
   * gets its address looked up and then stored.
   */
  @Test
  fun setArtwork_whenSavedArtworkHasNoAddress_looksItUpAndStoresIt() = runTest {
    savedRepository.saveArtwork(locatedArtwork)
    viewModel = located(addressRepository)
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        viewModel.uiState.value.addressState,
    )
    assertEquals(
        FakeAddressRepository.DEFAULT_ADDRESS,
        savedRepository.getSavedArtwork(locatedArtwork.uid)?.address,
    )
  }

  /**
   * Checks that a blank stored address is not shown: the address is looked up again and replaces
   * the blank one.
   */
  @Test
  fun setArtwork_whenStoredAddressIsBlank_looksItUpAndStoresIt() = runTest {
    savedRepository.saveArtwork(locatedArtwork.copy(address = " "))
    viewModel = located(addressRepository)
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        viewModel.uiState.value.addressState,
    )
    assertEquals(
        FakeAddressRepository.DEFAULT_ADDRESS,
        savedRepository.getSavedArtwork(locatedArtwork.uid)?.address,
    )
  }

  /** Checks that a failed address lookup for a saved artwork stores no address. */
  @Test
  fun setArtwork_whenAddressLookupFailsForSavedArtwork_storesNoAddress() = runTest {
    savedRepository.saveArtwork(locatedArtwork)
    val recording = AddressRecordingSavedRepository(savedRepository)
    viewModel =
        located(
            FakeAddressRepository(error = AppException.Network()),
            savedArtworksRepository = recording,
        )
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.Unavailable, viewModel.uiState.value.addressState)
    assertTrue(recording.storedAddresses.isEmpty())
    assertNull(savedRepository.getSavedArtwork(locatedArtwork.uid)?.address)
  }

  /** Checks that the address of an artwork that is not saved is looked up but not stored. */
  @Test
  fun setArtwork_whenArtworkIsNotSaved_looksUpAddressWithoutStoringIt() = runTest {
    val recording = AddressRecordingSavedRepository(savedRepository)
    viewModel = located(addressRepository, savedArtworksRepository = recording)
    advanceUntilIdle()

    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        viewModel.uiState.value.addressState,
    )
    assertEquals(1, addressRepository.requestedCoordinates.size)
    assertTrue(recording.storedAddresses.isEmpty())
    assertTrue(savedRepository.getSavedArtworks().isEmpty())
  }

  /** Checks that saving an artwork whose address was found stores the address with it. */
  @Test
  fun toggleSaveArtwork_afterAddressIsFound_savesArtworkWithAddress() = runTest {
    viewModel = located(addressRepository)
    advanceUntilIdle()

    viewModel.toggleSaveArtwork()
    advanceUntilIdle()

    assertEquals(
        FakeAddressRepository.DEFAULT_ADDRESS,
        savedRepository.getSavedArtwork(locatedArtwork.uid)?.address,
    )
  }

  /** Checks that an artwork saved before its address was found gets it stored once found. */
  @Test
  fun toggleSaveArtwork_beforeAddressIsFound_storesAddressOnceFound() = runTest {
    val addressResult = CompletableDeferred<String>()
    viewModel = located(deferredAddressRepository(addressResult))
    advanceUntilIdle()

    viewModel.toggleSaveArtwork()
    advanceUntilIdle()
    assertTrue(savedRepository.isArtworkSaved(locatedArtwork.uid))

    addressResult.complete(STORED_ADDRESS)
    advanceUntilIdle()

    assertEquals(STORED_ADDRESS, savedRepository.getSavedArtwork(locatedArtwork.uid)?.address)
  }

  /** Checks that unsaving an artwork before its address is found stores no address. */
  @Test
  fun toggleSaveArtwork_unsavingBeforeAddressIsFound_storesNoAddress() = runTest {
    savedRepository.saveArtwork(locatedArtwork)
    val addressResult = CompletableDeferred<String>()
    val recording = AddressRecordingSavedRepository(savedRepository)
    viewModel = located(deferredAddressRepository(addressResult), recording)
    advanceUntilIdle()

    viewModel.toggleSaveArtwork()
    advanceUntilIdle()
    addressResult.complete(STORED_ADDRESS)
    advanceUntilIdle()

    assertFalse(savedRepository.isArtworkSaved(locatedArtwork.uid))
    assertTrue(recording.storedAddresses.isEmpty())
  }

  /**
   * Checks that failing to store the address of a saved artwork keeps the found address and the
   * artwork on screen, without showing an error.
   */
  @Test
  fun setArtwork_whenStoringAddressFails_keepsFoundAddressWithoutError() = runTest {
    savedRepository.saveArtwork(locatedArtwork)
    val failing =
        AddressRecordingSavedRepository(savedRepository, addressFailure = AppException.Network())
    viewModel = located(addressRepository, failing)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(
        listOf(locatedArtwork.uid to FakeAddressRepository.DEFAULT_ADDRESS),
        failing.storedAddresses,
    )
    assertEquals(
        ArtworkAddressState.Found(FakeAddressRepository.DEFAULT_ADDRESS),
        state.addressState,
    )
    assertEquals(locatedArtwork.uid, state.artwork?.uid)
    assertFalse(state.hasLoadFailed)
    assertEquals(null, state.errorMessageResId)
  }

  /**
   * Checks that a refresh bringing an address stored since the cached copy, e.g. from another
   * device, shows it even though the lookup failed.
   */
  @Test
  fun setArtwork_whenRefreshBringsStoredAddress_showsIt() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    val failingLookup = FakeAddressRepository(error = AppException.Network())
    viewModel =
        cacheFirst(cached = locatedArtwork, fresh = fresh, addressRepository = failingLookup)
    advanceUntilIdle()
    assertEquals(ArtworkAddressState.Unavailable, viewModel.uiState.value.addressState)

    fresh.complete(locatedArtwork.copy(address = STORED_ADDRESS))
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.Found(STORED_ADDRESS), viewModel.uiState.value.addressState)
    assertEquals(1, failingLookup.requestedCoordinates.size)
  }

  /**
   * Checks that a refresh moving the artwork and bringing its stored address shows that address
   * without looking it up.
   */
  @Test
  fun setArtwork_whenRefreshChangesLocationWithStoredAddress_showsItWithoutLookup() = runTest {
    val fresh = CompletableDeferred<Artwork?>()
    viewModel = cacheFirst(cached = sampleArtwork, fresh = fresh)
    advanceUntilIdle()

    fresh.complete(sampleArtwork.copy(location = locatedArtwork.location, address = STORED_ADDRESS))
    advanceUntilIdle()

    assertEquals(ArtworkAddressState.Found(STORED_ADDRESS), viewModel.uiState.value.addressState)
    assertTrue(addressRepository.requestedCoordinates.isEmpty())
  }

  /**
   * Asserts that [state] is a found distance of [expectedMeters], up to floating-point noise.
   *
   * @param expectedMeters the expected distance in meters
   * @param state the distance state exposed by the ViewModel
   */
  private fun assertDistanceFound(expectedMeters: Double, state: ArtworkDistanceState) {
    assertTrue("Expected a found distance but was $state", state is ArtworkDistanceState.Found)
    assertEquals(
        expectedMeters,
        (state as ArtworkDistanceState.Found).meters,
        DISTANCE_DELTA_METERS,
    )
  }

  private fun expectedDistanceTo(artwork: Artwork): Double {
    val location = checkNotNull(artwork.location)
    return distanceMeters(
        Coordinate(latitude = userLocation.latitude, longitude = userLocation.longitude),
        Coordinate(latitude = location.latitude, longitude = location.longitude),
    )
  }

  /** Location provider answering [location] and counting how many times it was asked. */
  private class CountingLocationProvider(private val location: UserLocation) :
      LocationProvider by FakeLocationProvider() {
    var requests = 0
      private set

    override suspend fun getUserLocation(): UserLocation {
      requests++
      return location
    }
  }

  /**
   * Location provider whose n-th read of the user location answers only when the test completes the
   * n-th element of [answers], to simulate a slow GPS fix. Location updates come from
   * [FakeLocationProvider].
   */
  private class DeferredLocationProvider(
      private val answers: List<CompletableDeferred<UserLocation>>
  ) : LocationProvider by FakeLocationProvider() {
    var requests = 0
      private set

    override suspend fun getUserLocation(): UserLocation = answers[requests++].await()
  }

  private fun cacheFirst(
      cached: Artwork?,
      fresh: CompletableDeferred<Artwork?>,
      pendingSave: CompletableDeferred<Unit>? = null,
      locationProvider: LocationProvider = FakeLocationProvider(),
      addressRepository: AddressRepository = this.addressRepository,
      notificationManager: ArtworkNotificationManager? = null,
  ): ArtworkScreenViewModel =
      ArtworkScreenViewModel(
          sampleArtwork.uid,
          wikiDataRepository,
          CacheFirstSavedRepository(cached, fresh, pendingSave),
          addressRepository,
          locationProvider,
          FakeAuthRepository(),
          SavedArtistsRepository(FakeUserRepository()),
          notificationManager,
      )

  /**
   * Saved-artworks repository whose cached copy is fixed and whose up-to-date read answers only
   * when the test completes [fresh], to simulate a slow or offline network. When [pendingSave] is
   * set, saving suspends until the test completes it; unsaving always succeeds right away.
   */
  private class CacheFirstSavedRepository(
      private val cached: Artwork?,
      private val fresh: CompletableDeferred<Artwork?>,
      private val pendingSave: CompletableDeferred<Unit>? = null,
  ) : SavedArtworksRepository by ArtworkRepositoryLocal() {
    override suspend fun getCachedSavedArtwork(uid: ArtworkId): Artwork? = cached

    override suspend fun getSavedArtwork(uid: ArtworkId): Artwork? = fresh.await()

    override suspend fun saveArtwork(artwork: Artwork) {
      pendingSave?.await()
    }

    override suspend fun removeArtworkFromSaved(uid: ArtworkId) = Unit
  }

  private fun located(
      addressRepository: AddressRepository = FakeAddressRepository(),
      savedArtworksRepository: SavedArtworksRepository = savedRepository,
      locationProvider: LocationProvider = FakeLocationProvider(),
  ): ArtworkScreenViewModel {
    ArtworkRepositoryProvider.populateAPI(listOf(locatedArtwork))
    return ArtworkScreenViewModel(
        locatedArtwork.uid,
        wikiDataRepository,
        savedArtworksRepository,
        addressRepository,
        locationProvider,
        FakeAuthRepository(),
        SavedArtistsRepository(FakeUserRepository()),
    )
  }

  private fun artistSaveViewModel(
      authRepository: FakeAuthRepository,
      userRepository: UserRepository,
      artworkRepository: WikiDataRepository = wikiDataRepository,
  ): ArtworkScreenViewModel =
      ArtworkScreenViewModel(
          sampleArtwork.uid,
          artworkRepository,
          savedRepository,
          addressRepository,
          FakeLocationProvider(),
          authRepository,
          SavedArtistsRepository(userRepository),
      )

  /**
   * Returns an address repository whose lookups answer only when the test completes [result], to
   * simulate a slow network.
   */
  private fun deferredAddressRepository(result: CompletableDeferred<String>): AddressRepository =
      object : AddressRepository {
        override suspend fun getAddress(coordinate: Coordinate): String = result.await()
      }

  /**
   * Saved-artworks repository recording every address it is asked to store, then storing it in
   * [delegate], or throwing [addressFailure] instead when it is set.
   */
  private class AddressRecordingSavedRepository(
      private val delegate: SavedArtworksRepository,
      private val addressFailure: AppException? = null,
  ) : SavedArtworksRepository by delegate {
    /** Artwork identifiers and addresses received so far, in call order. */
    val storedAddresses = mutableListOf<Pair<ArtworkId, String>>()

    override suspend fun saveArtworkAddress(uid: ArtworkId, address: String) {
      storedAddresses += uid to address
      addressFailure?.let { throw it }
      delegate.saveArtworkAddress(uid, address)
    }
  }

  private companion object {
    // The haversine result is deterministic; the delta only absorbs floating-point noise.
    const val DISTANCE_DELTA_METERS = 0.01

    // Differs from FakeAddressRepository.DEFAULT_ADDRESS, so a stored address cannot be mistaken
    // for one looked up again.
    const val STORED_ADDRESS = "Rue de Varenne, Paris"
  }
}
