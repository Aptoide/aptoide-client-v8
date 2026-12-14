package cm.aptoide.pt.feature_apps.presentation

import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.domain.Review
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

// What was written about an app, where the build has reviews: the first ones when the app is
// shown, the next ones as a screen asks for more.
@ExperimentalCoroutinesApi
internal class ReviewsViewModelTest {

  // Each page is served for the cursor the page before it gave, and for no other
  private class Pages(vararg pages: Page<Review>) {
    private val byCursor = pages.withIndex().associate { (index, page) ->
      (if (index == 0) null else pages[index - 1].nextCursor) to page
    }
    val asked = mutableListOf<String?>()
    var before: suspend () -> Unit = {}
    var failures = 0

    val pager = Pager { cursor ->
      asked += cursor
      before()
      if (failures > 0) {
        failures--
        throw IOException("offline")
      }
      byCursor[cursor] ?: error("no page was served a cursor '$cursor'")
    }
  }

  private class Repository(var pages: Pages?) : ReviewsRepository {
    val asked = mutableListOf<String>()
    var failure: Exception? = null

    override suspend fun reviewsOf(packageName: String): Pager<Review>? {
      asked += packageName
      failure?.let { throw it }
      return pages?.pager
    }
  }

  private fun review(id: String) =
    Review(id = id, author = null, rating = 5, title = null, body = "Good", date = "")

  private fun page(vararg reviews: Review, next: String? = null) =
    Page(items = reviews.toList(), nextCursor = next)

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `A build without reviews shows none, and asks for none`() = scenario {
    m Given "a build that binds no reviews, one whose config has them off, and one that fails"
    val off = Repository(pages = null)
    val failing = Repository(Pages(page(review("r1")))).apply {
      failure = IllegalStateException("no config")
    }

    m When "the reviews of an app are shown by each, and more are asked for"
    val states = listOf(
      ReviewsViewModel("com.some.game", repository = null),
      ReviewsViewModel("com.some.game", off),
      ReviewsViewModel("com.some.game", failing),
    ).map {
      it.loadMore()
      it.uiState.value
    }

    // Null is what tells the screen to draw the app as it did before there were reviews
    m Then "there is nothing to show of them in any"
    assertEquals(listOf<ReviewsUiState?>(null, null, null), states)
  }

  @Test
  fun `The first reviews of the app are shown, with more to come`() = scenario {
    m Given "an app with two pages of reviews"
    val pages = Pages(page(review("r2"), next = "2"), page(review("r1")))
    val repository = Repository(pages)

    m When "its reviews are shown, and then more are asked for"
    val viewModel = ReviewsViewModel("com.some.game", repository)
    val first = viewModel.uiState.value
    viewModel.loadMore()

    m Then "they are those of the app: the first page, then both, with nothing more to come"
    assertEquals(listOf("com.some.game"), repository.asked)
    assertEquals(ReviewsUiState(reviews = listOf(review("r2")), hasMore = true), first)
    assertEquals(
      ReviewsUiState(reviews = listOf(review("r2"), review("r1"))),
      viewModel.uiState.value,
    )
    assertEquals(listOf(null, "2"), pages.asked)
    m And "asking again after the end reads nothing"
    viewModel.loadMore()
    assertEquals(listOf(null, "2"), pages.asked)
  }

  @Test
  fun `A review written or deleted re-reads the list from its first page`() = scenario {
    m Given "an app shown with its two pages of reviews, the reader's review not among them"
    val pages = Pages(page(review("r3"), review("r2"), next = "2"), page(review("r1")))
    val repository = Repository(pages)
    val changes = MutableSharedFlow<String>()
    val viewModel = ReviewsViewModel("com.some.game", repository, changes)
    viewModel.loadMore()

    m When "the reader writes one of another app, and then one of this app"
    val after = Pages(page(review("mine"), review("r3"), next = "2"), page(review("r2")))
    repository.pages = after
    runBlocking { changes.emit("com.other.game") }
    val untouched = viewModel.uiState.value
    runBlocking { changes.emit("com.some.game") }

    m Then "the other app's changed nothing here"
    assertEquals(listOf("r3", "r2", "r1"), untouched?.reviews?.map { it.id })
    m And "this app's list starts over, with the new review in it"
    assertEquals(listOf<String?>(null), after.asked)
    assertEquals(
      ReviewsUiState(reviews = listOf(review("mine"), review("r3")), hasMore = true),
      viewModel.uiState.value,
    )
  }

  @Test
  fun `A re-read that fails leaves the list as it was`() = scenario {
    m Given "an app shown with its reviews, and a service that then fails"
    val repository = Repository(Pages(page(review("r2"), review("r1"))))
    val changes = MutableSharedFlow<String>()
    val viewModel = ReviewsViewModel("com.some.game", repository, changes)
    val shown = viewModel.uiState.value

    m When "the reader writes a review of it"
    repository.pages = Pages(page(review("mine"))).apply { failures = 1 }
    runBlocking { changes.emit("com.some.game") }

    m Then "the list was asked for again, and what was shown is still there"
    assertEquals(listOf("com.some.game", "com.some.game"), repository.asked)
    assertEquals(shown, viewModel.uiState.value)
    assertEquals(listOf("r2", "r1"), shown?.reviews?.map { it.id })
  }

  @Test
  fun `A review that comes on two pages is shown once`() = scenario {
    m Given "an app whose second page starts with the review the first one ended with"
    val pages = Pages(
      page(review("r3"), review("r2"), next = "2"),
      page(review("r2"), review("r1")),
    )
    val viewModel = ReviewsViewModel("com.some.game", Repository(pages))

    m When "both pages are read"
    viewModel.loadMore()

    // Someone wrote a review between the two reads, and pushed the others down a place.
    // A list draws each row under the id of its review: the same id twice would crash it
    m Then "each review is there once, in the order it first came"
    assertEquals(
      listOf("r3", "r2", "r1"),
      viewModel.uiState.value?.reviews?.map { it.id },
    )
  }

  @Test
  fun `An app nobody wrote about has an empty list, which is not a failure`() = scenario {
    m Given "an app without reviews"
    val pages = Pages(page())

    m When "its reviews are shown"
    val viewModel = ReviewsViewModel("com.some.game", Repository(pages))

    m Then "the list is there and empty, with nothing more to come and nothing failed"
    assertEquals(ReviewsUiState(), viewModel.uiState.value)
  }

  @Test
  fun `While reviews are on their way the screen says so, and asking again reads nothing`() =
    scenario {
      m Given "an app whose first reviews take their time"
      val pages = Pages(page(review("r1")))
      val gate = CompletableDeferred<Unit>()
      pages.before = { gate.await() }

      m When "its reviews are shown and more are asked for meanwhile"
      val viewModel = ReviewsViewModel("com.some.game", Repository(pages))
      viewModel.loadMore()
      val meanwhile = viewModel.uiState.value
      gate.complete(Unit)

      m Then "it showed that they were on their way, and they were read once"
      assertEquals(ReviewsUiState(hasMore = true, loadingMore = true), meanwhile)
      assertEquals(listOf<String?>(null), pages.asked)
      assertEquals(ReviewsUiState(reviews = listOf(review("r1"))), viewModel.uiState.value)
    }

  @Test
  fun `First reviews that cannot be read say so in their place, and can be asked for again`() =
    scenario {
      m Given "an app whose reviews cannot be read at first"
      val pages = Pages(page(review("r1")))
      pages.failures = 1

      m When "its reviews are shown, and asked for again"
      val viewModel = ReviewsViewModel("com.some.game", Repository(pages))
      val failed = viewModel.uiState.value
      viewModel.loadMore()

      // The app itself is on screen: its reviews failing must not take it away
      m Then "the list said it failed, with nothing shown, and the second ask read it"
      assertEquals(ReviewsUiState(hasMore = true, loadMoreFailed = true), failed)
      assertEquals(ReviewsUiState(reviews = listOf(review("r1"))), viewModel.uiState.value)
      assertEquals(listOf<String?>(null, null), pages.asked)
    }

  @Test
  fun `A later page that cannot be read keeps what is shown, and is asked for again`() =
    scenario {
      m Given "an app with two pages of reviews, the first one shown"
      val pages = Pages(page(review("r2"), next = "2"), page(review("r1")))
      val viewModel = ReviewsViewModel("com.some.game", Repository(pages))
      pages.failures = 1

      m When "more are asked for and the read fails, and then they are asked for again"
      viewModel.loadMore()
      val failed = viewModel.uiState.value
      viewModel.loadMore()

      m Then "the first page stayed, marked as failed, and the second ask read the same page"
      assertEquals(
        ReviewsUiState(reviews = listOf(review("r2")), hasMore = true, loadMoreFailed = true),
        failed,
      )
      assertEquals(
        ReviewsUiState(reviews = listOf(review("r2"), review("r1"))),
        viewModel.uiState.value,
      )
      assertEquals(listOf(null, "2", "2"), pages.asked)
    }
}
