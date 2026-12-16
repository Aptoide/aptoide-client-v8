package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.extensions.toMb
import cm.aptoide.pt.feature_apps.data.deviceapi.toApp
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// On mobile data, an install asks first when the app is larger than
// MAX_APP_SIZE_METERED_DOWNLOAD (installWithRealChecks, in InstallViewStates.kt). That check
// runs inside a composable and reads the network from the context, so it is not reachable
// from here; what is pinned is the size it reads, App.appSize, for a row of the new services,
// which carried none before and so never asked.
internal class MeteredDownloadSizeTest {

  private val row = AppSummaryResponse(
    packageName = "com.kiloo.subwaysurf",
    name = "Subway Surfers",
    iconUrl = "https://img/icon",
  )

  @Test
  fun `A large row of the new services is large enough to ask on mobile data`() = scenario {
    m Given "a row of the new services for a 600 MB build"
    val large = row.copy(sizeBytes = 600_000_000L)

    m When "it is mapped"
    val app = large.toApp(storeName = "a-store")!!

    m Then "its size is over the limit, as that of a v7 row of the same build is"
    assertTrue(app.appSize.toMb() > MAX_APP_SIZE_METERED_DOWNLOAD)
  }

  @Test
  fun `A row of the new services without a size does not ask on size`() = scenario {
    m Given "a row of the new services that does not say its size, as search results do"

    m When "it is mapped"
    val app = row.toApp(storeName = "a-store")!!

    m Then "its size is under the limit, so only the wifi-only setting can make it ask"
    assertFalse(app.appSize.toMb() > MAX_APP_SIZE_METERED_DOWNLOAD)
  }
}
