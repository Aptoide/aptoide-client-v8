package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import android.content.Context
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEInstallEvidence
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaEInstallStageResult
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.paeInstallStage
import cm.aptoide.pt.campaigns.domain.resolveInstalledAt
import cm.aptoide.pt.campaigns.domain.tracking
import cm.aptoide.pt.extensions.getPackageInfo
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.paeConfirmGraceMinutes
import com.aptoide.android.aptoidegames.play_and_earn.paeConfirmWaitHours
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStateCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStageParam
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes the install stage of a game's Rewards tab (AND-1005, plan section 3.3) from the
 * missions answer and what the phone knows of the install, and keeps each stage in the install
 * fact so that every change is told to the analytics once, whatever the number of visits.
 *
 * Missions read from the cache after a failed request carry no attribution: the stage last
 * computed for the game stays on screen instead of falling back to the missions. One instance
 * for the app, so that stage survives the screen.
 */
@Singleton
class PaEInstallStageModel internal constructor(
  private val facts: PaEInstallFacts,
  private val walletAddress: suspend () -> String?,
  private val waitHours: suspend () -> Int,
  private val graceMinutes: suspend () -> Int,
  private val nowMillis: () -> Long,
  private val firstInstallTime: (packageName: String) -> Long?,
  private val stageChanged: (
    packageName: String,
    from: PaEStageParam?,
    to: PaEStageParam,
    opened: Boolean,
    waitHours: Int?,
  ) -> Unit,
  // Outlives the screen: the card is consumed as the user leaves it.
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

  @Inject
  constructor(
    @ApplicationContext context: Context,
    facts: PaEInstallFacts,
    walletCoreDataSource: WalletCoreDataSource,
    featureFlags: FeatureFlags,
    analytics: PaEAnalytics,
  ) : this(
    facts = facts,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    waitHours = featureFlags::paeConfirmWaitHours,
    graceMinutes = featureFlags::paeConfirmGraceMinutes,
    nowMillis = { System.currentTimeMillis() },
    firstInstallTime = { context.packageManager.getPackageInfo(it)?.firstInstallTime },
    stageChanged = analytics::sendPaEInstallStageChanged,
  )

  // Keyed by wallet and game: another account on the phone never sees this one's stage.
  private val last = ConcurrentHashMap<Pair<String?, String>, PaEInstallStageResult>()

  suspend fun compute(
    packageName: String,
    missions: PaEMissions,
    isInstalled: Boolean,
  ): PaEInstallStageResult {
    val owner = owner()
    if (missions.fromCache) last[owner to packageName]?.let { return it }
    val fact = owner?.let { facts.get(packageName, it) }
    val now = nowMillis()
    val evidence = PaEInstallEvidence(
      knownInstall = fact != null,
      installedAt = resolveInstalledAt(
        firstInstallTime = firstInstallTime(packageName).takeIf { isInstalled },
        finishedAt = fact?.finishedAt,
        startedAt = fact?.startedAt,
        nowMillis = now,
      ),
      openedAt = fact?.openedAt,
      confirmedSeen = fact?.isConfirmedSeen ?: false,
      firstOpenedAt = fact?.firstOpenedAt,
    )
    val result = paeInstallStage(
      attribution = missions.attribution,
      tracking = missions.tracking(),
      isInstalled = isInstalled,
      evidence = evidence,
      nowMillis = now,
      waitHours = waitHours(),
      graceMinutes = graceMinutes(),
    )
    // A cold cached read has no attribution: it is shown, never recorded nor told as a change.
    if (missions.fromCache) return result
    last[owner to packageName] = result
    if (owner != null && fact != null) {
      val stage = result.stage.toParam()
      facts.markStage(packageName, owner, stage.param)?.let { change ->
        stageChanged(
          packageName,
          PaEStageParam.entries.find { it.param == change.from },
          stage,
          result.opened,
          result.waitHours(now),
        )
      }
    }
    return result
  }

  /** The "Install confirmed" card was consumed: the next computation shows the missions. */
  suspend fun consumeConfirmed(packageName: String) {
    val owner = owner() ?: return
    facts.markConfirmedSeen(packageName, owner)
  }

  /** [consumeConfirmed] without waiting, for a screen that is going away. */
  fun consumeConfirmedLater(packageName: String) {
    scope.launch { consumeConfirmed(packageName) }
  }

  /** The hours "Could not confirm" counts, as the remote value says. */
  suspend fun confirmWaitHours(): Int = waitHours()

  private suspend fun owner() = walletAddress()?.takeUnless { it.isBlank() }
}

/** The stage as the analytics name it. */
fun PaEInstallStage.toParam(): PaEStageParam = when (this) {
  PaEInstallStage.MISSIONS -> PaEStageParam.MISSIONS
  PaEInstallStage.CONFIRMED -> PaEStageParam.CONFIRMED
  PaEInstallStage.WAITING_ON_USER -> PaEStageParam.WAITING_USER
  PaEInstallStage.WAITING_ON_GAME -> PaEStageParam.WAITING_GAME
  PaEInstallStage.NOT_CONFIRMED -> PaEStageParam.NOT_CONFIRMED
  PaEInstallStage.ALREADY_INSTALLED -> PaEStageParam.ALREADY_INSTALLED
  PaEInstallStage.NOT_ELIGIBLE -> PaEStageParam.NOT_ELIGIBLE
}

/** Whole hours since the install; null when its time is not known. */
fun PaEInstallStageResult.waitHours(nowMillis: Long): Int? = installedAt?.let {
  TimeUnit.MILLISECONDS.toHours((nowMillis - it).coerceAtLeast(0)).toInt()
}

/**
 * The stage the screen shows. Once the "Install confirmed" card was drawn on this screen
 * ([latched]), it stays until the user leaves, even when the fact already says it was consumed:
 * a reload or a rotation must not take it away under the user's eyes. Anything but the missions
 * (a refusal, a new install) still shows.
 */
fun latchedStage(result: PaEInstallStageResult, latched: Boolean): PaEInstallStageResult =
  if (latched && result.stage == PaEInstallStage.MISSIONS) {
    result.copy(stage = PaEInstallStage.CONFIRMED)
  } else {
    result
  }

/** What a "Check now" answer says, for the analytics. */
fun stageCheckResult(result: Result<PaEMissions>): PaEStateCheckResult =
  result.fold(
    onSuccess = { missions ->
      when (missions.attribution?.status) {
        PaEAttributionStatus.ACTIVE, PaEAttributionStatus.COMPLETED -> PaEStateCheckResult.CONFIRMED
        PaEAttributionStatus.NOT_ELIGIBLE -> PaEStateCheckResult.NOT_ELIGIBLE
        else -> PaEStateCheckResult.WAITING
      }
    },
    onFailure = { PaEStateCheckResult.ERROR },
  )

/**
 * "Check now" (state 2): one request at a time, and the button stays disabled for
 * [cooldownMillis] after the answer, so repeated taps cannot flood the backend. The stage shown
 * changes only with the answer, through the missions it updates.
 */
class PaEStageCheck(
  private val scope: CoroutineScope,
  private val cooldownMillis: Long = COOLDOWN_MILLIS,
) {

  private val _busy = MutableStateFlow(false)
  val busy: StateFlow<Boolean> = _busy.asStateFlow()

  /**
   * Runs [request] unless a check is running or cooling down.
   * @return whether it started.
   */
  fun check(
    request: suspend () -> Result<PaEMissions>,
    onResult: (PaEStateCheckResult) -> Unit,
  ): Boolean {
    if (_busy.value) return false
    _busy.value = true
    scope.launch {
      try {
        onResult(stageCheckResult(request()))
        delay(cooldownMillis)
      } finally {
        _busy.value = false
      }
    }
    return true
  }

  private companion object {
    const val COOLDOWN_MILLIS = 5_000L
  }
}
