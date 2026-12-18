package cm.aptoide.pt.feature_search.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_search.domain.model.SearchSuggestionType
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import cm.aptoide.pt.feature_search.domain.usecase.SearchUseCase
import cm.aptoide.pt.test.gherkin.scenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// The results of one search on its screen. A backend that pages them serves the first page,
// and the next ones as the list asks for more; one that does not answers them all at once,
// as before.
@ExperimentalCoroutinesApi
internal class SingleSearchViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  // A backend that answers all at once

  @Test
  fun `Results that come all at once are shown as before, with nothing more to ask for`() =
    scenario {
      m Given "a backend that answers a search with its whole list"
      val searches = Searches(whole = SearchAppResult.Success(apps("a", "b")))
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(searches))

      m When "the results are loaded, and the list asks for more"
      viewModel.loadResults()
      viewModel.loadMore()

      m Then "the whole list is shown, and it was read once"
      assertEquals(results("a", "b"), viewModel.uiState.value)
      assertEquals(1, searches.wholeReads)
      m And "the search was added to the history once"
      assertEquals(listOf("clash"), searches.history)
    }

  // A backend that pages

  @Test
  fun `The first page is shown, saying there is more`() = scenario {
    m Given "a backend with two pages of results"
    val pages = Pages(page("a", "b", next = "2"), page("c"))
    val searches = Searches(pages)
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(searches))

    m When "the results are loaded"
    viewModel.loadResults()

    m Then "the first page is shown, with more to come"
    assertEquals(results("a", "b", hasMore = true), viewModel.uiState.value)
    assertEquals(listOf<String?>(null), pages.asked)
    m And "the search was added to the history once, and never read all at once"
    assertEquals(listOf("clash"), searches.history)
    assertEquals(0, searches.wholeReads)
  }

  @Test
  fun `Asking for more adds the next page, until there is none`() = scenario {
    m Given "the first of two pages on screen"
    val pages = Pages(page("a", "b", next = "2"), page("c"))
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
    viewModel.loadResults()

    m When "the list asks for more, twice"
    viewModel.loadMore()
    val afterFirst = viewModel.uiState.value
    viewModel.loadMore()

    m Then "the second page was added after the first, and that was the end"
    assertEquals(results("a", "b", "c"), afterFirst)
    assertEquals(results("a", "b", "c"), viewModel.uiState.value)
    assertEquals(listOf(null, "2"), pages.asked)
  }

  @Test
  fun `While a page is on its way the list says so, and asking again reads nothing else`() =
    scenario {
      m Given "the first page on screen and a second one that takes its time"
      val gate = CompletableDeferred<Unit>()
      val pages = Pages(
        page("a", next = "2"),
        page("b", next = "3"),
        page("c"),
        holdAt = "2" to gate,
      )
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
      viewModel.loadResults()

      m When "the list asks for more twice before the page lands"
      viewModel.loadMore()
      viewModel.loadMore()
      val waiting = viewModel.uiState.value
      gate.complete(Unit)

      m Then "the list showed it was loading, and one page was read"
      assertEquals(results("a", hasMore = true, loadingMore = true), waiting)
      assertEquals(results("a", "b", hasMore = true), viewModel.uiState.value)
      assertEquals(listOf(null, "2"), pages.asked)
    }

  @Test
  fun `A cursor the service refuses starts the list again from its first page`() = scenario {
    m Given "two pages on screen, and a service that no longer honours the last cursor"
    val pages = Pages(
      page("a", next = "2"),
      page("b", next = "3"),
      refusing = "3",
      afterRefusal = page("x", "y", next = "9"),
    )
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
    viewModel.loadResults()
    viewModel.loadMore()

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "what was shown is replaced by the first page as it is now"
    assertEquals(results("x", "y", hasMore = true), viewModel.uiState.value)
  }

  // Inside a curated catalog the service drops what the catalog does not hold after ranking,
  // so pages can come back empty and say there is more

  @Test
  fun `Pages with nothing in them are read past until one brings results`() = scenario {
    m Given "a backend whose first two pages are empty and whose third has results"
    val pages = Pages(page(next = "2"), page(next = "3"), page("a", next = "4"), page("b"))
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))

    m When "the results are loaded"
    viewModel.loadResults()

    m Then "the first results there are get shown, never an empty list in between"
    assertEquals(results("a", hasMore = true), viewModel.uiState.value)
    assertEquals(listOf(null, "2", "3"), pages.asked)
  }

  @Test
  fun `Ten pages in a row with nothing in them end the search with no results`() = scenario {
    m Given "a backend that keeps answering empty pages with more to come"
    val pages = Pages(endless = true)
    val viewModel = SingleSearchViewModel("whatsapp", SearchUseCase(Searches(pages)))

    m When "the results are loaded"
    viewModel.loadResults()

    m Then "it stops after ten pages, with nothing found and nothing more to ask for"
    assertEquals(results(), viewModel.uiState.value)
    assertEquals(10, pages.asked.size)
  }

  @Test
  fun `Ten empty pages after some results end the list with what was found`() = scenario {
    m Given "a first page with results, followed by empty pages without end"
    val pages = Pages(page("a", next = "2"), endless = true)
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
    viewModel.loadResults()

    m When "the list asks for more, and then again"
    viewModel.loadMore()
    viewModel.loadMore()

    m Then "what was found stays, the list is over, and ten more pages were read in all"
    assertEquals(results("a"), viewModel.uiState.value)
    assertEquals(11, pages.asked.size)
  }

  @Test
  fun `A last page with nothing in it ends the list`() = scenario {
    m Given "a backend whose only page is empty and names no next one"
    val pages = Pages(page())
    val viewModel = SingleSearchViewModel("zzzz", SearchUseCase(Searches(pages)))

    m When "the results are loaded"
    viewModel.loadResults()

    m Then "nothing was found, from a single read"
    assertEquals(results(), viewModel.uiState.value)
    assertEquals(1, pages.asked.size)
  }

  // Failures

  @Test
  fun `A first page that cannot be reached is no connection, any other failure an error`() =
    scenario {
      m Given "one backend that cannot be reached and one whose service fails"
      val offline = SingleSearchViewModel(
        "clash", SearchUseCase(Searches(Pages(failing = null to IOException("timeout"))))
      )
      val failing = SingleSearchViewModel(
        "clash", SearchUseCase(Searches(Pages(failing = null to failure(502))))
      )

      m When "each loads its results"
      offline.loadResults()
      failing.loadResults()

      m Then "the first says there is no connection and the second that something went wrong"
      assertEquals(SearchUiState.NoConnection, offline.uiState.value)
      assertEquals(SearchUiState.Error, failing.uiState.value)
    }

  @Test
  fun `A next page that fails leaves the list as it was, saying so, to be asked for again`() =
    scenario {
      m Given "the first page on screen and a second one that fails once"
      val pages =
        Pages(page("a", next = "2"), page("b"), failing = "2" to IOException("timeout"))
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
      viewModel.loadResults()

      m When "the list asks for more, and again once the connection is back"
      viewModel.loadMore()
      val afterFailure = viewModel.uiState.value
      pages.failing = null
      viewModel.loadMore()

      m Then "the list stayed, said its next page failed, and the same page was read again"
      assertEquals(results("a", hasMore = true, loadMoreFailed = true), afterFailure)
      assertEquals(results("a", "b"), viewModel.uiState.value)
      assertEquals(listOf(null, "2", "2"), pages.asked)
    }

  @Test
  fun `While a failed page is read again the list shows it loading, not failed`() = scenario {
    m Given "a list whose second page failed, and now waits"
    val gate = CompletableDeferred<Unit>()
    val pages = Pages(
      page("a", next = "2"), page("b"),
      holdAt = "2" to gate,
      failing = "2" to IOException("timeout"),
    )
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
    viewModel.loadResults()
    gate.complete(Unit)
    viewModel.loadMore()

    m When "it is asked for again"
    pages.failing = null
    viewModel.loadMore()

    m Then "the failure is gone from the list"
    assertEquals(results("a", "b"), viewModel.uiState.value)
    assertEquals(listOf(null, "2", "2"), pages.asked)
  }

  @Test
  fun `A search asked for again while its first page is on its way is read once`() = scenario {
    m Given "a search whose first page is on its way"
    val gate = CompletableDeferred<Unit>()
    val pages = Pages(page("a", next = "2"), page("b"), holdAt = null to gate)
    val searches = Searches(pages)
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(searches))
    viewModel.loadResults()

    m When "the results are asked for again before it lands, and then the next page"
    viewModel.loadResults()
    val waiting = viewModel.uiState.value
    gate.complete(Unit)
    viewModel.loadMore()

    m Then "one search was made, kept once, and its pages follow one another"
    assertEquals(SearchUiState.ResultsLoading, waiting)
    assertEquals(results("a", "b"), viewModel.uiState.value)
    assertEquals(listOf(null, "2"), pages.asked)
    assertEquals(listOf("clash"), searches.history)
  }

  @Test
  fun `A failed search is read again from its first page when asked to`() = scenario {
    m Given "a search whose first page could not be reached"
    val pages = Pages(page("a"), failing = null to IOException("timeout"))
    val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
    viewModel.loadResults()

    m When "the connection is back and the results are loaded again"
    pages.failing = null
    viewModel.loadResults()

    m Then "the results are shown"
    assertEquals(results("a"), viewModel.uiState.value)
  }

  // Leaving the results and coming back

  @Test
  fun `Coming back to the results shows every page read so far, without reading again`() =
    scenario {
      m Given "two of three pages read, and the suggestions shown over them"
      val pages = Pages(page("a", next = "2"), page("b", next = "3"), page("c"))
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
      viewModel.loadResults()
      viewModel.loadMore()
      viewModel.onSearchInputValueChanged("cla")
      val over = viewModel.uiState.value

      m When "the results are loaded again"
      viewModel.loadResults()

      m Then "both pages are back, still with more to come, from no new read"
      assertInstanceOf(SearchUiState.Suggestions::class.java, over)
      assertEquals(results("a", "b", hasMore = true), viewModel.uiState.value)
      assertEquals(listOf(null, "2"), pages.asked)
    }

  @Test
  fun `Coming back to a search that found nothing does not make it again`() = scenario {
    m Given "a search that found nothing, from a backend that answers all at once"
    val searches = Searches(whole = SearchAppResult.Success(emptyList()))
    val viewModel = SingleSearchViewModel("qzxvwk", SearchUseCase(searches))
    viewModel.loadResults()

    m When "its screen comes back from another one, and loads the results again"
    viewModel.loadResults()

    m Then "nothing found is still what is shown, from the one read"
    assertEquals(results(), viewModel.uiState.value)
    assertEquals(1, searches.wholeReads)
    m And "the search was added to the history once"
    assertEquals(listOf("qzxvwk"), searches.history)
  }

  @Test
  fun `Coming back to a paged search that found nothing does not make it again`() = scenario {
    m Given "a search that found nothing, from a backend that pages"
    val pages = Pages(page())
    val viewModel = SingleSearchViewModel("qzxvwk", SearchUseCase(Searches(pages)))
    viewModel.loadResults()

    m When "its screen comes back from another one, and loads the results again"
    viewModel.loadResults()

    m Then "nothing found is still what is shown, from the one read"
    assertEquals(results(), viewModel.uiState.value)
    assertEquals(listOf<String?>(null), pages.asked)
  }

  @Test
  fun `A page that lands while the suggestions are shown waits for the results to come back`() =
    scenario {
      m Given "a second page on its way when the user starts typing again"
      val gate = CompletableDeferred<Unit>()
      val pages = Pages(page("a", next = "2"), page("b"), holdAt = "2" to gate)
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(Searches(pages)))
      viewModel.loadResults()
      viewModel.loadMore()
      viewModel.onSearchInputValueChanged("cla")

      m When "the page lands, and later the results are loaded again"
      gate.complete(Unit)
      val whileTyping = viewModel.uiState.value
      viewModel.loadResults()

      m Then "the suggestions stayed on screen, and the results came back with the page added"
      assertInstanceOf(SearchUiState.Suggestions::class.java, whileTyping)
      assertEquals(results("a", "b"), viewModel.uiState.value)
    }

  // Typing

  @Test
  fun `What is typed last is what the suggestions are for, however late an earlier answer`() =
    scenario {
      m Given "suggestions for \"cl\" that take their time, and the user typing on to \"cla\""
      val gate = CompletableDeferred<Unit>()
      val searches = Searches().apply { slowSuggestions["cl"] = gate }
      val viewModel = SingleSearchViewModel(query = null, SearchUseCase(searches))
      viewModel.onSearchInputValueChanged("cl")
      viewModel.onSearchInputValueChanged("cla")

      m When "the answer for \"cl\" lands after the one for \"cla\""
      gate.complete(Unit)

      m Then "the suggestions on screen are still the ones for \"cla\""
      assertEquals(listOf("cla!"), viewModel.suggestionsShown())
      m And "the answer that was no longer wanted was never read"
      assertEquals(listOf("cla"), searches.suggestionsAnswered)
    }

  @Test
  fun `Clearing the field brings the history back, however late the answer for what was typed`() =
    scenario {
      m Given "suggestions for \"cl\" that take their time, and the field cleared meanwhile"
      val gate = CompletableDeferred<Unit>()
      val searches = Searches().apply { slowSuggestions["cl"] = gate }
      val viewModel = SingleSearchViewModel(query = null, SearchUseCase(searches))
      viewModel.onSearchInputValueChanged("cl")
      viewModel.onSearchInputValueChanged("")

      m When "the answer for \"cl\" lands"
      gate.complete(Unit)

      m Then "the screen still shows the history, not suggestions for a word no longer there"
      val shown = viewModel.uiState.value as SearchUiState.Suggestions
      assertEquals(SearchSuggestionType.SEARCH_HISTORY, shown.searchSuggestions.suggestionType)
    }

  @Test
  fun `A history that changes while a word is typed leaves its suggestions on screen`() =
    scenario {
      m Given "the history on screen, and then a word typed"
      val history = MutableSharedFlow<List<String>>(replay = 1).apply { tryEmit(emptyList()) }
      val searches = Searches().apply { liveHistory = history }
      val viewModel = SingleSearchViewModel(query = null, SearchUseCase(searches))
      viewModel.onSearchInputValueChanged("cl")

      m When "the history changes"
      history.tryEmit(listOf("an earlier search"))

      m Then "the suggestions for the word stay on screen"
      assertEquals(listOf("cl!"), viewModel.suggestionsShown())
    }

  @Test
  fun `Suggestions that land after the results were asked for do not take the screen back`() =
    scenario {
      m Given "results on screen, then a word typed whose suggestions take their time"
      val gate = CompletableDeferred<Unit>()
      val searches = Searches(Pages(page("a"))).apply { slowSuggestions["cla"] = gate }
      val viewModel = SingleSearchViewModel("clash", SearchUseCase(searches))
      viewModel.loadResults()
      viewModel.onSearchInputValueChanged("cla")

      m When "the results are asked for again, and the suggestions land after that"
      viewModel.loadResults()
      gate.complete(Unit)

      m Then "the results stay on screen"
      assertEquals(results("a"), viewModel.uiState.value)
    }

  @Test
  fun `A view model with no query loads nothing`() = scenario {
    m Given "the search screen before anything was searched"
    val pages = Pages(page("a"))
    val viewModel = SingleSearchViewModel(query = null, SearchUseCase(Searches(pages)))

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "nothing is read"
    assertTrue(pages.asked.isEmpty())
  }

  private fun SingleSearchViewModel.suggestionsShown(): List<String>? =
    (uiState.value as? SearchUiState.Suggestions)?.searchSuggestions?.suggestionsList

  private fun apps(vararg packages: String): List<App> =
    packages.map { randomApp.copy(packageName = it, name = it) }

  private fun page(vararg packages: String, next: String? = null) =
    Page(items = packages.toList(), nextCursor = next)

  private fun results(
    vararg packages: String,
    hasMore: Boolean = false,
    loadingMore: Boolean = false,
    loadMoreFailed: Boolean = false,
  ) = Shown(packages.toList(), hasMore, loadingMore, loadMoreFailed)

  private fun failure(status: Int) = DeviceApiException.Generic(status, "failed")

  /** What a results state shows, by package: apps are made anew for every page read. */
  private data class Shown(
    val packages: List<String>,
    val hasMore: Boolean,
    val loadingMore: Boolean,
    val loadMoreFailed: Boolean,
  )

  private fun assertEquals(expected: Shown, actual: SearchUiState) {
    val results = assertInstanceOf(SearchUiState.Results::class.java, actual)
    assertEquals(
      expected,
      Shown(
        packages = results.searchResults.map { it.packageName },
        hasMore = results.hasMore,
        loadingMore = results.loadingMore,
        loadMoreFailed = results.loadMoreFailed,
      ),
    )
  }

  /**
   * The pages a service holds for a search, each found by the cursor of the one before: the
   * first by none, the second by "2", and so on, whatever cursors the pages themselves name.
   */
  private inner class Pages(
    private vararg val pages: Page<String>,
    /** After the pages given, empty pages that each name a next one, without end. */
    private val endless: Boolean = false,
    /** A cursor whose read waits for its gate. */
    private val holdAt: Pair<String?, CompletableDeferred<Unit>>? = null,
    /** A cursor whose read fails, until this is cleared. */
    var failing: Pair<String?, Throwable>? = null,
    /** A cursor the service refuses, and the first page it serves from then on. */
    private val refusing: String? = null,
    private val afterRefusal: Page<String>? = null,
  ) {
    val asked = mutableListOf<String?>()
    private var refused = false

    /** A reader of its own for every search made, each starting at the first page. */
    fun pager() = Pager { cursor -> load(cursor).map { apps(it).single() } }

    private suspend fun load(cursor: String?): Page<String> {
      if (cursor == null && refused) return afterRefusal!!
      asked += cursor
      holdAt?.takeIf { it.first == cursor }?.second?.await()
      failing?.takeIf { it.first == cursor }?.let { throw it.second }
      if (cursor != null && cursor == refusing) {
        refused = true
        throw failure(422)
      }
      val index = cursor?.toInt()?.minus(1) ?: 0
      return pages.getOrNull(index)
        ?: Page(emptyList(), nextCursor = (index + 2).toString().takeIf { endless })
    }
  }

  private inner class Searches(
    private val pages: Pages? = null,
    private val whole: SearchAppResult = SearchAppResult.Success(emptyList()),
  ) : SearchRepository {
    val history = mutableListOf<String>()
    var wholeReads = 0

    override fun searchApp(keyword: String): Flow<SearchAppResult> = flow {
      wholeReads++
      emit(whole)
    }

    override suspend fun searchPager(keyword: String): Pager<App>? = pages?.pager()

    // The history as the database tells it: again each time it changes. None unless set
    var liveHistory: Flow<List<String>>? = null

    override fun getSearchHistory(): Flow<List<String>> = liveHistory ?: flowOf(emptyList())

    override suspend fun addAppToSearchHistory(appName: String) {
      history += appName
    }

    override suspend fun removeAppFromSearchHistory(appName: String) = Unit

    // The keywords whose suggestions wait for their gate before they answer
    val slowSuggestions = mutableMapOf<String, CompletableDeferred<Unit>>()
    val suggestionsAnswered = mutableListOf<String>()

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> = flow {
      slowSuggestions[keyword]?.await()
      suggestionsAnswered += keyword
      emit(AutoCompleteResult.Success(listOf("$keyword!")))
    }

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> =
      flowOf(PopularAppSearchResult.Success(emptyList()))
  }
}
