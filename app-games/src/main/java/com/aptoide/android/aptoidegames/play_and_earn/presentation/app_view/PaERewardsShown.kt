package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEInstallStageResult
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
 * @param stage the revamp's stage of the install (C2, AND-1003); [state] keeps
 * the value the 1.23.4 reports read. Null, and not sent, with the install states switched off.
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
 * @param stage the revamp's install stage (AND-1005), when its switch is on. [PaERewardsShown.state]
 * keeps the value 1.23.4 sent (decision T5); a refusal on the tab has no stage.
 */
fun paeRewardsShown(
  attribution: PaEAttribution?,
  isInstalled: Boolean,
  refusal: PaERefusalCode?,
  fact: PaEInstallFact?,
  nowMillis: Long,
  stage: PaEInstallStageResult? = null,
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
    STATE_REFUSED -> refusal?.name?.lowercase()
    // AND-1024: the backend's reason is free text; only the fixed list is sent.
    STATE_NOT_ELIGIBLE -> paeNotEligibleReasonParam(attribution?.reason)
    else -> null
  }
  // An install on record says nothing of a game that is no longer on the phone.
  val install = fact.takeIf { isInstalled }
  return PaERewardsShown(
    state = state,
    reason = reason,
    entry = install.entryParam(),
    mmpClick = install.mmpClickParam(),
    wait = waitBucket(install?.let { it.finishedAt ?: it.startedAt }, nowMillis),
  ).let { shown ->
    val shownStage = stage?.takeIf { state != STATE_REFUSED } ?: return@let shown
    shown.copy(
      stage = shownStage.stage.toParam(),
      opened = shownStage.opened,
      waitHours = shownStage.waitHours(nowMillis),
    )
  }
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


/** A not-eligible install's reason as sent (AND-1024): `prior_install` or `other`. */
internal fun paeNotEligibleReasonParam(raw: String?): String =
  if (raw?.trim()?.lowercase() == REASON_PRIOR_INSTALL) REASON_PRIOR_INSTALL else REASON_OTHER

private const val REASON_OTHER = "other"
