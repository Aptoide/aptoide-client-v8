package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import androidx.compose.runtime.Composable
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberShownOnce

/**
 * A blocked view as `pae_blocked_shown` tells it (AND-1024): where, why, and what it offers.
 * @param code the refusal's code; null when the view has none (a generic error), sent as `none`.
 * @param action the view's button; null when it has none.
 */
data class PaEBlockedShown(
  val surface: PaEBlockedSurface,
  val code: PaERefusalCode?,
  val action: PaEBlockedAction?,
) {
  fun send(analytics: PaEAnalytics) =
    analytics.sendPaEBlockedShown(surface, code?.name, action)
}

/** A blocked view drawing [message] for [code]: it offers the message's button. */
fun paEBlockedShown(
  surface: PaEBlockedSurface,
  code: PaERefusalCode?,
  message: PaEBlockedMessage,
) = PaEBlockedShown(surface, code, message.action)

/**
 * Tells [shown] once per time the view comes up: not again after a rotation, again when it
 * leaves and comes back, and again for a different block.
 */
@Composable
fun PaEBlockedShownEvent(shown: PaEBlockedShown) {
  val analytics = rememberPaEAnalytics()
  rememberShownOnce(key = shown) { shown.send(analytics) }
}
