package cm.aptoide.pt.campaigns.presentation

import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart.UNDISPATCHED
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-1005: "Check now" and the Rewards tab's poll ask the backend again through one request at
// a time, and a failed check leaves what the tab shows.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEAppMissionsViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  private class FakeRepository(
    val first: PaEMissions,
  ) : PaEMissionsRepository {
    var fetches = 0
    var answer = CompletableDeferred<Result<PaEMissions>>()

    override suspend fun getCampaignMissions(
      packageName: String,
      forceRefresh: Boolean,
    ): Result<PaEMissions> {
      fetches++
      return answer.await()
    }

    override suspend fun getEventMissions(): Result<List<PaEMission>> = Result.success(emptyList())

    /** What the next observation answers; the first by default. */
    var observed: Flow<Result<PaEMissions>> = flowOf(Result.success(first))

    override fun observeCampaignMissions(packageName: String): Flow<Result<PaEMissions>> = observed

    override suspend fun getCachedMissions(packageName: String): PaEMissions? = null

    override suspend fun markMissionAsCompleted(packageName: String, missionTitle: String) = Unit
  }

  private fun missions(status: PaEAttributionStatus) = PaEMissions(
    checkpoints = emptyList(),
    missions = emptyList(),
    attribution = PaEAttribution(status),
  )

  @Test
  fun `Two checks at once send one request and both get its answer`() = coScenario {
    m Given "the tab showing a waiting install"
    val repository = FakeRepository(missions(PaEAttributionStatus.NOT_STARTED))
    val viewModel = PaEAppMissionsViewModel("com.game", repository)

    m When "two checks start before the first answers, and the backend confirms"
    val (first, second) = coroutineScope {
      val a = async(start = UNDISPATCHED) { viewModel.refresh() }
      val b = async(start = UNDISPATCHED) { viewModel.refresh() }
      repository.answer.complete(Result.success(missions(PaEAttributionStatus.ACTIVE)))
      a.await() to b.await()
    }

    m Then "one request went, both got the confirmation, and the tab shows it"
    assertEquals(1, repository.fetches)
    assertEquals(PaEAttributionStatus.ACTIVE, first.getOrThrow().attribution?.status)
    assertEquals(PaEAttributionStatus.ACTIVE, second.getOrThrow().attribution?.status)
    val shown = viewModel.uiState.value as PaEMissionsUiState.Idle
    assertEquals(PaEAttributionStatus.ACTIVE, shown.paeMissions.attribution?.status)
  }

  @Test
  fun `A failed check keeps what the tab shows`() = coScenario {
    m Given "the tab showing a waiting install"
    val repository = FakeRepository(missions(PaEAttributionStatus.NOT_STARTED))
    val viewModel = PaEAppMissionsViewModel("com.game", repository)

    m When "a check fails"
    repository.answer.complete(Result.failure(IOException("offline")))
    val result = viewModel.refresh()

    m Then "the failure is returned and the waiting install still shows"
    assertTrue(result.isFailure)
    val shown = viewModel.uiState.value as PaEMissionsUiState.Idle
    assertEquals(PaEAttributionStatus.NOT_STARTED, shown.paeMissions.attribution?.status)
  }

  @Test
  fun `A check after the last one ended sends a new request`() = coScenario {
    m Given "a check that ended"
    val repository = FakeRepository(missions(PaEAttributionStatus.NOT_STARTED))
    val viewModel = PaEAppMissionsViewModel("com.game", repository)
    repository.answer.complete(Result.success(missions(PaEAttributionStatus.NOT_STARTED)))
    viewModel.refresh()

    m When "another check starts"
    viewModel.refresh()

    m Then "it asks the backend again"
    assertEquals(2, repository.fetches)
  }

  // AND-1013 (C9): the tab is never a blank area; each failure has a Retry that leaves it.

  @Test
  fun `The tab loads, then shows the missions`() = coScenario {
    m Given "the missions request still running"
    val repository = FakeRepository(missions(PaEAttributionStatus.ACTIVE))
    val answer = CompletableDeferred<Result<PaEMissions>>()
    repository.observed = flow { emit(answer.await()) }

    m When "the tab opens"
    val viewModel = PaEAppMissionsViewModel("com.game", repository)

    m Then "the tab is loading"
    assertEquals(PaEMissionsUiState.Loading, viewModel.uiState.value)

    m And "the missions are shown once they arrive"
    answer.complete(Result.success(missions(PaEAttributionStatus.ACTIVE)))
    assertTrue(viewModel.uiState.value is PaEMissionsUiState.Idle)
  }

  @Test
  fun `A request failing for lack of network, with no cache, is no connection`() =
    assertTabShows(IOException("offline"), PaEMissionsUiState.NoConnection)

  @Test
  fun `A request failing otherwise, with no cache, is an error`() =
    assertTabShows(IllegalStateException(), PaEMissionsUiState.Error)

  @Test
  fun `Retry leaves no connection`() =
    assertRetryLoads(IOException("offline"), PaEMissionsUiState.NoConnection)

  @Test
  fun `Retry leaves an error`() =
    assertRetryLoads(IllegalStateException(), PaEMissionsUiState.Error)

  @Test
  fun `A failed reload keeps the missions shown`() = coScenario {
    m Given "a tab showing missions"
    val repository = FakeRepository(missions(PaEAttributionStatus.ACTIVE))
    val viewModel = PaEAppMissionsViewModel("com.game", repository)

    m When "a reload on resume fails"
    repository.observed = flowOf(Result.failure(IOException("offline")))
    viewModel.reload()

    m Then "the missions stay"
    assertEquals(
      PaEMissionsUiState.Idle(missions(PaEAttributionStatus.ACTIVE)),
      viewModel.uiState.value
    )
  }

  private fun failingRepository(failure: Throwable) =
    FakeRepository(missions(PaEAttributionStatus.ACTIVE)).apply {
      observed = flowOf(Result.failure(failure))
    }

  private fun assertTabShows(failure: Throwable, expected: PaEMissionsUiState) = coScenario {
    m Given "the missions request failing with $failure and nothing cached"
    val repository = failingRepository(failure)

    m When "the tab opens"
    val viewModel = PaEAppMissionsViewModel("com.game", repository)

    m Then "the tab shows $expected"
    assertEquals(expected, viewModel.uiState.value)
  }

  private fun assertRetryLoads(failure: Throwable, failed: PaEMissionsUiState) = coScenario {
    m Given "a tab that failed with $failure"
    val repository = failingRepository(failure)
    val viewModel = PaEAppMissionsViewModel("com.game", repository)
    assertEquals(failed, viewModel.uiState.value)

    m When "Retry is tapped while the backend has not answered yet"
    val answer = CompletableDeferred<Result<PaEMissions>>()
    repository.observed = flow { emit(answer.await()) }
    viewModel.reload()

    m Then "the tab is loading"
    assertEquals(PaEMissionsUiState.Loading, viewModel.uiState.value)

    m And "the missions are shown once they arrive"
    answer.complete(Result.success(missions(PaEAttributionStatus.ACTIVE)))
    assertTrue(viewModel.uiState.value is PaEMissionsUiState.Idle)
  }
}
