package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogParent
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.feature_categories.domain.Category

/**
 * Whether the catalog is the one of a games store: Aptoide Games, in its own build and on
 * Google Play. Such a store shows game categories alone, though its catalog may hold some
 * applications and the service lists their categories too.
 */
internal fun CatalogVariant.isGamesStore(): Boolean =
  this === CatalogVariant.AptoideGames || this === CatalogVariant.GoogleCertified

/**
 * Those of these categories a build reading [catalog] shows. All of them, but in a games
 * store, which shows the games' that are not known to hold none: what its list of categories
 * asks the service for, so that a row holding categories shows no other.
 */
internal fun List<Category>.shownIn(catalog: CatalogVariant): List<Category> =
  if (catalog.isGamesStore()) {
    filter { it.parent == CatalogParent.GAMES && it.appCount != 0 }
  } else {
    this
  }
