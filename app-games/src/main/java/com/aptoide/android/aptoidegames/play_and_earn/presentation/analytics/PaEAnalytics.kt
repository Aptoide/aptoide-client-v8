package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter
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

  /** The tap on "Sign in with Google"; `source` since AND-1003. */
  fun sendPaEGoogleLoginClick(source: PaESignInSource) {
    genericAnalytics.logEvent(
      name = "pae_steps_glogin",
      params = mapOfNonNull(P_SOURCE to source.param)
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

  /**
   * How a redeem ended. [code] (AND-1003) is `none` on success, else [paeErrorCode] of the
   * failure; sent from the view model, once per redeem.
   */
  fun sendPaEExchangeResult(success: Boolean, rewardType: PaERewardType, code: String) {
    genericAnalytics.logEvent(
      name = "pae_exchange_result",
      params = mapOfNonNull(
        P_STATUS to if (success) STATUS_SUCCESS else STATUS_FAIL,
        P_REWARD_TYPE to rewardType.analyticsName,
        P_CODE to paeResultCodeParam(code),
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

  // --- The mission funnel (AND-1023): list seen -> game page -> install click -> installed ->
  // confirmed -> first play -> progress -> completed -> credited. Every step about one game
  // carries package_name and tracking, so a GA4 funnel can join the steps and split them per
  // game and tracking. The "once" rules live in PaEMissionFunnel. Values from fixed lists only.

  /** A list of Play & Earn games came up, once per visit, with how many games it shows. */
  fun sendPaEListShown(surface: PaEListSurface, count: Int) {
    genericAnalytics.logEvent(
      name = "pae_list_shown",
      params = mapOfNonNull(P_SURFACE to surface.param, P_COUNT to count),
    )
  }

  /** The tap on Install of a Play & Earn game, before the download starts. */
  fun sendPaEInstallClick(
    packageName: String,
    entry: PaEInstallClickEntry,
    tracking: PaETracking?,
  ) {
    genericAnalytics.logEvent(
      name = "pae_install_click",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_ENTRY to entry.param,
        P_TRACKING to tracking.trackingParam(),
      ),
    )
  }

  /** @param first whether it is the account's first session of the game (AND-1023). */
  fun sendPaESessionStart(packageName: String, first: Boolean, tracking: PaETracking?) {
    genericAnalytics.logEvent(
      name = "pae_session_start",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_FIRST to first.yesNo(),
        P_TRACKING to tracking.trackingParam(),
      ),
    )
  }

  /** A mission passed [milestone] percent: one of [PAE_MILESTONES]. */
  fun sendPaEMissionProgress(
    packageName: String,
    missionType: PaEMissionType,
    milestone: Int,
    tracking: PaETracking?,
  ) {
    genericAnalytics.logEvent(
      name = "pae_mission_progress",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_MISSION_TYPE to missionType.name.lowercase(),
        P_MILESTONE to milestone.takeIf { it in PAE_MILESTONES },
        P_TRACKING to tracking.trackingParam(),
      ),
    )
  }

  /** @param missionId from [paeMissionId], never the title. */
  fun sendPaEMissionCompleted(
    packageName: String,
    missionId: String,
    missionType: PaEMissionType,
    units: Int,
    tracking: PaETracking?,
    source: PaEFunnelSource,
  ) {
    genericAnalytics.logEvent(
      name = "pae_mission_completed",
      params = missionParams(packageName, missionId, missionType, units, tracking, source),
    )
  }

  /** A mission's units were credited: the backend confirmed it, with units above zero. */
  fun sendPaERewardCredited(
    packageName: String,
    missionId: String,
    missionType: PaEMissionType,
    units: Int,
    tracking: PaETracking?,
    source: PaEFunnelSource,
  ) {
    genericAnalytics.logEvent(
      name = "pae_reward_credited",
      params = missionParams(packageName, missionId, missionType, units, tracking, source),
    )
  }

  private fun missionParams(
    packageName: String,
    missionId: String,
    missionType: PaEMissionType,
    units: Int,
    tracking: PaETracking?,
    source: PaEFunnelSource,
  ) = mapOfNonNull(
    P_PACKAGE_NAME to packageName,
    P_MISSION_ID to missionId,
    P_MISSION_TYPE to missionType.name.lowercase(),
    // Bounded, whatever the backend sends.
    P_UNITS to units.coerceIn(0, MAX_UNITS_PARAM),
    P_TRACKING to tracking.trackingParam(),
    P_SOURCE to source.param,
  )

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
        // AND-1003: the revamp's stage, beside the state the baseline reads; set from C2 on.
        // Without a stage none of the three is sent, so the event stays as in 1.23.4.
        P_STAGE to shown.stage?.param,
        P_OPENED to shown.stage?.let { shown.opened?.yesNo() },
        P_WAIT_HOURS to shown.stage?.let { shown.waitHours?.let(::waitHoursParam) },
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

  /** @param stage the install card it was tapped on; null on the paused screen (AND-1032). */
  fun sendPaERewardsBlockedLearnMoreClick(
    packageName: String,
    state: String,
    stage: PaEStageParam? = null,
  ) {
    genericAnalytics.logEvent(
      name = "pae_rewards_blocked_click_learnmore",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_STATE to state,
        P_STAGE to stage?.param,
      )
    )
  }

  /**
   * The restricted screen with what is known of the restriction (C4b): its public reason, or
   * `none`, and whether it is permanent.
   */
  fun sendPaERestrictedShown(reason: String?, permanent: Boolean) {
    genericAnalytics.logEvent(
      name = "pae_restricted_shown",
      params = mapOfNonNull(
        P_REASON to paeRestrictionReasonParam(reason),
        P_PERMANENT to permanent.yesNo(),
      )
    )
  }

  // --- The revamp's funnel (AND-1003, plan section 4.2). Fired by the package that builds each
  // surface; impressions through rememberShownOnce, results from the view model.

  fun sendPaENavRewardsClick(signedIn: Boolean) {
    genericAnalytics.logEvent(
      name = "pae_nav_click_rewards",
      params = mapOfNonNull(P_SIGNED_IN to signedIn.yesNo())
    )
  }

  fun sendPaEHubShown(signedIn: Boolean, entry: PaEHubEntry) {
    genericAnalytics.logEvent(
      name = "pae_hub_shown",
      params = mapOfNonNull(P_SIGNED_IN to signedIn.yesNo(), P_ENTRY to entry.param)
    )
  }

  fun sendPaEActionBarGuestChipClick() {
    genericAnalytics.logEvent(name = "pae_actionbar_click_guestchip", params = null)
  }

  fun sendPaEHubSignInClick() {
    genericAnalytics.logEvent(name = "pae_hub_click_signin", params = null)
  }

  fun sendPaEHubRedeemClick(enabled: Boolean, blockedBy: PaERedeemBlockedBy) {
    genericAnalytics.logEvent(
      name = "pae_hub_click_redeem",
      params = mapOfNonNull(P_ENABLED to enabled.yesNo(), P_BLOCKED_BY to blockedBy.param)
    )
  }

  fun sendPaEHubHistoryClick() {
    genericAnalytics.logEvent(name = "pae_hub_click_history", params = null)
  }

  /** @param earned and [redeemed]: how many rows of each, unknown (null) when it failed. */
  fun sendPaEHistoryShown(result: PaEHistoryResult, earned: Int?, redeemed: Int?) {
    genericAnalytics.logEvent(
      name = "pae_history_shown",
      params = mapOfNonNull(
        P_RESULT to result.param,
        P_EARNED to earned?.let(::countBucket),
        P_REDEEMED to redeemed?.let(::countBucket),
      )
    )
  }

  /** A filter chosen on History (AND-1034); not sent for the one it opens with. */
  fun sendPaEHistoryFilter(filter: PaEHistoryFilter) {
    genericAnalytics.logEvent(
      name = "pae_history_filter",
      params = mapOf(P_FILTER to filter.name.lowercase())
    )
  }

  /** @param reason null on success. */
  fun sendPaESignInResult(
    result: PaESignInResult,
    reason: PaESignInReason?,
    source: PaESignInSource,
  ) {
    genericAnalytics.logEvent(
      name = "pae_signin_result",
      params = mapOfNonNull(
        P_RESULT to result.param,
        P_REASON to reason?.param,
        P_SOURCE to source.param,
      )
    )
  }

  /**
   * @param code `none`, or a word of [paeErrorCode].
   * @param local the claim was stopped on the phone by a remembered refusal: no request was sent
   * (AND-1024).
   */
  fun sendPaEBonusResult(result: PaEBonusResult, code: String, local: Boolean = false) {
    genericAnalytics.logEvent(
      name = "pae_bonus_result",
      params = mapOfNonNull(
        P_RESULT to result.param,
        P_CODE to paeResultCodeParam(code),
        P_LOCAL to local.yesNo(),
      )
    )
  }

  fun sendPaEAppViewShown(
    packageName: String,
    installed: Boolean,
    tracking: PaETracking?,
    signedIn: Boolean,
    hint: PaEAppViewHint,
    newInstallsLine: Boolean,
  ) {
    genericAnalytics.logEvent(
      name = "pae_appview_shown",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_INSTALLED to installed.yesNo(),
        P_TRACKING to (tracking?.name?.lowercase() ?: FUNNEL_UNKNOWN),
        P_SIGNED_IN to signedIn.yesNo(),
        P_HINT to hint.param,
        P_NEW_INSTALLS_LINE to newInstallsLine.yesNo(),
      )
    )
  }

  fun sendPaEAppViewWhyClick(packageName: String) {
    genericAnalytics.logEvent(
      name = "pae_appview_click_why",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName)
    )
  }

  fun sendPaEMissionDetailClick(missionType: PaEMissionType) {
    genericAnalytics.logEvent(
      name = "pae_mission_click_detail",
      params = mapOfNonNull(P_MISSION_TYPE to missionType.name.lowercase())
    )
  }

  /**
   * The stage of an install changed (C2), once per change. [from] is null for the first stage
   * computed; [waitHours] null when the install time is not known.
   */
  fun sendPaEInstallStageChanged(
    packageName: String,
    from: PaEStageParam?,
    to: PaEStageParam,
    opened: Boolean,
    waitHours: Int?,
  ) {
    genericAnalytics.logEvent(
      name = "pae_install_stage_changed",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_FROM to (from?.param ?: CODE_NONE),
        P_TO to to.param,
        P_OPENED to opened.yesNo(),
        P_WAIT_HOURS to waitHours?.let(::waitHoursParam),
      )
    )
  }

  fun sendPaEStateActionClick(packageName: String, stage: PaEStageParam, action: PaEStateAction) {
    genericAnalytics.logEvent(
      name = "pae_state_click_action",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_STAGE to stage.param,
        P_ACTION to action.param,
      )
    )
  }

  fun sendPaEStateCheckResult(packageName: String, result: PaEStateCheckResult) {
    genericAnalytics.logEvent(
      name = "pae_state_check_result",
      params = mapOfNonNull(P_PACKAGE_NAME to packageName, P_RESULT to result.param)
    )
  }

  /** @param code the backend's code of the block, as it came: sent through [paeCodeParam]. */
  fun sendPaEBlockedActionClick(
    surface: PaEBlockedSurface,
    code: String?,
    action: PaEBlockedAction,
  ) {
    genericAnalytics.logEvent(
      name = "pae_blocked_click_action",
      params = mapOfNonNull(
        P_SURFACE to surface.param,
        P_CODE to paeCodeParam(code),
        P_ACTION to action.param,
      )
    )
  }

  /**
   * A blocked view came up (AND-1024), once per time it appears.
   * @param code the backend's code of the block, as it came: sent through [paeCodeParam].
   * @param actionOffered its button, if any: sent through [paeActionOfferedParam].
   */
  fun sendPaEBlockedShown(
    surface: PaEBlockedSurface,
    code: String?,
    actionOffered: PaEBlockedAction?,
  ) {
    genericAnalytics.logEvent(
      name = "pae_blocked_shown",
      params = mapOfNonNull(
        P_SURFACE to surface.param,
        P_CODE to paeCodeParam(code),
        P_ACTION_OFFERED to paeActionOfferedParam(actionOffered),
      )
    )
  }

  /**
   * The tracking service stopped for [packageName] (AND-1024): refused with [code], or, with
   * none, the session was lost. [packageName] is null when no Play & Earn game was in front.
   * Sent once per stop: a start that a refusal still remembered stops at once is told again.
   */
  fun sendPaESessionRefused(packageName: String?, code: PaERefusalCode?) {
    genericAnalytics.logEvent(
      name = "pae_session_refused",
      params = mapOfNonNull(
        P_PACKAGE_NAME to packageName,
        P_CODE to paeSessionRefusedCodeParam(code),
      )
    )
  }

  fun sendPaEBlockedRetryResult(
    surface: PaEBlockedSurface,
    code: String?,
    result: PaEBlockedRetryResult,
  ) {
    genericAnalytics.logEvent(
      name = "pae_blocked_retry_result",
      params = mapOfNonNull(
        P_SURFACE to surface.param,
        P_CODE to paeCodeParam(code),
        P_RESULT to result.param,
      )
    )
  }

  companion object {
    const val SOURCE_APKFY = "apkfy"
    const val SOURCE_GAMES_FEED = "games_feed"
    const val SOURCE_HUB = "hub"

    /** Retry on the snack of a bonus claim that failed (AND-1009). */
    const val SOURCE_BONUS_RETRY = "bonus_retry"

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
    private const val P_CODE = "code"
    private const val P_STAGE = "stage"
    private const val P_OPENED = "opened"
    private const val P_WAIT_HOURS = "wait_hours"
    private const val P_PERMANENT = "permanent"
    private const val P_SIGNED_IN = "signed_in"
    private const val P_ENABLED = "enabled"
    private const val P_BLOCKED_BY = "blocked_by"
    private const val P_RESULT = "result"
    private const val P_EARNED = "earned"
    private const val P_REDEEMED = "redeemed"
    private const val P_FILTER = "filter"
    private const val P_INSTALLED = "installed"
    private const val P_TRACKING = "tracking"
    private const val P_HINT = "hint"
    private const val P_NEW_INSTALLS_LINE = "new_installs_line"
    private const val P_MISSION_TYPE = "mission_type"
    private const val P_FROM = "from"
    private const val P_TO = "to"
    private const val P_ACTION = "action"
    private const val P_SURFACE = "surface"
    private const val P_ACTION_OFFERED = "action_offered"
    private const val P_LOCAL = "local"
  }
}

/** Stable lowercase token for the reward currency, used as the `reward_type` event parameter. */
private val PaERewardType.analyticsName: String
  get() = name.lowercase()

private const val P_CHECKS = "checks"

// AND-1023's parameters.
private const val P_FIRST = "first"
private const val P_MILESTONE = "milestone"
private const val P_MISSION_ID = "mission_id"
private const val MAX_UNITS_PARAM = 1_000_000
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
