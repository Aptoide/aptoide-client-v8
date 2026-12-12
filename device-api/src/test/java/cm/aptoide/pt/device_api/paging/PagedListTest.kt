package cm.aptoide.pt.device_api.paging

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

// A list as its screen holds it: what was read so far, growing a page at a time. Lists of
// every kind page the same way, so the adding up is done once, here.
@ExperimentalCoroutinesApi
internal class PagedListTest {

  /** A list served in pages by cursor, which records every request and can fail on demand. */
  private class Served(private val pages: Map<String?, Page<String>>) {
    val asked = mutableListOf<String?>()
    var failure: Throwable? = null

    val list = PagedList(
      Pager { cursor ->
        asked += cursor
        failure?.let { throw it }
        pages.getValue(cursor)
      }
    )
  }

  @Test
  fun `The first read shows the first page, saying whether there is more`() = coScenario {
    m Given "a list of two pages"
    val served = Served(
      mapOf(null to Page(listOf("a", "b"), "2"), "2" to Page(listOf("c"), null))
    )

    m When "it is read once"
    val shown = served.list.more()

    m Then "the first page is shown, with more to come"
    assertEquals(PagedItems(listOf("a", "b"), hasMore = true), shown)
  }

  @Test
  fun `Each read adds the next page to what was read`() = coScenario {
    m Given "a list of two pages"
    val served = Served(
      mapOf(null to Page(listOf("a", "b"), "2"), "2" to Page(listOf("c"), null))
    )

    m When "it is read twice"
    served.list.more()
    val shown = served.list.more()

    m Then "both pages are shown, in order, with nothing more to come"
    assertEquals(PagedItems(listOf("a", "b", "c"), hasMore = false), shown)
    assertEquals(listOf(null, "2"), served.asked)
  }

  @Test
  fun `Reading past the end changes nothing and asks for nothing`() = coScenario {
    m Given "a list of one page, already read"
    val served = Served(mapOf(null to Page(listOf("a"), null)))
    served.list.more()

    m When "it is read again"
    val shown = served.list.more()

    m Then "what was read is still shown, and the service was asked once"
    assertEquals(PagedItems(listOf("a"), hasMore = false), shown)
    assertEquals(listOf<String?>(null), served.asked)
  }

  @Test
  fun `A list started over replaces what its old cursors had served`() = coScenario {
    m Given "a list whose second cursor is refused once its first page was read"
    var refuse = false
    val asked = mutableListOf<String?>()
    val list = PagedList(
      Pager { cursor ->
        asked += cursor
        when {
          cursor == null && !refuse -> Page(listOf("a", "b"), "2")
          cursor == null -> Page(listOf("x", "y"), "9")
          else -> throw DeviceApiException.Generic(422, "cursor is not a token of this API")
        }
      }
    )
    list.more()
    refuse = true

    m When "the next page is read"
    val shown = list.more()

    m Then "the list is the first page as it is now, not the old one with it added"
    assertEquals(PagedItems(listOf("x", "y"), hasMore = true), shown)
    assertEquals(listOf(null, "2", null), asked)
  }

  @Test
  fun `A list whose cursors keep being refused ends instead of starting over for ever`() =
    coScenario {
      m Given "a service that serves the first page and refuses every cursor it gave"
      val asked = mutableListOf<String?>()
      val list = PagedList(
        Pager { cursor ->
          asked += cursor
          if (cursor == null) {
            Page(listOf("a", "b"), "2")
          } else {
            throw DeviceApiException.Generic(422, "cursor is not a token of this API")
          }
        }
      )
      list.more()

      m When "the next page is read, and again, and once more"
      val first = list.more()
      val second = list.more()
      val third = list.more()

      m Then "the list starts over once, with more to come"
      assertEquals(PagedItems(listOf("a", "b"), hasMore = true), first)
      m And "starting over a second time in a row ends it"
      assertEquals(PagedItems(listOf("a", "b"), hasMore = false), second)
      m And "after that nothing is asked"
      assertEquals(second, third)
      assertEquals(listOf(null, "2", null, "2", null), asked)
    }

  @Test
  fun `A list started over twice with a page read in between goes on`() = coScenario {
    m Given "a list of three pages whose cursors are refused now and then"
    val refused = mutableSetOf<String>()
    val list = PagedList(
      Pager { cursor ->
        when (cursor) {
          in refused -> throw DeviceApiException.Generic(422, "cursor is not a token of this API")
          null -> Page(listOf("a"), "2")
          "2" -> Page(listOf("b"), "3")
          else -> Page(listOf("c"), null)
        }
      }
    )
    list.more()

    m When "it starts over, reads its second page, and starts over again"
    refused += "2"
    list.more()
    refused.clear()
    list.more()
    refused += "3"
    val shown = list.more()

    m Then "it is the first page again, with more to come: each cursor was refused once"
    assertEquals(PagedItems(listOf("a"), hasMore = true), shown)
  }

  @Test
  fun `A list started over that has nothing any more is shown with nothing`() = coScenario {
    m Given "a list whose cursor is refused, and which is empty when read again"
    var emptied = false
    val list = PagedList(
      Pager { cursor ->
        when {
          cursor == null && !emptied -> Page(listOf("a", "b"), "2")
          cursor == null -> Page(emptyList(), null)
          else -> throw DeviceApiException.Generic(422, "cursor is not a token of this API")
        }
      }
    )
    list.more()
    emptied = true

    m When "the next page is read"
    val shown = list.more()

    m Then "the list is what the service lists now: nothing"
    assertEquals(PagedItems(emptyList<String>(), hasMore = false), shown)
  }

  @Test
  fun `An item a later page repeats is kept, as the service lists it`() = coScenario {
    m Given "a list whose second page repeats an item of the first"
    val served = Served(
      mapOf(null to Page(listOf("a", "b"), "2"), "2" to Page(listOf("b", "c"), null))
    )

    m When "both pages are read"
    served.list.more()
    val shown = served.list.more()

    m Then "the item is there twice: what is listed is not for this list to choose"
    assertEquals(PagedItems(listOf("a", "b", "b", "c"), hasMore = false), shown)
  }

  @Test
  fun `A page with nothing in it and more to come is read past`() = coScenario {
    // A service that drops what a catalog does not hold after ranking serves such pages
    m Given "a list whose second page is empty and names a third"
    val served = Served(
      mapOf(
        null to Page(listOf("a"), "2"),
        "2" to Page(emptyList(), "3"),
        "3" to Page(listOf("b"), null),
      )
    )
    served.list.more()

    m When "the next page is read"
    val shown = served.list.more()

    m Then "the read goes on to the page that has something"
    assertEquals(PagedItems(listOf("a", "b"), hasMore = false), shown)
    assertEquals(listOf(null, "2", "3"), served.asked)
  }

  @Test
  fun `Empty pages are not read past for ever`() = coScenario {
    m Given "a list that serves nothing but empty pages naming a next one"
    val asked = mutableListOf<String?>()
    val list = PagedList(
      Pager<String> { cursor ->
        asked += cursor
        Page(emptyList(), "${asked.size}")
      }
    )

    m When "it is read"
    val shown = list.more()

    m Then "it is taken as over after ten of them"
    assertEquals(PagedItems(emptyList<String>(), hasMore = false), shown)
    assertEquals(10, asked.size)
  }

  @Test
  fun `A failed read leaves the list as it was and asks for the same page next`() =
    coScenario {
      m Given "a list of two pages whose second fails once"
      val served = Served(
        mapOf(null to Page(listOf("a"), "2"), "2" to Page(listOf("b"), null))
      )
      served.list.more()
      served.failure = DeviceApiException.Generic(502, "upstream")

      m When "the next page is read, fails, and is read again"
      val failure = runCatching { served.list.more() }.exceptionOrNull()
      served.failure = null
      val shown = served.list.more()

      m Then "the failure reached the reader"
      assertInstanceOf(DeviceApiException::class.java, failure)
      m And "the second read asked for the same page and added it"
      assertEquals(PagedItems(listOf("a", "b"), hasMore = false), shown)
      assertEquals(listOf(null, "2", "2"), served.asked)
    }
}
