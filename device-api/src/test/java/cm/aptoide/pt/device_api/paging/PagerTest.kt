package cm.aptoide.pt.device_api.paging

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

@ExperimentalCoroutinesApi
internal class PagerTest {

  /** A list served in pages, which records the cursor of every request it gets. */
  private class Served(private val answer: suspend (cursor: String?) -> Page<String>) {
    val asked = mutableListOf<String?>()

    val pager = Pager { cursor ->
      asked += cursor
      answer(cursor)
    }
  }

  private fun refused(): Nothing =
    throw DeviceApiException.Invalid("cursor is not a token issued by this API")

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
    assertEquals(422, assertInstanceOf(DeviceApiException.Invalid::class.java, failure).statusCode)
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
    assertInstanceOf(DeviceApiException.Invalid::class.java, failure)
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
  fun `A refused cursor starts over by its status, whatever the type of the failure`() =
    coScenario {
      m Given "a list whose second page is refused with a failure of no type of its own"
      val list = Served { asked ->
        when (asked) {
          null -> Page(listOf("a"), "c1")
          else -> throw DeviceApiException.Generic(422, "refused")
        }
      }
      list.pager.next()

      m When "the next page is read"
      val step = list.pager.next()

      m Then "the list starts over from its first page"
      assertEquals(listOf(null, "c1", null), list.asked)
      assertEquals(true, step?.restarted)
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
  @Test
  fun `A restart that fails leaves the pager able to try again`() = coScenario {
    m Given "a list that refuses its cursor, and loses the connection while starting over"
    var firstPages = 0
    val list = Served { asked ->
      when {
        asked == "stale" -> refused()
        ++firstPages == 2 -> throw IOException("no connection")
        else -> Page(listOf("a"), nextCursor = "stale")
      }
    }
    list.pager.next()

    m When "the next page is read twice"
    val first = runCatching { list.pager.next() }
    val second = list.pager.next()

    m Then "the lost connection reached the caller"
    assertTrue(first.exceptionOrNull() is IOException)
    m And "the retry went the same way again, and this time started the list over"
    assertEquals(listOf(null, "stale", null, "stale", null), list.asked)
    assertEquals(PagerStep(listOf("a"), restarted = true, hasMore = true), second)
  }

  @Test
  fun `Two readers at once get two pages, one after the other`() = coScenario { scope ->
    m Given "a list whose pages take a while to arrive"
    val arrives = CompletableDeferred<Unit>()
    val list = Served { asked ->
      arrives.await()
      if (asked == null) Page(listOf("a"), nextCursor = "c1") else Page(listOf("b"), null)
    }

    m When "two readers ask for the next page before the first answer arrives"
    val first = scope.async { list.pager.next() }
    val second = scope.async { list.pager.next() }
    scope.runCurrent()
    arrives.complete(Unit)
    val pages = listOf(first.await(), second.await()).map { it?.items }

    m Then "the second waited for the first and asked for the page after it"
    assertEquals(listOf(null, "c1"), list.asked)
    assertEquals(listOf(listOf("a"), listOf("b")), pages)
  }

  @Test
  fun `A read that is cancelled leaves the pager where it was`() = coScenario { scope ->
    m Given "a list whose second page is still on its way when its reader goes away"
    val arrives = CompletableDeferred<Unit>()
    val list = Served { asked ->
      if (asked == null) {
        Page(listOf("a"), nextCursor = "c1")
      } else {
        arrives.await()
        Page(listOf("b"), nextCursor = null)
      }
    }
    list.pager.next()
    val reader = scope.launch { list.pager.next() }
    scope.runCurrent()

    m When "that read is cancelled and another reader asks"
    reader.cancelAndJoin()
    arrives.complete(Unit)
    val step = list.pager.next()

    m Then "the same page is asked for again: nothing was skipped, and nothing is held"
    assertEquals(listOf(null, "c1", "c1"), list.asked)
    assertEquals(PagerStep(listOf("b"), restarted = false, hasMore = false), step)
  }
}
