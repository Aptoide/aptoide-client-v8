package cm.aptoide.pt.feature_apps.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppsListUseCase
import cm.aptoide.pt.test.gherkin.scenario
import kotlinx.coroutines.CompletableDeferred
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

// A list of apps on its screen. A source that pages serves the first page, and the next
// ones as the list asks for more; one that does not answers its whole list at once, as
// every list did before.
@ExperimentalCoroutinesApi
internal class AppsListViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  // A source that answers all at once

  @Test
  fun `A list that comes all at once is shown as before, with nothing more to ask for`() =
    scenario {
      m Given "a source that answers with its whole list"
      val source = Source(whole = { apps("a", "b") })

      m When "the list is shown, and asks for more"
      val viewModel = AppsListViewModel("action", source)
      viewModel.loadMore()

      m Then "the whole list is shown, and it was read once"
      assertEquals(shown("a", "b"), viewModel.uiState.value)
      assertEquals(listOf("action"), source.wholeReads)
    }

  @Test
  fun `A list with nothing in it shows as empty`() = scenario {
    m Given "a source that answers with no apps"
    val source = Source(whole = { emptyList() })

    m When "the list is shown"
    val viewModel = AppsListViewModel("action", source)

    m Then "it is empty"
    assertEquals(AppsListUiState.Empty, viewModel.uiState.value)
  }

  @Test
  fun `A list that cannot be reached and one that fails are told apart`() = scenario {
    m Given "a source with no connection and one that fails"
    val unreachable = Source(whole = { throw IOException("timeout") })
    val failing = Source(whole = { throw IllegalStateException() })

    m When "each list is shown"
    val states = listOf(unreachable, failing).map {
      AppsListViewModel("action", it).uiState.value
    }

    m Then "one says there is no connection and the other that it failed"
    assertEquals(listOf(AppsListUiState.NoConnection, AppsListUiState.Error), states)
  }

  // A source that pages

  @Test
  fun `The first page is shown, saying there is more`() = scenario {
    m Given "a source with two pages"
    val source = Source(Pages(page("a", "b", next = "2"), page("c")))

    m When "the list is shown"
    val viewModel = AppsListViewModel("action", source)

    m Then "the first page is shown, with more to come"
    assertEquals(shown("a", "b", hasMore = true), viewModel.uiState.value)
    m And "the whole list was not asked for"
    assertEquals(emptyList<String>(), source.wholeReads)
    assertEquals(listOf("action"), source.pagersAsked)
  }

  @Test
  fun `Asking for more adds the next page`() = scenario {
    m Given "a source with two pages, the first one shown"
    val pages = Pages(page("a", "b", next = "2"), page("c"))
    val viewModel = AppsListViewModel("action", Source(pages))

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "both pages are shown, with nothing more to come"
    assertEquals(shown("a", "b", "c"), viewModel.uiState.value)
    assertEquals(listOf(null, "2"), pages.asked)
  }

  @Test
  fun `While a page is on its way the list says so, and asking again reads nothing`() =
    scenario {
      m Given "a source whose second page has not answered yet"
      val gate = CompletableDeferred<Unit>()
      val pages = Pages(page("a", next = "2"), page("b"), gates = mapOf("2" to gate))
      val viewModel = AppsListViewModel("action", Source(pages))

      m When "the list asks for more twice"
      viewModel.loadMore()
      viewModel.loadMore()
      val waiting = viewModel.uiState.value
      gate.complete(Unit)

      m Then "it showed what it had, saying more was on its way"
      assertEquals(shown("a", hasMore = true, loadingMore = true), waiting)
      m And "the page was asked for once, and is shown"
      assertEquals(listOf(null, "2"), pages.asked)
      assertEquals(shown("a", "b"), viewModel.uiState.value)
    }

  @Test
  fun `A page that fails leaves the list as it is, says so, and can be asked for again`() =
    scenario {
      m Given "a source whose second page fails once"
      val pages = Pages(page("a", next = "2"), page("b"))
      val viewModel = AppsListViewModel("action", Source(pages))
      pages.failure = IOException("timeout")

      m When "the list asks for more, and again once the connection is back"
      viewModel.loadMore()
      val failed = viewModel.uiState.value
      pages.failure = null
      viewModel.loadMore()

      m Then "the first page stayed, with a failure to load more and more still to come"
      assertEquals(shown("a", hasMore = true, loadMoreFailed = true), failed)
      m And "the second ask read the same page and added it"
      assertEquals(listOf(null, "2", "2"), pages.asked)
      assertEquals(shown("a", "b"), viewModel.uiState.value)
    }

  @Test
  fun `A list started over replaces what was shown`() = scenario {
    m Given "a source whose cursor is refused after the first page was shown"
    val pages = Pages(page("a", "b", next = "2"), page("c"))
    val viewModel = AppsListViewModel("action", Source(pages))
    pages.refuseCursors = true
    pages.first = page("x", next = "9")

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "it shows the first page as it is now, not the old one with it added"
    assertEquals(shown("x", hasMore = true), viewModel.uiState.value)
  }

  @Test
  fun `At the end of the list, asking for more reads nothing`() = scenario {
    m Given "a source with one page, shown"
    val pages = Pages(page("a"))
    val viewModel = AppsListViewModel("action", Source(pages))

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "nothing was asked for and the list is as it was"
    assertEquals(listOf<String?>(null), pages.asked)
    assertEquals(shown("a"), viewModel.uiState.value)
  }

  @Test
  fun `A first page with nothing in it and none after shows as empty`() = scenario {
    m Given "a source whose only page is empty"
    val source = Source(Pages(page()))

    m When "the list is shown"
    val viewModel = AppsListViewModel("action", source)

    m Then "it is empty"
    assertEquals(AppsListUiState.Empty, viewModel.uiState.value)
  }

  @Test
  fun `A first page that fails shows the failure, and reloading reads it again`() =
    scenario {
      m Given "a source whose first page fails once"
      val pages = Pages(page("a"))
      pages.failure = DeviceApiException.Generic(502, "upstream")
      val viewModel = AppsListViewModel("action", Source(pages))
      val failed = viewModel.uiState.value
      pages.failure = null

      m When "the list is reloaded"
      viewModel.reload()

      m Then "it failed first, and then shows the page"
      assertEquals(AppsListUiState.Error, failed)
      assertEquals(shown("a"), viewModel.uiState.value)
    }

  @Test
  fun `Reloading starts the list over, and a page still on its way does not land in it`() =
    scenario {
      m Given "a list whose second page has not answered when it is reloaded"
      val gate = CompletableDeferred<Unit>()
      val pages = Pages(page("a", next = "2"), page("b"), gates = mapOf("2" to gate))
      val source = Source(pages)
      val viewModel = AppsListViewModel("action", source)
      viewModel.loadMore()

      m When "the list is reloaded, and the old page answers after that"
      viewModel.reload()
      gate.complete(Unit)

      m Then "the list is its first page again, read anew"
      assertEquals(shown("a", hasMore = true), viewModel.uiState.value)
      assertEquals(listOf("action", "action"), source.pagersAsked)
    }

  private fun apps(vararg packages: String): List<App> =
    packages.map { randomApp.copy(packageName = it) }

  private fun page(vararg packages: String, next: String? = null) =
    Page(packages.toList(), nextCursor = next)

  private fun shown(
    vararg packages: String,
    hasMore: Boolean = false,
    loadingMore: Boolean = false,
    loadMoreFailed: Boolean = false,
  ) = Shown(packages.toList(), hasMore, loadingMore, loadMoreFailed)

  /** What a list shows, by package: apps made at random would never compare equal. */
  private data class Shown(
    val packages: List<String>,
    val hasMore: Boolean,
    val loadingMore: Boolean,
    val loadMoreFailed: Boolean,
  )

  private fun assertEquals(expected: Shown, actual: AppsListUiState) {
    val idle = actual as? AppsListUiState.Idle
    assertEquals(
      expected,
      idle?.let {
        Shown(it.apps.map(App::packageName), it.hasMore, it.loadingMore, it.loadMoreFailed)
      } ?: actual,
    )
  }

  /** A list served in two pages by cursor, recording every request. */
  private inner class Pages(
    var first: Page<String>,
    private val second: Page<String>? = null,
    private val gates: Map<String?, CompletableDeferred<Unit>> = emptyMap(),
  ) {
    val asked = mutableListOf<String?>()
    var failure: Throwable? = null
    var refuseCursors = false

    fun pager() = Pager { cursor ->
      asked += cursor
      gates[cursor]?.await()
      failure?.let { throw it }
      if (cursor != null && refuseCursors) {
        throw DeviceApiException.Generic(422, "cursor is not a token of this API")
      }
      (if (cursor == null) first else second!!).map { apps(it).single() }
    }
  }

  private inner class Source(
    private val pages: Pages? = null,
    private val whole: () -> List<App> = { error("This source pages") },
  ) : AppsListUseCase {
    val wholeReads = mutableListOf<String>()
    val pagersAsked = mutableListOf<String>()

    override suspend fun getAppsList(source: String): List<App> {
      wholeReads += source
      return whole()
    }

    override suspend fun pager(source: String): Pager<App>? {
      pagersAsked += source
      return pages?.pager()
    }
  }
}
