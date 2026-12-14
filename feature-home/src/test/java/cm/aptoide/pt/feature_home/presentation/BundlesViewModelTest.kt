package cm.aptoide.pt.feature_home.presentation

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundlesUseCase
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.Widget
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Optional

// The home on screen: read when it opens, read anew when the person pulls it, and tried
// again when it failed. Only the pull asks the service for a fresh home.
@ExperimentalCoroutinesApi
internal class BundlesViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `A home that opens is read as the service keeps it`() = coScenario {
    m Given "a source that serves the home"
    val source = Source()

    m When "the home opens"
    val home = viewModel(source)

    m Then "it was read once, not as a fresh one, and shows its rows"
    assertEquals(listOf(false), source.refreshes)
    assertEquals(BundlesViewUiStateType.IDLE, home.uiState.value.type)
    assertEquals(listOf("home-app_collection-1"), home.uiState.value.bundles.map { it.tag })
  }

  @Test
  fun `A home the person pulls is read anew`() = coScenario {
    m Given "a home on screen"
    val source = Source()
    val home = viewModel(source)

    m When "the person pulls it to read it again"
    home.loadFreshHomeBundles()

    m Then "the second read asked for a fresh home"
    assertEquals(listOf(false, true), source.refreshes)
  }

  @Test
  fun `A home tried again after it failed is not asked for as a fresh one`() = coScenario {
    // The person asked for the home, not for a newer one than the service keeps ready
    m Given "a home that could not be read, for the connection"
    val source = Source(failures = 1)
    val home = viewModel(source)
    assertEquals(BundlesViewUiStateType.NO_CONNECTION, home.uiState.value.type)

    m When "the person tries again"
    home.retryHomeBundles()

    m Then "it was read again as the service keeps it, and shows its rows"
    assertEquals(listOf(false, false), source.refreshes)
    assertEquals(BundlesViewUiStateType.IDLE, home.uiState.value.type)
  }

  private fun viewModel(source: Source) = BundlesViewModel(
    urlsCache = urlsCache(),
    bundlesUseCase = BundlesUseCase(NoWidgets, urlsCache(), Optional.of(source)),
    context = null,
  )

  private fun urlsCache() = UrlsCache(object : UrlsCacheInitializer {
    override suspend fun initialise(): Map<String, String> = emptyMap()
  })

  private object NoWidgets : WidgetsRepository {
    override suspend fun getStoreWidgets(context: String?, bypassCache: Boolean): List<Widget> =
      emptyList()
  }

  private class Source(private var failures: Int = 0) : HomeSource {
    val refreshes = mutableListOf<Boolean>()

    override suspend fun bundles(refresh: Boolean): List<Bundle> {
      refreshes += refresh
      if (failures-- > 0) throw IOException("offline")
      return listOf(
        Bundle(
          title = "Row",
          actions = emptyList(),
          type = Type.APP_GRID,
          tag = "home-app_collection-1",
        )
      )
    }
  }
}
