package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.annotation.StringRes
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Locale

/**
 * A redeem error's body text (AND-952).
 * @param retryAt when the limit ends, already written for the phone: the text's `%1$s`.
 */
data class ExchangeErrorBody(
  @StringRes val text: Int,
  val retryAt: String? = null,
)

/**
 * The body of a limit ([ExchangeErrorKind.hasEnd]); null for the other errors. It says when the
 * limit ends, unless the backend did not say or that moment is already gone.
 */
fun exchangeLimitBody(
  kind: ExchangeErrorKind,
  retryAt: Instant?,
  now: Instant,
  zone: ZoneId,
  locale: Locale,
): ExchangeErrorBody? {
  val end = retryAt?.takeIf { it.isAfter(now) }
  return when (kind) {
    // A first-redeem wait that cannot draw its card (no end, or one already gone) reads as the
    // redeem limit it is.
    ExchangeErrorKind.Limit,
    ExchangeErrorKind.FirstRedeemWait -> end
      ?.let {
        ExchangeErrorBody(
          text = R.string.play_and_earn_exchange_error_limit_body_until,
          retryAt = formatLimitEnd(it, now, zone, locale, timeOnlyToday = false),
        )
      }
      ?: ExchangeErrorBody(R.string.play_and_earn_exchange_error_limit_body)

    ExchangeErrorKind.TooManyAttempts -> end
      ?.let {
        ExchangeErrorBody(
          text = R.string.play_and_earn_exchange_error_too_many_attempts_body_until,
          retryAt = formatLimitEnd(it, now, zone, locale, timeOnlyToday = true),
        )
      }
      ?: ExchangeErrorBody(R.string.play_and_earn_exchange_error_too_many_attempts_body)

    ExchangeErrorKind.Generic,
    ExchangeErrorKind.BeingChecked,
    ExchangeErrorKind.Restricted,
    ExchangeErrorKind.Vpn -> null
  }
}

/** The title and body of a redeem error whose text never changes. */
data class ExchangeErrorText(
  @StringRes val title: Int,
  @StringRes val body: Int,
) {
  companion object {
    val BeingChecked = ExchangeErrorText(
      title = R.string.play_and_earn_exchange_error_being_checked_title,
      body = R.string.play_and_earn_exchange_error_being_checked_body,
    )

    // AND-1007: the hold screen's words.
    val Restricted = ExchangeErrorText(
      title = R.string.play_and_earn_hold_title,
      body = R.string.play_and_earn_hold_generic_body,
    )

    // AND-964: the Rewards tab's words for the same refusal (AND-1007: the revamp's).
    val Vpn = ExchangeErrorText(
      title = PaEBlockedMessage.Vpn.title,
      body = PaEBlockedMessage.Vpn.body,
    )
  }
}

/**
 * The fixed text of [kind]; null for the generic error, which keeps the error view's own text,
 * and for the limits, whose body is [exchangeLimitBody].
 */
fun exchangeFixedErrorText(kind: ExchangeErrorKind): ExchangeErrorText? = when (kind) {
  ExchangeErrorKind.BeingChecked -> ExchangeErrorText.BeingChecked
  ExchangeErrorKind.Restricted -> ExchangeErrorText.Restricted
  ExchangeErrorKind.Vpn -> ExchangeErrorText.Vpn
  ExchangeErrorKind.Generic,
  ExchangeErrorKind.Limit,
  ExchangeErrorKind.FirstRedeemWait,
  ExchangeErrorKind.TooManyAttempts -> null
}

/**
 * The button of a redeem error that is not a plain Retry (AND-1007): Keep earning under a limit,
 * which no retry can help before it ends, and Try again for a VPN, which checks the phone
 * before sending the redeem again. The first-redeem wait has its own (AND-982).
 */
fun exchangeErrorAction(kind: ExchangeErrorKind): PaEBlockedAction? = when (kind) {
  ExchangeErrorKind.Limit,
  ExchangeErrorKind.TooManyAttempts -> PaEBlockedAction.KEEP_EARNING

  ExchangeErrorKind.Vpn -> PaEBlockedAction.TRY_AGAIN
  ExchangeErrorKind.Generic,
  ExchangeErrorKind.FirstRedeemWait,
  ExchangeErrorKind.BeingChecked,
  ExchangeErrorKind.Restricted -> null
}

/**
 * Whether the error says "Your units are safe." (AND-1007): the refusals that come before
 * anything is deducted. The others have their own words for the units (being checked, the
 * hold) or none to give (a generic failure).
 */
fun exchangeErrorSaysUnitsSafe(kind: ExchangeErrorKind): Boolean = when (kind) {
  ExchangeErrorKind.Limit,
  ExchangeErrorKind.TooManyAttempts,
  ExchangeErrorKind.Vpn -> true

  ExchangeErrorKind.Generic,
  ExchangeErrorKind.FirstRedeemWait,
  ExchangeErrorKind.BeingChecked,
  ExchangeErrorKind.Restricted -> false
}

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

/**
 * [end] as the phone writes a date and time in [locale] and [zone]: only the time when
 * [timeOnlyToday] and it falls on the same local day as [now].
 */
fun formatLimitEnd(
  end: Instant,
  now: Instant,
  zone: ZoneId,
  locale: Locale,
  timeOnlyToday: Boolean,
): String {
  val localEnd = end.atZone(zone)
  val sameDay = localEnd.toLocalDate() == now.atZone(zone).toLocalDate()
  val formatter = if (timeOnlyToday && sameDay) {
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
  } else {
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
  }
  // The locale's own digits (Arabic, Persian, Burmese...), as the phone writes dates elsewhere:
  // java.time keeps 0-9 unless told otherwise.
  return localEnd.format(
    formatter.withLocale(locale).withDecimalStyle(DecimalStyle.of(locale))
  )
}
