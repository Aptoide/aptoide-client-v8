package cm.aptoide.pt.feature_apps.data

import cm.aptoide.pt.device_api.paging.Pager

interface AppsListRepository {

  suspend fun getAppsList(url: String, bypassCache: Boolean = false): List<App>

  suspend fun getRecommended(path: String): List<App>

  suspend fun getCategoryAppsList(categoryName: String): List<App>

  /**
   * The apps of a category a page at a time, for a backend that pages them: null from one
   * that does not, whose [getCategoryAppsList] is then all there is.
   */
  suspend fun categoryAppsPager(categoryName: String): Pager<App>? = null

  /**
   * The apps of a category in the order [sort] names, the way v7 names it (`pdownloads`,
   * `latest`, `alpha`). A backend that knows no other order answers [getCategoryAppsList].
   */
  suspend fun getCategoryAppsList(categoryName: String, sort: String): List<App> =
    getCategoryAppsList(categoryName)

  /** [categoryAppsPager] in the order [sort] names, as [getCategoryAppsList] with a sort. */
  suspend fun categoryAppsPager(categoryName: String, sort: String): Pager<App>? =
    categoryAppsPager(categoryName)

  suspend fun getAppVersions(packageName: String): List<App>

  suspend fun getAppsList(packageNames: String): List<App>

  suspend fun getSortedAppsList(sort: String, limit: Int): List<App>
}
