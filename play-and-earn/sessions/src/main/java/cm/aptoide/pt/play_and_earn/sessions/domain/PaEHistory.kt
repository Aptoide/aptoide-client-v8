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
  val at: Instant?,
  val kind: PaEEarnedKind,
)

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
  val at: Instant?,
  val status: PaERedeemStatus,
  val unitsReturned: Boolean,
)
