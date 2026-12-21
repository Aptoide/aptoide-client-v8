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

/** What the hold screen says of the restriction: its sentence and its end. */
data class PaEHoldText(
  @StringRes val body: Int,
  val end: PaEHoldEnd,
)

/**
 * The hold's text for what the backend said (plan §3.7): only the user's own reason, or the
 * generic sentence when it is not known; "permanent" ignores any date; an end that is missing or
 * already past ([now]) gives no end line.
 */
fun paEHoldTextOf(info: PaERestrictionInfo?, now: Instant): PaEHoldText = PaEHoldText(
  body = when (info?.reason) {
    PaERestrictionReason.MULTIPLE_ACCOUNTS -> R.string.play_and_earn_hold_reason_multiple_accounts
    PaERestrictionReason.MULTIPLE_DEVICES -> R.string.play_and_earn_hold_reason_multiple_devices
    PaERestrictionReason.COUNTRY_CHANGES -> R.string.play_and_earn_hold_reason_country_changes
    PaERestrictionReason.ANONYMOUS_NETWORK -> R.string.play_and_earn_hold_reason_anonymous_network
    PaERestrictionReason.MANUAL -> R.string.play_and_earn_hold_reason_manual
    null -> R.string.play_and_earn_hold_generic_body
  },
  end = when {
    info == null -> PaEHoldEnd.None
    info.permanent -> PaEHoldEnd.Permanent
    else -> info.endsAt?.takeIf { it.isAfter(now) }?.let(PaEHoldEnd::Until) ?: PaEHoldEnd.None
  },
)
