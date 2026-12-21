package com.aptoide.android.aptoidegames.play_and_earn.domain.rewards

/**
 * How each sign-in bonus claim ended (AND-1003), for the analytics: once per request that was
 * sent, and once per claim a remembered refusal stopped on the phone (AND-1024).
 */
fun interface PaEBonusEvents {

  /** @param error null when the bonus was collected; otherwise why the request failed. */
  fun bonusEnded(error: Throwable?)

  /**
   * A claim stopped on the phone by a remembered refusal: no request was sent (AND-1024). Once
   * per claim, so each tap on a bonus still offered is told.
   */
  fun bonusRefusedOnPhone() = Unit
}
