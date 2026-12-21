package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppCollectionSectionResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.TopChartSectionResponse
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.feature_home.domain.HomeRowLayouts
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

// The curator may say how a row of apps of a home of the new services is drawn. What is sent
// wins over what the build gives the row's name and over the kind of its section; a row sent
// nothing, or something this build does not know, is drawn as the build would draw it.
internal class DeviceApiHomeSentLayoutsTest {

  private val app = AppSummaryResponse(packageName = "com.roblox.client", name = "Roblox")

  // As an app gives them: the trending chart in a grid, Just Arrived large
  private val layouts = HomeRowLayouts(
    mapOf("trending" to Type.APP_GRID, "just-arrived" to Type.CAROUSEL_LARGE)
  )

  private fun collection(name: String?, layout: String?) = HomeSection.AppCollection(
    AppCollectionSectionResponse(
      title = "Row",
      apps = listOf(app),
      sectionSlug = name,
      layout = layout,
    )
  )

  private fun chart(name: String?, layout: String?) = HomeSection.TopChart(
    TopChartSectionResponse(
      title = "Chart",
      apps = listOf(app),
      sectionSlug = name,
      layout = layout,
    )
  )

  @ParameterizedTest
  @CsvSource(
    "grid, APP_GRID",
    "carousel, CAROUSEL",
    "carousel_large, CAROUSEL_LARGE",
    "brick, CAROUSEL_LARGE",
  )
  fun `A row is drawn with the layout the service sends`(sent: String, type: Type) = scenario {
    m Given "a collection and a chart the curator wants drawn as $sent"
    val home = listOf(collection("christmas-time", sent), chart("top-royale", sent))

    m When "the home is mapped"
    val rows = home.toSectionBundles("apps", layouts, campaignRepository = null)

    m Then "both are drawn as $type, whatever the kind of their section"
    assertEquals(listOf(type, type), rows.map { it.type })
  }

  @ParameterizedTest
  @CsvSource(
    "trending, carousel, CAROUSEL",
    "trending, carousel_large, CAROUSEL_LARGE",
    "just-arrived, grid, APP_GRID",
    "just-arrived, carousel, CAROUSEL",
  )
  fun `The layout sent wins over the one the build gives the row's name`(
    name: String,
    sent: String,
    type: Type,
  ) = scenario {
    m Given "the row $name, which the build draws another way, sent as $sent"
    val home = listOf(chart(name, sent), collection(name, sent))

    m When "the home is mapped"
    val rows = home.toSectionBundles("apps", layouts, campaignRepository = null)

    m Then "it is drawn as $type, as a chart and as a collection"
    assertEquals(listOf(type, type), rows.map { it.type })
  }

  @ParameterizedTest
  @ValueSource(strings = ["", " ", "mosaic", "GRID", "Carousel", "carousel-large", "grid "])
  fun `A layout this build does not know is as none sent`(sent: String) = scenario {
    m Given "a named chart, a collection and a chart sent the layout '$sent'"
    val home = listOf(
      chart("trending", sent),
      collection("christmas-time", sent),
      chart("top-royale", sent),
    )

    m When "the home is mapped"
    val rows = home.toSectionBundles("apps", layouts, campaignRepository = null)

    m Then "each is drawn as the build draws it: by its name, else by its kind"
    assertEquals(listOf(Type.APP_GRID, Type.APP_GRID, Type.CAROUSEL), rows.map { it.type })
  }

  @ParameterizedTest
  @CsvSource(
    "trending, APP_GRID, APP_GRID",
    "just-arrived, CAROUSEL_LARGE, CAROUSEL_LARGE",
    "christmas-time, CAROUSEL, APP_GRID",
  )
  fun `A row sent no layout is drawn as the build draws it`(
    name: String,
    asChart: Type,
    asCollection: Type,
  ) = scenario {
    m Given "a chart and a collection named $name, with no layout"
    val chart = listOf(chart(name, layout = null))
    val collection = listOf(collection(name, layout = null))

    m When "each home is mapped"
    val types = listOf(chart, collection).map {
      it.toSectionBundles("apps", layouts, campaignRepository = null).single().type
    }

    m Then "each is drawn by its name, else by the kind of its section"
    assertEquals(listOf(asChart, asCollection), types)
  }
}
