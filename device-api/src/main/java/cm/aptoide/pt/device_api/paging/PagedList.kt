package cm.aptoide.pt.device_api.paging

/**
 * A cursor-paginated list as its screen holds it: everything read so far, growing by a page
 * each time [more] is called. One of these reads one list once, as its [pager] does.
 *
 * A page can come back with nothing in it and still not be the last: a service that ranks
 * its whole catalog and only then drops what a build's catalog does not hold serves such
 * pages. They are read past, so that a list never shows as over while there may be more
 * further on. That has to end somewhere: after [MAX_EMPTY_PAGES] in a row the list is taken
 * as over.
 */
class PagedList<T>(private val pager: Pager<T>) {

  private var items: List<T> = emptyList()

  /**
   * Everything read so far with the next page added, and whether there is more after it. A
   * failure leaves what was read as it was, and the same page is read on the next call.
   */
  suspend fun more(): PagedItems<T> {
    var emptyPages = 0
    while (true) {
      val step = pager.next() ?: return PagedItems(items, hasMore = false)
      // A list read again from its first page replaces what its old cursors had served
      items = if (step.restarted) step.items else items + step.items
      if (step.items.isNotEmpty() || !step.hasMore) return PagedItems(items, step.hasMore)
      if (++emptyPages == MAX_EMPTY_PAGES) return PagedItems(items, hasMore = false)
    }
  }

  private companion object {
    const val MAX_EMPTY_PAGES = 10
  }
}

/** What a [PagedList] holds after a read: all of it, and whether [more][PagedList.more] is left. */
data class PagedItems<T>(
  val items: List<T>,
  val hasMore: Boolean,
)
