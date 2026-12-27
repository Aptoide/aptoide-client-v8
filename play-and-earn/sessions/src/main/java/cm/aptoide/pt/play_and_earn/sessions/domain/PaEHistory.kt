package cm.aptoide.pt.play_and_earn.sessions.domain

import java.time.Instant

/** How many of each list the app asks for (the backend allows 1 to 100). */
const val PAE_HISTORY_LIMIT = 50

/**
 * The account's latest rewards and redeems, newest first, in units (AND-1012). No money: none is
 * stored with a reward or a redeem, and a past row is not restated at today's rate (P9).
 *
 * @param earnedHasMore and [redeemedHasMore]: older rows exist beyond the ones listed.
 */
data class PaEHistory(
  val earned: List<PaEEarned>,
  val redeemed: List<PaERedeemed>,
  val earnedHasMore: Boolean,
  val redeemedHasMore: Boolean,
)

/** What the History list shows (AND-1034). */
enum class PaEHistoryFilter { ALL, EARNED, REDEEMED }

/** A row of the History list: a [PaEEarned] or a [PaERedeemed]. */
sealed interface PaEHistoryRow {
  /** When it happened; null when the backend had no time it could send. */
  val at: Instant?
}

/** @param olderNotShown older rows exist beyond the ones in [rows]. */
data class PaEMergedHistory(
  val rows: List<PaEHistoryRow>,
  val olderNotShown: Boolean,
)

/**
 * The rows [filter] shows, newest first, the ones with no time last. At the same time a redeem
 * goes before a reward, and otherwise a row keeps its place in its own list.
 *
 * The backend cuts each list on its own, so [PaEHistoryFilter.ALL] stops at the newest of the
 * points where a list with more behind it ends: past it, one kind would be missing. Rows with no
 * time cannot be placed against that cut and are left out of ALL while there is one.
 */
fun mergedHistory(history: PaEHistory, filter: PaEHistoryFilter): PaEMergedHistory =
  when (filter) {
    PaEHistoryFilter.EARNED ->
      PaEMergedHistory(history.earned.newestFirst(), history.earnedHasMore)

    PaEHistoryFilter.REDEEMED ->
      PaEMergedHistory(history.redeemed.newestFirst(), history.redeemedHasMore)

    PaEHistoryFilter.ALL -> {
      val cut = listOfNotNull(
        history.earned.takeIf { history.earnedHasMore }?.oldestTime(),
        history.redeemed.takeIf { history.redeemedHasMore }?.oldestTime(),
      ).maxOrNull()
      // The redeems first: the sort is stable, so they stay first at the same time.
      val rows = (history.redeemed + history.earned).newestFirst()
      PaEMergedHistory(
        rows = if (cut == null) rows else rows.filter { row -> row.at?.let { it >= cut } == true },
        olderNotShown = cut != null,
      )
    }
  }

private fun List<PaEHistoryRow>.newestFirst() = sortedByDescending { it.at }

private fun List<PaEHistoryRow>.oldestTime() = mapNotNull { it.at }.minOrNull()

enum class PaEEarnedKind {
  MISSION,

  /** The first sign-in's reward: a mission with no campaign, so no game. */
  SIGN_IN_BONUS,
}

/**
 * A credited reward.
 *
 * @param title the mission's title; null when the backend has none.
 * @param appName the game's store name; null for the bonus, or when the store did not answer.
 * @param at when it was credited; null when the backend had no time it could send.
 */
data class PaEEarned(
  val title: String?,
  val appName: String?,
  val packageName: String?,
  val units: Long,
  override val at: Instant?,
  val kind: PaEEarnedKind,
) : PaEHistoryRow

/** A redeem's state as the user is told it (plan section 3.11, decision P9). */
enum class PaERedeemStatus {
  /** Units debited, waiting for a person to send the code. */
  REQUESTED,

  /** The code was sent. */
  SENT,

  /** The debit is in progress or had no clear answer; also any state this app does not know. */
  BEING_CHECKED,

  /** A reviewer refused it; its units came back only if [PaERedeemed.unitsReturned]. */
  NOT_APPROVED,
}

/**
 * A redeem.
 *
 * @param reward the redeem type as the backend names it (e.g. `ROBLOX_ROBUX`).
 */
data class PaERedeemed(
  val reward: String,
  val units: Long,
  override val at: Instant?,
  val status: PaERedeemStatus,
  val unitsReturned: Boolean,
) : PaEHistoryRow
