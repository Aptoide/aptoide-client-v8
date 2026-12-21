package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppCollectionSectionResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.TopChartSectionResponse
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.HomeRowLayouts
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// A row of a home of the new services sent no layout, that today's home of the build draws
// its own way, is drawn that way, by its name. Every other such row is drawn by the kind of
// its section.
internal class DeviceApiHomeLayoutsTest {

  private val app = AppSummaryResponse(packageName = "com.roblox.client", name = "Roblox")

  // As an app gives them: a chart in a grid, Editors' Choice its own way, Just Arrived large
  private val layouts = HomeRowLayouts(
    mapOf(
      "trending" to Type.APP_GRID,
      "top-games" to Type.APP_GRID,
      "editors-choice" to Type.CAROUSEL,
      "just-arrived" to Type.CAROUSEL_LARGE,
    )
  )

  private fun collection(name: String?) = HomeSection.AppCollection(
    AppCollectionSectionResponse(title = "Row", apps = listOf(app), sectionSlug = name)
  )

  private fun chart(name: String?) = HomeSection.TopChart(
    TopChartSectionResponse(title = "Chart", apps = listOf(app), sectionSlug = name)
  )

  @ParameterizedTest
  @CsvSource(
    "trending, APP_GRID",
    "top-games, APP_GRID",
    "editors-choice, CAROUSEL",
    "just-arrived, CAROUSEL_LARGE",
  )
  fun `A chart named as a row of today's home is drawn as that row`(name: String, type: Type) =
    scenario {
      m Given "a home whose top chart is named $name"
      val home = listOf(chart(name))

      m When "it is mapped with the layouts of the build"
      val row = home.toSectionBundles(
        storeName = "apps",
        layouts = layouts,
        campaignRepository = null,
      ).single()

      m Then "the row is drawn as $type, tagged by its name and holding its apps"
      assertEquals(type, row.type)
      assertEquals("home-$name", row.tag)
      assertEquals(listOf("com.roblox.client"), (row.content as BundleContent.Apps).apps.map {
        it.packageName
      })
    }

  @ParameterizedTest
  @CsvSource(
    "trending, APP_GRID",
    "editors-choice, CAROUSEL",
    "just-arrived, CAROUSEL_LARGE",
  )
  fun `A collection named as a row of today's home is drawn as that row`(
    name: String,
    type: Type,
  ) = scenario {
    m Given "a home whose collection is named $name"
    val home = listOf(collection(name))

    m When "it is mapped with the layouts of the build"
    val row = home.toSectionBundles(
      storeName = "apps",
      layouts = layouts,
      campaignRepository = null,
    ).single()

    m Then "the row is drawn as $type"
    assertEquals(type, row.type)
  }

  @Test
  fun `A row of another name is drawn by the kind of its section`() = scenario {
    m Given "a collection and a chart with names today's home has no layout for"
    val home = listOf(collection("christmas-time"), chart("top-royale"))

    m When "it is mapped with the layouts of the build"
    val rows = home.toSectionBundles(
      storeName = "apps",
      layouts = layouts,
      campaignRepository = null,
    )

    m Then "the collection is a grid and the chart a carousel"
    assertEquals(listOf(Type.APP_GRID, Type.CAROUSEL), rows.map { it.type })
  }

  @Test
  fun `A row named by its kind and place is drawn by its kind`() = scenario {
    m Given "a chart and a collection the service does not name, and a second trending"
    val home = listOf(chart(null), collection("trending"), chart("trending"))

    m When "it is mapped with the layouts of the build"
    val rows = home.toSectionBundles(
      storeName = "apps",
      layouts = layouts,
      campaignRepository = null,
    )

    m Then "only the first trending takes the name, and its layout; the others are by kind"
    assertEquals(
      listOf("home-top_chart-1", "home-trending", "home-top_chart-3"),
      rows.map { it.tag },
    )
    assertEquals(listOf(Type.CAROUSEL, Type.APP_GRID, Type.CAROUSEL), rows.map { it.type })
  }

  @Test
  fun `A build with no layouts draws every row by its kind`() = scenario {
    m Given "a home with the trending chart and the Editors' Choice collection"
    val home = listOf(chart("trending"), collection("editors-choice"))

    m When "it is mapped as a build that gives no layouts maps it"
    val rows = home.toSectionBundles(storeName = "apps", campaignRepository = null)

    m Then "the chart is a carousel and the collection a grid, as before"
    assertEquals(listOf(Type.CAROUSEL, Type.APP_GRID), rows.map { it.type })
  }

  @Test
  fun `The layout of a name is the build's, and the kind's for a name it has none for`() =
    scenario {
      m Given "the layouts of a build"
      m When "the layout of a name it has and of one it has not is asked"
      val named = layouts.layoutOf("editors-choice", kindDefault = Type.APP_GRID)
      val other = layouts.layoutOf("christmas-time", kindDefault = Type.APP_GRID)

      m Then "the first is the build's and the second the kind's"
      assertEquals(Type.CAROUSEL, named)
      assertEquals(Type.APP_GRID, other)
    }

  @Test
  fun `A section named for cards of a kind of game keeps its name`() = scenario {
    m Given "a home with the curated genre card-and-board-games, and one named as a card is"
    val home = listOf(collection("card-and-board-games"), collection("card-news-1"))

    m When "it is mapped"
    val rows = home.toSectionBundles(
      storeName = "apps",
      layouts = layouts,
      campaignRepository = null,
    )

    m Then "the genre keeps its name, and the other is named by its kind and place"
    assertEquals(
      listOf("home-card-and-board-games", "home-app_collection-2"),
      rows.map { it.tag },
    )
  }
}
