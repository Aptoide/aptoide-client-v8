package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaERewardsState
import cm.aptoide.pt.campaigns.domain.paeRewardsState
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.FUNNEL_UNKNOWN
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStageParam
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.entryParam
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.mmpClickParam
import java.util.concurrent.TimeUnit

/**
 * What the analytics are told the game's Rewards tab shows (AND-1000).
 * @param state `not_installed`, `missions`, `paused`, `not_eligible` or `refused`.
 * @param reason why, for `not_eligible` (the backend's reason) and `refused` (its code).
 * @param entry where this app started the game's install: `pae_view`, `other`, or `unknown`
 * when it started none (the game was already on the phone, or came from elsewhere).
 * @param mmpClick what became of that install's MMP click: an outcome, `not_sent`, or `unknown`.
 * @param wait how long ago that install finished, as a bucket.
 * @param stage the revamp's stage of the install (C2, AND-1003); [state] stays its
 * [PaEStageParam.legacyState]. Null, and not sent, until C2 computes it.
 * @param opened whether the game was opened from Play & Earn since its install; with [stage].
 * @param waitHours whole hours since the install; with [stage], when the install time is known.
 */
data class PaERewardsShown(
  val state: String,
  val reason: String?,
  val entry: String,
  val mmpClick: String,
  val wait: String,
  val stage: PaEStageParam? = null,
  val opened: Boolean? = null,
  val waitHours: Int? = null,
)

/**
 * @param refusal the code of the session refusal the tab shows instead of the missions.
 * @param fact this account's install of the game, when this app started one.
 */
fun paeRewardsShown(
  attribution: PaEAttribution?,
  isInstalled: Boolean,
  refusal: PaERefusalCode?,
  fact: PaEInstallFact?,
  nowMillis: Long,
): PaERewardsShown {
  val rewardsState = paeRewardsState(attribution, isInstalled)
  val state = when {
    refusal != null -> STATE_REFUSED
    rewardsState == PaERewardsState.PAUSED -> STATE_PAUSED
    rewardsState == PaERewardsState.NOT_ELIGIBLE -> STATE_NOT_ELIGIBLE
    isInstalled -> STATE_MISSIONS
    else -> STATE_NOT_INSTALLED
  }
  val reason = when (state) {
    STATE_REFUSED -> refusal?.name
    STATE_NOT_ELIGIBLE -> attribution?.reason
    else -> null
  }?.trim()?.lowercase()?.take(MAX_PARAM_LENGTH)?.takeUnless { it.isEmpty() }
  // An install on record says nothing of a game that is no longer on the phone.
  val install = fact.takeIf { isInstalled }
  return PaERewardsShown(
    state = state,
    reason = reason,
    entry = install.entryParam(),
    mmpClick = install.mmpClickParam(),
    wait = waitBucket(install?.let { it.finishedAt ?: it.startedAt }, nowMillis),
  )
}

/** How long ago [sinceMillis] was, as a bucket; unknown without it, or with a clock set back. */
fun waitBucket(sinceMillis: Long?, nowMillis: Long): String {
  val waited = sinceMillis?.let { nowMillis - it } ?: return FUNNEL_UNKNOWN
  return when {
    waited < 0 -> FUNNEL_UNKNOWN
    waited < TimeUnit.MINUTES.toMillis(10) -> "lt_10m"
    waited < TimeUnit.HOURS.toMillis(1) -> "lt_1h"
    waited < TimeUnit.DAYS.toMillis(1) -> "lt_24h"
    waited < TimeUnit.DAYS.toMillis(3) -> "lt_3d"
    else -> "gte_3d"
  }
}

internal const val STATE_NOT_INSTALLED = "not_installed"
internal const val STATE_MISSIONS = "missions"
internal const val STATE_PAUSED = "paused"
internal const val STATE_NOT_ELIGIBLE = "not_eligible"
internal const val STATE_REFUSED = "refused"

// The analytics keep 100 characters of a parameter.
private const val MAX_PARAM_LENGTH = 100
