package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

// AND-1011 (plan section 3.5): one rule for the first-redeem wait, shared by the hub's balance
// card and the AND-982 screen.
internal class PaEFirstRedeemWaitTest {

  private val at = Instant.parse("2026-12-20T12:00:00Z")

  @Test
  fun `The wait is on before the instant and over from it`() = scenario {
    m Given "a first-redeem time"

    m When "it is checked a millisecond before, at, and a millisecond after it"
    val waiting = listOf(at.minusMillis(1), at, at.plusMillis(1))
      .map { isFirstRedeemWaiting(at, it) }

    m Then "only before it does the wait hold"
    assertEquals(listOf(true, false, false), waiting)
  }

  @Test
  fun `No first-redeem time is no wait`() = scenario {
    m Given "no first-redeem time (an older backend, or no reward yet)"

    m When "it is checked"
    val waiting = isFirstRedeemWaiting(null, at)

    m Then "there is no wait: Redeem follows the units alone"
    assertEquals(false, waiting)
  }

  @Test
  fun `The time until the wait ends is what is left of it`() = scenario {
    m Given "a first-redeem time two minutes away, one now, and none"

    m When "the time until each ends is asked for"
    val left = listOf(at, at.plusSeconds(120), null)
      .map { millisUntilFirstRedeemWaitEnds(it, at) }

    m Then "it is none, two minutes, none"
    assertEquals(listOf<Long?>(null, 120_000L, null), left)
  }
}
