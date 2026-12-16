package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.install_info_mapper.domain.InstallPackageInfoMapper
import cm.aptoide.pt.install_manager.dto.InstallPackageInfo
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.presentation.withExperiment
import com.aptoide.android.aptoidegames.analytics.presentation.withoutExperiment
import com.aptoide.android.aptoidegames.analytics.toBiParameters
import com.aptoide.android.aptoidegames.analytics.toGenericParameters
import com.aptoide.android.aptoidegames.installer.analytics.AnalyticsInstallPackageInfoMapper
import com.aptoide.android.aptoidegames.installer.analytics.AnalyticsPayload
import com.aptoide.android.aptoidegames.installer.analytics.SilentInstallChecker
import com.aptoide.android.aptoidegames.installer.analytics.toAnalyticsPayload
import com.aptoide.android.aptoidegames.installer.analytics.toAnalyticsUiContext
import com.aptoide.android.aptoidegames.installer.analytics.toAppGenericParameters
import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// How the arm gets from the tested screen to the download: on the analytics context, through
// navigation as a route argument, into the payload stored with the install, and out on the
// events of both streams.
@ExperimentalCoroutinesApi
internal class ExperimentAnalyticsTest {

  private val tagged = AnalyticsUIContext.Empty.copy(
    currentScreen = "home",
    experiment = "home_suggested:columns"
  )

  @AfterEach
  fun `forget the install context`() {
    AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = AnalyticsUIContext.Empty
  }

  @Test
  fun `Events sent from a tested screen name the arm in both streams`() = scenario {
    m Given "the analytics context of a tested screen"

    m When "the parameters of an event are built for the BI and for Firebase"
    val bi = tagged.toBiParameters()
    val firebase = tagged.toGenericParameters()

    m Then "both carry the experiment and its arm"
    assertEquals("home_suggested:columns", bi["experiment"])
    assertEquals("home_suggested:columns", firebase["experiment"])
  }

  @Test
  fun `Events sent from any other screen carry no experiment`() = scenario {
    m Given "the analytics context of a screen that is in no test"
    val plain = AnalyticsUIContext.Empty.copy(currentScreen = "home")

    m When "the parameters of an event are built"
    val bi = plain.toBiParameters()
    val firebase = plain.toGenericParameters()

    m Then "neither has the field"
    assertFalse(bi.containsKey("experiment"))
    assertFalse(firebase.containsKey("experiment"))
  }

  @Test
  fun `The arm travels to the next screen as a route argument`() = scenario {
    m Given "a route opened from a tested row"
    val route = "app/com.spotify.music?previousScreen=home"

    m When "the arm is added and navigation decodes the argument once"
    val sent = route.withExperiment("home_suggested:columns")
    val argument = sent.substringAfter("abTest=")
    val arrived = URLDecoder.decode(argument, Charsets.UTF_8.name())

    m Then "it arrives as it left, and the route kept what it had"
    assertEquals("$route&abTest=home_suggested%3Acolumns", sent)
    assertEquals("home_suggested:columns", arrived)
  }

  @Test
  fun `Two tests on one path travel together`() = scenario {
    m Given "a route opened from a screen that sits inside two tests"
    val both = "home_order:new_order".withExperimentTag("home_suggested:columns")

    m When "the arms are added and navigation decodes the argument once"
    val argument = "app/com.spotify.music".withExperiment(both).substringAfter("abTest=")
    val arrived = URLDecoder.decode(argument, Charsets.UTF_8.name())

    m Then "both arrive, the outer first, and neither is repeated"
    assertEquals("home_order:new_order,home_suggested:columns", arrived)
    assertEquals(both, both.withExperimentTag("home_suggested:columns"))
    assertEquals("home_suggested:columns", null.withExperimentTag("home_suggested:columns"))
  }

  @Test
  fun `A route that already names its arms is not given them again`() = scenario {
    m Given "a route a tested row already added its arm to"
    val route = "app/com.spotify.music".withExperiment("home_suggested:columns")

    m When "the screen the row is on adds its own, as it does to every route it opens"
    val sent = route.withExperiment("home_order:new_order")

    m Then "the route is as the row left it: one argument, encoded once"
    assertEquals("app/com.spotify.music?abTest=home_suggested%3Acolumns", sent)
  }

  @Test
  fun `A route from outside loses the arms it claims and nothing else`() = scenario {
    m Given "routes that came with a launch, claiming an arm first, last, alone and not at all"
    val routes = listOf(
      "app/com.spotify.music?abTest=home_suggested%3Acolumns&previousScreen=home",
      "app/com.spotify.music?previousScreen=home&abTest=home_suggested%3Acolumns",
      "gamesFeed?abTest=home_suggested%3Acolumns",
      "gamesFeed?package_name=com.example.game",
      "gamesFeed",
    )

    m When "the claimed arms are taken off"
    val clean = routes.map { it.withoutExperiment() }

    m Then "each route keeps its screen and its other arguments"
    assertEquals(
      listOf(
        "app/com.spotify.music?previousScreen=home",
        "app/com.spotify.music?previousScreen=home",
        "gamesFeed",
        "gamesFeed?package_name=com.example.game",
        "gamesFeed",
      ),
      clean
    )
  }

  @Test
  fun `A route opened outside any test gets no argument`() = scenario {
    m Given "a route opened from a screen that is in no test"
    val route = "app/com.spotify.music"

    m When "the absent arm is added"
    val sent = route.withExperiment(null)

    m Then "the route is unchanged"
    assertEquals(route, sent)
  }

  @Test
  fun `An install started on a tested screen stores the arm with it`() = coScenario {
    m Given "an install button tapped inside a tested row"
    AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = tagged
    val mapper = AnalyticsInstallPackageInfoMapper(
      mapper = object : InstallPackageInfoMapper {
        override suspend fun map(app: App) = InstallPackageInfo(versionCode = 1)
      },
      silentInstallChecker = object : SilentInstallChecker {},
      isForUI = true
    )

    m When "the install is prepared"
    val payload = mapper.map(randomApp).payload.toAnalyticsPayload()

    m Then "its stored payload names the arm, and so does the context its events are built from"
    assertEquals("home_suggested:columns", payload?.experiment)
    assertEquals("home_suggested:columns", payload?.toAnalyticsUiContext()?.experiment)
  }

  @Test
  fun `The download and install events of that install name the arm`() = scenario {
    m Given "the stored payload of an install started on a tested screen"
    val stored = Gson().toJson(payload.copy(experiment = "home_suggested:columns"))

    m When "it is read back, as it is when the download ends, and its parameters are built"
    val restored = stored.toAnalyticsPayload()
    val firebase = restored.toAppGenericParameters(packageName = "com.spotify.music")
    val bi = restored?.toAnalyticsUiContext().toBiParameters()

    m Then "both streams carry the arm"
    assertEquals("home_suggested:columns", firebase["experiment"])
    assertEquals("home_suggested:columns", bi["experiment"])
  }

  @Test
  fun `An install stored before the update still reads, with no experiment`() = scenario {
    m Given "a payload stored by an older version, without the field"
    val stored = Gson().toJson(payload)
      .also { assertFalse(it.contains("experiment")) }

    m When "it is read back and its parameters are built"
    val restored = stored.toAnalyticsPayload()
    val firebase = restored.toAppGenericParameters(packageName = "com.roblox.client")

    m Then "it has no experiment, and the rest is intact"
    assertNull(restored?.experiment)
    assertFalse(firebase.containsKey("experiment"))
    assertEquals("com.roblox.client", firebase["package_name"])
  }

  private val payload = AnalyticsPayload(
    action = null,
    isApkfy = false,
    homeTab = null,
    isAab = false,
    aabTypes = "",
    isAppCoins = false,
    isInCatappult = null,
    hasObb = false,
    versionCode = 1,
    context = "home",
    previousContext = null,
    store = "aptoide-games",
    bundleMeta = null,
    searchMeta = null,
    itemPosition = null,
    trustedBadge = null,
    userClicks = 1,
    catalogSource = "v7",
  )
}
