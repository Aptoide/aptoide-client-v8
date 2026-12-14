package cm.aptoide.pt.feature_editorial.presentation

import cm.aptoide.pt.feature_editorial.Pages
import cm.aptoide.pt.feature_editorial.SlugEditorialRepository
import cm.aptoide.pt.feature_editorial.UrlEditorialRepository
import cm.aptoide.pt.feature_editorial.comment
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.page
import cm.aptoide.pt.test.gherkin.scenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// What readers wrote under an article, where the repository has it: the first comments when
// the article is shown, the next ones as its screen asks for more.
@ExperimentalCoroutinesApi
internal class ArticleCommentsViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `An article of a repository without comments shows none, and asks for none`() = scenario {
    m Given "a repository that has no comments to give"
    val repository = UrlEditorialRepository()

    m When "the comments of an article are shown, and more are asked for"
    val viewModel = ArticleCommentsViewModel("an-article", repository)
    viewModel.loadMore()

    m Then "there is nothing to show of them"
    assertNull(viewModel.uiState.value)
  }

  @Test
  fun `The first comments are shown with how many the article has`() = scenario {
    m Given "an article with twelve comments, the first two on the first page"
    val pages = Pages(page(comment("c2"), comment("c1"), next = "2"), page())
    val repository = SlugEditorialRepository(comments = pages, commentsTotal = 12)

    m When "its comments are shown"
    val viewModel = ArticleCommentsViewModel("an-article", repository)

    m Then "they are those of the article"
    assertEquals(listOf("an-article"), repository.commentsAsked)
    m And "the first two are shown, with the count and more to come"
    assertEquals(
      ArticleCommentsUiState(
        comments = listOf(comment("c2"), comment("c1")),
        total = 12,
        hasMore = true,
      ),
      viewModel.uiState.value,
    )
  }

  @Test
  fun `Asking for more adds the next comments`() = scenario {
    m Given "an article with two pages of comments, the first one shown"
    val pages = Pages(page(comment("c2"), next = "2"), page(comment("c1")))
    val viewModel = ArticleCommentsViewModel(
      "an-article",
      SlugEditorialRepository(comments = pages, commentsTotal = 2),
    )

    m When "the screen asks for more"
    viewModel.loadMore()

    m Then "both pages are shown, with nothing more to come"
    assertEquals(
      ArticleCommentsUiState(comments = listOf(comment("c2"), comment("c1")), total = 2),
      viewModel.uiState.value,
    )
    assertEquals(listOf(null, "2"), pages.asked)
  }

  @Test
  fun `While comments are on their way the screen says so, and asking again reads nothing`() =
    scenario {
      m Given "an article whose first comments take their time"
      val pages = Pages(page(comment("c1")))
      val gate = CompletableDeferred<Unit>()
      pages.before = { gate.await() }

      m When "its comments are shown and more are asked for meanwhile"
      val viewModel = ArticleCommentsViewModel(
        "an-article",
        SlugEditorialRepository(comments = pages, commentsTotal = 1),
      )
      viewModel.loadMore()
      val meanwhile = viewModel.uiState.value
      gate.complete(Unit)

      m Then "it showed that they were on their way"
      assertEquals(ArticleCommentsUiState(hasMore = true, loadingMore = true), meanwhile)
      m And "they were read once"
      assertEquals(listOf<String?>(null), pages.asked)
      assertEquals(
        ArticleCommentsUiState(comments = listOf(comment("c1")), total = 1),
        viewModel.uiState.value,
      )
    }

  @Test
  fun `Comments that fail to come can be asked for again`() = scenario {
    m Given "an article whose first comments fail once"
    val pages = Pages(page(comment("c1")))
    pages.before = { throw IOException("timeout") }
    val viewModel = ArticleCommentsViewModel(
      "an-article",
      SlugEditorialRepository(comments = pages, commentsTotal = 1),
    )
    val failed = viewModel.uiState.value

    m When "they are asked for again"
    viewModel.loadMore()

    m Then "the first ask said that it failed, with nothing shown"
    assertEquals(ArticleCommentsUiState(hasMore = true, loadMoreFailed = true), failed)
    m And "the second brought them"
    assertEquals(
      ArticleCommentsUiState(comments = listOf(comment("c1")), total = 1),
      viewModel.uiState.value,
    )
  }

  @Test
  fun `A comment written under the article reads its comments again from the first`() =
    scenario {
      m Given "an article shown with its two comments, on one page"
      val pages = Pages(
        page(comment("c2"), comment("c1")),
        page(comment("mine"), comment("c2"), next = "2"),
      )
      val repository = SlugEditorialRepository(comments = pages, commentsTotal = 2)
      val changes = MutableSharedFlow<String>()
      val viewModel = ArticleCommentsViewModel("an-article", repository, changes)

      m When "the reader comments on another article, and then on this one"
      runBlocking { changes.emit("another-article") }
      val untouched = viewModel.uiState.value
      repository.commentsTotal = 3
      runBlocking { changes.emit("an-article") }

      m Then "the other article's changed nothing here"
      assertEquals(listOf("c2", "c1"), untouched?.comments?.map { it.id })
      assertEquals(2, untouched?.total)
      m And "this article's comments start over, with the new one first and counted"
      assertEquals(listOf("an-article", "an-article"), repository.commentsAsked)
      assertEquals(listOf<String?>(null, null), pages.asked)
      assertEquals(
        ArticleCommentsUiState(
          comments = listOf(comment("mine"), comment("c2")),
          total = 3,
          hasMore = true,
        ),
        viewModel.uiState.value,
      )
    }

  @Test
  fun `A re-read that fails leaves the comments as they were`() = scenario {
    m Given "an article shown with its comment, and a service that then fails"
    val pages = Pages(page(comment("c1")), page(comment("mine"), comment("c1")))
    val repository = SlugEditorialRepository(comments = pages, commentsTotal = 1)
    val changes = MutableSharedFlow<String>()
    val viewModel = ArticleCommentsViewModel("an-article", repository, changes)
    val shown = viewModel.uiState.value

    m When "the reader writes a comment under it"
    pages.before = { throw IOException("offline") }
    runBlocking { changes.emit("an-article") }

    m Then "the comments were asked for again, and what was shown is still there"
    assertEquals(listOf("an-article", "an-article"), repository.commentsAsked)
    assertEquals(shown, viewModel.uiState.value)
    assertEquals(listOf("c1"), shown?.comments?.map { it.id })
  }

  @Test
  fun `An article nobody wrote under shows no comments`() = scenario {
    m Given "an article with no comments"
    val repository = SlugEditorialRepository(
      comments = Pages<ArticleComment>(page()),
      commentsTotal = 0,
    )

    m When "its comments are shown"
    val viewModel = ArticleCommentsViewModel("an-article", repository)

    m Then "there are none, and none to come"
    assertEquals(ArticleCommentsUiState(total = 0), viewModel.uiState.value)
  }
}
