package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.newservices.di.DeviceApiNetworkModule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// The catalog a build reads decides every app it can show, so which one is a product decision.
// Each build takes it from its own source set; this runs in every build and pins all three, so
// that none can drift as a side effect of another change.
internal class CatalogVariantConfigTest {

  @Test
  fun `Each build reads the catalog decided for it`() = scenario {
    m Given "the brand and the distribution this build is of"
    val decided = when {
      // Google Play only allows what Google certifies
      BuildConfig.FLAVOR_distribution == "gplay" -> CatalogVariant.GoogleCertified
      BuildConfig.FLAVOR_brand == "vanilla" -> CatalogVariant.Whole
      else -> CatalogVariant.AptoideGames
    }

    m When "the catalog of the build is read"
    val catalog = CATALOG_VARIANT

    m Then "it is the one decided for that brand and distribution"
    assertEquals(decided, catalog)
    m And "it is the one handed to everything that reads the device API"
    assertEquals(decided, DeviceApiNetworkModule.provideCatalogVariant())
  }
}
