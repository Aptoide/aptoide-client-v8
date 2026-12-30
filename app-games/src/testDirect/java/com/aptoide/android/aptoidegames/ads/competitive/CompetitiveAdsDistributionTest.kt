package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.COMPETITIVE_ADS_AVAILABLE
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveAdsDistributionTest {

  @Test
  fun `The builds Aptoide distributes can show the competitive card`() = scenario {
    m Given "a build of this distribution"

    m When "it is asked whether it has the feature"
    val available = COMPETITIVE_ADS_AVAILABLE

    m Then "the feature is in the build"
    assertTrue(available)
  }
}
