package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.emptyFile
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.presentation.withExperiment
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.searchRows
import com.aptoide.android.aptoidegames.experiments.searchTop
import com.aptoide.android.aptoidegames.experiments.withExperimentTag
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppFacts
import com.aptoide.android.aptoidegames.feature_apps.presentation.facts
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// The line under the name of a search result in the facts arm of search_rows, and the one
// pure rule it shares with the match card of search_top
internal class SearchRowsTest {

  private fun rated(average: Double, votes: Long) =
    emptyApp.copy(pRating = Rating(avgRating = average, totalVotes = votes, votes = emptyList()))

  @Test
  fun `The line under a search result's name is tested with today's rating as control`() =
    scenario {
      m Given "the experiments the build declares"
      val declared = declaredExperiments

      m When "the one on the rows of the search results is looked for"
      val experiment = declared.single { it.key == "search_rows" }

      m Then "it shows today's rating as control, or the facts"
      assertEquals(listOf("rating", "facts"), experiment.arms)
      assertEquals("rating", experiment.control)
    }

  @Test
  fun `A row states the rating only when there is an average above zero`() = scenario {
    m Given "rated results of both services, and results with no average of both"
    val apps = listOf(
      rated(average = 4.3, votes = 120),
      rated(average = 0.0, votes = 0),
      // Votes that average nothing state nothing: the rule is the average, not the votes
      rated(average = 0.0, votes = 5),
      emptyApp.copy(origin = AppOrigin.DEVICE_API),
      rated(average = 4.0, votes = 3).copy(origin = AppOrigin.DEVICE_API),
    )

    m When "the facts of each row are read"
    val ratings = apps.map { it.searchRowFacts(showsTrusted = true).rating }

    m Then "only the ones with an average state it: never a dash or a zero"
    assertEquals(listOf(4.3, null, null, null, 4.0), ratings)
  }

  @Test
  fun `A row states the size only when it is above zero`() = scenario {
    m Given "results of 210 MB and results of no known size, of both services"
    val apps = listOf(
      emptyApp.copy(file = emptyFile.copy(size = 210_000_000L)),
      // A v7 result always "shows" its size: one of zero bytes must still state none
      emptyApp.copy(file = emptyFile.copy(size = 0L)),
      emptyApp.copy(origin = AppOrigin.DEVICE_API),
      emptyApp.copy(origin = AppOrigin.DEVICE_API, file = emptyFile.copy(size = 210_000_000L)),
    )

    m When "the facts of each row are read"
    val sizes = apps.map { it.searchRowFacts(showsTrusted = true).size }

    m Then "only the sized ones state their size"
    assertEquals(listOf(210_000_000L, null, null, 210_000_000L), sizes)
  }

  @Test
  fun `A row states the bonus only for a game with AppCoins`() = scenario {
    m Given "a result with AppCoins and one without"
    val apps = listOf(emptyApp.copy(isAppCoins = true), emptyApp.copy(isAppCoins = false))

    m When "the facts of each row are read"
    val bonuses = apps.map { it.searchRowFacts(showsTrusted = true).bonus }

    m Then "only the first states the bonus"
    assertEquals(listOf(true, false), bonuses)
  }

  @Test
  fun `A row says trusted when the scan says so, whatever its case`() = scenario {
    m Given "results whose scan verdict is written in each case, others and none"
    val verdicts = listOf("TRUSTED", "trusted", "Trusted", "WARNING", "UNKNOWN", "", null)
    val apps = verdicts.map { emptyApp.copy(malware = it) }

    m When "the facts of each row are read where the brand shows the mark"
    val trusted = apps.map { it.searchRowFacts(showsTrusted = true).trusted }

    m Then "only the trusted verdicts say so"
    assertEquals(listOf(true, true, true, false, false, false, false), trusted)
  }

  @Test
  fun `A brand that does not show the trusted mark never says trusted`() = scenario {
    m Given "a result the scan found trusted"
    val app = emptyApp.copy(malware = "TRUSTED")

    m When "the facts of its row are read where the brand does not show the mark"
    val facts = app.searchRowFacts(showsTrusted = false)

    m Then "the row does not say trusted"
    assertEquals(false, facts.trusted)
  }

  @Test
  fun `A result with nothing to state gives an empty line`() = scenario {
    m Given "a new services result with no rating, size, bonus or verdict"
    val app = emptyApp.copy(origin = AppOrigin.DEVICE_API, malware = null)

    m When "the facts of its row are read"
    val facts = app.searchRowFacts(showsTrusted = true)

    m Then "there are none"
    assertEquals(AppFacts(), facts)
    assertTrue(facts.isEmpty)
  }

  @Test
  fun `The card states the downloads and the rows do not, from the same rule`() = scenario {
    m Given "a full result the scan found trusted"
    val app = emptyApp.copy(
      pRating = Rating(avgRating = 4.5, totalVotes = 10, votes = emptyList()),
      pDownloads = 1_000_000,
      file = emptyFile.copy(size = 2_000_000L),
      isAppCoins = true,
      malware = "TRUSTED",
    )

    m When "the line of the match card and the line of a row are read"
    val card = app.matchCardFacts(showsArt = true).line
    val row = app.searchRowFacts(showsTrusted = true)

    m Then "the card states the downloads and never the trusted mark"
    assertEquals(AppFacts(4.5, 1_000_000, 2_000_000L, bonus = true, trusted = false), card)
    m And "the row states no downloads, and the trusted mark"
    assertEquals(AppFacts(4.5, null, 2_000_000L, bonus = true, trusted = true), row)
    m And "both come from the one rule of the facts of an app"
    assertEquals(app.facts(withDownloads = true, showsTrusted = false), card)
  }

  @Test
  fun `A result opened from both experiments names both, the rows first`() = scenario {
    m Given "a user in both experiments of the search results, the rows' slot outside"
    val outer = searchRows.tag("facts")
    val inner = outer.withExperimentTag(searchTop.tag("match_first"))

    m When "a result is opened through the inner slot, and so through the outer one"
    val route = "app/com.roblox.client".withExperiment(inner).withExperiment(outer)
    val arrived = URLDecoder.decode(route.substringAfter("abTest="), Charsets.UTF_8.name())

    m Then "the click's context and the route name both arms, the outer first, once each"
    assertEquals("search_rows:facts,search_top:match_first", inner)
    assertEquals(inner, arrived)
  }

  @Test
  fun `A result opened from one of the two experiments names that one alone`() = scenario {
    m Given "a user in the rows' experiment only, and one in the top's only"
    val rowsOnly = null.withExperimentTag(searchRows.tag("facts"))
    val topOnly = null.withExperimentTag(searchTop.tag("match_first"))

    m When "each opens a result"
    val routes = listOf(rowsOnly, topOnly).map { "app/com.roblox.client".withExperiment(it) }
    val arrived = routes.map {
      URLDecoder.decode(it.substringAfter("abTest="), Charsets.UTF_8.name())
    }

    m Then "each route names the one experiment its user is in"
    assertEquals(listOf("search_rows:facts", "search_top:match_first"), arrived)
  }
}
