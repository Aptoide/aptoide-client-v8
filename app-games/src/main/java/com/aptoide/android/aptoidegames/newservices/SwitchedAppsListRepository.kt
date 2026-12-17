package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The lists of apps, read from the new services or from v7 as [SurfaceBackend] says, asked
 * on every read. Two lists have an address in the new services: the chart of the catalog,
 * and the apps of a category where the [catalog] can be browsed by category, which come a
 * page at a time to a screen that asks for pages. Each has its own switch.
 *
 * Everything else is addressed the v7 way - an url of the v7 home, a list of packages, the
 * AppCoins charts - and is v7's until what addresses it moves.
 *
 * Nothing the new services answer is looked for in v7 afterwards.
 */
@Singleton
internal class SwitchedAppsListRepository @Inject constructor(
  @V7Backend private val v7: AppsListRepository,
  private val apps: DeviceApiAppsDataSource,
  private val catalog: CatalogVariant,
  private val surfaces: SurfaceBackend,
) : AppsListRepository {

  override suspend fun getAppsList(url: String, bypassCache: Boolean): List<App> =
    v7.getAppsList(url, bypassCache)

  override suspend fun getRecommended(path: String): List<App> = v7.getRecommended(path)

  override suspend fun getCategoryAppsList(categoryName: String): List<App> =
    if (readsCategoriesFromV1()) {
      apps.browse(category = categoryName, limit = CATEGORY_PAGE)
    } else {
      v7.getCategoryAppsList(categoryName)
    }

  // Every page is asked for the way the first is: a cursor is only good for that
  override suspend fun categoryAppsPager(categoryName: String): Pager<App>? =
    if (readsCategoriesFromV1()) {
      Pager { cursor ->
        apps.browsePage(category = categoryName, cursor = cursor, limit = CATEGORY_PAGE)
      }
    } else {
      null
    }

  override suspend fun getCategoryAppsList(categoryName: String, sort: String): List<App> =
    if (readsCategoriesFromV1()) {
      apps.browse(category = categoryName, sort = sort.toNewServicesSort(), limit = CATEGORY_PAGE)
    } else {
      v7.getCategoryAppsList(categoryName, sort)
    }

  override suspend fun categoryAppsPager(categoryName: String, sort: String): Pager<App>? =
    if (readsCategoriesFromV1()) {
      val newServicesSort = sort.toNewServicesSort()
      Pager { cursor ->
        apps.browsePage(
          category = categoryName,
          sort = newServicesSort,
          cursor = cursor,
          limit = CATEGORY_PAGE,
        )
      }
    } else {
      v7.categoryAppsPager(categoryName, sort)
    }

  override suspend fun getAppVersions(packageName: String): List<App> =
    v7.getAppVersions(packageName)

  override suspend fun getAppsList(packageNames: String): List<App> =
    v7.getAppsList(packageNames)

  // The chart is of the whole catalog of the build, as the v7 one is of the whole store
  override suspend fun getSortedAppsList(sort: String, limit: Int): List<App> =
    if (!sort.startsWith(APPCOINS_SORT_PREFIX) && surfaces.readsV1(Surface.LISTINGS)) {
      apps.chart(sort = sort.toNewServicesSort(), limit = limit)
    } else {
      v7.getSortedAppsList(sort, limit)
    }

  // A catalog that cannot be browsed by category has nothing to switch: the config is not
  // even asked
  private suspend fun readsCategoriesFromV1() =
    catalog.browsesCategories && surfaces.readsV1(Surface.CATEGORIES)

  private companion object {
    // The new services chart the apps with AppCoins only within a category
    const val APPCOINS_SORT_PREFIX = "appc"

    // As many as a category shows in v7, which has no limit of its own and answers with 50.
    // It is also the most the new services give in one page
    const val CATEGORY_PAGE = 50
  }
}
