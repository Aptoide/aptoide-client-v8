package com.aptoide.android.aptoidegames.mmp

import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// What an install from a row of the home is told to come from.
internal class BundleUTMSetupTest {

  @Test
  fun `A row of a home of the new services is told by its kind and place`() = scenario {
    m Given "rows named by the new services' home: a collection and a top chart"
    m When "what installs from each come from is asked"
    val collection = getBundleHomeUTMInfo("home-app_collection-3", Type.APP_GRID)
    val chart = getBundleHomeUTMInfo("home-top_chart-1", Type.CAROUSEL)

    m Then "each is its own name"
    assertEquals(UTMInfo(utmContent = "home-app_collection-3"), collection)
    assertEquals(UTMInfo(utmContent = "home-top_chart-1"), chart)
  }

  @Test
  fun `To see all of a row of the new services is told by the name of the row`() = scenario {
    m Given "what a row named by the service offers, and what one named by kind and place does"
    m When "what installs from seeing all of each come from is asked"
    val named = getBundleSeeAllUTMInfo("home-top-royale-more")
    val placed = getBundleSeeAllUTMInfo("home-app_collection-3-more")

    m Then "each is the name of its row, told as the rows of v7 tell seeing all"
    assertEquals(UTMInfo(utmContent = "top-royale-seeall"), named)
    assertEquals(UTMInfo(utmContent = "app_collection-3-seeall"), placed)
  }

  @Test
  fun `A promo card is told by its kind, whichever home placed it`() = scenario {
    m Given "a news card of v7 and one of the new services"
    m When "what installs from each come from is asked"
    val ofV7 = getBundleHomeUTMInfo("news-item-1", Type.NEWS_ITEM)
    val ofV1 = getBundleHomeUTMInfo("home-card-news-1", Type.NEWS_ITEM)

    m Then "both are a promo card of news"
    val news = UTMInfo(
      utmMedium = "promo-card",
      utmCampaign = "news",
      utmContent = "home-promo-card",
    )
    assertEquals(news, ofV7)
    assertEquals(news, ofV1)
  }

  @Test
  fun `The rows of v7 are told as before`() = scenario {
    m Given "rows of v7: one with a name of its own, one of a group, and one that is neither"
    m When "what installs from each come from is asked"
    val named = getBundleHomeUTMInfo("apps-group-editors-choice", Type.CAROUSEL)
    val grouped = getBundleHomeUTMInfo("apps-group-racing", Type.APP_GRID)
    val other = getBundleHomeUTMInfo("my-games", Type.MY_GAMES)

    m Then "nothing changed for them"
    assertEquals(UTMInfo(utmContent = "home-editors-choice"), named)
    assertEquals(UTMInfo(utmContent = "home-racing"), grouped)
    assertEquals(UTMInfo(), other)
  }

  @ParameterizedTest
  @CsvSource(
    "featured-appcoins, home-get-rewarded",
    "just-arrived, home-just-arrived",
    "trending, home-trending",
    "editors-choice, home-editors-choice",
    "action-games, home-action-games",
    "christmas-time, home-christmas-time",
  )
  fun `A row is told the same on both homes`(name: String, content: String) = scenario {
    m Given "the row $name of a home of v7 and of one of the new services"
    m When "what installs from each come from is asked"
    val ofV7 = getBundleHomeUTMInfo("apps-group-$name", Type.APP_GRID)
    val ofV1 = getBundleHomeUTMInfo("home-$name", Type.APP_GRID)

    m Then "both are $content"
    assertEquals(UTMInfo(utmContent = content), ofV7)
    assertEquals(UTMInfo(utmContent = content), ofV1)
  }

  @ParameterizedTest
  @CsvSource(
    "featured-appcoins, get-rewarded-seeall",
    "just-arrived, just-arrived-seeall",
    "trending, trending-seeall",
    "editors-choice, editors-choice-seeall",
    "action-games, action-games-seeall",
  )
  fun `Seeing all of a row is told the same on both homes`(name: String, content: String) =
    scenario {
      m Given "the offer to see all of the row $name on a home of v7 and on one of v1"
      m When "what installs from each come from is asked"
      val ofV7 = getBundleSeeAllUTMInfo("apps-group-$name-more")
      val ofV1 = getBundleSeeAllUTMInfo("home-$name-more")

      m Then "both are $content"
      assertEquals(UTMInfo(utmContent = content), ofV7)
      assertEquals(UTMInfo(utmContent = content), ofV1)
    }

  @Test
  fun `The end of an offer is taken off for a row of the new services as for one of v7`() =
    scenario {
      m Given "the get-rewarded row of the new services, asked with and without the offer's end"
      m When "what installs from it and from its See All come from is asked"
      val row = getBundleHomeUTMInfo("home-featured-appcoins-more", Type.APP_GRID)
      val seeAll = getBundleSeeAllUTMInfo("home-featured-appcoins")

      m Then "they are told as the row of v7 is"
      assertEquals(UTMInfo(utmContent = "home-get-rewarded"), row)
      assertEquals(UTMInfo(utmContent = "get-rewarded-seeall"), seeAll)
    }
}
