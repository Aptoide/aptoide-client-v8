package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant

/**
 * The catalog this build reads from the device API, one definition per kind of build.
 * Aptoide Games off Google Play reads the catalog curated for it. Its apkfy fallback does
 * not: see [com.aptoide.android.aptoidegames.apkfy.di.ApkfyFallbackModule].
 */
internal val CATALOG_VARIANT = CatalogVariant.AptoideGames
