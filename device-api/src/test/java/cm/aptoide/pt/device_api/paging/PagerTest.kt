package cm.aptoide.pt.device_api.paging

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

@ExperimentalCoroutinesApi
internal class PagerTest {

  /** A list served in pages, which records the cursor of every request it gets. */
  private class Served(private val answer: (cursor: String?) -> Page<String>) {
    val asked = mutableListOf<String?>()

    val pager = Pager { cursor ->
      asked += cursor
      answer(cursor)
    }
  }

  private fun refused(): Nothing =
    throw DeviceApiException.Generic(422, "cursor is not a token issued by this API")

  @Test
  fun `The first page is asked for without a cursor`() = coScenario {
    m Given "a list with one page after the first"
    val list = Served { Page(listOf("a", "b"), nextCursor = "c1") }

    m When "the first page is read"
    val step = list.pager.next()

    m Then "it was asked for with no cursor"
    assertEquals(listOf<String?>(null), list.asked)
    m And "its items come back, with more to read and nothing to replace"
    assertEquals(PagerStep(listOf("a", "b"), restarted = false, hasMore = true), step)
  }

  @Test
  fun `The next page is asked for with the cursor exactly as it was given`() = coScenario {
    m Given "a list whose first page gives an opaque cursor"
    val cursor = "eyJvIjogMjV9.c2ln=="
    val list = Served { asked ->
      if (asked == null) Page(listOf("a"), cursor) else Page(listOf("b"), nextCursor = null)
    }

    m When "two pages are read"
    list.pager.next()
    val second = list.pager.next()

    m Then "the second was asked for with that cursor, untouched"
    assertEquals(listOf(null, cursor), list.asked)
    m And "it is the last one"
    assertEquals(PagerStep(listOf("b"), restarted = false, hasMore = false), second)
  }

  @Test
  fun `After the last page there is nothing to read and nothing is asked`() = coScenario {
    m Given "a list of a single page, already read"
    val list = Served { Page(listOf("a"), nextCursor = null) }
    list.pager.next()

    m When "another page is read"
    val step = list.pager.next()

    m Then "there is none, and the service was not asked again"
    assertNull(step)
    assertEquals(1, list.asked.size)
  }

  @Test
  fun `An empty first page is a list with nothing in it`() = coScenario {
    m Given "a list with no items"
    val list = Served { Page(emptyList(), nextCursor = null) }

    m When "the first page is read"
    val step = list.pager.next()

    m Then "it is empty and final, not a failure"
    assertEquals(PagerStep(emptyList<String>(), restarted = false, hasMore = false), step)
  }

  @Test
  fun `A refused cursor starts the list over from its first page`() = coScenario {
    m Given "a list whose cursor is refused when it is used"
    var firstPages = 0
    val list = Served { asked ->
      when (asked) {
        null -> Page(listOf("first-${++firstPages}"), nextCursor = "stale")
        else -> refused()
      }
    }
    list.pager.next()

    m When "the next page is read"
    val step = list.pager.next()

    m Then "the cursor was tried, then the first page asked for again"
    assertEquals(listOf(null, "stale", null), list.asked)
    m And "what comes back is marked as replacing what was read before"
    assertEquals(PagerStep(listOf("first-2"), restarted = true, hasMore = true), step)
  }

  @Test
  fun `After starting over, paging goes on from the new first page`() = coScenario {
    m Given "a list that refuses the cursor it gave before, and gives a new one on starting over"
    var firstPages = 0
    val list = Served { asked ->
      when (asked) {
        null -> Page(listOf("a"), nextCursor = if (++firstPages == 1) "stale" else "fresh")
        "fresh" -> Page(listOf("b"), nextCursor = null)
        else -> refused()
      }
    }
    list.pager.next()
    list.pager.next()

    m When "the next page is read"
    val step = list.pager.next()

    m Then "it is asked for with the cursor of the new first page"
    assertEquals(listOf(null, "stale", null, "fresh"), list.asked)
    m And "it adds to the list, it does not replace it again"
    assertEquals(PagerStep(listOf("b"), restarted = false, hasMore = false), step)
  }

  @Test
  fun `A first page that is refused is a failure, not a restart`() = coScenario {
    m Given "a list that refuses the request for its first page"
    val list = Served { refused() }

    m When "the first page is read"
    val failure = runCatching { list.pager.next() }.exceptionOrNull()

    m Then "the refusal reaches the caller, after a single request"
    assertEquals(422, assertInstanceOf(DeviceApiException.Generic::class.java, failure).statusCode)
    assertEquals(1, list.asked.size)
  }

  @Test
  fun `A list that refuses again after starting over fails, it does not loop`() = coScenario {
    m Given "a list that refuses its cursor, and then its first page too"
    var requests = 0
    val list = Served { if (++requests == 1) Page(listOf("a"), "stale") else refused() }
    list.pager.next()

    m When "the next page is read"
    val failure = runCatching { list.pager.next() }.exceptionOrNull()

    m Then "the refusal reaches the caller after one restart"
    assertInstanceOf(DeviceApiException.Generic::class.java, failure)
    assertEquals(listOf(null, "stale", null), list.asked)
  }

  @Test
  fun `Any other failure leaves the pager where it was, to try again`() = coScenario {
    m Given "a list whose second page fails once for lack of a connection"
    var failed = false
    val list = Served { asked ->
      when {
        asked == null -> Page(listOf("a"), nextCursor = "c1")
        !failed -> throw IOException("no connection").also { failed = true }
        else -> Page(listOf("b"), nextCursor = null)
      }
    }
    list.pager.next()

    m When "the next page is read twice"
    val first = runCatching { list.pager.next() }
    val second = list.pager.next()

    m Then "the failure reached the caller as it was, without starting over"
    assertTrue(first.exceptionOrNull() is IOException)
    m And "the retry asked for the same page and got it"
    assertEquals(listOf(null, "c1", "c1"), list.asked)
    assertEquals(PagerStep(listOf("b"), restarted = false, hasMore = false), second)
  }

  @Test
  fun `A failure of the service other than a refused cursor does not start over`() =
    coScenario {
      m Given "a list whose second page fails because the source of the service is down"
      val list = Served { asked ->
        if (asked == null) Page(listOf("a"), "c1") else throw DeviceApiException.Upstream("down")
      }
      list.pager.next()

      m When "the next page is read"
      val failure = runCatching { list.pager.next() }.exceptionOrNull()

      m Then "that failure reaches the caller and the first page was not asked for again"
      assertInstanceOf(DeviceApiException.Upstream::class.java, failure)
      assertEquals(listOf(null, "c1"), list.asked)
    }
}
