package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withSearchMeta
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// The screen shown while a search is typed, in the arm with apps: when apps are looked for,
// how many are kept, which part of a name shows what is typed, and what a tap on an app or an
// install from it reports.
internal class SearchTypingTest {

  private val typed =
    SearchMeta(insertedKeyword = "mob", searchKeyword = "mob", searchType = "suggested")

  @Test
  fun `The experiment is declared with today's terms as control and the apps as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the search typing one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "search_typing" }

      m Then "it has two arms and today's terms are the control"
      assertEquals(listOf("terms", SEARCH_TYPING_APPS), experiment?.arms)
      assertEquals("terms", experiment?.control)
      assertEquals("exp_search_typing", experiment?.configKey)
    }

  @Test
  fun `Only the apps arm shows apps, and an arm this build does not know is the control`() =
    scenario {
      m Given "the arms a slot can be handed"
      val arms = listOf("apps", "terms", "carousel", "")

      m When "each is asked whether it shows apps"
      val shows = arms.map(::showsTypedApps)

      m Then "only the apps arm does"
      assertEquals(listOf(true, false, false, false), shows)
    }

  @Test
  fun `Apps are looked for from three characters, spaces around them aside`() = scenario {
    m Given "texts of two characters, of two with spaces, of three and of more"
    val texts = listOf("", "mo", "  mo  ", " m o", "mob", " mob ", "mobile legends")

    m When "each is asked whether apps are looked for"
    val asks = texts.map(::asksForApps)

    m Then "only those of three characters or more, spaces around them aside, are"
    assertEquals(listOf(false, false, false, true, true, true, true), asks)
  }

  @Test
  fun `At most three apps are kept, in the order found`() = scenario {
    m Given "five apps found"
    val found = List(5) { randomApp.copy(packageName = "app.$it") }

    m When "the apps to show are kept"
    val kept = keptTypedApps(found)

    m Then "they are the first three"
    assertEquals(found.take(3), kept)
  }

  @Test
  fun `Fewer than three apps are all kept`() = scenario {
    m Given "two apps found"
    val found = List(2) { randomApp.copy(packageName = "app.$it") }

    m When "the apps to show are kept"
    val kept = keptTypedApps(found)

    m Then "both are"
    assertEquals(found, kept)
  }

  @Test
  fun `What is typed is found at the start of a name`() = scenario {
    m Given "a name that starts with what is typed"
    val name = "Mobile Legends: Bang Bang"

    m When "the part that shows 'Mob' is looked for"
    val range = typedRange(name, "Mob")

    m Then "it is the first three characters"
    assertEquals(0..2, range)
  }

  @Test
  fun `What is typed is found in the middle of a name, whatever its case`() = scenario {
    m Given "a name that holds what is typed in capitals, past its start"
    val name = "PUBG MOBILE"

    m When "the part that shows 'mob' is looked for"
    val range = typedRange(name, "mob")

    m Then "it is where 'MOB' is"
    assertEquals(5..7, range)
  }

  @Test
  fun `Only the first place a name holds what is typed is shown`() = scenario {
    m Given "a name that holds what is typed twice"
    val name = "Bang Bang"

    m When "the part that shows 'ban' is looked for"
    val range = typedRange(name, "ban")

    m Then "it is the first one"
    assertEquals(0..2, range)
  }

  @Test
  fun `The spaces around what is typed are not looked for`() = scenario {
    m Given "a name and a text typed with spaces around it"
    val name = "Roblox"

    m When "the part that shows ' rob ' is looked for"
    val range = typedRange(name, " rob ")

    m Then "it is where 'Rob' is"
    assertEquals(0..2, range)
  }

  @Test
  fun `A name that does not hold what is typed shows nothing of it`() = scenario {
    m Given "a name found for a text it does not hold"
    val name = "Mobile Legends: Adventure"

    m When "the part that shows 'mlbb' is looked for"
    val range = typedRange(name, "mlbb")

    m Then "there is none"
    assertNull(range)
  }

  @Test
  fun `Nothing typed shows nothing`() = scenario {
    m Given "a name and nothing typed but spaces"
    val name = "Roblox"

    m When "the part that shows '   ' and '' is looked for"
    val ranges = listOf(typedRange(name, "   "), typedRange(name, ""))

    m Then "there is none"
    assertEquals(listOf(null, null), ranges)
  }

  @Test
  fun `An app found while typing reports the text typed, as a picked suggestion would`() =
    scenario {
      m Given "' mobi' on screen, over apps still those found for 'mob'"
      val text = " mobi"

      m When "the search those apps report is made"
      val meta = typedAppSearchMeta(typed = text, foundFor = "mob")

      m Then "it is the text as typed, the search that found them, as a suggestion"
      assertEquals(SearchMeta(" mobi", "mob", "suggested"), meta)
    }

  @Test
  fun `An app found while typing reports its place and the text, and keeps the rest`() =
    scenario {
      m Given "the screen's context while typing: no search yet, under the apps' placement"
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        searchMeta = null,
        bundleMeta = TYPED_APPS_META,
        experiment = "search_typing:apps",
      )

      m When "the second app's context is made for 'mob'"
      val forApp = context.forTypedApp(1, "mob", "mob")

      m Then "it has the app's place and the text typed"
      assertEquals(1, forApp.itemPosition)
      assertEquals(typed, forApp.searchMeta)
      m And "the placement, the screen and the arm are kept"
      assertEquals(TYPED_APPS_META, forApp.bundleMeta)
      assertEquals("Search", forApp.currentScreen)
      assertEquals("search_typing:apps", forApp.experiment)
    }

  @Test
  fun `An app's page opened while typing carries its place and the text typed`() = scenario {
    m Given "the route of the page of the third app found for 'mob'"
    val route = typedAppRoute(randomApp.copy(packageName = "com.mobile"), 2, "mob", "mob")

    m When "the screen adds its own search on the way, none while typing"
    val opened = route.withSearchMeta(null)

    m Then "the route names the app's place"
    assertTrue("itemPosition=2" in opened)
    m And "it carries the text typed as its search"
    assertEquals(
      typed,
      SearchMeta.fromString(
        URLDecoder.decode(
          opened.substringAfter("searchMeta=").substringBefore('&'),
          "UTF-8"
        )
      )
    )
  }

  @Test
  fun `An app's page opened while a newer text is typed carries the search that found it`() =
    scenario {
      m Given "the route of the page of an app found for 'mob', opened while 'mobi' is typed"
      val route = typedAppRoute(randomApp.copy(packageName = "com.mobile"), 0, "mobi", "mob")

      m When "its search is read"
      val search = SearchMeta.fromString(
        URLDecoder.decode(route.substringAfter("searchMeta=").substringBefore('&'), "UTF-8")
      )

      m Then "it is 'mobi' as typed and 'mob' as searched, as a suggestion"
      assertEquals(SearchMeta("mobi", "mob", "suggested"), search)
    }

  @Test
  fun `A tap on an app found while typing sends only the promo click, with its place and text`() =
    scenario {
      m Given "the screen showing the apps of 'mob' while 'mobi' is typed"
      val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
      val analytics = BundleAnalytics(
        GenericAnalytics(
          object : AnalyticsSender {
            override fun logEvent(name: String, params: Map<String, Any?>?) {
              events += name to params
            }
          }
        )
      )
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        bundleMeta = TYPED_APPS_META,
      )
      val opened = mutableListOf<String>()
      val app = randomApp.copy(packageName = "com.mobile", campaigns = null)

      m When "the second app found is tapped"
      openTypedApp(
        app = app,
        index = 1,
        typed = "mobi",
        foundFor = "mob",
        analyticsContext = context,
        bundleAnalytics = analytics,
        navigate = { opened += it },
      )

      m Then "one event is sent, the promo click, at the app's place under the placement"
      assertEquals(listOf("app_promo_clicked"), events.map { it.first })
      val params = events.single().second.orEmpty()
      assertEquals(1, params["item_position"])
      assertEquals("search-typing", params["section_id"])
      m And "it carries the search that found the app and the text on screen, as a suggestion"
      assertEquals("mob", params["search_keyword"])
      assertEquals("mobi", params["inserted_keyword"])
      assertEquals("suggested", params["search_type"])
      m And "the app's page is opened at its place, with that search"
      assertEquals(listOf(typedAppRoute(app, 1, "mobi", "mob")), opened)
    }

  @Test
  fun `No app found keeps nothing`() = scenario {
    m Given "no app found"
    val found = emptyList<App>()

    m When "the apps to show are kept"
    val kept = keptTypedApps(found)

    m Then "there is none"
    assertFalse(kept.isNotEmpty())
  }

  @Test
  fun `Apps carried over from another text are not shown until they are the text's own`() =
    scenario {
      m Given "the apps of 'mobile', there when the screen is shown again with 'mobil'"
      val carriedOver = TypedApps(foundFor = "mobile", apps = listOf(randomApp))

      m When "what is shown is asked for 'mobil', and for 'mobile' typed again"
      val forAnother = carriedOver.shownFor(typed = "mobil", carriedOver = carriedOver)
      val forItsOwn = carriedOver.shownFor(typed = " mobile ", carriedOver = carriedOver)

      m Then "no app is shown for the other text, and they are for their own"
      assertEquals(NoTypedApps, forAnother)
      assertEquals(carriedOver, forItsOwn)
    }

  @Test
  fun `Apps found on this screen stay while a newer text is looked for`() = scenario {
    m Given "the apps of 'mob', found since the screen was shown, and older ones carried over"
    val found = TypedApps(foundFor = "mob", apps = listOf(randomApp))
    val carriedOver = TypedApps(foundFor = "roblox", apps = listOf(randomApp))

    m When "what is shown is asked while 'mobi' is typed"
    val withNoneCarried = found.shownFor(typed = "mobi", carriedOver = null)
    val withOthersCarried = found.shownFor(typed = "mobi", carriedOver = carriedOver)

    m Then "they are shown"
    assertEquals(found, withNoneCarried)
    assertEquals(found, withOthersCarried)
  }
}
