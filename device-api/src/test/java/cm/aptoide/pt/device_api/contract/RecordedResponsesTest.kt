package cm.aptoide.pt.device_api.contract

import cm.aptoide.pt.device_api.catalog.CatalogParent
import cm.aptoide.pt.device_api.error.Problem
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.CardsResponse
import cm.aptoide.pt.device_api.generated.model.CategoriesResponse
import cm.aptoide.pt.device_api.generated.model.HomeResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.PromoKind
import cm.aptoide.pt.device_api.generated.model.Provenance
import cm.aptoide.pt.device_api.generated.model.RelatedAppsResponse
import cm.aptoide.pt.device_api.generated.model.ScanVerdict
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.generated.model.SignerConsistency
import cm.aptoide.pt.device_api.generated.model.SuggestResponse
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.device_api.union.PromoTarget
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * The generated models against what the service really sends, read with a plain Gson as the
 * Retrofit converter does.
 */
internal class RecordedResponsesTest {

  private val gson = Gson()

  @Test
  fun `An app detail keeps its texts, counters, release and trust`() = scenario {
    m Given "the recorded detail of Roblox"
    m When "it is read"
    val app = gson.recorded<AppResponse>("app_detail")

    m Then "its identity and texts are there"
    assertEquals("com.roblox.client", app.packageName)
    assertEquals("roblox-game", app.uname)
    assertEquals("Roblox", app.name)
    assertEquals("Roblox Corporation", app.publisherName)
    assertEquals("adventure", app.category?.slug)
    assertEquals("games", app.category?.parent)
    m And "its counters and rating"
    assertEquals(1_763_032_439L, app.downloads)
    assertEquals(4.26, app.rating?.average)
    assertEquals(54_505_180L, app.rating?.count)
    assertEquals(12, app.ageRating?.rating)
    assertEquals(false, app.aptoideBilling)
    m And "the release resolved for the device, with its artifacts"
    assertEquals("2.749.1427", app.release?.versionName)
    assertEquals(24087, app.release?.versionCode)
    assertEquals(157_850_794L, app.release?.sizeBytes)
    assertEquals(29, app.release?.permissions?.size)
    assertEquals(2, app.release?.artifacts?.size)
    val base = app.release?.artifacts?.first()
    assertEquals(ArtifactKind.APK, base?.kind)
    assertEquals(107_346_104L, base?.sizeBytes)
    assertEquals("75384e6c440352cacf580040a169f699", base?.md5)
    m And "the trust signals"
    assertEquals(ScanVerdict.UNKNOWN, app.trust?.scanVerdict)
    assertEquals(SignerConsistency.UNKNOWN, app.trust?.signerConsistency)
    assertEquals(Provenance.MIRRORED, app.trust?.provenance)
    m And "a null the service sent is a null"
    val screenshot = app.screenshots?.first()
    assertEquals(
      "https://pool.img.aptoide.com/252c80120f679d134592add357730044.jpg",
      screenshot?.url,
    )
    assertNull(screenshot?.width)
    assertNull(screenshot?.height)
  }

  @Test
  fun `A rating keeps how its votes are spread`() = scenario {
    m Given "the recorded detail of Fortnite, which has votes for every number of stars"
    m When "it is read"
    val rating = gson.recorded<AppResponse>("app_detail_rated").rating

    m Then "the average and the total are there"
    assertEquals(3.82, rating?.average)
    assertEquals(6727L, rating?.count)
    m And "each number of stars has its count, in the served order"
    assertEquals(
      listOf(5 to 3941L, 4 to 426L, 3 to 812L, 2 to 311L, 1 to 1237L),
      rating?.distribution?.map { it.stars to it.count },
    )
  }

  @Test
  fun `A listing page keeps its items in order and its cursor`() = scenario {
    m Given "the recorded first page of the listing by downloads"
    m When "it is read"
    val page = gson.recorded<SearchResponse>("apps_page")

    m Then "the items come in the served order"
    assertEquals(
      listOf(
        "com.google.android.apps.youtube.music",
        "com.google.android.as.oss",
        "com.sec.android.app.myfiles",
      ),
      page.items?.map { it.packageName },
    )
    m And "each carries its summary fields"
    val first = page.items?.first()
    assertEquals(2_000_000_000L, first?.downloads)
    assertEquals(82_065_537L, first?.sizeBytes)
    assertEquals(461L, first?.rating?.count)
    assertEquals("applications", first?.category?.parent)
    m And "the cursor is kept as it was sent"
    assertEquals("djdvOjM=", page.nextCursor)
  }

  @Test
  fun `A scan verdict this build does not know reads as none, and the row is still read`() =
    scenario {
      m Given "a page whose row carries a verdict added after this build was made"
      val served = """
        {"items": [{"package_name": "a.game", "name": "A game",
          "trust": {"scan_verdict": "quarantined"}, "size_bytes": 1024}]}
      """.trimIndent()

      m When "it is read"
      val row = gson.fromJson(served, SearchResponse::class.java).items.orEmpty().single()

      m Then "the row is there, with what else it says, and names no verdict"
      assertEquals("a.game", row?.packageName)
      assertEquals(1024L, row?.sizeBytes)
      assertNull(row?.trust?.scanVerdict)
    }

  @Test
  fun `A list row describes the release its page serves`() = scenario {
    m Given "the recorded first page of a category, served after rows began to say more"
    m When "it is read"
    val page = gson.recorded<SearchResponse>("apps_page_described")

    m Then "a row says its version, size, publisher, summary, scan verdict and first release"
    val row = page.items.orEmpty().single { it.packageName == "com.imangi.templerun2" }
    assertEquals("1.138.0", row.versionName)
    assertEquals(190_807_086L, row.sizeBytes)
    assertEquals("Imangi Studios", row.publisherName)
    assertEquals(
      "Run, jump, and escape in the ultimate endless jungle adventure game!",
      row.summary,
    )
    assertEquals(ScanVerdict.TRUSTED, row.trust?.scanVerdict)
    assertEquals("2013-01-23", row.firstReleasedAt)
    m And "a row the service knows less of leaves that out"
    val lesser = page.items.orEmpty().first()
    assertNull(lesser.summary)
    assertNull(lesser.firstReleasedAt)
  }

  @Test
  fun `A search answer is a page like a listing`() = scenario {
    m Given "the recorded answer of a search for minecraft"
    m When "it is read"
    val page = gson.recorded<SearchResponse>("apps_search")

    m Then "the results are there"
    assertEquals(3, page.items?.size)
    assertEquals("com.mojang.minecrafttrialpe", page.items?.first()?.packageName)
  }

  @Test
  fun `Related apps are a plain list`() = scenario {
    m Given "the recorded related apps of Roblox"
    m When "they are read"
    val related = gson.recorded<RelatedAppsResponse>("apps_related")

    m Then "the apps are there"
    assertEquals(3, related.items?.size)
    assertEquals("com.miui.videoplayer", related.items?.first()?.packageName)
  }

  @Test
  fun `Categories keep their parent and their app count`() = scenario {
    m Given "the recorded categories"
    m When "they are read"
    val categories = gson.recorded<CategoriesResponse>("categories").categories

    m Then "every category is there"
    assertEquals(49, categories?.size)
    m And "each has its slug, title, parent and count"
    val first = categories?.first()
    assertEquals("art-and-design", first?.slug)
    assertEquals("Art & Design", first?.title)
    assertEquals("applications", first?.parent)
    assertEquals(2750, first?.appCount)
  }

  @Test
  fun `The recorded categories belong to the two halves the catalog is cut by`() = scenario {
    m Given "the recorded categories"
    m When "the parents they name are read"
    val parents = gson.recorded<CategoriesResponse>("categories").categories
      ?.mapNotNull { it.parent }?.toSet()

    m Then "they are the two a listing can be asked for"
    assertEquals(setOf(CatalogParent.GAMES, CatalogParent.APPS), parents)
  }

  @Test
  fun `Suggestions keep their order`() = scenario {
    m Given "the recorded suggestions for mine"
    m When "they are read"
    val suggestions = gson.recorded<SuggestResponse>("suggest").suggestions

    m Then "the terms come in the served order"
    assertEquals(8, suggestions?.size)
    assertEquals(listOf("minecraft", "minecraft pe"), suggestions?.take(2)?.map { it.term })
  }

  @Test
  fun `Home sections are told apart by their type`() = scenario {
    m Given "the recorded home of the aptoide-games variant"
    m When "it is read"
    val home = gson.recorded<HomeResponse>("home")

    m Then "the variant is the one asked for"
    assertEquals("aptoide-games", home.variant)
    m And "each section is of its own kind, in the served order"
    val sections = home.sections.orEmpty()
    assertEquals(4, sections.size)
    val banner = assertInstanceOf(HomeSection.FeaturedBanner::class.java, sections[0]).section
    val editorial = assertInstanceOf(HomeSection.EditorialCard::class.java, sections[1]).section
    val grid = assertInstanceOf(HomeSection.CategoryGrid::class.java, sections[2]).section
    val collection = assertInstanceOf(HomeSection.AppCollection::class.java, sections[3]).section
    m And "each carries its own content"
    assertEquals("com.epicgames.fortnite", banner.app?.packageName)
    assertEquals("Battle Royale Heavyweights", editorial.title)
    assertEquals(3, grid.categories?.size)
    assertEquals("best apps collection", collection.title)
    assertEquals(3, collection.apps?.size)
  }

  @Test
  fun `A home section says its name and how its row continues`() = scenario {
    m Given "the recorded home of the whole catalog, served after sections began to say more"
    m When "it is read"
    val sections = gson.recorded<HomeResponse>("home_named").sections.orEmpty()

    m Then "a chart says its name and the listing that continues it"
    val chart = assertInstanceOf(HomeSection.TopChart::class.java, sections[0]).section
    assertEquals("daab1635-d769-40f0-85dc-9925fb4eb6d2", chart.sectionSlug)
    assertEquals(ListingSort.TRENDING, chart.listing?.sort)
    assertNull(chart.listing?.category)
    assertEquals(false, chart.hasMore)
    m And "a collection says its name and the collection it shows the head of"
    val collection = assertInstanceOf(HomeSection.AppCollection::class.java, sections[1]).section
    assertEquals("e2fd3f84-dcb6-40ba-bd54-f37de04685ea", collection.sectionSlug)
    assertEquals("top-royale", collection.collectionSlug)
    assertEquals(false, collection.hasMore)
  }

  @Test
  fun `A home served before sections said more reads as saying nothing`() = scenario {
    m Given "the recorded home of the aptoide-games variant, from before"
    m When "it is read"
    val collection = gson.recorded<HomeResponse>("home").sections.orEmpty()
      .filterIsInstance<HomeSection.AppCollection>().single().section

    m Then "its section has no name, no collection and nothing more"
    assertNull(collection.sectionSlug)
    assertNull(collection.collectionSlug)
    assertEquals(false, collection.hasMore ?: false)
  }

  @Test
  fun `A download counter beyond what an Int holds is read`() = scenario {
    m Given "the recorded home, where WhatsApp has more than twelve billion downloads"
    m When "it is read"
    val collection = gson.recorded<HomeResponse>("home").sections.orEmpty()
      .filterIsInstance<HomeSection.AppCollection>().single().section

    m Then "the counter is whole"
    val whatsapp = collection.apps?.single { it.packageName == "com.whatsapp" }
    assertEquals(12_594_562_576L, whatsapp?.downloads)
  }

  @Test
  fun `A promo card leads to its target`() = scenario {
    m Given "the recorded cards of the aptoide-games variant"
    m When "they are read"
    val card = gson.recorded<CardsResponse>("cards").cards?.single()

    m Then "the card has its kind and texts"
    assertEquals(PromoKind.NEWS, card?.kind)
    assertEquals("headline", card?.headline)
    m And "its target is the app it promotes"
    val target = assertInstanceOf(PromoTarget.App::class.java, card?.target).target
    assertEquals("com.epicgames.fortnite", target.packageName)
    assertEquals("Fortnite", target.app?.name)
  }

  @Test
  fun `A refusal is a problem with a status and a reason`() = scenario {
    m Given "the recorded answers for an unknown package and for a refused cursor"
    m When "they are read"
    val notFound = gson.recorded<Problem>("problem_404")
    val refusedCursor = gson.recorded<Problem>("problem_422_cursor")

    m Then "each has its status and the reason to show or log"
    assertEquals(404, notFound.status)
    assertEquals("App 'com.does.not.exist.zzz' is not in the catalog.", notFound.detail)
    assertEquals(422, refusedCursor.status)
    assertEquals("cursor is not a token issued by this API", refusedCursor.detail)
  }
}
