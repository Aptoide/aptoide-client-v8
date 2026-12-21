package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.annotation.StringRes
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.toMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShown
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
    ExchangeErrorKind.Vpn,
    ExchangeErrorKind.Refused -> null
  }
}

/**
 * What a redeem refused for good says (AND-1026), never Retry, which could not change it. The
 * phone and an old app are the game Rewards tab's messages ([toMessage]), with their actions.
 * The region speaks of redeeming, not of a game, and offers Keep earning: other games would not
 * make redeeming available. A limit of another kind, or no code, says the redeem could not go
 * through.
 */
fun exchangeRefusedMessage(code: PaERefusalCode?): PaEBlockedMessage = when (code) {
  PaERefusalCode.DEVICE_NOT_SUPPORTED,
  PaERefusalCode.UPDATE_REQUIRED -> PaERefusal(code).toMessage()

  PaERefusalCode.REGION_NOT_SUPPORTED -> PaEBlockedMessage(
    title = R.string.play_and_earn_refused_title,
    body = R.string.play_and_earn_exchange_error_region_body,
    unitsSafe = true,
    action = PaEBlockedAction.KEEP_EARNING,
  )

  else -> PaEBlockedMessage(
    title = R.string.play_and_earn_refused_title,
    body = R.string.play_and_earn_exchange_error_refused_body,
    unitsSafe = true,
    action = PaEBlockedAction.KEEP_EARNING,
  )
}

/**
 * The title and body of a redeem error whose text never changes.
 * @param hint a line in the box under the body.
 */
data class ExchangeErrorText(
  @StringRes val title: Int,
  @StringRes val body: Int,
  @StringRes val hint: Int? = null,
) {
  companion object {
    // AND-1025: the units of the redeem are held while it is checked. No time is promised.
    val BeingChecked = ExchangeErrorText(
      title = R.string.play_and_earn_exchange_error_being_checked_title,
      body = R.string.play_and_earn_exchange_error_being_checked_body,
      hint = R.string.play_and_earn_exchange_error_being_checked_units,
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
 * for the limits, whose body is [exchangeLimitBody], and for a restricted account, which is the
 * full hold screen (AND-1025).
 */
fun exchangeFixedErrorText(kind: ExchangeErrorKind): ExchangeErrorText? = when (kind) {
  ExchangeErrorKind.BeingChecked -> ExchangeErrorText.BeingChecked
  ExchangeErrorKind.Vpn -> ExchangeErrorText.Vpn
  ExchangeErrorKind.Restricted,
  ExchangeErrorKind.Refused,
  ExchangeErrorKind.Generic,
  ExchangeErrorKind.Limit,
  ExchangeErrorKind.FirstRedeemWait,
  ExchangeErrorKind.TooManyAttempts -> null
}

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

/**
 * A redeem error as `pae_blocked_shown` tells it (AND-1024): its code, the error's own when it
 * carries one, else the one its kind stands for; and its button. Retry on the generic error is
 * told as Try again. Null for a restricted account: the hold is told by `pae_restricted_shown`.
 */
fun exchangeBlockedShown(kind: ExchangeErrorKind, code: PaERefusalCode?): PaEBlockedShown? {
  val action = when (kind) {
    ExchangeErrorKind.Restricted -> return null
    ExchangeErrorKind.Generic,
    ExchangeErrorKind.Vpn -> PaEBlockedAction.TRY_AGAIN

    ExchangeErrorKind.Limit,
    ExchangeErrorKind.FirstRedeemWait,
    ExchangeErrorKind.TooManyAttempts,
    ExchangeErrorKind.BeingChecked -> PaEBlockedAction.KEEP_EARNING

    ExchangeErrorKind.Refused -> exchangeRefusedMessage(code).action
  }
  return PaEBlockedShown(PaEBlockedSurface.REDEEM, code ?: kind.refusalCode, action)
}
