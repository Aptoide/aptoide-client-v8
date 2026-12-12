package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App

interface AppsListUseCase {
  suspend fun getAppsList(source: String): List<App>

  /**
   * The same list a page at a time, when it is read from a backend that pages it: null
   * otherwise, and [getAppsList] is then the whole of it.
   */
  suspend fun pager(source: String): Pager<App>? = null
}
