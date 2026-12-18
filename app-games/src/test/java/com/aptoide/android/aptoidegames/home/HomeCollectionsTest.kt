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
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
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

// The themed rows of the home: which rows they are, which apps the grid arm lays out on how
// many lines, and where a tap on one of them leads.
internal class HomeCollectionsTest {

  private fun row(tag: String, type: Type = Type.APP_GRID) =
    Bundle(title = "A row", actions = emptyList(), type = type, tag = tag)

  private fun apps(count: Int): List<App> =
    List(count) { emptyApp.copy(appId = it + 1L, packageName = "com.example.app$it") }

  private fun campaign(id: String?) = CampaignImpl(
    impressions = emptyList(),
    clicks = emptyList(),
    downloads = emptyList(),
    campaignId = id,
    repository = object : CampaignRepository {
      override suspend fun knock(url: String) = Unit
    },
  )

  @Test
  fun `The experiment has today's row as control and the grid as the other arm`() = scenario {
    m Given "the experiments this build can run"
    m When "the themed rows one is looked up"
    val experiment = declaredExperiments.firstOrNull { it.key == "home_collections" }

    m Then "it has two arms and today's row is the control"
    assertEquals(listOf("row", COLLECTIONS_GRID), experiment?.arms)
    assertEquals("row", experiment?.control)
    assertEquals("exp_home_collections", experiment?.configKey)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      // Aptoide Games, with no See All
      "apps-group-featured-appcoins",
      // Aptoide, each with See All
      "apps-group-looking-for-this", "apps-group-get-rewarded", "apps-group-idle-and-clicker",
      "apps-group-mmorpgs",
    ]
  )
  fun `A themed grid of the production home is a collection row`(tag: String) = scenario {
    m Given "a grid of the production home with the tag $tag"
    val bundle = row(tag)

    m When "it is asked whether it is a themed row"
    val isRow = bundle.isCollectionRow()

    m Then "it is"
    assertTrue(isRow)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "apps-group-trending", "apps-group-top-apps", "apps-group-top-games",
      "apps-group-editors-choice",
    ]
  )
  fun `A grid of a chart or of the editors' choice is not a collection row`(tag: String) =
    scenario {
      m Given "a grid with the tag $tag"
      val bundle = row(tag)

      m When "it is asked whether it is a themed row"
      val isRow = bundle.isCollectionRow()

      m Then "it is not"
      assertFalse(isRow)
    }

  @ParameterizedTest
  @ValueSource(strings = ["apps-group-action-games", "apps-group-idle-and-clicker-games"])
  fun `A genre row is not a collection row`(tag: String) = scenario {
    m Given "a genre grid of the Aptoide Games home, $tag"
    val bundle = row(tag)

    m When "it is asked whether it is a themed row"
    val isRow = bundle.isCollectionRow()

    m Then "it is not: the genre selector knows it"
    assertFalse(isRow)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["APP_GRID"], mode = EXCLUDE)
  fun `A themed tag drawn another way is not a collection row`(type: Type) = scenario {
    m Given "a row with the tag apps-group-looking-for-this drawn as $type"
    val bundle = row("apps-group-looking-for-this", type)

    m When "it is asked whether it is a themed row"
    val isRow = bundle.isCollectionRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `The bonus row is not a collection row`() = scenario {
    m Given "the bonus row of the Aptoide Games home, typed as v7 types it"
    val bundle = row("apps-group-appcoins-group-for-banner", Type.APPC_BANNER)

    m When "it is asked whether it is a themed row"
    val isRow = bundle.isCollectionRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `A promo card is not a collection row`() = scenario {
    m Given "a card of a home answered whole, drawn as a grid"
    val card = row("apps-group-looking-for-this").copy(
      content = BundleContent.Promo(
        headline = "Play now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToApp(randomApp),
      )
    )

    m When "it is asked whether it is a themed row"
    val isRow = card.isCollectionRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @ParameterizedTest
  @CsvSource(
    // A 360 dp phone has 328 dp for the line: cells of 76 dp. "Install" needs 67, "Instalar" 76
    "328, 67, 4", "328, 76, 4",
    // "Cancelar" needs 83 and "Installieren" 96: three to a line there
    "328, 83, 3", "328, 96, 3",
    // A 411 dp phone has 379 dp: cells of 88.75 dp
    "379, 83, 4", "379, 96, 3",
  )
  fun `A line takes four apps where the install button fits in a cell of four, else three`(
    width: Int,
    button: Int,
    columns: Int,
  ) = scenario {
    m Given "a line $width dp wide and an install button that needs $button dp"
    m When "the apps a line takes are counted"
    val count = collectionColumns(width.dp, button.dp)

    m Then "it takes $columns"
    assertEquals(columns, count)
  }

  @ParameterizedTest
  @CsvSource(
    "2, true, 0, 0", "3, true, 1, 3", "5, true, 1, 3", "6, true, 1, 3",
    "2, false, 0, 0", "3, false, 1, 3", "5, false, 2, 5", "6, false, 2, 6", "9, false, 2, 6",
  )
  fun `Where a line takes three apps the grid is laid out in threes`(
    count: Int,
    hasSeeAll: Boolean,
    lines: Int,
    shown: Int,
  ) = scenario {
    m Given "a row of $count apps, with See All: $hasSeeAll, on a screen that takes three a line"
    val list = apps(count)

    m When "its grid is laid out"
    val grid = collectionGrid(list, hasSeeAll, columns = 3)

    m Then "it has $lines lines, the row's first $shown apps in order, three to a line"
    assertEquals(lines, grid?.size ?: 0)
    assertEquals(list.take(shown).chunked(3), grid.orEmpty())
  }

  @Test
  fun `A short second line holds what is left of the row, after a full first line`() =
    scenario {
      m Given "a row of five apps with no See All"
      val list = apps(5)

      m When "its grid is laid out four to a line, and three to a line"
      val ofFour = collectionGrid(list, hasSeeAll = false, columns = 4)
      val ofThree = collectionGrid(list, hasSeeAll = false, columns = 3)

      m Then "four and one, and three and two"
      assertEquals(listOf(list.take(4), list.drop(4)), ofFour)
      assertEquals(listOf(list.take(3), list.drop(3)), ofThree)
    }

  @ParameterizedTest
  @CsvSource(
    "0, true", "3, true", "0, false", "3, false",
  )
  fun `A row of fewer than four apps has no grid`(count: Int, hasSeeAll: Boolean) = scenario {
    m Given "a row of $count apps, with See All: $hasSeeAll"
    val list = apps(count)

    m When "its grid is laid out"
    val grid = collectionGrid(list, hasSeeAll)

    m Then "there is none: today's row is drawn"
    assertNull(grid)
  }

  @ParameterizedTest
  @ValueSource(ints = [4, 5, 7, 8, 9, 12])
  fun `A row with See All shows its first four apps on one line`(count: Int) = scenario {
    m Given "a row of $count apps with See All"
    val list = apps(count)

    m When "its grid is laid out"
    val grid = collectionGrid(list, hasSeeAll = true)

    m Then "it is one line of the first four apps, in order"
    assertEquals(listOf(list.take(4)), grid)
  }

  @ParameterizedTest
  @CsvSource("4, 1, 4", "5, 2, 5", "7, 2, 7", "8, 2, 8", "9, 2, 8", "12, 2, 8")
  fun `A row without See All shows up to two lines, the second as long as its apps go`(
    count: Int,
    lines: Int,
    shown: Int,
  ) = scenario {
    m Given "a row of $count apps with no See All: what the grid leaves out is nowhere else"
    val list = apps(count)

    m When "its grid is laid out"
    val grid = collectionGrid(list, hasSeeAll = false)

    m Then "it has $lines lines, the first of four"
    assertEquals(lines, grid?.size)
    assertEquals(COLLECTION_COLUMNS, grid?.first()?.size)
    m And "they are the row's first $shown apps in order"
    assertEquals(list.take(shown), grid?.flatten())
  }

  @ParameterizedTest
  @CsvSource(
    "0, 0, 4, 0", "0, 3, 4, 3", "1, 0, 4, 4", "1, 3, 4, 7",
    "0, 2, 3, 2", "1, 0, 3, 3", "1, 2, 3, 5",
  )
  fun `An app of the grid has the place it has in today's row`(
    line: Int,
    column: Int,
    columns: Int,
    place: Int,
  ) = scenario {
    m Given "the app at column $column of line $line of a grid of $columns"
    m When "its place in the row is asked for"
    val position = collectionPosition(line, column, columns)

    m Then "it is $place, as the lines are cut from the row in order"
    assertEquals(place, position)
    m And "it is where the grid put that app"
    val grid = collectionGrid(apps(12), hasSeeAll = false, columns = columns)
    assertEquals(apps(12)[place], grid?.get(line)?.get(column))
  }

  @Test
  fun `A tap on an app opens its page with its place in the row and its campaign`() =
    scenario {
      m Given "the sixth app of a row, with a campaign"
      val app = emptyApp.copy(appId = 42, packageName = "com.example.game")
        .copy(campaigns = campaign("summer"))

      m When "the route of a tap on it is built"
      val route = collectionAppRoute(app, index = 5)

      m Then "it opens the app's page"
      assertTrue(route.startsWith("app/app_id=42?"), route)
      m And "it carries the campaign"
      assertTrue(route.contains("utm_campaign=summer"), route)
      m And "it carries the app's place in the row"
      assertTrue(route.contains("itemPosition=5"), route)
    }

  @Test
  fun `A tap on an app with no campaign carries none`() = scenario {
    m Given "the first app of a row, with no campaign"
    val app = emptyApp.copy(appId = 7, packageName = "com.example.other")

    m When "the route of a tap on it is built"
    val route = collectionAppRoute(app, index = 0)

    m Then "it opens the app's page at the first place, with no campaign"
    assertTrue(route.startsWith("app/app_id=7?"), route)
    assertTrue(route.contains("itemPosition=0"), route)
    assertFalse(route.contains("utm_campaign"), route)
  }
}
