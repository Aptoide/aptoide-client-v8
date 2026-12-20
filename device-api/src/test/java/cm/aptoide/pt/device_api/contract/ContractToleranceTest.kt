package cm.aptoide.pt.device_api.contract

import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.CardsResponse
import cm.aptoide.pt.device_api.generated.model.HomeResponse
import cm.aptoide.pt.device_api.generated.model.PromoCardResponse
import cm.aptoide.pt.device_api.generated.model.PromoKind
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.generated.model.Subtype
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.device_api.union.PromoTarget
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.io.File

/**
 * What the client must survive: the contract grows without notice, and a response that is
 * new to this build, or incomplete, costs the part that is not understood and nothing else.
 */
internal class ContractToleranceTest {

  private val gson = Gson()

  @Test
  fun `An enum value this build does not know reads as nothing`() = scenario {
    m Given "a card of a kind added after this build, and an artifact of a new kind"
    val card = """{"kind":"flash_sale","headline":"Today only","subtitle":"s"}"""
    val app = """
      {"package_name":"com.app","release":{"version_code":7,"artifacts":[
        {"kind":"asset_pack","url":"https://dl/1","size_bytes":10},
        {"kind":"apk","url":"https://dl/2","size_bytes":20}
      ]}}
    """

    m When "they are read"
    val readCard = gson.read<PromoCardResponse>(card)
    val readApp = gson.read<AppResponse>(app)

    m Then "the unknown values are absent and everything around them is intact"
    assertNull(readCard.kind)
    assertEquals("Today only", readCard.headline)
    assertEquals("s", readCard.subtitle)
    val artifacts = readApp.release?.artifacts.orEmpty()
    assertNull(artifacts[0].kind)
    assertEquals("https://dl/1", artifacts[0].url)
    assertEquals(ArtifactKind.APK, artifacts[1].kind)
    assertEquals(7, readApp.release?.versionCode)
  }

  @Test
  fun `A known enum value is read`() = scenario {
    m Given "a card of a kind this build knows"
    m When "it is read"
    val card = gson.read<PromoCardResponse>("""{"kind":"new_version"}""")

    m Then "the kind is there"
    assertEquals(PromoKind.NEW_VERSION, card.kind)
  }

  @Test
  fun `A home section of a type this build does not know is kept apart, not fatal`() = scenario {
    m Given "a home with a section type added after this build, between two known ones"
    val home = """
      {"variant":"aptoide-games","sections":[
        {"type":"app_collection","title":"Picks","apps":[{"package_name":"com.a"}]},
        {"type":"live_event","title":"Tonight","starts_at":"2026-12-10T20:00:00Z"},
        {"type":"top_chart","title":"Top","apps":[{"package_name":"com.b"}]}
      ]}
    """

    m When "it is read"
    val sections = gson.read<HomeResponse>(home).sections.orEmpty()

    m Then "the unknown section is marked as such, with the type that was sent"
    assertEquals(HomeSection.Unknown("live_event"), sections[1])
    m And "the sections around it are whole and in order"
    val picks = assertInstanceOf(HomeSection.AppCollection::class.java, sections[0]).section
    val top = assertInstanceOf(HomeSection.TopChart::class.java, sections[2]).section
    assertEquals("Picks", picks.title)
    assertEquals("com.a", picks.apps?.single()?.packageName)
    assertEquals("Top", top.title)
    assertEquals("com.b", top.apps?.single()?.packageName)
  }

  @Test
  fun `An editorial card is read with what it says of its article`() = scenario {
    m Given "a home with two editorial cards, one of a kind added after this build"
    val home = """
      {"variant":"aptoide-games","sections":[
        {"type":"editorial_card","section_slug":"editorial","slug":"vikings","title":"Vikings",
         "cover_image_url":"https://img.test/v.jpg","subtype":"news","summary":"A new season.",
         "published_at":"2026-10-29T15:00:57Z","view_count":6},
        {"type":"editorial_card","slug":"cast","title":"Cast","subtype":"podcast",
         "summary":null,"published_at":null,"view_count":null}
      ]}
    """

    m When "it is read"
    val cards = gson.read<HomeResponse>(home).sections.orEmpty()
      .map { assertInstanceOf(HomeSection.EditorialCard::class.java, it).section }

    m Then "the first says its kind, summary, date and views as sent"
    assertEquals(Subtype.NEWS, cards[0].subtype)
    assertEquals("A new season.", cards[0].summary)
    assertEquals("2026-10-29T15:00:57Z", cards[0].publishedAt)
    assertEquals(6, cards[0].viewCount)
    m And "the second is whole, without the kind this build does not know"
    assertEquals("cast", cards[1].slug)
    assertNull(cards[1].subtype)
    assertNull(cards[1].summary)
    assertNull(cards[1].publishedAt)
    assertNull(cards[1].viewCount)
  }

  @Test
  fun `A row of articles is read with its articles, a kind this build does not know included`() =
    scenario {
      m Given "a home with a row of two articles, the second of a kind added after this build"
      val home = """
        {"variant":"aptoide-games","sections":[
          {"type":"editorial_list","section_slug":"editorial","title":"Editorial",
           "has_more":true,"items":[
            {"slug":"vikings","locale":"en","subtype":"news","title":"Vikings",
             "summary":"A new season.","cover_image_url":"https://img.test/v.jpg",
             "published_at":"2026-10-29T15:00:57Z","view_count":6},
            {"slug":"cast","locale":"en","subtype":"podcast","title":"Cast","summary":null,
             "cover_image_url":null,"published_at":null,"view_count":0}
          ]}
        ]}
      """

      m When "it is read"
      val row = gson.read<HomeResponse>(home).sections.orEmpty().single()
        .let { assertInstanceOf(HomeSection.EditorialList::class.java, it).section }

      m Then "the row says its title, its name and that it has more"
      assertEquals("Editorial", row.title)
      assertEquals("editorial", row.sectionSlug)
      assertEquals(true, row.hasMore)
      m And "its articles are whole and in order, the second without its unknown kind"
      val items = row.items.orEmpty()
      assertEquals(listOf("vikings", "cast"), items.map { it.slug })
      assertEquals(Subtype.NEWS, items[0].subtype)
      assertEquals("2026-10-29T15:00:57Z", items[0].publishedAt)
      assertEquals(6, items[0].viewCount)
      assertNull(items[1].subtype)
      assertEquals("Cast", items[1].title)
    }

  @Test
  fun `A place for a row the app draws itself is read with the row it is for`() = scenario {
    m Given "a home that places two of the app's own rows, one of them unnamed, among its own"
    val home = """
      {"variant":"aptoide-games","sections":[
        {"type":"client_slot","slot":"my_games","section_slug":"my-games"},
        {"type":"top_chart","title":"Top","apps":[{"package_name":"com.b"}]},
        {"type":"client_slot","slot":"sponsored_row","section_slug":null}
      ]}
    """

    m When "it is read"
    val sections = gson.read<HomeResponse>(home).sections.orEmpty()

    m Then "each place says which row it is for, and the name the service gave it"
    val first = assertInstanceOf(HomeSection.ClientSlot::class.java, sections[0]).section
    val last = assertInstanceOf(HomeSection.ClientSlot::class.java, sections[2]).section
    assertEquals("my_games" to "my-games", first.slot to first.sectionSlug)
    assertEquals("sponsored_row" to null, last.slot to last.sectionSlug)
    m And "the section between them is whole"
    assertInstanceOf(HomeSection.TopChart::class.java, sections[1])
  }

  @Test
  fun `A place for a row of a later contract, or for none, is read and left to its reader`() =
    scenario {
      m Given "a home with a place for a row this build does not draw, and one that names none"
      val home = """
        {"sections":[
          {"type":"client_slot","slot":"daily_quest","section_slug":"quests"},
          {"type":"client_slot"}
        ]}
      """

      m When "it is read"
      val sections = gson.read<HomeResponse>(home).sections.orEmpty()

      m Then "neither fails the home: the row asked for is there to be judged, or missing"
      val slots = sections.map { assertInstanceOf(HomeSection.ClientSlot::class.java, it).section }
      assertEquals(listOf<String?>("daily_quest", null), slots.map { it.slot })
      assertEquals(listOf<String?>("quests", null), slots.map { it.sectionSlug })
    }

  @Test
  fun `A home section without a readable type is unknown`() = scenario {
    m Given "sections with no type, a type that is not text, and one that is not an object"
    val home = """{"sections":[{"title":"No type"},{"type":7},"nonsense",{"type":null}]}"""

    m When "they are read"
    val sections = gson.read<HomeResponse>(home).sections

    m Then "each is unknown and none fails the response"
    assertEquals(
      listOf(
        HomeSection.Unknown(null),
        HomeSection.Unknown("7"),
        HomeSection.Unknown(null),
        HomeSection.Unknown(null),
      ),
      sections,
    )
  }

  @Test
  fun `A null where a home section should be is an unknown section, not a null`() = scenario {
    m Given "a home whose list of sections holds a null before a known section"
    val home = """{"sections":[null,{"type":"top_chart","title":"Top"}]}"""

    m When "it is read"
    val sections: List<HomeSection?> = gson.read<HomeResponse>(home).sections.orEmpty()

    m Then "the list holds no null, as its type promises to whoever walks it"
    assertEquals(HomeSection.Unknown(null), sections[0])
    assertInstanceOf(HomeSection.TopChart::class.java, sections[1])
  }

  @Test
  fun `A known section that breaks the contract fails the read`() = scenario {
    m Given "a home where a known section sends text where its apps should be"
    val home = """
      {"sections":[
        {"type":"app_collection","title":"Picks","apps":[]},
        {"type":"top_chart","title":"Top","apps":"oops"}
      ]}
    """

    m When "it is read"
    val read = { gson.read<HomeResponse>(home) }

    // Unlike a type that is new to this build, this is the service breaking its contract. It
    // is reported as a failed read, which deviceApiCall types, and not hidden as a skipped row
    m Then "the read fails as a parse failure"
    assertThrows(JsonParseException::class.java) { read() }
  }

  @Test
  fun `A field of a later contract deep inside a known section costs nothing`() = scenario {
    m Given "a featured banner that carries fields this build does not know, at three depths"
    val home = """
      {"sections":[{"type":"featured_banner","tagline":"Play","later":{"a":[1,2]},
        "app":{"package_name":"com.a","category":{"slug":"action","later":true}}}]}
    """

    m When "it is read"
    val banner = gson.read<HomeResponse>(home).sections.orEmpty().single()

    m Then "the banner and what this build knows of its app are whole"
    val section = assertInstanceOf(HomeSection.FeaturedBanner::class.java, banner).section
    assertEquals("Play", section.tagline)
    assertEquals("com.a", section.app?.packageName)
    assertEquals("action", section.app?.category?.slug)
  }

  @Test
  fun `A card without a target, or with a null one, has none`() = scenario {
    m Given "a card with a null target and a card with no target"
    val cards = """{"cards":[{"headline":"a","target":null},{"headline":"b"}]}"""

    m When "they are read"
    val read = gson.read<CardsResponse>(cards).cards.orEmpty()

    m Then "neither has a target, and both are otherwise whole"
    assertNull(read[0].target)
    assertNull(read[1].target)
    assertEquals(listOf("a", "b"), read.map { it.headline })
  }

  @Test
  fun `A promo card with a target this build does not know keeps the rest`() = scenario {
    m Given "cards leading to a collection, which this build does not know, and to an editorial"
    val cards = """
      {"cards":[
        {"kind":"event","headline":"New","target":{"type":"collection","slug":"winter"}},
        {"kind":"news","headline":"Read","target":{"type":"editorial","slug":"story"}}
      ]}
    """

    m When "they are read"
    val read = gson.read<CardsResponse>(cards).cards.orEmpty()

    m Then "the unknown target is marked as such and its card is otherwise whole"
    assertEquals(PromoTarget.Unknown("collection"), read[0].target)
    assertEquals(PromoKind.EVENT, read[0].kind)
    assertEquals("New", read[0].headline)
    m And "the known target is read"
    val editorial = assertInstanceOf(PromoTarget.Editorial::class.java, read[1].target).target
    assertEquals("story", editorial.slug)
  }

  @Test
  fun `Every section and target type in the contract is known to this build`() = scenario {
    m Given "the types the vendored contract declares for home sections and card targets"
    // Unit tests run from the module directory
    val contract = File("openapi/device.json")
    check(contract.isFile) { "No contract at ${contract.absolutePath}: run from :device-api" }
    val schemas = JsonParser.parseString(contract.readText())
      .asJsonObject["components"].asJsonObject["schemas"].asJsonObject
    fun types(schema: String, property: String, inItems: Boolean): Set<String> {
      val union = schemas[schema].asJsonObject["properties"].asJsonObject[property].asJsonObject
        .let { if (inItems) it["items"].asJsonObject else it }
      val mapped = union["discriminator"].asJsonObject["mapping"].asJsonObject.keySet()
      // A member the contract lists without a type to tell it by could not be checked here
      assertEquals(union["oneOf"].asJsonArray.size(), mapped.size)
      return mapped
    }

    val sectionTypes = types("HomeResponse", "sections", inItems = true)
    val targetTypes = types("PromoCardResponse", "target", inItems = false)

    m When "a section and a target of each type are read"
    val sections = sectionTypes.associateWith {
      gson.read<HomeResponse>("""{"sections":[{"type":"$it"}]}""").sections?.single()
    }
    val targets = targetTypes.associateWith {
      gson.read<PromoCardResponse>("""{"target":{"type":"$it"}}""").target
    }

    m Then "none is unknown: a type added to the contract needs a decision here"
    assertFalse(sectionTypes.isEmpty())
    assertFalse(targetTypes.isEmpty())
    assertEquals(emptyList<String>(), sections.filterValues { it is HomeSection.Unknown }.keys.toList())
    assertEquals(emptyList<String>(), targets.filterValues { it is PromoTarget.Unknown }.keys.toList())
  }

  @Test
  fun `A missing field costs that field and nothing else`() = scenario {
    m Given "a page whose items lack most fields, and an empty object"
    val page = """{"items":[{"package_name":"com.a"},{"name":"Nameless"}]}"""

    m When "they are read"
    val read = gson.read<SearchResponse>(page)
    val empty = gson.read<SearchResponse>("{}")

    m Then "what was sent is there"
    assertEquals("com.a", read.items?.get(0)?.packageName)
    assertEquals("Nameless", read.items?.get(1)?.name)
    m And "what was not is absent"
    assertNull(read.items?.get(0)?.name)
    assertNull(read.items?.get(0)?.rating)
    assertNull(read.items?.get(1)?.packageName)
    assertNull(read.nextCursor)
    assertNotNull(empty)
    assertNull(empty.items)
  }

  @Test
  fun `A field this build does not know is ignored`() = scenario {
    m Given "an app summary with a field added after this build"
    val summary = """{"package_name":"com.a","campaign":{"click_url":"https://c"},"name":"A"}"""

    m When "it is read"
    val read = gson.read<AppSummaryResponse>(summary)

    m Then "the known fields are there"
    assertEquals("com.a", read.packageName)
    assertEquals("A", read.name)
  }

  @Test
  fun `Every counter holds more than an Int does`() = scenario {
    m Given "an app whose downloads, size and rating counts are all beyond two billion"
    val app = """
      {"package_name":"com.big","downloads":3000000000,"aptoide_downloads":3000000001,
       "rating":{"average":4.5,"count":3000000002,
                 "distribution":[{"stars":5,"count":3000000003}]},
       "release":{"size_bytes":5000000000,
                  "artifacts":[{"kind":"obb_main","size_bytes":5000000001}]}}
    """

    m When "it is read"
    val read = gson.read<AppResponse>(app)

    m Then "each counter is whole"
    assertEquals(3_000_000_000L, read.downloads)
    assertEquals(3_000_000_001L, read.aptoideDownloads)
    assertEquals(3_000_000_002L, read.rating?.count)
    assertEquals(3_000_000_003L, read.rating?.distribution?.single()?.count)
    assertEquals(5_000_000_000L, read.release?.sizeBytes)
    assertEquals(5_000_000_001L, read.release?.artifacts?.single()?.sizeBytes)
  }
}
