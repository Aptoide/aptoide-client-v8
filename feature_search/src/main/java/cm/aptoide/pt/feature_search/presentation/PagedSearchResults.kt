package cm.aptoide.pt.feature_search.presentation

import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App

/**
 * The results of one search as they add up, read from [pager] a page at a time: a
 * [PagedList] of them, shown as results.
 */
internal class PagedSearchResults(pager: Pager<App>) {

  private val results = PagedList(pager)

  /**
   * Everything read so far with the next results added, and whether there are more after
   * them. A failure leaves what was read as it was, and the same page is read on the next
   * call.
   */
  suspend fun more(): SearchUiState.Results =
    results.more().let { SearchUiState.Results(it.items, hasMore = it.hasMore) }
}
