package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_PACKAGE_NAME
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.mapOfNonNull
import com.aptoide.android.aptoidegames.analytics.toGenericParameters
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.PaERewardsShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import javax.inject.Inject

class PaEAnalytics @Inject constructor(
  private val genericAnalytics: GenericAnalytics,
) {

  fun sendPaEHomeAppClick(packageName: String) {
    genericAnalytics.logEvent(
      name = "pae_home_click_app",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
      )
    )
  }

  fun sendPaEHomeEarnNowClick() {
    genericAnalytics.logEvent(
      name = "pae_home_click_earnnow",
      params = null
    )
  }

  fun sendPaEActionBarBadgeClick() {
    genericAnalytics.logEvent(
      name = "pae_actionbar_click_badge",
      params = null
    )
  }

  fun sendPaERewardsHomeTabClick() {
    genericAnalytics.logEvent(
      name = "pae_rewards_click_tab",
      params = null
    )
  }

  fun sendPaERewardsHubKnowMoreClick() {
    genericAnalytics.logEvent(
      name = "pae_hub_click_knowmore",
      params = null
    )
  }

  fun sendPaERewardsHubLetsGoClick() {
    genericAnalytics.logEvent(
      name = "pae_hub_click_letsgo",
      params = null
    )
  }

  fun sendPaEPlayClick(
    packageName: String,
    analyticsContext: AnalyticsUIContext,
  ) {
    genericAnalytics.logEvent(
      name = "pae_play",
      params = analyticsContext.toGenericParameters(
        P_PACKAGE_NAME to packageName,
      )
    )
  }

  fun sendPaEAppLaunched(
    packageName: String,
    analyticsContext: AnalyticsUIContext,
  ) {
    genericAnalytics.logEvent(
      name = "pae_home_applaunched",
      params = analyticsContext.toGenericParameters(
        P_PACKAGE_NAME to packageName,
      )
    )
  }

  fun sendPaEGoogleLoginClick() {
    genericAnalytics.logEvent(
      name = "pae_steps_glogin",
      params = null
    )
  }

  fun sendPaEPermissionRestrictedSettingsClick() {
    genericAnalytics.logEvent(
      name = "pae_perms_restricted_click",
      params = null
    )
  }

  fun sendPaEFinalPermissionsClick() {
    genericAnalytics.logEvent(
      name = "pae_perms_final_click",
      params = null
    )
  }

  fun sendPaEUsageAccessPermissionGranted() {
    genericAnalytics.logEvent(
      name = "pae_perms_usageaccess_granted",
      params = null
    )
  }

  fun sendPaEOverlayPermissionGranted() {
    genericAnalytics.logEvent(
      name = "pae_perms_overlay_granted",
      params = null
    )
  }

  fun sendPaELockedDialogShowMeHowClick() {
    genericAnalytics.logEvent(
      name = "pae_lockeddialog_click_showmehow",
      params = null
    )
  }

  fun sendPaEExchangeNowClick() {
    genericAnalytics.logEvent(
      name = "pae_exchangenow_click",
      params = null
    )
  }

  // --- First sign-in reward funnel (apkfy reward screen + games-feed reward card) ---

  fun sendPaERewardCardShown(source: String, rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_rewardcard_shown",
      params = mapOfNonNull(
        P_SOURCE to source,
        P_REWARD_TYPE to rewardType.analyticsName,
      )
    )
  }

  fun sendPaERewardCardCollectClick(source: String, rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_rewardcard_click_collect",
      params = mapOfNonNull(
        P_SOURCE to source,
        P_REWARD_TYPE to rewardType.analyticsName,
      )
    )
  }

  fun sendPaERewardCardDismissClick(source: String, rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_rewardcard_click_dismiss",
      params = mapOfNonNull(
        P_SOURCE to source,
        P_REWARD_TYPE to rewardType.analyticsName,
      )
    )
  }

  fun sendPaERewardClaimed(source: String, rewardType: PaERewardType, units: Int) {
    genericAnalytics.logEvent(
      name = "pae_reward_claimed",
      params = mapOfNonNull(
        P_SOURCE to source,
        P_REWARD_TYPE to rewardType.analyticsName,
        P_UNITS to units,
      )
    )
  }

  // --- Reward-claimed success dialog ---

  fun sendPaERewardDialogEarnMoreClick() {
    genericAnalytics.logEvent(name = "pae_rewarddialog_click_earnmore", params = null)
  }

  fun sendPaERewardDialogMyBalanceClick() {
    genericAnalytics.logEvent(name = "pae_rewarddialog_click_mybalance", params = null)
  }

  // --- Redeem / exchange flow ---

  fun sendPaERedeemClick() {
    genericAnalytics.logEvent(name = "pae_redeem_click_redeem", params = null)
  }

  fun sendPaERedeemEarnMoreClick() {
    genericAnalytics.logEvent(name = "pae_redeem_click_earnmore", params = null)
  }

  fun sendPaEPickRewardClick(rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_pickreward_click_select",
      params = mapOfNonNull(P_REWARD_TYPE to rewardType.analyticsName)
    )
  }

  fun sendPaEExchangeGetCodeClick(rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_exchangeemail_click_getcode",
      params = mapOfNonNull(P_REWARD_TYPE to rewardType.analyticsName)
    )
  }

  fun sendPaEExchangeResult(success: Boolean, rewardType: PaERewardType) {
    genericAnalytics.logEvent(
      name = "pae_exchange_result",
      params = mapOfNonNull(
        P_STATUS to if (success) STATUS_SUCCESS else STATUS_FAIL,
        P_REWARD_TYPE to rewardType.analyticsName,
      )
    )
  }

  fun sendPaEExchangeSuccessEarnMoreClick() {
    genericAnalytics.logEvent(name = "pae_exchangesuccess_click_earnmore", params = null)
  }

  fun sendPaEBalanceScreenShown() {
    genericAnalytics.logEvent(
      name = "pae_balance_screen_shown",
      params = null
    )
  }

  // --- Play session lifecycle ---

  fun sendPaESessionStart(packageName: String) {
    genericAnalytics.logEvent(
      name = "pae_session_start",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName)
    )
  }

  fun sendPaEMissionCompleted(packageName: String) {
    genericAnalytics.logEvent(
      name = "pae_mission_completed",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName)
    )
  }

  // --- Device checks (AND-956) ---

  fun sendPaEDeviceRisk(firedChecks: List<String>) {
    genericAnalytics.logEvent(name = "pae_device_risk", params = deviceRiskParams(firedChecks))
  }

  // --- Where users get stuck (AND-1000) ---

  fun sendPaEInstallStarted(packageName: String, entry: String) {
    genericAnalytics.logEvent(
      name = "pae_install_started",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName, P_ENTRY to entry)
    )
  }

  fun sendPaEMmpClick(packageName: String, mmpClick: String) {
    genericAnalytics.logEvent(
      name = "pae_mmp_click",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName, P_MMP_CLICK to mmpClick)
    )
  }

  fun sendPaEInstallRefused(packageName: String, reason: String) {
    genericAnalytics.logEvent(
      name = "pae_install_refused",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName, P_REASON to reason)
    )
  }

  fun sendPaEInstallFinished(packageName: String, entry: String, mmpClick: String) {
    genericAnalytics.logEvent(
      name = "pae_install_finished",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_ENTRY to entry,
        P_MMP_CLICK to mmpClick,
      )
    )
  }

  fun sendPaERewardsStateShown(packageName: String, shown: PaERewardsShown) {
    genericAnalytics.logEvent(
      name = "pae_rewards_state_shown",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_STATE to shown.state,
        P_REASON to shown.reason,
        P_ENTRY to shown.entry,
        P_MMP_CLICK to shown.mmpClick,
        P_WAIT to shown.wait,
      )
    )
  }

  fun sendPaEInstallConfirmed(packageName: String, shown: PaERewardsShown) {
    genericAnalytics.logEvent(
      name = "pae_install_confirmed",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_STATE to shown.state,
        P_ENTRY to shown.entry,
        P_MMP_CLICK to shown.mmpClick,
        P_WAIT to shown.wait,
      )
    )
  }

  fun sendPaERewardsBlockedLearnMoreClick(packageName: String, state: String) {
    genericAnalytics.logEvent(
      name = "pae_rewards_blocked_click_learnmore",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName, P_STATE to state)
    )
  }

  fun sendPaERestrictedShown() {
    genericAnalytics.logEvent(name = "pae_restricted_shown", params = null)
  }

  companion object {
    const val SOURCE_APKFY = "apkfy"
    const val SOURCE_GAMES_FEED = "games_feed"

    private const val STATUS_SUCCESS = "success"
    private const val STATUS_FAIL = "fail"

    private const val P_SOURCE = "source"
    private const val P_REWARD_TYPE = "reward_type"
    private const val P_UNITS = "units"
    private const val P_STATUS = "status"
    private const val P_ENTRY = "entry"
    private const val P_MMP_CLICK = "mmp_click"
    private const val P_STATE = "state"
    private const val P_REASON = "reason"
    private const val P_WAIT = "wait"
  }
}

/** Stable lowercase token for the reward currency, used as the `reward_type` event parameter. */
private val PaERewardType.analyticsName: String
  get() = name.lowercase()

private const val P_CHECKS = "checks"
private const val P_COUNT = "count"

// Firebase Analytics drops the characters of a string parameter value past the 100th.
private const val MAX_PARAM_VALUE_LENGTH = 100

/**
 * The `pae_device_risk` parameters: `checks` holds the fired check names, sorted and
 * comma-separated; a list longer than one value allows continues in `checks_2`, `checks_3`, ...,
 * always split between names. `count` is how many checks fired.
 */
internal fun deviceRiskParams(firedChecks: List<String>): Map<String, Any> {
  val chunks = mutableListOf<String>()
  var current = ""
  firedChecks.sorted().map { it.take(MAX_PARAM_VALUE_LENGTH) }.forEach { name ->
    current = when {
      current.isEmpty() -> name
      current.length + 1 + name.length <= MAX_PARAM_VALUE_LENGTH -> "$current,$name"
      else -> name.also { chunks += current }
    }
  }
  if (current.isNotEmpty()) chunks += current
  return chunks.mapIndexed { index, chunk ->
    (if (index == 0) P_CHECKS else "${P_CHECKS}_${index + 1}") to chunk
  }.toMap<String, Any>() + (P_COUNT to firedChecks.size)
}
