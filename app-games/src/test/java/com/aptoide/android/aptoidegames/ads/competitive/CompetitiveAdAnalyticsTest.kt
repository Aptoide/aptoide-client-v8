package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.native_ads.RecordingAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveAdAnalyticsTest {

  private val recorded = RecordingAnalytics()
  private val analytics = CompetitiveAdAnalytics(recorded.generic(), versionCode = 711)

  @Test
  fun `Each surface reports the card by its own names, and the ad it took the place of`() =
    scenario {
      m Given "the card on a search and on a page"
      val search = CompetitiveTrigger.Search("block blast secret")
      val page = CompetitiveTrigger.Page(BLOCK_BLAST)

      m When "it is shown, touched and installed from"
      analytics.sendImpression(rule(), search, mmpLinks = true)
      analytics.sendClick(rule(), search, CompetitiveTarget.INSTALL)
      analytics.sendInstall(rule(), page)

      m Then "the events are those of the specification"
      assertEquals(
        listOf("comp_ad_search_impression", "comp_ad_search_click", "comp_ad_appview_install"),
        recorded.names(),
      )
      assertTrue(recorded.names().all { it.length <= 40 })
      val (impression, click, install) = recorded.events.map { it.second.orEmpty() }
      assertEquals("rtb", impression["displaced"])
      assertEquals("like", impression["headline"])
      assertEquals("true", impression["mmp_links"].toString())
      assertEquals("install", click["target"])
      assertEquals("max", install["displaced"])
      assertEquals(BLOCK_BLAST, install["trigger_package"])

      m And "what was searched for is in none"
      assertFalse(recorded.events.any { "secret" in it.toString() })
    }
}
