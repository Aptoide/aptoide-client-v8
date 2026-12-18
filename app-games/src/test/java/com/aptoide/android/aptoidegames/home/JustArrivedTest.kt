package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.Obb
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import java.time.Instant
import java.util.TimeZone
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

// The Just Arrived row of the home: which row it is, how old an app of it is, the label that
// says so, and the facts under an app's name.
internal class JustArrivedTest {

  private val now = Instant.parse("2026-12-18T12:00:00Z")

  private fun row(tag: String, type: Type = Type.CAROUSEL_LARGE) =
    Bundle(title = "Just Arrived", actions = emptyList(), type = type, tag = tag)

  private fun app(
    avgRating: Double = 0.0,
    votes: Long = 0,
    size: Long = 0,
    developer: String? = null,
  ) = emptyApp.copy(
    pRating = Rating(avgRating = avgRating, totalVotes = votes, votes = emptyList()),
    file = emptyApp.file.copy(size = size),
    developerName = developer,
  )

  @Test
  fun `The experiment has today's row as control and the dated items as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the Just Arrived one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "home_just_arrived" }

      m Then "it has two arms and today's row is the control"
      assertEquals(listOf("plain", JUST_ARRIVED_DATED), experiment?.arms)
      assertEquals("plain", experiment?.control)
      assertEquals("exp_home_just_arrived", experiment?.configKey)
    }

  @Test
  fun `The large carousel with the Just Arrived tag is the row`() = scenario {
    m Given "the third row of the production home"
    val bundle = row("apps-group-just-arrived")

    m When "it is asked whether it is the Just Arrived row"
    val isRow = bundle.isJustArrivedRow()

    m Then "it is"
    assertTrue(isRow)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["CAROUSEL_LARGE"], mode = EXCLUDE)
  fun `The Just Arrived tag drawn another way is not the row`(type: Type) = scenario {
    m Given "a row with the Just Arrived tag drawn as $type"
    val bundle = row("apps-group-just-arrived", type)

    m When "it is asked whether it is the Just Arrived row"
    val isRow = bundle.isJustArrivedRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "apps-group-action-games", "apps-group-just-arrived-more", "apps-group-looking-for-this",
      "just-arrived", "",
    ]
  )
  fun `A large carousel with another tag is not the row`(tag: String) = scenario {
    m Given "a large carousel with the tag '$tag'"
    val bundle = row(tag)

    m When "it is asked whether it is the Just Arrived row"
    val isRow = bundle.isJustArrivedRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `A promo card with the Just Arrived tag is not the row`() = scenario {
    m Given "a card of a home answered whole, with the Just Arrived tag"
    val card = row("apps-group-just-arrived").copy(
      content = BundleContent.Promo(
        headline = "Play now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToApp(randomApp),
      )
    )

    m When "it is asked whether it is the Just Arrived row"
    val isRow = card.isJustArrivedRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @ParameterizedTest
  @CsvSource(
    "2026-12-18 10:00:00, 0",
    "2026-12-18 12:00:00, 0",
    "2026-12-17 12:00:01, 0",
    "2026-12-17 12:00:00, 1",
    "2026-12-15 11:00:00, 3",
    "2026-11-18 12:00:00, 30",
    "2026-11-17 12:00:01, 30",
    "2026-11-17 12:00:00, 31",
    "2025-12-18 12:00:00, 365",
  )
  fun `The age is the number of whole days since the app was added`(
    added: String,
    days: Long,
  ) = scenario {
    m Given "an app added at $added UTC and the time now, ${now}"
    m When "its age is read"
    val age = addedDaysAgo(added, now)

    m Then "it is $days whole days"
    assertEquals(days, age)
  }

  @Test
  fun `An app added at 23 59 is not a day old at 00 01 the next day`() = scenario {
    m Given "an app added at 23:59 UTC"
    val added = "2026-12-17 23:59:00"

    m When "its age is read two minutes later, past midnight"
    val age = addedDaysAgo(added, Instant.parse("2026-12-18T00:01:00Z"))

    m Then "it is 0 days: a day is 24 hours gone by, not a date turned"
    assertEquals(0L, age)
  }

  @Test
  fun `The date is read as UTC whatever the phone's time zone`() = scenario {
    m Given "a phone fourteen hours ahead of UTC"
    val zone = TimeZone.getDefault()
    TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))

    m When "an app added 24 hours ago, by UTC, has its age read"
    val age = runCatching { addedDaysAgo("2026-12-17 12:00:00", now) }
    TimeZone.setDefault(zone)

    m Then "it is one day"
    assertEquals(1L, age.getOrThrow())
  }

  @Test
  fun `A date a little ahead of the phone's clock is today`() = scenario {
    m Given "a phone whose clock is half an hour behind the store's"
    val added = "2026-12-18 12:30:00"

    m When "the age of an app added just now, by the store, is read"
    val age = addedDaysAgo(added, now)

    m Then "it is 0 days"
    assertEquals(0L, age)
  }

  @Test
  fun `A date exactly an hour ahead of the phone's clock is still today`() = scenario {
    m Given "a phone whose clock is a whole hour behind the store's"
    val added = "2026-12-18 13:00:00"

    m When "the age of an app added just now, by the store, is read"
    val age = addedDaysAgo(added, now)

    m Then "it is 0 days: the hour is allowed in full"
    assertEquals(0L, age)
  }

  @ParameterizedTest
  @ValueSource(strings = ["2026-12-18 13:00:01", "2026-12-25 12:00:00"])
  fun `A date in the future has no age`(added: String) = scenario {
    m Given "an app said to be added at $added, more than an hour after now"
    m When "its age is read"
    val age = addedDaysAgo(added, now)

    m Then "it has none"
    assertNull(age)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "", " ", "yesterday", "2026-12-18", "2026-13-40 00:00:00", "18/12/2026 10:00:00",
      // Days no month has: a lenient reader would roll them into a real date
      "2026-02-30 10:00:00", "2026-04-31 10:00:00",
    ]
  )
  fun `An unreadable date has no age`(added: String) = scenario {
    m Given "an app with the date '$added'"
    m When "its age is read"
    val age = addedDaysAgo(added, now)

    m Then "it has none"
    assertNull(age)
  }

  @Test
  fun `A missing date has no age`() = scenario {
    m Given "an app with no date"
    m When "its age is read"
    val age = addedDaysAgo(null, now)

    m Then "it has none"
    assertNull(age)
  }

  @Test
  fun `An app added today is new today`() = scenario {
    m Given "an app 0 days old"
    m When "its label is chosen"
    val label = newLabel(0)

    m Then "it says today"
    assertEquals(NewLabel.Today, label)
  }

  @ParameterizedTest
  @ValueSource(longs = [1, 3, 30])
  fun `An app up to 30 days old is new with its days`(days: Long) = scenario {
    m Given "an app $days days old"
    m When "its label is chosen"
    val label = newLabel(days)

    m Then "it says $days days ago"
    assertEquals(NewLabel.DaysAgo(days.toInt()), label)
  }

  @ParameterizedTest
  @ValueSource(longs = [31, 365, -1])
  fun `An app older than 30 days has no label`(days: Long) = scenario {
    m Given "an app $days days old"
    m When "its label is chosen"
    val label = newLabel(days)

    m Then "there is none"
    assertNull(label)
  }

  @Test
  fun `An app of no known age has no label`() = scenario {
    m Given "an app whose age is not known"
    m When "its label is chosen"
    val label = newLabel(null)

    m Then "there is none"
    assertNull(label)
  }

  @Test
  fun `An app with votes, a size and a developer has all three facts`() = scenario {
    m Given "an app rated 4.4 by 12 people, of 62 MB, by Aptoide"
    val app = app(avgRating = 4.4, votes = 12, size = 62_000_000, developer = "Aptoide")

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "they are the rating, the size and the developer"
    assertEquals(JustArrivedFacts(rating = 4.4, size = 62_000_000, developer = "Aptoide"), facts)
  }

  @Test
  fun `An app nobody voted on has no rating`() = scenario {
    m Given "an app with no votes, whatever its average says"
    val app = app(avgRating = 4.0, votes = 0, size = 62_000_000)

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "there is no rating"
    assertNull(facts.rating)
    m And "the size is still there"
    assertEquals(62_000_000L, facts.size)
  }

  @Test
  fun `An app with votes but no average has no rating`() = scenario {
    m Given "an app with votes and an average of 0"
    val app = app(avgRating = 0.0, votes = 3)

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "there is no rating"
    assertNull(facts.rating)
  }

  @Test
  fun `An app of no known size has no size`() = scenario {
    m Given "an app of size 0"
    val app = app(avgRating = 3.5, votes = 2, size = 0)

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "there is no size"
    assertNull(facts.size)
  }

  @Test
  fun `The size counts the expansion files too`() = scenario {
    m Given "an app of 60 MB with 2 MB more of expansion files"
    val app = app(size = 60_000_000).copy(
      obb = Obb(
        main = emptyApp.file.copy(size = 2_000_000),
        patch = null,
      )
    )

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "the size is 62 MB, what is downloaded"
    assertEquals(62_000_000L, facts.size)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", "  "])
  fun `A blank developer is no developer`(developer: String) = scenario {
    m Given "an app whose developer is '$developer'"
    val app = app(developer = developer)

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "there is no developer"
    assertNull(facts.developer)
  }

  @Test
  fun `The developer is told without the spaces around it`() = scenario {
    m Given "an app whose developer is written with spaces around it"
    val app = app(developer = " Aptoide ")

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "the developer is the name alone"
    assertEquals("Aptoide", facts.developer)
  }

  @Test
  fun `An app with none of the three has no facts`() = scenario {
    m Given "an app with no votes, no size and no developer"
    val app = app()

    m When "its facts are read"
    val facts = app.justArrivedFacts()

    m Then "it has none"
    assertEquals(JustArrivedFacts(rating = null, size = null, developer = null), facts)
    m And "it says so"
    assertTrue(facts.isEmpty)
  }
}
