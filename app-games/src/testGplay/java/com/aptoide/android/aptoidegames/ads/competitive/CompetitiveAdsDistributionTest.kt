package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.COMPETITIVE_ADS_AVAILABLE
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

internal class CompetitiveAdsDistributionTest {

  @Test
  fun `The Google Play build never asks for, matches or shows the competitive card`() = scenario {
    m Given "a build of this distribution"

    m When "it is asked whether it has the feature"
    val available = COMPETITIVE_ADS_AVAILABLE

    m Then "the feature is not in the build"
    assertFalse(available)
  }
}
