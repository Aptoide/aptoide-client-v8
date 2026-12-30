package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveAdCapPolicyTest {

  private val caps = CompetitiveCaps(perDay = 3, perWeek = 8)

  private fun at(instant: String) = Instant.parse(instant).toEpochMilli()

  private fun ago(duration: Duration) = NOON - duration.toMillis()

  @Test
  fun `The fourth impression of a day is refused`() = scenario {
    m Given "two and three impressions this morning"
    val two = listOf(ago(Duration.ofHours(1)), ago(Duration.ofHours(2)))
    val three = two + ago(Duration.ofHours(3))

    m When "one more is asked for at noon"

    m Then "a third is allowed and a fourth is not"
    assertTrue(CompetitiveAdCapPolicy.allows(two, caps, NOON))
    assertFalse(CompetitiveAdCapPolicy.allows(three, caps, NOON))
  }

  @Test
  fun `The day is the UTC one, whatever the hours between`() = scenario {
    m Given "three impressions just before midnight UTC"
    val log = List(3) { at("2026-12-29T23:59:00Z") }

    m When "one more is asked for just before and just after midnight"
    val before = CompetitiveAdCapPolicy.allows(log, caps, at("2026-12-29T23:59:59Z"))
    val after = CompetitiveAdCapPolicy.allows(log, caps, at("2026-12-30T00:00:00Z"))

    m Then "the new day starts its own count"
    assertFalse(before)
    assertTrue(after)
  }

  @Test
  fun `The week rolls, it does not start on a day`() = scenario {
    m Given "eight impressions in the last seven days, none today"
    val week = List(7) { ago(Duration.ofDays(2)) } + ago(Duration.ofDays(7).minusMinutes(1))

    m When "one more is asked for now and two minutes later"
    val now = CompetitiveAdCapPolicy.allows(week, caps, NOON)
    val later = CompetitiveAdCapPolicy.allows(week, caps, NOON + Duration.ofMinutes(2).toMillis())

    m Then "it waits for the oldest to be seven days old"
    assertFalse(now)
    assertTrue(later)
  }

  @Test
  fun `What a clock set ahead logged does not hold the card back once it is right`() = scenario {
    m Given "eight impressions of next year, and one of a clock a little ahead"
    val ahead = List(8) { NOON + Duration.ofDays(365).toMillis() }
    val littleAhead = NOON + Duration.ofMinutes(1).toMillis()

    m When "one more is asked for today, and the log pruned"
    val allowed = CompetitiveAdCapPolicy.allows(ahead, caps, NOON)
    val kept = CompetitiveAdCapPolicy.prune(ahead + littleAhead, NOON)

    m Then "those of next year are neither counted nor kept"
    assertTrue(allowed)
    assertEquals(listOf(littleAhead), kept)
  }

  @Test
  fun `A cap of zero never shows`() = scenario {
    m Given "no impressions and a cap of zero a day"

    m When "one is asked for"

    m Then "nothing is allowed"
    assertFalse(CompetitiveAdCapPolicy.allows(emptyList(), CompetitiveCaps(0, 8), NOON))
  }

  @Test
  fun `The log forgets what is older than eight days`() = scenario {
    m Given "impressions of one, seven and nine days ago"
    val one = ago(Duration.ofDays(1))
    val seven = ago(Duration.ofDays(7))
    val nine = ago(Duration.ofDays(9))

    m When "the log is pruned"
    val kept = CompetitiveAdCapPolicy.prune(listOf(nine, seven, one), NOON)

    m Then "only the last is gone"
    assertEquals(listOf(seven, one), kept)
  }
}
