package cm.aptoide.pt.feature_editorial.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_editorial.Pages
import cm.aptoide.pt.feature_editorial.SlugEditorialRepository
import cm.aptoide.pt.feature_editorial.UrlEditorialRepository
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.usecase.ArticlesMetaUseCase
import cm.aptoide.pt.feature_editorial.metas
import cm.aptoide.pt.feature_editorial.page
import cm.aptoide.pt.feature_editorial.urlsCache
import cm.aptoide.pt.test.gherkin.scenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// A list of articles on its screen. A repository that pages serves the first page, and the
// next ones as the list asks for more; one that does not answers its whole list at once, as
// every list did before.
@ExperimentalCoroutinesApi
internal class EditorialsListViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  // A repository that answers all at once

  @Test
  fun `A list that comes all at once is shown as before, with nothing more to ask for`() =
    scenario {
      m Given "a repository that answers with its whole list"
      val repository = UrlEditorialRepository { metas("a", "b") }

      m When "the list is shown, and asks for more"
      val viewModel = viewModel(repository, subtype = "NEWS")
      viewModel.loadMore()

      m Then "the whole list is shown, and it was read once, by the url of the list"
      assertEquals(shown("a", "b"), viewModel.uiState.value)
      assertEquals(listOf(DEFAULT_URL to "NEWS"), repository.listUrls)
    }

  @Test
  fun `A list with nothing in it shows as empty`() = scenario {
    m Given "a repository that answers with no articles"
    val repository = UrlEditorialRepository { emptyList() }

    m When "the list is shown"
    val viewModel = viewModel(repository)

    m Then "it is empty"
    assertEquals(ArticleListUiState.Empty, viewModel.uiState.value)
  }

  // A repository that pages

  @Test
  fun `The first page is shown, saying there is more`() = scenario {
    m Given "a repository with two pages of articles"
    val repository = SlugEditorialRepository(Pages(page(*articles("a", "b"), next = "2"), page()))

    m When "the list of the news is shown"
    val viewModel = viewModel(repository, subtype = "NEWS")

    m Then "the first page is shown, with more to come"
    assertEquals(shown("a", "b", hasMore = true), viewModel.uiState.value)
    m And "the pages were asked for the news, and the whole list was not"
    assertEquals(listOf<String?>("NEWS"), repository.pagersAsked)
    assertEquals(emptyList<Pair<String, String?>>(), repository.listUrls)
  }

  @Test
  fun `Asking for more adds the next page`() = scenario {
    m Given "a repository with two pages, the first one shown"
    val pages = Pages(page(*articles("a", "b"), next = "2"), page(*articles("c")))
    val viewModel = viewModel(SlugEditorialRepository(pages))

    m When "the list asks for more"
    viewModel.loadMore()

    m Then "both pages are shown, with nothing more to come"
    assertEquals(shown("a", "b", "c"), viewModel.uiState.value)
    assertEquals(listOf(null, "2"), pages.asked)
  }

  @Test
  fun `While a page is on its way the list says so, and asking again reads nothing`() =
    scenario {
      m Given "a repository whose second page takes its time"
      val pages = Pages(page(*articles("a"), next = "2"), page(*articles("b")))
      val viewModel = viewModel(SlugEditorialRepository(pages))
      val gate = CompletableDeferred<Unit>()
      pages.before = { gate.await() }

      m When "the list asks for more, twice"
      viewModel.loadMore()
      viewModel.loadMore()
      val meanwhile = viewModel.uiState.value
      gate.complete(Unit)

      m Then "it showed that more was on its way"
      assertEquals(shown("a", hasMore = true, loadingMore = true), meanwhile)
      m And "the page was read once and added"
      assertEquals(listOf(null, "2"), pages.asked)
      assertEquals(shown("a", "b"), viewModel.uiState.value)
    }

  @Test
  fun `A page that fails to come leaves the list as it is, and can be asked for again`() =
    scenario {
      m Given "a repository whose second page fails once"
      val pages = Pages(page(*articles("a"), next = "2"), page(*articles("b")))
      val viewModel = viewModel(SlugEditorialRepository(pages))
      pages.before = { throw IOException("timeout") }

      m When "the list asks for more, and then again"
      viewModel.loadMore()
      val failed = viewModel.uiState.value
      viewModel.loadMore()

      m Then "the first ask left the list as it was, saying that it failed"
      assertEquals(shown("a", hasMore = true, loadMoreFailed = true), failed)
      m And "the second read the same page and added it"
      assertEquals(listOf(null, "2", "2"), pages.asked)
      assertEquals(shown("a", "b"), viewModel.uiState.value)
    }

  @Test
  fun `A first page that cannot be reached and one that fails are told apart`() = scenario {
    m Given "a repository with no connection and one that the service refuses"
    val unreachable = Pages<ArticleMeta>(page()).apply { before = { throw IOException("x") } }
    val refused = Pages<ArticleMeta>(page()).apply {
      before = { throw DeviceApiException.Upstream("down") }
    }

    m When "each list is shown"
    val states = listOf(unreachable, refused).map {
      viewModel(SlugEditorialRepository(it)).uiState.value
    }

    m Then "one says there is no connection and the other that it failed"
    assertEquals(listOf(ArticleListUiState.NoConnection, ArticleListUiState.Error), states)
  }

  @Test
  fun `A first page with nothing in it and nothing after it shows as empty`() = scenario {
    m Given "a repository whose only page is empty"
    val repository = SlugEditorialRepository(Pages(page()))

    m When "the list is shown"
    val viewModel = viewModel(repository)

    m Then "it is empty"
    assertEquals(ArticleListUiState.Empty, viewModel.uiState.value)
  }

  @Test
  fun `A list read anew starts from its first page`() = scenario {
    m Given "a list that has read two pages"
    val repository = SlugEditorialRepository(
      Pages(
        page(*articles("a"), next = "2"),
        page(*articles("b")),
        page(*articles("fresh")),
      )
    )
    val viewModel = viewModel(repository)
    viewModel.loadMore()

    m When "it is read anew"
    viewModel.reload()

    m Then "a new list is asked for, and its first page is all that is shown"
    assertEquals(2, repository.pagersAsked.size)
    assertEquals(shown("fresh"), viewModel.uiState.value)
  }

  @Test
  fun `A page still on its way when the list is read anew does not land in the new list`() =
    scenario {
      m Given "a list whose second page takes its time, and comes whatever happens meanwhile"
      val pages = Pages(
        page(*articles("a"), next = "2"),
        page(*articles("anew")),
        page(*articles("late")),
      )
      val viewModel = viewModel(SlugEditorialRepository(pages))
      val gate = CompletableDeferred<Unit>()
      pages.before = { withContext(NonCancellable) { gate.await() } }
      viewModel.loadMore()

      m When "the list is read anew before that page comes, and then it comes"
      viewModel.reload()
      gate.complete(Unit)

      m Then "only the new list is shown"
      assertEquals(shown("anew"), viewModel.uiState.value)
    }

  private fun articles(vararg ids: String) = metas(*ids).toTypedArray()

  private fun shown(
    vararg ids: String,
    hasMore: Boolean = false,
    loadingMore: Boolean = false,
    loadMoreFailed: Boolean = false,
  ) = ArticleListUiState.Idle(
    articles = metas(*ids),
    hasMore = hasMore,
    loadingMore = loadingMore,
    loadMoreFailed = loadMoreFailed,
  )

  private fun viewModel(repository: EditorialRepository, subtype: String? = null) =
    EditorialsListViewModel(
      tag = "editorial-more",
      subtype = subtype,
      articlesMetaUseCase = ArticlesMetaUseCase(repository, urlsCache(), DEFAULT_URL),
    )

  private companion object {
    const val DEFAULT_URL = "https://ws.test/cards/get/type=CURATION_1"
  }
}
