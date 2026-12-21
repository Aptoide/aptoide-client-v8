package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.feature_apps.data.deviceapi.toApp
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// On mobile data an install asks first when the user chose Wi-Fi only, or when the app is
// larger than 500 MB. A row of the new services carried no size before, so it asked only for
// the setting.
internal class MeteredDownloadSizeTest {

  private val row = AppSummaryResponse(
    packageName = "com.kiloo.subwaysurf",
    name = "Subway Surfers",
    iconUrl = "https://img/icon",
  )

  @Test
  fun `An install asks on mobile data for the setting or for a size over 500 MB`() = scenario {
    m Given "a network that is metered or not, the Wi-Fi only setting, and sizes around the limit"
    val cases = listOf(
      Triple(true, false, 500_000_000L) to false,
      Triple(true, false, 500_000_001L) to true,
      Triple(true, false, 0L) to false,
      Triple(true, true, 0L) to true,
      Triple(false, false, 3_000_000_000L) to false,
      Triple(false, true, 3_000_000_000L) to false,
    )

    m When "each is asked whether the install asks first"
    val asked = cases.map { (case, _) ->
      val (metered, wifiOnly, size) = case
      asksBeforeMeteredDownload(metered = metered, wifiOnly = wifiOnly, appSize = size)
    }

    m Then "it asks only on a metered network, for the setting or over the limit"
    assertEquals(cases.map { it.second }, asked)
  }

  @Test
  fun `A large row of the new services asks on mobile data`() = scenario {
    m Given "a row of the new services for a 600 MB build"
    val large = row.copy(sizeBytes = 600_000_000L)

    m When "it is mapped and installed on mobile data without the Wi-Fi only setting"
    val app = large.toApp(storeName = "a-store", campaignRepository = null)!!
    val asks = asksBeforeMeteredDownload(metered = true, wifiOnly = false, appSize = app.appSize)

    m Then "it asks, as a v7 row of the same build does"
    assertTrue(asks)
  }

  @Test
  fun `A row of the new services without a size does not ask on size`() = scenario {
    m Given "a row of the new services that does not say its size, as search results do"

    m When "it is mapped and installed on mobile data without the Wi-Fi only setting"
    val app = row.toApp(storeName = "a-store", campaignRepository = null)!!
    val asks = asksBeforeMeteredDownload(metered = true, wifiOnly = false, appSize = app.appSize)

    m Then "it does not ask: only the setting can make it"
    assertFalse(asks)
  }
}
