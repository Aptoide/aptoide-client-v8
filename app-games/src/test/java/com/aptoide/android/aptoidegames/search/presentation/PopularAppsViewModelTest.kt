package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import cm.aptoide.pt.test.gherkin.scenario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// The popular apps of the search start screen with apps: read once, shown as they come, and
// none when they cannot be read, so that the screen shows no block for them.
@ExperimentalCoroutinesApi
internal class PopularAppsViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `The popular apps are read once and shown`() = scenario {
    m Given "a repository with two popular apps"
    val popular = listOf(randomApp.copy(packageName = "a"), randomApp.copy(packageName = "b"))
    val repository = Repository(flowOf(popular))

    m When "the view model is made and its apps are read twice"
    val viewModel = PopularAppsViewModel(repository)
    val first = viewModel.apps.value
    val second = viewModel.apps.value

    m Then "both reads show the two apps, and the repository was asked once"
    assertEquals(popular, first)
    assertEquals(popular, second)
    assertEquals(1, repository.reads)
  }

  @Test
  fun `Until the popular apps arrive there are none yet`() = scenario {
    m Given "a repository whose popular apps have not arrived"
    val pending = MutableSharedFlow<List<App>>(extraBufferCapacity = 1)
    val repository = Repository(pending)

    m When "the view model is made"
    val viewModel = PopularAppsViewModel(repository)
    val before = viewModel.apps.value
    pending.tryEmit(listOf(randomApp.copy(packageName = "a")))

    m Then "it says they are still on their way, then shows them"
    assertNull(before)
    assertEquals(listOf("a"), viewModel.apps.value?.map { it.packageName })
  }

  @Test
  fun `Popular apps that fail to be read are none`() = scenario {
    m Given "a repository whose popular apps fail"
    val repository = Repository(flow { throw IOException("timeout") })

    m When "the view model is made"
    val viewModel = PopularAppsViewModel(repository)

    m Then "there are none, so the screen shows no block for them"
    assertEquals(emptyList<App>(), viewModel.apps.value)
  }

  private class Repository(private val popular: Flow<List<App>>) : SearchRepository {
    var reads = 0

    override fun getPopularApps(): Flow<List<App>> {
      reads++
      return popular
    }

    override fun searchApp(keyword: String): Flow<SearchAppResult> = emptyFlow()

    override fun getSearchHistory(): Flow<List<String>> = emptyFlow()

    override suspend fun addAppToSearchHistory(appName: String) = Unit

    override suspend fun removeAppFromSearchHistory(appName: String) = Unit

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
      emptyFlow()

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> = emptyFlow()
  }
}
