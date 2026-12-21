package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.formatLimitEnd
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

// The first-redeem wait (AND-982, AND-1011): one rule, used by the AND-982 countdown screen that
// answers a refused redeem and by the hub's balance card, which tells the wait before any attempt.

/**
 * Whether the first-redeem wait ending at [firstRedeemAt] still holds at [now]: Redeem stays
 * disabled until then. No time (an older backend, no reward yet, the rule off) is no wait.
 */
fun isFirstRedeemWaiting(firstRedeemAt: Instant?, now: Instant): Boolean =
  firstRedeemWaitMillisLeft(firstRedeemAt, now) != null

/** How long until the wait ending at [firstRedeemAt] is over; null when there is none. */
fun millisUntilFirstRedeemWaitEnds(firstRedeemAt: Instant?, now: Instant): Long? =
  firstRedeemWaitMillisLeft(firstRedeemAt, now)

/**
 * The time card of the first-redeem wait (AND-982): what is left, and when it ends.
 * @param endsAt the end as the phone writes it: only the time when it is today.
 */
data class FirstRedeemWaitCard(
  val hours: Int,
  val minutes: Int,
  val endsAt: String,
)

/**
 * The card for a wait ending at [retryAt]; null when there is no end to count down to
 * ([firstRedeemWaitMillisLeft]). A started minute counts as a whole one: the card never
 * promises less time than is left, and never shows 0m while the wait is on.
 */
fun firstRedeemWaitCard(
  retryAt: Instant?,
  now: Instant,
  zone: ZoneId,
  locale: Locale,
): FirstRedeemWaitCard? {
  val millisLeft = firstRedeemWaitMillisLeft(retryAt, now) ?: return null
  val minutesLeft = (millisLeft + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE
  return FirstRedeemWaitCard(
    hours = (minutesLeft / MINUTES_PER_HOUR).toInt(),
    minutes = (minutesLeft % MINUTES_PER_HOUR).toInt(),
    endsAt = formatLimitEnd(retryAt!!, now, zone, locale, timeOnlyToday = true),
  )
}

/**
 * How long until [firstRedeemWaitCard] shows other minutes: what is left of the minute that
 * has started. Null when there is no card; a wait that had one is then over.
 */
fun millisUntilFirstRedeemWaitChanges(retryAt: Instant?, now: Instant): Long? =
  firstRedeemWaitMillisLeft(retryAt, now)?.let { (it - 1) % MILLIS_PER_MINUTE + 1 }

/**
 * What is left of a wait ending at [retryAt]; null when the backend did not say when, that
 * moment is already gone, or it is more than [MAX_FIRST_REDEEM_WAIT] away. The wait is a day
 * long: an end that far is not one to count down to, and one at the edge of what a date can
 * hold must not break the arithmetic.
 */
private fun firstRedeemWaitMillisLeft(retryAt: Instant?, now: Instant): Long? = retryAt
  ?.takeIf { it.isAfter(now) && !it.isAfter(now.plus(MAX_FIRST_REDEEM_WAIT)) }
  ?.let { Duration.between(now, it).toMillis() }

private val MAX_FIRST_REDEEM_WAIT: Duration = Duration.ofDays(7)
private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60L
