package cm.aptoide.pt.campaigns.presentation

import cm.aptoide.pt.campaigns.data.PaECampaignsRepository
import cm.aptoide.pt.campaigns.domain.PaEApp
import cm.aptoide.pt.campaigns.domain.PaEBundle
import cm.aptoide.pt.campaigns.domain.PaEBundles
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-1013 (C9): the hub's games list is never a blank area; each failure has a Retry that
// leaves it.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEBundlesViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  private class FakeRepository : PaECampaignsRepository {
    var answer = CompletableDeferred<Result<PaEBundles>>()

    override suspend fun getCampaigns(): Result<PaEBundles> = answer.await()

    override suspend fun getAvailablePackages(): Result<Set<String>> =
      Result.success(emptySet())

    override suspend fun getCachedApp(packageName: String): Result<PaEApp?> =
      Result.success(null)

    fun answerNext(result: Result<PaEBundles>) {
      answer = CompletableDeferred(result)
    }
  }

  private val game = PaEApp(
    packageName = "com.game",
    icon = "",
    graphic = "",
    name = "Game",
    uname = "game",
    progress = null,
  )

  private val bundles = PaEBundles(
    keepPlaying = PaEBundle(title = "Keep playing", apps = listOf(game)),
    trending = PaEBundle(title = "Trending", apps = emptyList()),
  )

  @Test
  fun `The list loads, then shows the games`() = coScenario {
    m Given "the campaigns request still running"
    val repository = FakeRepository()

    m When "the hub opens"
    val viewModel = PaEBundlesViewModel(repository)

    m Then "the list is loading"
    assertEquals(PaEBundlesUiState.Loading, viewModel.uiState.value)

    m And "the games are shown once they arrive"
    repository.answer.complete(Result.success(bundles))
    assertEquals(PaEBundlesUiState.Idle(bundles), viewModel.uiState.value)
  }

  @Test
  fun `An answer whose sections have no apps is empty`() = assertListShows(
    answer = Result.success(
      PaEBundles(
        keepPlaying = PaEBundle(title = "Keep playing", apps = emptyList()),
        trending = null,
      )
    ),
    expected = PaEBundlesUiState.Empty,
  )

  @Test
  fun `An answer with no sections is empty`() = assertListShows(
    answer = Result.success(PaEBundles(keepPlaying = null, trending = null)),
    expected = PaEBundlesUiState.Empty,
  )

  @Test
  fun `A request failing for lack of network is no connection`() = assertListShows(
    answer = Result.failure(IOException("offline")),
    expected = PaEBundlesUiState.NoConnection,
  )

  @Test
  fun `A request failing otherwise is an error`() = assertListShows(
    answer = Result.failure(IllegalStateException()),
    expected = PaEBundlesUiState.Error,
  )

  @Test
  fun `Retry leaves no connection`() = assertRetryLoads(IOException("offline"))

  @Test
  fun `Retry leaves an error`() = assertRetryLoads(IllegalStateException())

  private fun assertListShows(answer: Result<PaEBundles>, expected: PaEBundlesUiState) =
    coScenario {
      m Given "the campaigns answer $answer"
      val repository = FakeRepository().apply { answerNext(answer) }

      m When "the hub opens"
      val viewModel = PaEBundlesViewModel(repository)

      m Then "the list shows $expected"
      assertEquals(expected, viewModel.uiState.value)
    }

  private fun assertRetryLoads(failure: Throwable) = coScenario {
    m Given "a list that failed with $failure"
    val repository = FakeRepository().apply { answerNext(Result.failure(failure)) }
    val viewModel = PaEBundlesViewModel(repository)
    assertTrue(viewModel.uiState.value !is PaEBundlesUiState.Idle)

    m When "Retry is tapped while the backend has not answered yet"
    repository.answer = CompletableDeferred()
    viewModel.reload()

    m Then "the list is loading"
    assertEquals(PaEBundlesUiState.Loading, viewModel.uiState.value)

    m And "the games are shown once they arrive"
    repository.answer.complete(Result.success(bundles))
    assertEquals(PaEBundlesUiState.Idle(bundles), viewModel.uiState.value)
  }
}
