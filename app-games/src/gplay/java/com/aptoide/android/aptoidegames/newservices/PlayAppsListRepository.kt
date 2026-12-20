package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.catalog.CatalogParent
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_categories.domain.categorySlug
import cm.aptoide.pt.feature_categories.domain.newServicesCategoryName
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The apps lists of the Play build. The catalog is read from the new services, and v7 keeps
 * what only it serves: the AppCoins listings, and whatever is addressed the v7 way - an url,
 * a list of packages.
 *
 * Each read goes to exactly one of the two, decided by what is asked.
 */
@Singleton
internal class PlayAppsListRepository @Inject constructor(
  @V7Backend private val v7: AppsListRepository,
  private val newServices: DeviceApiAppsDataSource,
) : AppsListRepository {

  override suspend fun getAppsList(url: String, bypassCache: Boolean): List<App> =
    NewServicesListingUrl.parse(url)
      ?.let {
        newServices.browse(
          category = it.category,
          sort = it.sort,
          limit = it.limit,
          refresh = bypassCache,
        )
      }
      ?: v7.getAppsList(url, bypassCache)

  override suspend fun getRecommended(path: String): List<App> =
    path.packageNameOnly()
      ?.let { newServices.related(packageName = it) }
      ?: v7.getRecommended(path)

  override suspend fun getCategoryAppsList(categoryName: String): List<App> =
    newServices.browse(category = categoryName.amongTheGames(), limit = CATEGORY_PAGE)

  override suspend fun getAppVersions(packageName: String): List<App> =
    v7.getAppVersions(packageName)

  override suspend fun getAppsList(packageNames: String): List<App> =
    v7.getAppsList(packageNames)

  override suspend fun getSortedAppsList(sort: String, limit: Int): List<App> =
    if (sort.startsWith(APPCOINS_SORT_PREFIX)) {
      v7.getSortedAppsList(sort, limit)
    } else {
      newServices.browse(
        category = CatalogParent.GAMES,
        sort = sort.toNewServicesSort(),
        limit = limit,
      )
    }

  // The build lists the games alone, so a category named without its parent, as an old route
  // names it, is one of them. Asked for by the slug alone it could be an app category: the
  // service reads `sports` as the applications' one
  private fun String.amongTheGames(): String =
    if (categorySlug(this) != this || this == CatalogParent.GAMES) {
      this
    } else {
      newServicesCategoryName(slug = this, parent = CatalogParent.GAMES)
    }

  // The package of a path that names nothing but one. Anything more, such as the AppCoins
  // section, is a v7 notion.
  private fun String.packageNameOnly(): String? {
    if (!startsWith(PACKAGE_NAME)) return null
    val packageName = removePrefix(PACKAGE_NAME)
    return packageName.takeIf { it.isNotBlank() && "/" !in it }
  }

  private companion object {
    const val PACKAGE_NAME = "package_name="
    const val APPCOINS_SORT_PREFIX = "appc"

    // As many as a category shows in v7, which has no limit of its own and answers with 50
    const val CATEGORY_PAGE = 50
  }
}
