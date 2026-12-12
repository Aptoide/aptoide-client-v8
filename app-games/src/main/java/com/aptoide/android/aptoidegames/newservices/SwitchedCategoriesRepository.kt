package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.feature_categories.data.CategoriesRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.DeviceApiCategoriesDataSource
import cm.aptoide.pt.feature_categories.domain.AppCategory
import cm.aptoide.pt.feature_categories.domain.Category
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The categories, read from the new services or from v7 as [SurfaceBackend] says, asked on
 * every read. From the new services they are all the service lists for the [catalog], in
 * its order: the url a list is asked by is a v7 address and says nothing to them.
 *
 * A catalog that cannot be browsed by category keeps its categories in v7, where they can
 * be opened. So do the categories installed apps belong to, which only v7 tells.
 */
@Singleton
internal class SwitchedCategoriesRepository @Inject constructor(
  @V7Backend private val v7: CategoriesRepository,
  private val categories: DeviceApiCategoriesDataSource,
  private val catalog: CatalogVariant,
  private val surfaces: SurfaceBackend,
) : CategoriesRepository {

  override suspend fun getCategoriesList(url: String): List<Category> =
    if (catalog.browsesCategories && surfaces.readsV1(Surface.CATEGORIES)) {
      categories.allCategories()
    } else {
      v7.getCategoriesList(url)
    }

  override suspend fun getGlobalCategoriesList(url: String): List<Category> =
    v7.getGlobalCategoriesList(url)

  override suspend fun getAppsCategories(packageNames: List<String>): List<AppCategory> =
    v7.getAppsCategories(packageNames)
}
