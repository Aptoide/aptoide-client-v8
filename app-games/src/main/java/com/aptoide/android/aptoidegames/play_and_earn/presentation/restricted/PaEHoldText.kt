package com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted

import androidx.annotation.StringRes
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionReason
import com.aptoide.android.aptoidegames.R
import java.time.Instant

/** The line under the hold's sentence that says when it ends (AND-1008). */
sealed interface PaEHoldEnd {
  /** Not known, or already past: no line. */
  data object None : PaEHoldEnd

  data object Permanent : PaEHoldEnd

  data class Until(val endsAt: Instant) : PaEHoldEnd
}

/**
 * What the hold screen says of the restriction: its sentence, its end, and [note], a line for a
 * hold whose end is not known (AND-1025), so the screen does not read as a dead end.
 */
data class PaEHoldText(
  @StringRes val body: Int,
  val end: PaEHoldEnd,
  @StringRes val note: Int? = null,
)

/**
 * The hold's text for what the backend said (plan §3.7): only the user's own reason, or the
 * generic sentence when it is not known; "permanent" ignores any date; an end that is missing or
 * already past ([now]) gives no end line.
 */
fun paEHoldTextOf(info: PaERestrictionInfo?, now: Instant): PaEHoldText {
  val end = when {
    info == null -> PaEHoldEnd.None
    info.permanent -> PaEHoldEnd.Permanent
    else -> info.endsAt?.takeIf { it.isAfter(now) }?.let(PaEHoldEnd::Until) ?: PaEHoldEnd.None
  }
  return PaEHoldText(body = holdBodyOf(info?.reason), end = end, note = holdNoteOf(info, end))
}

/**
 * AND-1025: with no end to show, the hold says it is checked automatically and lifts itself;
 * not for a hold the team set by hand, which its own sentence already explains.
 */
private fun holdNoteOf(info: PaERestrictionInfo?, end: PaEHoldEnd): Int? =
  R.string.play_and_earn_hold_checked_automatically.takeIf {
    end == PaEHoldEnd.None && info?.reason != PaERestrictionReason.MANUAL
  }

private fun holdBodyOf(reason: PaERestrictionReason?): Int = when (reason) {
  PaERestrictionReason.MULTIPLE_ACCOUNTS -> R.string.play_and_earn_hold_reason_multiple_accounts
  PaERestrictionReason.MULTIPLE_DEVICES -> R.string.play_and_earn_hold_reason_multiple_devices
  PaERestrictionReason.COUNTRY_CHANGES -> R.string.play_and_earn_hold_reason_country_changes
  PaERestrictionReason.ANONYMOUS_NETWORK -> R.string.play_and_earn_hold_reason_anonymous_network
  PaERestrictionReason.MANUAL -> R.string.play_and_earn_hold_reason_manual
  null -> R.string.play_and_earn_hold_generic_body
}
