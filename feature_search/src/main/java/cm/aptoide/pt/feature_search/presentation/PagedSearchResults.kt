package cm.aptoide.pt.feature_search.presentation

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App

/**
 * The results of one search as they add up, read from [pager] a page at a time.
 *
 * A page can come back with nothing in it and still not be the last: a service that ranks
 * its whole catalog and only then drops what this build's catalog does not hold serves such
 * pages. They are read past, so that the list never shows as empty while there may be
 * results further on. That has to end somewhere: after [MAX_EMPTY_PAGES] in a row the search
 * is taken as over.
 */
internal class PagedSearchResults(private val pager: Pager<App>) {

  private var apps: List<App> = emptyList()

  /**
   * Everything read so far with the next results added, and whether there are more after
   * them. A failure leaves what was read as it was, and the same page is read on the next
   * call.
   */
  suspend fun more(): SearchUiState.Results {
    var emptyPages = 0
    while (true) {
      val step = pager.next() ?: return shown(hasMore = false)
      // A list read again from its first page replaces what its old cursors had served
      apps = if (step.restarted) step.items else apps + step.items
      if (step.items.isNotEmpty() || !step.hasMore) return shown(hasMore = step.hasMore)
      if (++emptyPages == MAX_EMPTY_PAGES) return shown(hasMore = false)
    }
  }

  private fun shown(hasMore: Boolean) = SearchUiState.Results(apps, hasMore = hasMore)

  private companion object {
    const val MAX_EMPTY_PAGES = 10
  }
}
