package cm.aptoide.pt.feature_apps.data

import cm.aptoide.pt.device_api.paging.Pager

interface AppsListRepository {

  suspend fun getAppsList(url: String, bypassCache: Boolean = false): List<App>

  suspend fun getAppsList(storeId: Long, groupId: Long, bypassCache: Boolean = false): List<App>

  suspend fun getRecommended(path: String): List<App>

  suspend fun getCategoryAppsList(categoryName: String): List<App>

  /**
   * The apps of a category a page at a time, for a backend that pages them: null from one
   * that does not, whose [getCategoryAppsList] is then all there is.
   */
  suspend fun categoryAppsPager(categoryName: String): Pager<App>? = null

  suspend fun getAppVersions(packageName: String): List<App>

  suspend fun getAppsList(packageNames: String): List<App>

  suspend fun getSortedAppsList(sort: String, limit: Int): List<App>
}
