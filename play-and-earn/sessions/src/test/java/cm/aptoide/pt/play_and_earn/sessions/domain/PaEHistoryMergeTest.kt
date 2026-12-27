package cm.aptoide.pt.play_and_earn.sessions.domain

import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter.ALL
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter.EARNED
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter.REDEEMED
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.time.Instant

// AND-1034: History is one list. The server cuts rewards and redeems each on its own, so "All"
// stops where the first of them stops: past it, one kind would be missing with no sign of it.
internal class PaEHistoryMergeTest {

  @Test
  fun `All shows both lists in one order, newest first`() = scenario {
    m Given "rewards and redeems whose times alternate"
    val history = history(
      earned = listOf(earned("a", day = 20), earned("b", day = 10)),
      redeemed = listOf(redeemed("x", day = 15), redeemed("y", day = 5)),
    )

    m When "they are merged"
    val merged = mergedHistory(history, ALL)

    m Then "they alternate in the list, and nothing is said to be missing"
    assertEquals(listOf("a", "x", "b", "y"), merged.names())
    assertEquals(false, merged.olderNotShown)
  }

  @Test
  fun `At the same time a redeem goes before a reward`() = scenario {
    m Given "a reward and a redeem of the same moment"
    val history = history(
      earned = listOf(earned("a", day = 10)),
      redeemed = listOf(redeemed("x", day = 10)),
    )

    m When "they are merged"
    val merged = mergedHistory(history, ALL)

    m Then "the redeem is first"
    assertEquals(listOf("x", "a"), merged.names())
  }

  @Test
  fun `Two identical rows keep the order the server gave them`() = scenario {
    m Given "two equal rewards and two equal redeems of the same moment"
    val earned = listOf(earned("a", day = 10), earned("a", day = 10))
    val redeemed = listOf(redeemed("x", day = 10), redeemed("x", day = 10))

    m When "they are merged"
    val rows = mergedHistory(history(earned, redeemed), ALL).rows

    m Then "each is where its own list had it"
    (redeemed + earned).forEachIndexed { index, row -> assertSame(row, rows[index]) }
  }

  @Test
  fun `Rows with no time go last`() = scenario {
    m Given "a reward and a redeem without a time, first in their lists"
    val history = history(
      earned = listOf(earned("a", day = null), earned("b", day = 10)),
      redeemed = listOf(redeemed("x", day = null), redeemed("y", day = 5)),
    )

    m When "each filter is applied"
    val all = mergedHistory(history, ALL)
    val earned = mergedHistory(history, EARNED)

    m Then "they are after the rows with one, the redeem before the reward"
    assertEquals(listOf("b", "y", "x", "a"), all.names())
    assertEquals(listOf("b", "a"), earned.names())
  }

  @Test
  fun `With older rewards behind, All stops at the oldest reward`() = scenario {
    m Given "rewards with more behind them, and redeems before, at and after the oldest one"
    val history = history(
      earned = listOf(earned("a", day = 20), earned("b", day = 10)),
      redeemed = listOf(redeemed("x", 15), redeemed("y", 10), redeemed("z", 9)),
      earnedHasMore = true,
    )

    m When "each filter is applied"
    m Then "All ends at that reward, its own moment included, and says older is not shown"
    assertEquals(shown(true, "a", "x", "y", "b"), history.shown(ALL))

    m And "each kind shows its own list in full; only the rewards have more"
    assertEquals(shown(true, "a", "b"), history.shown(EARNED))
    assertEquals(shown(false, "x", "y", "z"), history.shown(REDEEMED))
  }

  @Test
  fun `With older redeems behind, All stops at the oldest redeem`() = scenario {
    m Given "redeems with more behind them, and a reward older than all of them"
    val history = history(
      earned = listOf(earned("a", day = 20), earned("b", day = 10)),
      redeemed = listOf(redeemed("x", day = 15)),
      redeemedHasMore = true,
    )

    m When "each filter is applied"
    m Then "All ends at that redeem; only the redeems have more"
    assertEquals(shown(true, "a", "x"), history.shown(ALL))
    assertEquals(shown(false, "a", "b"), history.shown(EARNED))
    assertEquals(shown(true, "x"), history.shown(REDEEMED))
  }

  @Test
  fun `With older rows behind both, All stops at the newest of the two ends`() = scenario {
    m Given "both lists with more, the redeems reaching further back"
    val history = history(
      earned = listOf(earned("a", day = 20), earned("b", day = 10)),
      redeemed = listOf(redeemed("x", day = 15), redeemed("y", day = 5)),
      earnedHasMore = true,
      redeemedHasMore = true,
    )

    m When "each filter is applied"
    m Then "All ends where the rewards end; each kind shows its own list in full"
    assertEquals(shown(true, "a", "x", "b"), history.shown(ALL))
    assertEquals(shown(true, "a", "b"), history.shown(EARNED))
    assertEquals(shown(true, "x", "y"), history.shown(REDEEMED))
  }

  @Test
  fun `A list with more but no row with a time cuts nothing`() = scenario {
    m Given "rewards with more behind them, none with a time"
    val history = history(
      earned = listOf(earned("a", day = null)),
      redeemed = listOf(redeemed("x", day = 15)),
      earnedHasMore = true,
    )

    m When "each filter is applied"
    m Then "All shows every row with no note; the rewards say they have more"
    assertEquals(shown(false, "x", "a"), history.shown(ALL))
    assertEquals(shown(true, "a"), history.shown(EARNED))
  }

  @Test
  fun `A list with more but no row with a time leaves the other list's cut`() = scenario {
    m Given "both lists with more, only the redeems with times"
    val history = history(
      earned = listOf(earned("a", day = null)),
      redeemed = listOf(redeemed("x", day = 15)),
      earnedHasMore = true,
      redeemedHasMore = true,
    )

    m When "all is shown"
    m Then "it is cut at the oldest redeem"
    assertEquals(shown(true, "x"), history.shown(ALL))
  }

  @Test
  fun `Under a cut, rows with no time show only under their own filter`() = scenario {
    m Given "rewards with more behind them, and rows without a time in both lists"
    val history = history(
      earned = listOf(earned("a", day = 20), earned("b", day = null)),
      redeemed = listOf(redeemed("x", day = 25), redeemed("y", day = null)),
      earnedHasMore = true,
    )

    m When "each filter is applied"
    m Then "All leaves them out, their own filter shows them"
    assertEquals(shown(true, "x", "a"), history.shown(ALL))
    assertEquals(shown(true, "a", "b"), history.shown(EARNED))
    assertEquals(shown(false, "x", "y"), history.shown(REDEEMED))
  }

  @Test
  fun `Empty lists give no rows and no note`() = scenario {
    m Given "an account with nothing, and one with rewards only"
    val nothing = history()
    val rewardsOnly = history(earned = listOf(earned("a", day = 10)))

    m When "each filter is applied"
    m Then "a filter with nothing of its kind is empty"
    PaEHistoryFilter.entries.forEach { assertEquals(shown(false), nothing.shown(it)) }
    assertEquals(shown(false, "a"), rewardsOnly.shown(ALL))
    assertEquals(shown(false), rewardsOnly.shown(REDEEMED))
  }

  private fun history(
    earned: List<PaEEarned> = emptyList(),
    redeemed: List<PaERedeemed> = emptyList(),
    earnedHasMore: Boolean = false,
    redeemedHasMore: Boolean = false,
  ) = PaEHistory(earned, redeemed, earnedHasMore, redeemedHasMore)

  private fun at(day: Int?) = day?.let { Instant.parse("2026-12-01T10:00:00Z").plusSeconds(it * DAY) }

  private fun earned(name: String, day: Int?) =
    PaEEarned(name, "Game", "com.game", 10, at(day), PaEEarnedKind.MISSION)

  private fun redeemed(name: String, day: Int?) =
    PaERedeemed(name, 500, at(day), PaERedeemStatus.SENT, unitsReturned = false)

  private fun PaEMergedHistory.names() = rows.map {
    when (it) {
      is PaEEarned -> it.title
      is PaERedeemed -> it.reward
    }
  }

  /** The names of the rows, and whether older ones are said not to be shown. */
  private fun PaEHistory.shown(filter: PaEHistoryFilter) =
    mergedHistory(this, filter).let { it.names() to it.olderNotShown }

  private fun shown(olderNotShown: Boolean, vararg names: String) =
    names.toList<String?>() to olderNotShown

  private companion object {
    const val DAY = 86_400L
  }
}
