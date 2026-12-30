package com.aptoide.android.aptoidegames.ads.competitive

import java.util.concurrent.TimeUnit

/**
 * How often a promoted game may be shown, from the times it was. The day is the UTC one, as the
 * live-ops counters have it; the week is the last seven times 24 hours.
 */
internal object CompetitiveAdCapPolicy {

  private val DAY = TimeUnit.DAYS.toMillis(1)
  private val WEEK = 7 * DAY

  // A day more than the longest cap needs
  private val KEPT = 8 * DAY

  // How far ahead a clock may have been put right by
  private val AHEAD = DAY

  fun allows(impressions: List<Long>, caps: CompetitiveCaps, now: Long): Boolean {
    val today = impressions.count { it.utcDay() == now.utcDay() }
    val thisWeek = impressions.count { it.isWithin(WEEK, now) }
    return today < caps.perDay && thisWeek < caps.perWeek
  }

  /** [impressions] without those too old to count for any cap. */
  fun prune(impressions: List<Long>, now: Long): List<Long> =
    impressions.filter { it.isWithin(KEPT, now) }

  // One of a clock set far ahead would otherwise count until that day came
  private fun Long.isWithin(span: Long, now: Long): Boolean =
    this > now - span && this <= now + AHEAD

  private fun Long.utcDay(): Long = Math.floorDiv(this, DAY)
}
