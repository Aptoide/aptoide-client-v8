package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.catalog.CatalogParent
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.feature_categories.data.CategoriesRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.DeviceApiCategoriesDataSource
import cm.aptoide.pt.feature_categories.domain.AppCategory
import cm.aptoide.pt.feature_categories.domain.Category
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The categories, read from the new services or from v7 as [SurfaceBackend] says, asked on
 * every read. From the new services they are the ones the service lists for the catalog of
 * the build, in its order: the url a list is asked by is a v7 address and says nothing to
 * them. Aptoide lists them all. A games store ([isGamesStore]) lists the games' half alone,
 * without the categories known to hold no games, as Aptoide Games on Google Play does, and
 * whatever list is asked. The home does the same for a row whose categories the service
 * sent with it ([SwitchedHomeSource]), so that no tile opens a category the categories
 * screen does not show.
 *
 * The categories installed apps belong to are v7's, which alone tells them.
 */
@Singleton
internal class SwitchedCategoriesRepository @Inject constructor(
  @V7Backend private val v7: CategoriesRepository,
  private val catalog: CatalogVariant,
  private val categories: DeviceApiCategoriesDataSource,
  private val surfaces: SurfaceBackend,
) : CategoriesRepository {

  override suspend fun getCategoriesList(url: String): List<Category> =
    if (surfaces.readsV1(Surface.CATEGORIES)) {
      if (catalog.isGamesStore()) {
        categories.categories(parent = CatalogParent.GAMES)
      } else {
        categories.allCategories()
      }
    } else {
      v7.getCategoriesList(url)
    }

  override suspend fun getGlobalCategoriesList(url: String): List<Category> =
    v7.getGlobalCategoriesList(url)

  override suspend fun getAppsCategories(packageNames: List<String>): List<AppCategory> =
    v7.getAppsCategories(packageNames)
}
