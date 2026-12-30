package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.native_ads.FakeFeatureFlags
import com.aptoide.android.aptoidegames.experiments.competitiveAd
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.searchCategory
import com.aptoide.android.aptoidegames.experiments.searchRows
import com.aptoide.android.aptoidegames.experiments.searchTop
import com.aptoide.android.aptoidegames.experiments.withExperimentTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveAdConfigTest {

  @Test
  fun `The card is an arm of a test whose control is today's ad`() = scenario {
    m Given "the experiment the build declares"

    m When "its arms are read"

    m Then "it is asked by its own key, and only the card's arm draws the card"
    assertTrue(competitiveAd in declaredExperiments)
    assertEquals("exp_comp_ad", competitiveAd.configKey)
    assertEquals("ad", competitiveAd.control)
    assertEquals(listOf("card"), competitiveAd.arms.filter(::showsCompetitiveCard))
    assertFalse(showsCompetitiveCard(competitiveAd.control))
  }

  @Test
  fun `What the results and a page report together fits in what Firebase keeps`() = scenario {
    m Given "a user in the new arm of every test on the way from a search to a page"
    val tags = listOf(searchRows, searchTop, searchCategory, competitiveAd)
      .map { experiment -> experiment.tag(experiment.arms.last()) }

    m When "an install from the page the card opened names them, and the page's own card again"
    val reported = (tags + tags.last()).fold(null as String?) { all, tag ->
      all.withExperimentTag(tag)
    }

    m Then "it is within the 100 characters of a value"
    assertEquals(tags.joinToString(","), reported)
    assertTrue(reported.orEmpty().length <= 100)
  }

  @Test
  fun `The ceiling on the share is a percentage, all of it unless told`() = coScenario {
    m Given "no ceiling, and ceilings in and out of range"

    m When "the ceiling is read"
    val read = listOf(null, 25, -5, 250).map { value ->
      val flags = FakeFeatureFlags()
      value?.let { flags.ints["competitive_ad_max_share"] = it }
      CompetitiveAdConfig.maxShare(flags)
    }

    m Then "each is held between 0 and 100"
    assertEquals(listOf(100, 25, 0, 100), read)
  }
}
