package com.aptoide.android.aptoidegames.home

import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.CampaignImpl
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.homeTrending
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE
import org.junit.jupiter.params.provider.ValueSource

// The chart rows of the home as ranked columns: which rows they are, how their apps fall into
// columns, how wide a column is, and where a tapped app leads.
internal class HomeTrendingTest {

  private fun row(tag: String, type: Type = Type.APP_GRID) =
    Bundle(title = "Trending", actions = emptyList(), type = type, tag = tag)

  private fun apps(count: Int): List<App> =
    List(count) { emptyApp.copy(appId = it.toLong(), packageName = "app.$it") }

  // The columns as the indices of their apps, which are the apps' places in the row
  private fun List<List<IndexedValue<App>>>.shape(): List<List<Int>> =
    map { column -> column.map { it.index } }

  @Test
  fun `The experiment has today's row as control and the ranked columns as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the trending one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "home_trending" }

      m Then "it is declared with two arms and today's row is the control"
      assertEquals(listOf("row", TRENDING_RANKED), experiment?.arms)
      assertEquals("row", experiment?.control)
      m And "it is the one the home's slot reads"
      assertEquals(homeTrending, experiment)
    }

  @ParameterizedTest
  @ValueSource(strings = ["apps-group-trending", "apps-group-top-apps", "apps-group-top-games"])
  fun `A grid of apps with a chart tag is a chart row`(tag: String) = scenario {
    m Given "a grid of apps with the tag '$tag'"
    val bundle = row(tag)

    m When "it is asked whether it is a chart row"
    val isChart = bundle.isChartRow()

    m Then "it is"
    assertTrue(isChart)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["APP_GRID"], mode = EXCLUDE)
  fun `A chart tag drawn another way is not a chart row`(type: Type) = scenario {
    m Given "rows with each chart tag drawn as $type"
    val bundles = listOf(CHART_TRENDING_TAG, CHART_TOP_APPS_TAG, CHART_TOP_GAMES_TAG)
      .map { row(it, type) }

    m When "each is asked whether it is a chart row"
    val charts = bundles.filter { it.isChartRow() }

    m Then "none is"
    assertEquals(emptyList<Bundle>(), charts)
  }

  @Test
  fun `A promo card with a chart tag is not a chart row`() = scenario {
    m Given "a card of a home answered whole, with the trending tag"
    val card = row(CHART_TRENDING_TAG).copy(
      content = BundleContent.Promo(
        headline = "Play now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToApp(randomApp),
      )
    )

    m When "it is asked whether it is a chart row"
    val isChart = card.isChartRow()

    m Then "it is not"
    assertFalse(isChart)
  }

  @Test
  fun `A grid of apps that holds its apps with a chart tag is a chart row`() = scenario {
    m Given "a grid of apps with the trending tag whose home said its apps"
    val bundle = row(CHART_TRENDING_TAG).copy(content = BundleContent.Apps(apps(5)))

    m When "it is asked whether it is a chart row"
    val isChart = bundle.isChartRow()

    m Then "it is"
    assertTrue(isChart)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "apps-group-action-games", "apps-group-must-play-games", "apps-group-just-arrived",
      "apps-group-editors-choice", "apps-group-trending-more", "apps-group-top", "trending", "",
    ]
  )
  fun `A grid of apps with a genre or themed tag is not a chart row`(tag: String) = scenario {
    m Given "a grid of apps with the tag '$tag'"
    val bundle = row(tag)

    m When "it is asked whether it is a chart row"
    val isChart = bundle.isChartRow()

    m Then "it is not"
    assertFalse(isChart)
  }

  @ParameterizedTest
  @CsvSource("0, true", "0, false", "2, true", "2, false")
  fun `A row of fewer than three apps has no columns`(count: Int, hasSeeAll: Boolean) =
    scenario {
      m Given "a chart row of $count apps, with See All: $hasSeeAll"
      val row = apps(count)

      m When "its apps are put in ranked columns"
      val columns = rankedColumns(row, hasSeeAll)

      m Then "there are none: the row is drawn as today"
      assertNull(columns)
    }

  @ParameterizedTest
  @CsvSource(
    delimiter = '|',
    value = [
      "3  | true  | 0,1,2",
      "3  | false | 0,1,2",
      "4  | true  | 0,1,2",
      "4  | false | 0,1,2;3",
      "9  | true  | 0,1,2;3,4,5;6,7,8",
      "9  | false | 0,1,2;3,4,5;6,7,8",
      "10 | true  | 0,1,2;3,4,5;6,7,8",
      "10 | false | 0,1,2;3,4,5;6,7,8;9",
      "15 | true  | 0,1,2;3,4,5;6,7,8;9,10,11;12,13,14",
      "15 | false | 0,1,2;3,4,5;6,7,8;9,10,11;12,13,14",
      "20 | true  | 0,1,2;3,4,5;6,7,8;9,10,11;12,13,14",
      "20 | false | 0,1,2;3,4,5;6,7,8;9,10,11;12,13,14",
    ]
  )
  fun `The apps fall into columns of three in their order`(
    count: Int,
    hasSeeAll: Boolean,
    expected: String,
  ) = scenario {
    m Given "a chart row of $count apps, with See All: $hasSeeAll"
    val row = apps(count)

    m When "its apps are put in ranked columns"
    val columns = rankedColumns(row, hasSeeAll)

    m Then "the columns hold the places $expected"
    val shape = expected.split(';').map { column -> column.split(',').map(String::toInt) }
    assertEquals(shape, columns?.shape())
    m And "each place holds the app the row has there"
    columns?.flatten()?.forEach { assertEquals(row[it.index], it.value) }
  }

  @ParameterizedTest
  @CsvSource("320, 248", "360, 288", "411, 339", "600, 360", "200, 240", "1000, 360")
  fun `A column leaves the next one peeking and stays within its bounds`(
    viewport: Int,
    width: Int,
  ) = scenario {
    m Given "a home $viewport dp wide"
    val screen = viewport.dp

    m When "the width of a column is read"
    val column = rankedColumnWidth(screen)

    m Then "it is $width dp"
    assertEquals(width.dp, column)
  }

  @ParameterizedTest
  @ValueSource(ints = [320, 360, 411, 600])
  fun `On a phone a column fits on the screen and leaves the name room`(viewport: Int) =
    scenario {
      m Given "a phone $viewport dp wide"
      val screen = viewport.dp

      m When "a column is laid out on it"
      val column = rankedColumnWidth(screen)

      m Then "the column fits between the padding at both ends"
      assertTrue(column <= screen - 32.dp, "$column on $screen")
      m And "the name keeps room for a few letters beside the icon, rank and button"
      assertTrue(rankedNameWidth(column) >= 32.dp, "${rankedNameWidth(column)} on $screen")
    }

  @Test
  fun `The name has the room a column gives it less the rest of the line`() = scenario {
    m Given "the column of a 320 dp phone and the one of a 411 dp phone"
    val narrow = rankedColumnWidth(320.dp)
    val usual = rankedColumnWidth(411.dp)

    m When "the room of the name is read in each"
    val narrowName = rankedNameWidth(narrow)
    val usualName = rankedNameWidth(usual)

    m Then "it is the column less the icon, paddings, rank, gap and button"
    assertEquals(36.dp, narrowName)
    assertEquals(127.dp, usualName)
  }

  @Test
  fun `Three rows of a column are as high as three chart rows and their gaps`() = scenario {
    m Given "a column of three apps of 64 dp, 8 dp apart"
    m When "its height is read"
    val height = rankedColumnHeight()

    m Then "it is 208 dp"
    assertEquals(208.dp, height)
    m And "the row while it loads is as high as its header and three rows"
    assertEquals(250.dp, rankedLoadingHeight())
  }

  @ParameterizedTest
  @ValueSource(ints = [0, 1, 4, 14])
  fun `A tapped app opens the app view with the route and position of today's row`(index: Int) =
    scenario {
      m Given "the app at place $index of a chart row, with a campaign of its own"
      val app = emptyApp.copy(
        appId = 42,
        packageName = "com.example.game",
        campaigns = CampaignImpl(
          impressions = emptyList(),
          clicks = emptyList(),
          downloads = emptyList(),
          campaignId = "campaign-7",
          repository = object : CampaignRepository {
            override suspend fun knock(url: String) = Unit
          },
        ),
      )

      m When "it is tapped in the ranked columns"
      val route = rankedAppRoute(app, index)

      m Then "the route is the one a tap on today's row opens"
      val today = buildAppViewRoute(appSource = app, utmCampaign = app.campaigns?.campaignId)
        .withItemPosition(index)
      assertEquals(today, route)
      m And "it reports the place in the row, not the rank shown"
      assertTrue(route.contains("itemPosition=$index"), route)
      m And "it carries the campaign"
      assertTrue(route.contains("campaign-7"), route)
    }

  @Test
  fun `A tapped app with no campaign opens the app view as today's row does`() = scenario {
    m Given "the first app of a chart row, with no campaign"
    val app = emptyApp.copy(appId = 7, packageName = "com.example.other")

    m When "it is tapped in the ranked columns"
    val route = rankedAppRoute(app, 0)

    m Then "the route is the one a tap on today's row opens"
    assertEquals(
      buildAppViewRoute(appSource = app, utmCampaign = null).withItemPosition(0),
      route,
    )
  }
}
