package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.feature_categories.domain.storeCategoriesUrl
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.deviceapi.DeviceApiHomeDataSource
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * The home, answered whole by the new services when [SurfaceBackend] says it reads them,
 * asked on every read. Sent back to v7 this serves nothing, and the rows of v7 are read.
 *
 * A row of categories shows the categories its section lists where the categories of the
 * [catalog] read the new services. Where they read v7 - a catalog that is not browsed by
 * category, or categories sent back - the row keeps the place the service gave it and reads
 * the categories of the store from v7, which are the ones that can be opened.
 *
 * There is no falling back: a home the new services fail to answer fails.
 *
 * The client of the new services is built on the first read that needs it: this is made
 * when the app starts, before anything says which backend the home reads.
 */
@Singleton
internal class SwitchedHomeSource @Inject constructor(
  private val home: Provider<DeviceApiHomeDataSource>,
  private val catalog: CatalogVariant,
  private val surfaces: SurfaceBackend,
  @StoreName private val storeName: String,
) : HomeSource {

  override suspend fun bundles(refresh: Boolean): List<Bundle>? {
    if (!surfaces.readsV1(Surface.HOME)) return null
    val rows = home.get().home(refresh)
    if (rows.none { it.type == Type.CATEGORIES }) return rows
    val listsCategories = catalog.browsesCategories && surfaces.readsV1(Surface.CATEGORIES)
    return if (listsCategories) {
      rows.filterNot { it.listsNoCategory() }
    } else {
      rows.map { it.readingCategoriesFromV7() }
    }
  }

  // A grid with nothing to list is no row, where what it lists is what is shown
  private fun Bundle.listsNoCategory(): Boolean =
    (content as? BundleContent.Categories)?.categories?.isEmpty() == true

  private fun Bundle.readingCategoriesFromV7(): Bundle =
    if (type == Type.CATEGORIES) {
      copy(content = null, view = storeCategoriesUrl(storeName))
    } else {
      this
    }
}
