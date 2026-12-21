package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// The url a list of the new services is kept as by shared code, which only knows urls
internal class DeviceApiListUrlTest {

  @Test
  fun `A collection is addressed by its slug`() = scenario {
    m Given "a collection a curator keeps"
    val list = DeviceApiList.Collection("top-royale")

    m When "its url is written and read back"
    val url = DeviceApiListUrl.build(list)
    val read = url?.let(DeviceApiListUrl::parse)

    m Then "the url is one rows offer to see all of"
    assertEquals("newservices/listApps/collection=top-royale", url)
    m And "it reads back as the same collection, with no number of apps asked"
    assertEquals(AddressedList(list, limit = null), read)
  }

  @Test
  fun `A chart is addressed by its sort, and by its category when it has one`() = scenario {
    m Given "the chart of the catalog and the chart of a category"
    val whole = DeviceApiList.Listing(sort = "trending")
    val ofCategory = DeviceApiList.Listing(sort = "downloads", category = "action")

    m When "their urls are written"
    val wholeUrl = DeviceApiListUrl.build(whole)
    val categoryUrl = DeviceApiListUrl.build(ofCategory)

    m Then "each says what orders it, and the category only where there is one"
    assertEquals("newservices/listApps/sort=trending", wholeUrl)
    assertEquals("newservices/listApps/sort=downloads/category=action", categoryUrl)
    m And "they read back as they were"
    assertEquals(AddressedList(whole), DeviceApiListUrl.parse(wholeUrl!!))
    assertEquals(AddressedList(ofCategory), DeviceApiListUrl.parse(categoryUrl!!))
  }

  @ParameterizedTest(name = "with {0} added")
  @ValueSource(strings = ["/limit=50", "/limit%3D50"])
  fun `The number of apps shared code adds to an url is read with it`(added: String) = scenario {
    // To see all of a row shared code appends a limit, plain or as an encoded path segment
    m Given "the url of a collection, with a limit appended"
    val url = DeviceApiListUrl.build(DeviceApiList.Collection("top-royale")) + added

    m When "it is read"
    val read = DeviceApiListUrl.parse(url)

    m Then "it is the collection, and fifty of its apps"
    assertEquals(AddressedList(DeviceApiList.Collection("top-royale"), limit = 50), read)
  }

  @ParameterizedTest(name = "a limit of \"{0}\"")
  @ValueSource(strings = ["0", "-3", "many", ""])
  fun `A number of apps that is not one is as none asked`(limit: String) = scenario {
    m Given "the url of a chart with an odd limit"
    val url = "newservices/listApps/sort=trending/limit=$limit"

    m When "it is read"
    val read = DeviceApiListUrl.parse(url)

    m Then "it is the chart, with no number of apps asked"
    assertEquals(AddressedList(DeviceApiList.Listing("trending"), limit = null), read)
  }

  @ParameterizedTest(name = "\"{0}\"")
  @ValueSource(
    strings = [
      "listApps/store_name=aptoide-games/group_name=trending",
      "store/groups/get/store_name=aptoide-games",
      "https://ws75.aptoide.com/api/7/listApps/sort=trending",
      "newservices/listApps",
      "newservices/listApps/",
      "newservices/listApps/limit=50",
      "newservices/listApps/sort=newest",
      "newservices/listApps/sort=trending/category=../admin",
      "newservices/listApps/collection=Top Royale",
      "newservices/listApps/collection=",
      "newservices/listApps/collection=$TOO_LONG",
      "",
    ]
  )
  fun `An url that is not a list of the new services reads as none`(url: String) = scenario {
    m Given "an url of v7, or one that names no list the new services have"
    m When "it is read"
    val read = DeviceApiListUrl.parse(url)

    m Then "it is not theirs"
    assertNull(read)
  }

  @ParameterizedTest(name = "a collection named \"{0}\"")
  @ValueSource(strings = ["", "Top Royale", "a/b", "a=b", "../admin", "top?x=1", TOO_LONG])
  fun `A collection whose name is more than an identifier has no url`(slug: String) = scenario {
    m Given "a collection named with what could change the meaning of an url or a path"
    m When "its url is written"
    val url = DeviceApiListUrl.build(DeviceApiList.Collection(slug))

    m Then "there is none"
    assertNull(url)
  }

  @Test
  fun `A chart by a sort the services do not have, or of an odd category, has no url`() =
    scenario {
      m Given "a chart sorted an unknown way, and one of a category that is no identifier"
      m When "their urls are written"
      val unknownSort = DeviceApiListUrl.build(DeviceApiList.Listing(sort = "newest"))
      val oddCategory = DeviceApiListUrl.build(
        DeviceApiList.Listing(sort = "trending", category = "a/b")
      )

      m Then "neither has one"
      assertNull(unknownSort)
      assertNull(oddCategory)
    }
}

// One letter more than the services let a name have
private const val SIXTEEN = "aaaaaaaaaaaaaaaa"
private const val TOO_LONG = SIXTEEN + SIXTEEN + SIXTEEN + SIXTEEN + "a"
