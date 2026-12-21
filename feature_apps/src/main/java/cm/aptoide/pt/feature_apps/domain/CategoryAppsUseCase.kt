package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.feature_apps.data.AppsListRepository
import javax.inject.Inject

class CategoryAppsUseCase @Inject constructor(
  private val appsListRepository: AppsListRepository
) : AppsListUseCase {

  /**
   * [source] - a categoryName to get apps for
   */
  override suspend fun getAppsList(source: String) =
    appsListRepository.getCategoryAppsList(categoryName = source)

  override suspend fun pager(source: String) =
    appsListRepository.categoryAppsPager(categoryName = source)

  /** The same lists in the order [sort] names, the way v7 names it. */
  fun sortedBy(sort: String): AppsListUseCase = object : AppsListUseCase {
    override suspend fun getAppsList(source: String) =
      appsListRepository.getCategoryAppsList(categoryName = source, sort = sort)

    override suspend fun pager(source: String) =
      appsListRepository.categoryAppsPager(categoryName = source, sort = sort)
  }
}
