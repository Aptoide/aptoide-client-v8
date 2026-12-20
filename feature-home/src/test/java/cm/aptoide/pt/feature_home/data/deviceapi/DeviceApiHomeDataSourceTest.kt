package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.CardsApi
import cm.aptoide.pt.device_api.generated.api.HomeApi
import cm.aptoide.pt.device_api.generated.model.AppCollectionSectionResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.AppTargetResponse
import cm.aptoide.pt.device_api.generated.model.CardsResponse
import cm.aptoide.pt.device_api.generated.model.CategoryGridSectionResponse
import cm.aptoide.pt.device_api.generated.model.CategoryResponse
import cm.aptoide.pt.device_api.generated.model.ChartListingResponse
import cm.aptoide.pt.device_api.generated.model.ClientSlotSectionResponse
import cm.aptoide.pt.device_api.generated.model.EditorialCardSectionResponse
import cm.aptoide.pt.device_api.generated.model.EditorialListSectionResponse
import cm.aptoide.pt.device_api.generated.model.EditorialRowItemResponse
import cm.aptoide.pt.device_api.generated.model.EditorialTargetResponse
import cm.aptoide.pt.device_api.generated.model.FeaturedBannerSectionResponse
import cm.aptoide.pt.device_api.generated.model.HomeResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.PromoCardResponse
import cm.aptoide.pt.device_api.generated.model.PromoKind
import cm.aptoide.pt.device_api.generated.model.Subtype
import cm.aptoide.pt.device_api.generated.model.TopChartSectionResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlsResponse
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.device_api.union.PromoTarget
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.BundleSource
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import cm.aptoide.pt.feature_home.domain.actionsUrls
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.ZoneId
import java.time.ZoneOffset

// The home of the new services: its sections in the order served, each already holding what
// it shows, with the promo cards before them.
@ExperimentalCoroutinesApi
internal class DeviceApiHomeDataSourceTest {

  @Test
  fun `The home is asked for the catalog of the build, in the language of the phone`() =
    coScenario { scope ->
      m Given "a build of the Aptoide Games catalog on a phone in Portuguese"
      val service = FakeHomeService()
      val dataSource = dataSource(
        service,
        scope,
        variant = CatalogVariant.AptoideGames,
        locale = { "pt-PT" },
      )

      m When "the home is read"
      dataSource.home(refresh = false)

      m Then "its sections and its cards are asked for once each, for that catalog and language"
      assertEquals(listOf(Asked("aptoide-games", "pt-PT", refresh = null)), service.homes)
      assertEquals(listOf(Asked("aptoide-games", "pt-PT", refresh = null)), service.cards)
    }

  @Test
  fun `The whole catalog names no variant`() = coScenario { scope ->
    m Given "a build of the whole catalog, with no language to tell"
    val service = FakeHomeService()
    val dataSource = dataSource(service, scope, variant = CatalogVariant.Whole, locale = { null })

    m When "the home is read"
    dataSource.home(refresh = false)

    m Then "neither request names a variant or a language"
    assertEquals(listOf(Asked(null, null, refresh = null)), service.homes)
    assertEquals(listOf(Asked(null, null, refresh = null)), service.cards)
  }

  @Test
  fun `A home read anew by the person asks the service for a fresh one`() = coScenario { scope ->
    m Given "a home"
    val service = FakeHomeService()

    m When "it is read as a refresh"
    dataSource(service, scope).home(refresh = true)

    m Then "both requests say so"
    assertEquals(listOf(1), service.homes.map { it.refresh })
    assertEquals(listOf(1), service.cards.map { it.refresh })
  }

  @Test
  fun `A collection of apps is a grid row that holds its apps`() = coScenario { scope ->
    m Given "a home with a collection of two apps"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(title = "Best BR games", apps = listOf(fortnite, roblox))
        )
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "it is a grid row with the title of the section and no way to see more"
    assertEquals(Type.APP_GRID, row.type)
    assertEquals("Best BR games", row.title)
    assertEquals(emptyList<Any>(), row.actions)
    m And "it holds the apps, in order, to be opened by package in the store of the build"
    val apps = (row.content as BundleContent.Apps).apps
    assertEquals(listOf("com.epicgames.fortnite", "com.roblox.client"), apps.map { it.packageName })
    assertEquals(listOf("Fortnite", "Roblox"), apps.map { it.name })
    assertTrue(apps.all { it.origin == AppOrigin.DEVICE_API && it.store.storeName == "apps" })
  }

  @Test
  fun `A top chart is a carousel row that holds its apps`() = coScenario { scope ->
    m Given "a home with a top chart"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.TopChart(TopChartSectionResponse(title = "Top apps", apps = listOf(roblox)))
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "it is a carousel with its title and its apps"
    assertEquals(Type.CAROUSEL, row.type)
    assertEquals("Top apps", row.title)
    assertEquals(
      listOf("com.roblox.client"),
      (row.content as BundleContent.Apps).apps.map { it.packageName },
    )
  }

  @Test
  fun `A featured banner holds its app, its tagline and its image`() = coScenario { scope ->
    m Given "a home with a banner for an app, and one that has no image of its own"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.FeaturedBanner(
          FeaturedBannerSectionResponse(
            app = fortnite,
            tagline = "Editor's pick",
            imageUrl = "https://img.test/banner.png",
          )
        ),
        HomeSection.FeaturedBanner(FeaturedBannerSectionResponse(app = roblox)),
      )
    )

    m When "the home is read"
    val (first, second) = dataSource(service, scope).home(refresh = false)

    m Then "each is a featured row with the app, and what the service said of it"
    assertEquals(Type.FEATURE_GRAPHIC, first.type)
    val banner = first.content as BundleContent.Featured
    assertEquals("com.epicgames.fortnite", banner.app.packageName)
    assertEquals("Editor's pick", banner.tagline)
    assertEquals("https://img.test/banner.png", banner.image)
    val plain = second.content as BundleContent.Featured
    assertEquals("com.roblox.client", plain.app.packageName)
    assertNull(plain.tagline)
    assertNull(plain.image)
  }

  @Test
  fun `A grid of categories holds the categories the section lists`() = coScenario { scope ->
    m Given "a home with a grid of two categories, titled"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.CategoryGrid(
          CategoryGridSectionResponse(
            title = "Browse",
            categories = listOf(
              CategoryResponse(slug = "action", title = "Action", parent = "games"),
              CategoryResponse(slug = "puzzle", title = "Puzzle", parent = "games"),
            ),
          )
        )
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "it is a categories row with that title and those categories, by half and slug"
    assertEquals(Type.CATEGORIES, row.type)
    assertEquals("Browse", row.title)
    val categories = (row.content as BundleContent.Categories).categories
    assertEquals(listOf("games/action", "games/puzzle"), categories.map { it.name })
    assertEquals(listOf("Action", "Puzzle"), categories.map { it.title })
  }

  @Test
  fun `An editorial card holds one article, opened by its slug`() = coScenario { scope ->
    m Given "a home with an editorial card"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.EditorialCard(
          EditorialCardSectionResponse(
            slug = "battle-royale-heavyweights",
            title = "Battle Royale Heavyweights",
            coverImageUrl = "https://img.test/cover.jpg",
          )
        )
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "it is an editorial row with no title of its own"
    assertEquals(Type.EDITORIAL, row.type)
    assertEquals("", row.title)
    m And "it holds the article, which goes by its slug"
    val article = (row.content as BundleContent.Article).article
    assertEquals("battle-royale-heavyweights", article.slug)
    assertEquals("battle-royale-heavyweights", article.id)
    assertEquals("Battle Royale Heavyweights", article.title)
    assertEquals("https://img.test/cover.jpg", article.image)
  }

  @Test
  fun `An editorial card says the kind, the summary, the date and the views of its article`() =
    coScenario { scope ->
      m Given "a home whose editorial card says what a card of the list of articles shows"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.EditorialCard(
            EditorialCardSectionResponse(
              slug = "vikings-war-of-clans-pvp",
              title = "Vikings: War of Clans",
              coverImageUrl = "https://img.test/vikings.jpg",
              subtype = Subtype.NEWS,
              summary = "The new season is here.",
              publishedAt = "2026-10-29T15:04:05.123456Z",
              viewCount = 1234,
            )
          )
        )
      )

      m When "the home is read on a phone in Tokyo"
      val row = dataSource(service, scope, zone = { ZoneId.of("Asia/Tokyo") })
        .home(refresh = false)
        .single()

      m Then "the article of the card has its kind, its summary and its views"
      val article = (row.content as BundleContent.Article).article
      assertEquals(ArticleType.NEWS, article.subtype)
      assertEquals("The new season is here.", article.summary)
      assertEquals(1234, article.views)
      m And "its date is the instant it was published at, as the time of day of the phone"
      assertEquals("2026-10-30 00:04:05", article.date)
      m And "the row still has no title of its own"
      assertEquals("", row.title)
    }

  @Test
  fun `A row of articles holds them in the order sent, under its title, with a See All`() =
    coScenario { scope ->
      m Given "a home with a row of two articles that has more to show"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = "Editorial",
              sectionSlug = "editorial",
              items = listOf(vikings, mechArena),
              hasMore = true,
            )
          )
        )
      )

      m When "the home is read on a phone in Tokyo"
      val row = dataSource(service, scope, zone = { ZoneId.of("Asia/Tokyo") })
        .home(refresh = false)
        .single()

      m Then "it is an editorial row with the title and the name of its section"
      assertEquals(Type.EDITORIAL, row.type)
      assertEquals("Editorial", row.title)
      assertEquals("home-editorial", row.tag)
      m And "it holds the two articles in that order, each as a card of the list shows it"
      val articles = (row.content as BundleContent.Articles).articles
      assertEquals(listOf("vikings-war-of-clans-pvp", "mech-arena"), articles.map { it.slug })
      assertEquals(listOf("Vikings: War of Clans", "Mech Arena"), articles.map { it.title })
      assertEquals(
        listOf(ArticleType.NEWS, ArticleType.GAME_OF_THE_WEEK),
        articles.map { it.subtype },
      )
      assertEquals("The new season is here.", articles[0].summary)
      assertEquals("https://img.test/vikings.jpg", articles[0].image)
      assertEquals("2026-10-30 00:04:05", articles[0].date)
      assertEquals(1234, articles[0].views)
      m And "it offers the rest: the list of articles, which is read by no address"
      assertTrue(row.hasMoreAction)
      assertEquals(
        listOf(
          WidgetAction(type = WidgetActionType.BUTTON, tag = "home-editorial-more", url = "")
        ),
        row.actions,
      )
      m And "it gives the addresses kept for the lists of apps none to keep"
      assertEquals(emptyMap<String, String>(), listOf(row).actionsUrls)
    }

  @Test
  fun `A row of articles with no more to show, or with no title, offers no See All`() =
    coScenario { scope ->
      m Given "a row that shows all its articles, one that does not say, and one without a title"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = "All of them",
              sectionSlug = "all",
              items = listOf(vikings),
              hasMore = false,
            )
          ),
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = "Unsaid",
              sectionSlug = "unsaid",
              items = listOf(vikings),
              hasMore = null,
            )
          ),
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = " ",
              sectionSlug = "untitled",
              items = listOf(vikings),
              hasMore = true,
            )
          ),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "the three rows are there and none offers a See All"
      assertEquals(listOf("home-all", "home-unsaid", "home-untitled"), rows.map { it.tag })
      assertEquals(listOf("All of them", "Unsaid", ""), rows.map { it.title })
      assertEquals(listOf(false, false, false), rows.map { it.hasMoreAction })
    }

  @Test
  fun `An article that could not be opened is left out, and a row left with none is no row`() =
    coScenario { scope ->
      m Given "a row with an article without a slug and a null, a row of such alone, an empty row"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = "Some",
              sectionSlug = "some",
              items = withNull(vikings.copy(slug = " "), mechArena),
              hasMore = true,
            )
          ),
          HomeSection.EditorialList(
            EditorialListSectionResponse(
              title = "None to open",
              sectionSlug = "none-to-open",
              items = listOf(vikings.copy(slug = null)),
            )
          ),
          HomeSection.EditorialList(
            EditorialListSectionResponse(title = "Empty", sectionSlug = "empty", items = null)
          ),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "only the first is a row, with the article that can be opened"
      assertEquals(listOf("home-some"), rows.map { it.tag })
      val articles = (rows.single().content as BundleContent.Articles).articles
      assertEquals(listOf("mech-arena"), articles.map { it.slug })
    }

  @Test
  fun `An editorial card of a service that says only its picture and title is that alone`() =
    coScenario { scope ->
      // An older service, or a card that fell back to what its curator saved
      m Given "a home whose editorial card has no kind, summary, date or views, and a date unread"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.EditorialCard(
            EditorialCardSectionResponse(slug = "a", title = "A", coverImageUrl = null)
          ),
          HomeSection.EditorialCard(
            EditorialCardSectionResponse(slug = "b", title = "B", publishedAt = "yesterday")
          ),
        )
      )

      m When "the home is read"
      val articles = dataSource(service, scope).home(refresh = false)
        .map { (it.content as BundleContent.Article).article }

      m Then "both cards are there, with nothing made up for what was not said"
      assertEquals(listOf("a", "b"), articles.map { it.slug })
      assertEquals(listOf(ArticleType.OTHER, ArticleType.OTHER), articles.map { it.subtype })
      assertEquals(listOf("", ""), articles.map { it.summary })
      assertEquals(listOf("", ""), articles.map { it.date })
      assertEquals(listOf(0L, 0L), articles.map { it.views })
    }

  @Test
  fun `A section this build does not know is skipped, and the others keep their place`() =
    coScenario { scope ->
      m Given "a home with a section of a kind added later, between two collections"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.AppCollection(AppCollectionSectionResponse(title = "A", apps = listOf(roblox))),
          HomeSection.Unknown("video_reel"),
          HomeSection.AppCollection(AppCollectionSectionResponse(title = "B", apps = listOf(roblox))),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "the two collections are its rows"
      assertEquals(listOf("A", "B"), rows.map { it.title })
      m And "each is named by its kind and the place the service gave it"
      assertEquals(listOf("home-app_collection-1", "home-app_collection-3"), rows.map { it.tag })
    }

  @Test
  fun `The place of My Games is a row for it, where the service put it`() = coScenario { scope ->
    m Given "a home that places My Games between two collections"
    val service = FakeHomeService(
      sections = listOf(
        collection("A"),
        place(slot = "my_games", name = "my-games"),
        collection("B"),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "My Games is the second of its three rows"
    assertEquals(listOf(Type.APP_GRID, Type.MY_GAMES, Type.APP_GRID), rows.map { it.type })
    m And "it is titled as the old home titles it, and named as the service named its place"
    val myGames = rows[1]
    assertEquals("My Games", myGames.title)
    assertEquals("home-my-games", myGames.tag)
    assertEquals(BundleSource.MANUAL, myGames.bundleSource)
    m And "it holds nothing and offers nothing: the app fills the row itself"
    assertNull(myGames.content)
    assertEquals(emptyList<Any>(), myGames.actions)
  }

  @Test
  fun `My Games in a place the service does not name is named by its row and place`() =
    coScenario { scope ->
      m Given "a home that places My Games second, from a service that names no section"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.TopChart(TopChartSectionResponse(title = "Top", apps = listOf(roblox))),
          place(slot = "my_games", name = null),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "the row is named by what it is and where it is"
      assertEquals(listOf("home-top_chart-1", "home-my_games-2"), rows.map { it.tag })
    }

  @ParameterizedTest
  @ValueSource(strings = ["sponsored-row", "ads", "my-games", ""])
  fun `The sponsored row is a row of ads, named as one whatever its place is called`(
    name: String,
  ) = coScenario { scope ->
    // The app tells a row of ads by its name, and treats a tap on one of its apps as a tap
    // on an ad: the name a curator gave the place must not undo that
    m Given "a home that places the sponsored row after a collection, the place named '$name'"
    val service = FakeHomeService(
      sections = listOf(
        collection("A"),
        place(slot = "sponsored_row", name = name.ifEmpty { null }),
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).last()

    m Then "it is the row of ads, named as the app names it"
    assertEquals(Type.RTB_PROMO, row.type)
    assertEquals("home-rtb-promo", row.tag)
    m And "it is marked as filled by a machine, as the old home marks it"
    assertEquals(BundleSource.AUTOMATIC, row.bundleSource)
    m And "it holds nothing and offers nothing: the app fills the row itself"
    assertNull(row.content)
    assertEquals(emptyList<Any>(), row.actions)
  }

  @Test
  fun `A place for a row this build does not draw is skipped, the others keep theirs`() =
    coScenario { scope ->
      m Given "a home with places for the bonus banner, a row added later, and no row at all"
      // A row is asked for by its name as the contract writes it, and by nothing like it
      val service = FakeHomeService(
        sections = listOf(
          place(slot = "bonus_banner", name = "bonus-banner"),
          collection("A"),
          place(slot = "daily_quest", name = "quests"),
          place(slot = null, name = "nothing"),
          place(slot = "My_Games", name = "shouted"),
          place(slot = " my_games", name = "led"),
          place(slot = "sponsored_row ", name = "trailed"),
          collection("B"),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "the two collections are its rows, named by the places the service gave them"
      assertEquals(listOf("A", "B"), rows.map { it.title })
      assertEquals(listOf("home-app_collection-2", "home-app_collection-8"), rows.map { it.tag })
    }

  @Test
  fun `A row placed twice is drawn once, where it was placed first`() = coScenario { scope ->
    // The service places each row once in a home: this is for the day it does not
    m Given "a home that places My Games and the sponsored row twice each"
    val service = FakeHomeService(
      sections = listOf(
        place(slot = "sponsored_row", name = "ads-top"),
        place(slot = "my_games", name = "mine"),
        collection("A"),
        place(slot = "my_games", name = "mine-again"),
        place(slot = "sponsored_row", name = "ads-bottom"),
        collection("B"),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "each is a row once, at its first place"
    assertEquals(
      listOf(Type.RTB_PROMO, Type.MY_GAMES, Type.APP_GRID, Type.APP_GRID),
      rows.map { it.type },
    )
    m And "the rows after the repeats keep the places the service gave them"
    assertEquals(
      listOf("home-rtb-promo", "home-mine", "home-app_collection-3", "home-app_collection-6"),
      rows.map { it.tag },
    )
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "rtb-games",
      "my-games-more",
      "card-games",
      "My-Games",
      "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
    ]
  )
  fun `My Games in a place whose name is not a plain one is named by its row and place`(
    name: String,
  ) = coScenario { scope ->
    // The place of My Games is named under the rules of every section: a name must not make
    // the row pass for a row of ads, an offer to see all, or a promo card
    m Given "a home that places My Games first, the place named '$name'"
    val service = FakeHomeService(sections = listOf(place(slot = "my_games", name = name)))

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "the name is not taken"
    assertEquals(Type.MY_GAMES, row.type)
    assertEquals("home-my_games-1", row.tag)
  }

  @Test
  fun `A section cannot take the name of the sponsored row`() = coScenario { scope ->
    m Given "a home whose collection is named as the app names the row of ads, before that row"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(
            title = "A",
            apps = listOf(roblox),
            sectionSlug = "rtb-promo",
          )
        ),
        place(slot = "sponsored_row", name = "sponsored-row"),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "the collection is named by its kind and place, and only the row of ads is named so"
    assertEquals(listOf(Type.APP_GRID, Type.RTB_PROMO), rows.map { it.type })
    assertEquals(listOf("home-app_collection-1", "home-rtb-promo"), rows.map { it.tag })
  }

  @Test
  fun `A home of nothing but places is the rows the app draws`() = coScenario { scope ->
    m Given "a home that only places My Games, the sponsored row and the bonus banner"
    val service = FakeHomeService(
      sections = listOf(
        place(slot = "my_games", name = null),
        place(slot = "sponsored_row", name = null),
        place(slot = "bonus_banner", name = null),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "it is the two rows this build draws, in the order placed"
    assertEquals(listOf(Type.MY_GAMES, Type.RTB_PROMO), rows.map { it.type })
    assertEquals(listOf("home-my_games-1", "home-rtb-promo"), rows.map { it.tag })
  }

  @Test
  fun `A place of My Games named as a section before it is named by its row and place`() =
    coScenario { scope ->
      m Given "a home whose collection and place of My Games are named alike"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.AppCollection(
            AppCollectionSectionResponse(title = "A", apps = listOf(roblox), sectionSlug = "mine")
          ),
          place(slot = "my_games", name = "mine"),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "no two rows share a name: the second is named by its row and place"
      assertEquals(listOf("home-mine", "home-my_games-2"), rows.map { it.tag })
    }

  @Test
  fun `A section the service does not name is named by its kind and place`() =
    coScenario { scope ->
      // A title is written in the language of the phone, so it cannot name a row for those
      // who count installs by row
      m Given "a home with one section of each kind, none named by the service"
      val service = FakeHomeService(sections = oneOfEach)

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "each row is named by kind and place, as curated by people"
      assertEquals(
        listOf(
          "home-featured_banner-1",
          "home-app_collection-2",
          "home-top_chart-3",
          "home-category_grid-4",
          "home-editorial_card-5",
        ),
        rows.map { it.tag },
      )
      assertTrue(rows.all { it.bundleSource == BundleSource.MANUAL })
    }

  @Test
  fun `A section the service names gives its row that name`() = coScenario { scope ->
    // The name is a curator's, or the id of the section: it stays when the home is reordered
    // or a title is rewritten, which is what those who count installs by row need
    m Given "a home whose sections are named by the service"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(
            title = "Best BR games",
            apps = listOf(fortnite),
            sectionSlug = "top-royale",
          )
        ),
        HomeSection.TopChart(
          TopChartSectionResponse(
            title = "Top apps",
            apps = listOf(roblox),
            sectionSlug = "daab1635-0c0f-4f7c-9a53-2f6f3f1d7c11",
          )
        ),
        HomeSection.CategoryGrid(
          CategoryGridSectionResponse(
            sectionSlug = "browse",
            categories = listOf(CategoryResponse(slug = "action")),
          )
        ),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "each row is named as its section is, whatever its kind and its place"
    assertEquals(
      listOf("home-top-royale", "home-daab1635-0c0f-4f7c-9a53-2f6f3f1d7c11", "home-browse"),
      rows.map { it.tag },
    )
  }

  @ParameterizedTest(name = "a section named \"{0}\"")
  @ValueSource(
    strings = [
      "",
      "  ",
      "Top Royale",
      "top_royale",
      "top--royale",
      "-top",
      "top-",
      "top/royale",
      // The app tells its ad rows by these three letters in a name
      "heartbeat",
      // What an offer to see all of a row ends with: the row "best" offers "best-more"
      "best-more",
      // What the promo cards are named by
      "card-news-1",
      "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
    ]
  )
  fun `A name that is not a plain one is not taken`(slug: String) = coScenario { scope ->
    m Given "a home whose collection has a name the service would not have given"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(title = "Row", apps = listOf(roblox), sectionSlug = slug)
        )
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "the row is named by its kind and place, as one the service did not name"
    assertEquals("home-app_collection-1", row.tag)
  }

  @Test
  fun `Of two sections with one name, the first has it`() = coScenario { scope ->
    m Given "a home with two collections named alike"
    val named = AppCollectionSectionResponse(
      title = "Row",
      apps = listOf(roblox),
      sectionSlug = "top-royale",
    )
    val service = FakeHomeService(
      sections = listOf(HomeSection.AppCollection(named), HomeSection.AppCollection(named))
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "no two rows share a name: the second is named by its kind and place"
    assertEquals(listOf("home-top-royale", "home-app_collection-2"), rows.map { it.tag })
  }

  @Test
  fun `A collection with more than its row shows offers the rest of it`() =
    coScenario { scope ->
      m Given "a row the service says has more, the head of a collection kept under a slug"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.AppCollection(
            AppCollectionSectionResponse(
              title = "Best BR games",
              apps = listOf(fortnite, roblox),
              sectionSlug = "battle-royale",
              collectionSlug = "top-royale",
              hasMore = true,
            )
          )
        )
      )

      m When "the home is read"
      val row = dataSource(service, scope).home(refresh = false).single()

      m Then "the row offers to see all, as a row of v7 does, by the url of the collection"
      assertEquals(
        listOf(
          WidgetAction(
            type = WidgetActionType.BUTTON,
            tag = "home-battle-royale-more",
            url = "newservices/listApps/collection=top-royale",
          )
        ),
        row.actions,
      )
      assertTrue(row.hasAppsListMoreAction)
    }

  @Test
  fun `A top chart with more offers the listing it is the head of`() = coScenario { scope ->
    m Given "a chart of a category and a chart of the catalog, each with more to show"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.TopChart(
          TopChartSectionResponse(
            title = "Trending in action",
            apps = listOf(roblox),
            sectionSlug = "trending-action",
            listing = ChartListingResponse(sort = ListingSort.TRENDING, category = "action"),
            hasMore = true,
          )
        ),
        HomeSection.TopChart(
          TopChartSectionResponse(
            title = "Top apps",
            apps = listOf(roblox),
            sectionSlug = "top-apps",
            listing = ChartListingResponse(sort = ListingSort.DOWNLOADS),
            hasMore = true,
          )
        ),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "each offers the rest by its sort, and by its category where it has one"
    assertEquals(
      listOf(
        "home-trending-action-more" to "newservices/listApps/sort=trending/category=action",
        "home-top-apps-more" to "newservices/listApps/sort=downloads",
      ),
      rows.map { it.actions.single().tag to it.actions.single().url },
    )
    assertTrue(rows.all { it.hasAppsListMoreAction })
  }

  @Test
  fun `A row with no more to show, or nowhere to read it, offers nothing`() =
    coScenario { scope ->
      m Given "rows that say they have no more, and rows that do not say where the rest is"
      val collection = AppCollectionSectionResponse(title = "Row", apps = listOf(roblox))
      val chart = TopChartSectionResponse(title = "Top", apps = listOf(roblox))
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.AppCollection(collection.copy(collectionSlug = "top", hasMore = false)),
          HomeSection.AppCollection(collection.copy(collectionSlug = "top")),
          HomeSection.AppCollection(collection.copy(hasMore = true)),
          HomeSection.AppCollection(collection.copy(collectionSlug = "Top 10", hasMore = true)),
          // To see all of a row is a screen titled as the row: one with no title has none
          HomeSection.AppCollection(
            collection.copy(title = "  ", collectionSlug = "top", hasMore = true)
          ),
          HomeSection.TopChart(chart.copy(hasMore = true)),
          HomeSection.TopChart(chart.copy(listing = ChartListingResponse(), hasMore = true)),
          HomeSection.TopChart(
            chart.copy(listing = ChartListingResponse(sort = ListingSort.TRENDING))
          ),
          HomeSection.TopChart(
            chart.copy(
              listing = ChartListingResponse(sort = ListingSort.TRENDING, category = "a/b"),
              hasMore = true,
            )
          ),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "every row is there, and none offers to see all"
      assertEquals(9, rows.size)
      assertTrue(rows.all { it.actions.isEmpty() && !it.hasAppsListMoreAction })
    }

  @Test
  fun `A row named by kind and place offers its rest under that name`() = coScenario { scope ->
    m Given "a collection the service does not name, with more to show"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(
            title = "Row",
            apps = listOf(roblox),
            collectionSlug = "top-royale",
            hasMore = true,
          )
        )
      )
    )

    m When "the home is read"
    val row = dataSource(service, scope).home(refresh = false).single()

    m Then "what it offers is told by the name the row has"
    assertEquals("home-app_collection-1", row.tag)
    assertEquals("home-app_collection-1-more", row.actions.single().tag)
  }

  @Test
  fun `A section with nothing to show is left out`() = coScenario { scope ->
    m Given "sections with no apps, an app with no package, no app and no slug"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(AppCollectionSectionResponse(title = "Empty", apps = emptyList())),
        HomeSection.TopChart(TopChartSectionResponse(title = "Unlisted")),
        HomeSection.AppCollection(
          AppCollectionSectionResponse(title = "Nameless", apps = listOf(AppSummaryResponse()))
        ),
        HomeSection.FeaturedBanner(FeaturedBannerSectionResponse(tagline = "No app")),
        HomeSection.EditorialCard(EditorialCardSectionResponse(title = "No slug", slug = " ")),
        HomeSection.AppCollection(AppCollectionSectionResponse(title = "Kept", apps = listOf(roblox))),
      )
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "only the section that has something is a row"
    assertEquals(listOf("Kept"), rows.map { it.title })
  }

  @Test
  fun `A grid of categories with none to list keeps its place, holding none`() =
    coScenario { scope ->
      // A build that reads its categories elsewhere takes only the place from the section:
      // whether a grid with none is shown is for the one that shows it
      m Given "a grid that lists nothing, one whose only category has no slug, and a row"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.CategoryGrid(CategoryGridSectionResponse(title = "None")),
          HomeSection.CategoryGrid(
            CategoryGridSectionResponse(
              title = "Unnamed",
              categories = listOf(CategoryResponse(title = "No slug")),
            )
          ),
          HomeSection.AppCollection(
            AppCollectionSectionResponse(title = "Row", apps = listOf(roblox))
          ),
        )
      )

      m When "the home is read"
      val rows = dataSource(service, scope).home(refresh = false)

      m Then "both grids are rows in their places, holding no category"
      assertEquals(listOf("None", "Unnamed", "Row"), rows.map { it.title })
      assertEquals(
        listOf(BundleContent.Categories(emptyList()), BundleContent.Categories(emptyList())),
        rows.take(2).map { it.content },
      )
    }

  @Test
  fun `An app that cannot be shown is left out of its row, and the rest stay`() =
    coScenario { scope ->
      m Given "a collection with two apps around one that has no package"
      val service = FakeHomeService(
        sections = listOf(
          HomeSection.AppCollection(
            AppCollectionSectionResponse(
              title = "Row",
              apps = listOf(fortnite, AppSummaryResponse(name = "Nameless"), roblox),
            )
          )
        )
      )

      m When "the home is read"
      val row = dataSource(service, scope).home(refresh = false).single()

      m Then "the row holds the apps that can be shown, in order"
      val apps = (row.content as BundleContent.Apps).apps
      assertEquals(listOf("Fortnite", "Roblox"), apps.map { it.name })
    }

  @Test
  fun `Two sections of a kind are told apart by their place`() = coScenario { scope ->
    m Given "a home with two collections around a section this build does not know"
    val collection = AppCollectionSectionResponse(title = "Row", apps = listOf(roblox))
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(collection),
        HomeSection.Unknown("quiz"),
        HomeSection.AppCollection(collection),
      ),
      promos = listOf(newsAbout(fortnite), newsAbout(roblox)),
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "no two rows share a name, and a section keeps the place the service gave it"
    assertEquals(
      listOf(
        "home-card-news-1",
        "home-card-news-2",
        "home-app_collection-1",
        "home-app_collection-3",
      ),
      rows.map { it.tag },
    )
  }

  @Test
  fun `A title of blanks is no title`() = coScenario { scope ->
    m Given "a collection with a title of blanks, one with none, and a card with a blank headline"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(AppCollectionSectionResponse(title = "  ", apps = listOf(roblox))),
        HomeSection.TopChart(TopChartSectionResponse(apps = listOf(roblox))),
        HomeSection.AppCollection(
          AppCollectionSectionResponse(title = " Padded ", apps = listOf(roblox))
        ),
      ),
      promos = listOf(newsAbout(fortnite).copy(headline = " \n ")),
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "each has no title, and a title is shown without what surrounds it"
    assertEquals(listOf("", "", "", "Padded"), rows.map { it.title })
    assertEquals("", (rows.first().content as BundleContent.Promo).headline)
  }

  @Test
  fun `An app's pictures that are not on the web are not loaded`() = coScenario { scope ->
    m Given "apps whose icon and graphic are not addresses of the web: in a row, a banner, a card"
    val hostile = fortnite.copy(
      iconUrl = "content://media/external/images/1",
      featureGraphicUrl = "file:///data/data/x/shared_prefs/a.xml",
    )
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(
          AppCollectionSectionResponse(title = "Row", apps = listOf(hostile, roblox))
        ),
        HomeSection.FeaturedBanner(FeaturedBannerSectionResponse(app = hostile)),
      ),
      promos = listOf(newsAbout(hostile)),
    )

    m When "the home is read"
    val (card, row, banner) = dataSource(service, scope).home(refresh = false)

    m Then "each app is there without those pictures"
    val ofCard = ((card.content as BundleContent.Promo).leadsTo as PromoDestination.ToApp).app
    val ofRow = (row.content as BundleContent.Apps).apps
    val ofBanner = (banner.content as BundleContent.Featured).app
    assertEquals(listOf("", "", ""), listOf(ofCard, ofRow.first(), ofBanner).map { it.icon })
    assertEquals(
      listOf("", "", ""),
      listOf(ofCard, ofRow.first(), ofBanner).map { it.featureGraphic },
    )
    m And "an app whose pictures are on the web keeps them"
    assertEquals("https://img.test/roblox.png", ofRow.last().icon)
  }

  @Test
  fun `A picture that is not on the web is not loaded`() = coScenario { scope ->
    m Given "a banner, an article and a card whose pictures are not addresses of the web"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.FeaturedBanner(
          FeaturedBannerSectionResponse(app = fortnite, imageUrl = "content://media/1")
        ),
        HomeSection.EditorialCard(
          EditorialCardSectionResponse(slug = "s", title = "T", coverImageUrl = "file:///x.png")
        ),
      ),
      promos = listOf(newsAbout(fortnite).copy(imageUrl = "javascript:alert(1)")),
    )

    m When "the home is read"
    val (card, banner, article) = dataSource(service, scope).home(refresh = false)

    m Then "each is there without that picture"
    assertNull((card.content as BundleContent.Promo).image)
    assertNull((banner.content as BundleContent.Featured).image)
    assertEquals("", (article.content as BundleContent.Article).article.image)
  }

  @Test
  fun `The promo cards come first, in the order served`() = coScenario { scope ->
    m Given "a home with a collection, and two cards"
    val service = FakeHomeService(
      sections = listOf(
        HomeSection.AppCollection(AppCollectionSectionResponse(title = "Row", apps = listOf(roblox)))
      ),
      promos = listOf(
        newsAbout(fortnite),
        PromoCardResponse(
          kind = PromoKind.EVENT,
          headline = "Summer event",
          target = PromoTarget.Editorial(EditorialTargetResponse(slug = "summer-event")),
        ),
      ),
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "the cards are before the row, as the service ordered them"
    assertEquals(listOf(Type.NEWS_ITEM, Type.IN_GAME_EVENT, Type.APP_GRID), rows.map { it.type })
    m And "each card is named by its kind and its place among the cards"
    assertEquals(
      listOf("home-card-news-1", "home-card-event-2", "home-app_collection-1"),
      rows.map { it.tag },
    )
  }

  @Test
  fun `A card says what it tells and where it leads`() = coScenario { scope ->
    m Given "a card about an app and a card about an article"
    val service = FakeHomeService(
      promos = listOf(
        PromoCardResponse(
          kind = PromoKind.NEW_APP,
          headline = "New Fortnite Season",
          subtitle = "Drop in",
          imageUrl = "https://img.test/season.jpg",
          target = PromoTarget.App(
            AppTargetResponse(packageName = "com.epicgames.fortnite", app = fortnite)
          ),
        ),
        PromoCardResponse(
          kind = PromoKind.NEW_VERSION,
          headline = "Read all about it",
          target = PromoTarget.Editorial(EditorialTargetResponse(slug = "all-about-it")),
        ),
      ),
    )

    m When "the home is read"
    val (aboutApp, aboutArticle) = dataSource(service, scope).home(refresh = false)

    m Then "the first is a new app card with its words, its picture and the app"
    assertEquals(Type.NEW_APP, aboutApp.type)
    val first = aboutApp.content as BundleContent.Promo
    assertEquals("New Fortnite Season", first.headline)
    assertEquals("Drop in", first.subtitle)
    assertEquals("https://img.test/season.jpg", first.image)
    val app = assertInstanceOf(PromoDestination.ToApp::class.java, first.leadsTo).app
    assertEquals("com.epicgames.fortnite", app.packageName)
    m And "the second is a new version card that leads to the article by its slug"
    assertEquals(Type.NEW_APP_VERSION, aboutArticle.type)
    val second = aboutArticle.content as BundleContent.Promo
    assertNull(second.subtitle)
    assertEquals(PromoDestination.ToArticle("all-about-it"), second.leadsTo)
  }

  @Test
  fun `A card of a kind or a target this build does not know is skipped`() = coScenario { scope ->
    m Given "cards with no kind, an unknown target, no target, an app with no package, no slug"
    val service = FakeHomeService(
      promos = listOf(
        newsAbout(fortnite).copy(kind = null),
        newsAbout(fortnite).copy(target = PromoTarget.Unknown("collection")),
        newsAbout(fortnite).copy(target = null),
        newsAbout(fortnite).copy(target = PromoTarget.App(AppTargetResponse())),
        newsAbout(fortnite).copy(target = PromoTarget.Editorial(EditorialTargetResponse(slug = ""))),
        newsAbout(roblox),
      ),
    )

    m When "the home is read"
    val rows = dataSource(service, scope).home(refresh = false)

    m Then "only the card that says what it is and where it leads is shown, in its place"
    assertEquals(listOf("home-card-news-6"), rows.map { it.tag })
  }

  @Test
  fun `A home with nothing in it is an empty home, not a failure`() = coScenario { scope ->
    m Given "a service that lists no section and no card, and one that sends neither list"
    val empty = FakeHomeService()
    val bare = FakeHomeService(home = HomeResponse(), cardsAnswer = CardsResponse())

    m When "each home is read"
    val rows = dataSource(empty, scope).home(refresh = false) +
      dataSource(bare, scope).home(refresh = false)

    m Then "there are no rows"
    assertEquals(emptyList<Bundle>(), rows)
  }

  @Test
  fun `A home without its cards is still the home`() = coScenario { scope ->
    // The cards are an addition to the home: their failing is no reason to show none of it
    m Given "a home whose cards cannot be read: for the service, the connection, or what it sent"
    val sections = listOf(
      HomeSection.AppCollection(AppCollectionSectionResponse(title = "Row", apps = listOf(roblox)))
    )
    val refused = FakeHomeService(sections = sections, cardsFailure = refusal(502))
    val offline = FakeHomeService(sections = sections, cardsFailure = IOException("offline"))
    val unreadable = FakeHomeService(
      sections = sections,
      cardsFailure = IllegalStateException("Expected BEGIN_OBJECT but was STRING"),
    )

    m When "each home is read"
    val rows = dataSource(refused, scope).home(refresh = false) +
      dataSource(offline, scope).home(refresh = false) +
      dataSource(unreadable, scope).home(refresh = false)

    m Then "its sections are shown, without cards"
    assertEquals(listOf("Row", "Row", "Row"), rows.map { it.title })
  }

  @Test
  fun `A home that cannot be read does not wait for its cards`() = coScenario { scope ->
    m Given "a home the service refuses, whose cards never answer"
    val service = FakeHomeService(homeFailure = refusal(502), cardsNeverAnswer = true)

    m When "it is read"
    val failed = runCatching { dataSource(service, scope).home(refresh = false) }.exceptionOrNull()

    m Then "it fails as the home did, and the cards are not waited for"
    assertInstanceOf(DeviceApiException::class.java, failed)
    assertEquals(false, service.cardsAwaited)
  }

  @Test
  fun `A read that is given up is given up, cards and all`() = coScenario { scope ->
    // Giving up is not a failure of the cards: it must not come out as a home without them
    m Given "a home whose cards never answer"
    val sections = listOf(
      HomeSection.AppCollection(AppCollectionSectionResponse(title = "Row", apps = listOf(roblox)))
    )
    val service = FakeHomeService(sections = sections, cardsNeverAnswer = true)

    m When "it is read, and the read is given up"
    var answered = false
    val reading = scope.launch {
      dataSource(service, scope).home(refresh = false)
      answered = true
    }
    scope.testScheduler.advanceUntilIdle()
    assertEquals(true, service.cardsAwaited)
    reading.cancel()
    scope.testScheduler.advanceUntilIdle()

    m Then "nothing was answered, and the cards are no longer waited for"
    assertEquals(false, answered)
    assertEquals(false, service.cardsAwaited)
  }

  @Test
  fun `A home that cannot be read fails, as what it failed for`() = coScenario { scope ->
    m Given "a home the service refuses, and one the connection does not reach"
    val refused = dataSource(FakeHomeService(homeFailure = refusal(502)), scope)
    val offline = dataSource(FakeHomeService(homeFailure = IOException("offline")), scope)

    m When "each is read"
    val refusedWith = runCatching { refused.home(refresh = false) }.exceptionOrNull()
    val offlineWith = runCatching { offline.home(refresh = false) }.exceptionOrNull()

    m Then "the first fails as the service's failure and the second as the connection's"
    assertInstanceOf(DeviceApiException::class.java, refusedWith)
    assertInstanceOf(IOException::class.java, offlineWith)
  }

  @Test
  fun `The apps of a card, a banner, a collection and a chart carry the calls sent for them`() =
    coScenario { scope ->
      m Given "a home whose card, banner, collection and chart each show an app it tracks"
      fun tracked(name: String) = roblox.copy(
        packageName = "com.$name",
        trackingUrls = TrackingUrlsResponse(
          download = listOf(
            TrackingUrlResponse(name = "aptoide-mmp", url = "https://mmp.test/d?p=$name")
          ),
        ),
      )
      val service = FakeHomeService(
        promos = listOf(newsAbout(tracked("card"))),
        sections = listOf(
          HomeSection.FeaturedBanner(FeaturedBannerSectionResponse(app = tracked("banner"))),
          HomeSection.AppCollection(
            AppCollectionSectionResponse(title = "Row", apps = listOf(tracked("row")))
          ),
          HomeSection.TopChart(
            TopChartSectionResponse(title = "Top", apps = listOf(tracked("chart")))
          ),
        ),
      )
      val calls = RecordedCalls()

      m When "the home is read and every app on it reports a download"
      val rows = dataSource(service, scope, campaignRepository = calls).home(refresh = false)
      rows.flatMap { it.content.shownApps() }
        .forEach { it.campaigns?.sendDownloadEvent(type = "aptoide-mmp") }

      m Then "each made its own call, through what the data source was given"
      assertEquals(
        listOf("card", "banner", "row", "chart").map { "https://mmp.test/d?p=$it" },
        calls.made,
      )
    }

  private fun BundleContent?.shownApps(): List<App> = when (this) {
    is BundleContent.Apps -> apps
    is BundleContent.Featured -> listOf(app)
    is BundleContent.Promo -> listOfNotNull((leadsTo as? PromoDestination.ToApp)?.app)
    else -> emptyList()
  }

  private fun dataSource(
    service: FakeHomeService,
    scope: TestScope,
    variant: CatalogVariant = CatalogVariant.Whole,
    locale: () -> String? = { "en" },
    campaignRepository: CampaignRepository? = null,
    zone: () -> ZoneId = { ZoneOffset.UTC },
  ) = DeviceApiHomeDataSource(
    home = service,
    cards = service.cardsApi,
    variant = variant,
    storeName = "apps",
    campaignRepository = campaignRepository,
    locale = locale,
    dispatcher = StandardTestDispatcher(scope.testScheduler),
    zone = zone,
  )
}

// A list as Gson reads one that has a null in it, whatever its type says
@Suppress("UNCHECKED_CAST")
private fun <T> withNull(vararg items: T): List<T> = (items.toList() + null) as List<T>

private val vikings = EditorialRowItemResponse(
  slug = "vikings-war-of-clans-pvp",
  locale = "en",
  subtype = Subtype.NEWS,
  title = "Vikings: War of Clans",
  summary = "The new season is here.",
  coverImageUrl = "https://img.test/vikings.jpg",
  publishedAt = "2026-10-29T15:04:05.123456Z",
  viewCount = 1234,
)

private val mechArena = EditorialRowItemResponse(
  slug = "mech-arena",
  locale = "en",
  subtype = Subtype.GAME_OF_THE_WEEK,
  title = "Mech Arena",
  summary = null,
  coverImageUrl = null,
  publishedAt = null,
  viewCount = 0,
)

private val fortnite = AppSummaryResponse(
  packageName = "com.epicgames.fortnite",
  name = "Fortnite",
  iconUrl = "https://img.test/fortnite.png",
  featureGraphicUrl = "https://img.test/fortnite-graphic.jpg",
  downloads = 10_000_000,
)

private val roblox = AppSummaryResponse(
  packageName = "com.roblox.client",
  name = "Roblox",
  iconUrl = "https://img.test/roblox.png",
)

private fun newsAbout(app: AppSummaryResponse) = PromoCardResponse(
  kind = PromoKind.NEWS,
  headline = "News about ${app.name}",
  imageUrl = "https://img.test/news.jpg",
  target = PromoTarget.App(AppTargetResponse(packageName = app.packageName, app = app)),
)

private fun collection(title: String) =
  HomeSection.AppCollection(AppCollectionSectionResponse(title = title, apps = listOf(roblox)))

private fun place(slot: String?, name: String?) =
  HomeSection.ClientSlot(ClientSlotSectionResponse(slot = slot, sectionSlug = name))

private val oneOfEach = listOf(
  HomeSection.FeaturedBanner(FeaturedBannerSectionResponse(app = fortnite)),
  HomeSection.AppCollection(AppCollectionSectionResponse(title = "Row", apps = listOf(roblox))),
  HomeSection.TopChart(TopChartSectionResponse(title = "Top", apps = listOf(roblox))),
  HomeSection.CategoryGrid(
    CategoryGridSectionResponse(categories = listOf(CategoryResponse(slug = "action")))
  ),
  HomeSection.EditorialCard(EditorialCardSectionResponse(slug = "s", title = "T")),
)

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
)

private data class Asked(val variant: String?, val locale: String?, val refresh: Int?)

private class FakeHomeService(
  sections: List<HomeSection> = emptyList(),
  promos: List<PromoCardResponse> = emptyList(),
  private val home: HomeResponse = HomeResponse(sections = sections),
  private val cardsAnswer: CardsResponse = CardsResponse(cards = promos),
  private val homeFailure: Throwable? = null,
  private val cardsFailure: Throwable? = null,
  private val cardsNeverAnswer: Boolean = false,
) : HomeApi {

  var cardsAwaited = false

  val homes = mutableListOf<Asked>()
  val cards = mutableListOf<Asked>()

  override suspend fun getHome(
    variant: String?,
    locale: String?,
    country: String?,
    refresh: Int?,
  ): HomeResponse {
    homes += Asked(variant, locale, refresh)
    homeFailure?.let { throw it }
    return home
  }

  val cardsApi = object : CardsApi {
    override suspend fun getCards(
      locale: String?,
      variant: String?,
      country: String?,
      refresh: Int?,
    ): CardsResponse {
      cards += Asked(variant, locale, refresh)
      if (cardsNeverAnswer) {
        cardsAwaited = true
        try {
          awaitCancellation()
        } finally {
          cardsAwaited = false
        }
      }
      cardsFailure?.let { throw it }
      return cardsAnswer
    }
  }
}

/** What makes the attribution calls, recording them instead. */
private class RecordedCalls : CampaignRepository {
  val made = mutableListOf<String>()

  override suspend fun knock(url: String) {
    made += url
  }
}
