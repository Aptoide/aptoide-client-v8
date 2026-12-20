package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

/**
 * How each sign-in bonus request ended (AND-1003), for the analytics. Told once per request that
 * was sent: a claim a remembered refusal stops on the phone sends nothing, so it tells nothing.
 */
fun interface PaEBonusEvents {

  /** @param error null when the bonus was collected; otherwise why the request failed. */
  fun bonusEnded(error: Throwable?)
}
