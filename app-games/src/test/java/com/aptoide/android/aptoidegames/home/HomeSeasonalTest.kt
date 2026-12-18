package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

// A seasonal row of the home: its last day as the config gives it, where the row is in its
// life on a given day, and the line that says so under its title.
@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeSeasonalTest {

  private val holidays = "apps-group-holiday-events"
  private val lastDay = LocalDate.parse("2026-12-31")

  private fun row(tag: String) =
    Bundle(title = "Holiday Events", actions = emptyList(), type = Type.CAROUSEL, tag = tag)

  /** The config, answering [value] for the row ends, or failing with [failure]. */
  private class Config(
    private val value: String? = null,
    private val failure: Throwable? = null,
  ) : FeatureFlags {
    val reads = mutableListOf<String>()

    override suspend fun getFlagAsString(key: String): String? {
      reads += key
      failure?.let { throw it }
      return value
    }
  }

  private fun state(name: String): SeasonalState = when (name) {
    "Ended" -> SeasonalState.Ended
    "Far" -> SeasonalState.Far
    else -> SeasonalState.Ends(name.removePrefix("Ends(").removeSuffix(")").toLong())
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `The experiment has today's rows as control and the dated rows as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the seasonal one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "home_seasonal" }

      m Then "it has two arms and today's rows are the control"
      assertEquals(listOf("plain", SEASONAL_DATED), experiment?.arms)
      assertEquals("plain", experiment?.control)
      assertEquals("exp_home_seasonal", experiment?.configKey)
    }

  @Test
  fun `Each row named in the config ends on its day`() = scenario {
    m Given "a config naming the last day of two rows"
    val json = """{"$holidays": "2026-12-31", "apps-group-winter": "2027-01-15"}"""

    m When "the row ends are read"
    val ends = rowEnds(json)

    m Then "each row has its day"
    assertEquals(
      mapOf(holidays to lastDay, "apps-group-winter" to LocalDate.parse("2027-01-15")),
      ends,
    )
  }

  @ParameterizedTest
  @ValueSource(strings = ["2026-02-30", "2026-12-1", "31-12-2026", "2026/12/31", "", "soon"])
  fun `A day that is no date leaves its row out and keeps the others`(day: String) = scenario {
    m Given "a config with the day '$day' for one row and a good day for another"
    val json = """{"apps-group-bad": "$day", "$holidays": "2026-12-31"}"""

    m When "the row ends are read"
    val ends = rowEnds(json)

    m Then "only the row with a good day has an end"
    assertEquals(mapOf(holidays to lastDay), ends)
  }

  @ParameterizedTest
  @ValueSource(
    strings = ["20261231", "true", "null", "{\"day\": \"2026-12-31\"}", "[\"2026-12-31\"]"]
  )
  fun `A day that is not a string leaves its row out`(day: String) = scenario {
    m Given "a config with $day for one row and a good day for another"
    val json = """{"apps-group-bad": $day, "$holidays": "2026-12-31"}"""

    m When "the row ends are read"
    val ends = rowEnds(json)

    m Then "only the row with a string day has an end"
    assertEquals(mapOf(holidays to lastDay), ends)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "[{\"apps-group-holiday-events\": \"2026-12-31\"}]",
      "{\"apps-group-holiday-events\": \"2026-12-31\"",
      "{apps-group-holiday-events: 2026-12-31}",
      "{\"apps-group-holiday-events\": \"2026-12-31\"} trailing",
      "\"2026-12-31\"",
      "42",
      "",
      "   ",
    ]
  )
  fun `A value that is not a JSON object ends no row`(json: String) = scenario {
    m Given "the config value '$json'"
    m When "the row ends are read"
    val ends = rowEnds(json)

    m Then "no row has an end"
    assertEquals(emptyMap<String, LocalDate>(), ends)
  }

  @Test
  fun `No value ends no row`() = scenario {
    m Given "a config without the key"
    m When "the row ends are read"
    val ends = rowEnds(null)

    m Then "no row has an end"
    assertEquals(emptyMap<String, LocalDate>(), ends)
  }

  @Test
  fun `A row has the end the config gives its tag`() = scenario {
    m Given "the holiday row and a config that ends it on the 31st"
    val ends = mapOf(holidays to lastDay)

    m When "the row's end is looked up"
    val end = row(holidays).seasonalEnd(ends)

    m Then "it is the 31st"
    assertEquals(lastDay, end)
  }

  @Test
  fun `A row the config does not name has no end and is not in the experiment`() = scenario {
    m Given "a row of another tag and a config that ends the holiday row"
    val ends = mapOf(holidays to lastDay)

    m When "the row's end is looked up"
    val end = row("apps-group-trending").seasonalEnd(ends)

    m Then "it has none"
    assertNull(end)
  }

  @ParameterizedTest
  @CsvSource(
    "2026-12-30, 1",
    "2026-12-31, 0",
    "2027-01-01, -1",
    "2026-12-01, 30",
    "2026-11-30, 31",
    "2025-12-31, 365",
  )
  fun `The days left are the calendar days until the last day`(today: String, left: Long) =
    scenario {
      m Given "a row ending on $lastDay, on $today"
      m When "the days left are counted"
      val days = daysLeft(lastDay, LocalDate.parse(today))

      m Then "there are $left"
      assertEquals(left, days)
    }

  @ParameterizedTest
  @CsvSource(
    "2026-12-30, Ends(1)",
    "2026-12-31, Ends(0)",
    "2027-01-01, Ended",
    "2027-03-01, Ended",
    "2026-12-01, Ends(30)",
    "2026-11-30, Far",
    "2026-06-01, Far",
  )
  fun `A row ends in its last 30 days, has ended after its last day, and is far before`(
    today: String,
    state: String,
  ) = scenario {
    m Given "a row ending on $lastDay, on $today"
    m When "its state is read"
    val read = seasonalState(lastDay, LocalDate.parse(today))

    m Then "it is $state"
    assertEquals(state(state), read)
  }

  @Test
  fun `The last day says it ends today`() = scenario {
    m Given "a row on its last day"
    val state = SeasonalState.Ends(0)

    m When "its line is chosen"
    val line = seasonalLine(state)

    m Then "it ends today"
    assertEquals(SeasonalLine.Today, line)
  }

  @ParameterizedTest
  @ValueSource(ints = [1, 2, 7, 30])
  fun `A day before the last says how many days are left`(days: Int) = scenario {
    m Given "a row with $days days left"
    val state = SeasonalState.Ends(days.toLong())

    m When "its line is chosen"
    val line = seasonalLine(state)

    m Then "it ends in $days days"
    assertEquals(SeasonalLine.Days(days), line)
  }

  @Test
  fun `A row far from its end says nothing`() = scenario {
    m Given "a row more than 30 days from its end"
    m When "its line is chosen"
    val line = seasonalLine(SeasonalState.Far)

    m Then "there is none"
    assertNull(line)
  }

  @Test
  fun `A row that has ended says nothing`() = scenario {
    m Given "a row after its last day"
    m When "its line is chosen"
    val line = seasonalLine(SeasonalState.Ended)

    m Then "there is none"
    assertNull(line)
  }

  @ParameterizedTest
  @CsvSource(
    "2026-12-30, Ends(1)",
    "2026-12-31, Ends(0)",
    "2027-01-01, Ended",
    "2026-12-01, Ends(30)",
  )
  fun `A row near or past its last day is in the experiment`(today: String, expected: String) =
    scenario {
      m Given "a row whose last day is 2026-12-31, on $today"
      val ends = mapOf(holidays to lastDay)

      m When "it is asked where the row is in the experiment"
      val state = row(holidays).seasonalTestState(ends, LocalDate.parse(today))

      m Then "it is $expected"
      assertEquals(state(expected), state)
    }

  @Test
  fun `A row far from its last day is not in the experiment`() = scenario {
    m Given "a row whose last day is 31 days ahead"
    val ends = mapOf(holidays to lastDay)

    m When "it is asked where the row is in the experiment"
    val state = row(holidays).seasonalTestState(ends, LocalDate.parse("2026-11-30"))

    m Then "it is not in it: both arms would draw it alike"
    assertNull(state)
  }

  @Test
  fun `A row with no last day is not in the experiment on any day`() = scenario {
    m Given "a row the config does not name"
    val ends = mapOf(holidays to lastDay)

    m When "it is asked where the row is in the experiment"
    val state = row("apps-group-trending").seasonalTestState(ends, lastDay)

    m Then "it is not in it"
    assertNull(state)
  }

  @ParameterizedTest
  @CsvSource(
    "dated, Ended,    gone",
    "dated, Ends(0),  today",
    "dated, Ends(5),  5",
    "dated, Ends(30), 30",
    "dated, Far,      row",
    "plain, Ended,    row",
    "plain, Ends(0),  row",
    "plain, Ends(5),  row",
    "plain, Far,      row",
    "other, Ended,    row",
    "other, Ends(5),  row",
  )
  fun `Only the dated arm drops an ended row and says when a row ends`(
    arm: String,
    state: String,
    expected: String,
  ) = scenario {
    m Given "a dated row in the state $state, for a user in the arm '$arm'"
    val rowState = state(state)

    m When "the slot is asked what to draw"
    val draw = seasonalDraw(arm, rowState)

    m Then "it draws: $expected"
    val wanted = when (expected) {
      "gone" -> SeasonalDraw.Gone
      "row" -> SeasonalDraw.Row(line = null)
      "today" -> SeasonalDraw.Row(line = SeasonalLine.Today)
      else -> SeasonalDraw.Row(line = SeasonalLine.Days(expected.toInt()))
    }
    assertEquals(wanted, draw)
  }

  @Test
  fun `A tag written twice takes its last day, and a document that is null ends no row`() =
    scenario {
      m Given "a config that names a row twice, and one that is the JSON null"
      val twice = """{"$holidays": "2026-12-24", "$holidays": "2026-12-31"}"""

      m When "each is read"
      val fromTwice = rowEnds(twice)
      val fromNull = rowEnds("null")

      m Then "the row named twice ends on the day written last"
      assertEquals(mapOf(holidays to lastDay), fromTwice)
      m And "the null document ends no row"
      assertEquals(emptyMap<String, LocalDate>(), fromNull)
    }

  @Test
  fun `The row ends are read from their config key`() = coScenario {
    m Given "a config ending the holiday row on the 31st"
    val config = Config(value = """{"$holidays": "2026-12-31"}""")

    m When "the row ends are read"
    val ends = readRowEnds(config)

    m Then "the holiday row ends on the 31st"
    assertEquals(mapOf(holidays to lastDay), ends)
    m And "the key read is the row ends'"
    assertEquals(listOf("home_row_ends"), config.reads)
  }

  @Test
  fun `A config that cannot be read ends no row`() = coScenario {
    m Given "a config that fails"
    val config = Config(failure = IOException("The config cannot be read"))

    m When "the row ends are read"
    val ends = readRowEnds(config)

    m Then "no row has an end"
    assertEquals(emptyMap<String, LocalDate>(), ends)
  }

  @Test
  fun `A home that leaves while the row ends are read stops reading`() = coScenario {
    m Given "a read that is cancelled"
    val config = Config(failure = CancellationException("The home left"))

    m When "the row ends are read"
    val thrown = runCatching { readRowEnds(config) }.exceptionOrNull()

    m Then "the cancellation goes on up"
    assertTrue(thrown is CancellationException)
  }

  @Test
  fun `The home has no row ends until they are read, then the config's`() = coScenario { scope ->
    m Given "a config ending the holiday row on the 31st"
    Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))
    val viewModel = HomeSeasonalViewModel(Config(value = """{"$holidays": "2026-12-31"}"""))
    val before = viewModel.ends.value

    m When "the home's row ends are read"
    scope.runCurrent()

    m Then "the holiday row ends on the 31st"
    assertEquals(mapOf(holidays to lastDay), viewModel.ends.value)
    m And "there were none before"
    assertEquals(emptyMap<String, LocalDate>(), before)
  }
}
