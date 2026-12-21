package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.toPaERefusal
import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.play_and_earn.events.data.EventForbiddenException
import cm.aptoide.pt.play_and_earn.events.data.EventsRepository
import cm.aptoide.pt.play_and_earn.events.domain.EventType
import cm.aptoide.pt.play_and_earn.exchange.domain.GetExchangeRateUseCase
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.domain.rewards.PaEBonusEvents
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.math.RoundingMode
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

data class PendingPaEReward(
  val paERewardType: PaERewardType,
  val rewardAmount: String,
  val units: Int,
)

/**
 * Backend's view of the user's reward: unknown until fetched, unclaimed (with data), claimed or
 * refused.
 */
sealed interface RewardState {
  /** Mission state not resolved yet (fetch in flight or failed) — offer surfaces stay hidden. */
  data object Loading : RewardState
  data class Unclaimed(val reward: PendingPaEReward) : RewardState
  data object Claimed : RewardState

  /**
   * The backend refused the bonus for a reason retrying cannot fix (AND-953): a restricted
   * account, an unsupported region or device, or an outdated app; or this phone already received
   * it on another account (AND-964). Offer surfaces hide it, as if there were none, until the
   * refusal expires ([PaESignInBonusRefusal]) or the account changes.
   */
  data object Refused : RewardState
}

/**
 * What a claim of the sign-in bonus ended in, when it was not collected nor refused with a code
 * (AND-1009): each is said in a snack, so no tap goes unanswered.
 */
sealed interface SignInBonusNotice {
  /** The backend had granted it already (409): the offer ends, with no dialog. */
  data object AlreadyCollected : SignInBonusNotice

  /** Refused with no code, or one this app does not know: the offer stays. */
  data object NotAvailable : SignInBonusNotice

  /**
   * A network or server error: the offer stays, and [reward] can be claimed again at once with
   * [SignInRewardRepository.retry], by the account it failed for ([generation]) only.
   */
  data class Failed(val reward: PendingPaEReward, internal val generation: Int) :
    SignInBonusNotice
}

@Singleton
class SignInRewardRepository internal constructor(
  private val eventsRepository: EventsRepository,
  private val paeMissionsRepository: PaEMissionsRepository,
  private val getExchangeRateUseCase: GetExchangeRateUseCase,
  private val walletUnitsRefresher: WalletUnitsRefresher,
  private val bonusRefusal: PaESignInBonusRefusal,
  private val scope: CoroutineScope,
  private val deviceReport: PaEDeviceReport,
  private val bonusEvents: PaEBonusEvents,
  private val accountRestriction: PaEAccountRestriction,
) {

  @Inject
  constructor(
    eventsRepository: EventsRepository,
    paeMissionsRepository: PaEMissionsRepository,
    getExchangeRateUseCase: GetExchangeRateUseCase,
    walletUnitsRefresher: WalletUnitsRefresher,
    bonusRefusal: PaESignInBonusRefusal,
    deviceReport: PaEDeviceReport,
    bonusEvents: PaEBonusEvents,
    accountRestriction: PaEAccountRestriction,
  ) : this(
    eventsRepository = eventsRepository,
    paeMissionsRepository = paeMissionsRepository,
    getExchangeRateUseCase = getExchangeRateUseCase,
    walletUnitsRefresher = walletUnitsRefresher,
    bonusRefusal = bonusRefusal,
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    deviceReport = deviceReport,
    bonusEvents = bonusEvents,
    accountRestriction = accountRestriction,
  )

  private val _rewardState = MutableStateFlow<RewardState>(RewardState.Loading)
  val rewardState: StateFlow<RewardState> = _rewardState.asStateFlow()

  private val _claimSuccessEvent = MutableSharedFlow<PendingPaEReward>()
  val claimSuccessEvent: SharedFlow<PendingPaEReward> = _claimSuccessEvent.asSharedFlow()

  private val _refusedEvent = MutableSharedFlow<PaERefusalCode>()

  /**
   * Why a claim the user just made was refused for good (AND-953), once per refusal, so the
   * surface can say so. A bonus found refused later (app restart, another surface) says nothing.
   * Also a VPN (AND-964), which keeps the bonus claimable: the user must know to turn it off.
   */
  val refusedEvent: SharedFlow<PaERefusalCode> = _refusedEvent.asSharedFlow()

  private val _notice = MutableSharedFlow<SignInBonusNotice>()
  val notice: SharedFlow<SignInBonusNotice> = _notice.asSharedFlow()

  private val _claiming = MutableStateFlow(false)
  val claiming: StateFlow<Boolean> = _claiming.asStateFlow()

  private var refreshJob: Job? = null

  // Bumped when the account changes: a claim answered after that belongs to the last account.
  private val accountGeneration = AtomicInteger()

  // The claim [claiming] stands for: an account change starts a new one, so a claim held for the
  // last account neither blocks the next account's tap nor ends its progress (AND-1009).
  private val currentClaim = AtomicInteger()

  init {
    refresh()
  }

  /**
   * Fetches the FIRST_SIGN_IN event mission and resolves the reward amount (from its units, via
   * the exchange rate) and claimed state (from its progress). Failures keep the state [Loading] —
   * offer surfaces call this again on entry, so a failed startup fetch gets retried. Once resolved
   * the state is never re-fetched: the missions endpoint doesn't report claimed progress yet, so a
   * re-fetch could regress an in-session Claimed back to Unclaimed.
   *
   * A refused bonus (AND-953) is not fetched while its refusal holds; once it has expired or was
   * cleared, this fetches it again as from the start.
   */
  fun refresh() {
    val state = _rewardState.value
    if (state != RewardState.Loading && state != RewardState.Refused) return
    if (refreshJob?.isActive == true) return
    load(checkRefusal = true)
  }

  /**
   * The account changed (sign-in or sign-out): nothing known of the last account's bonus holds
   * for the next. Its refusal is forgotten and the bonus is loaded again for the new account, so
   * neither a refusal nor a collected bonus carries over (AND-1009: a collected one did). A claim
   * still in flight for the last account can no longer change anything.
   */
  suspend fun accountChanged() {
    accountGeneration.incrementAndGet()
    currentClaim.incrementAndGet()
    _claiming.value = false
    softly("forget the sign-in bonus refusal", Unit) { bonusRefusal.clear() }
    refreshJob?.cancel()
    // The store is not asked again: a clear that failed must not hide the offer.
    load(checkRefusal = false)
  }

  private fun load(checkRefusal: Boolean) {
    refreshJob = scope.launch {
      if (checkRefusal && isRefused()) {
        _rewardState.value = RewardState.Refused
        return@launch
      }
      _rewardState.value = RewardState.Loading
      val mission = paeMissionsRepository.getEventMissions().getOrNull()
        ?.firstOrNull { it.eventType() == EventType.FIRST_SIGN_IN }
        ?: return@launch // stays Loading; retried on the next offer-surface entry

      _rewardState.value = if (mission.progress?.status == PaEMissionStatus.COMPLETED) {
        RewardState.Claimed
      } else {
        RewardState.Unclaimed(
          PendingPaEReward(
            paERewardType = PaERewardType.ROBUX,
            rewardAmount = formatRewardAmount(mission.units),
            units = mission.units,
          )
        )
      }
    }
  }

  // Converts reward units to their monetary value via the exchange rate, falling back to the
  // default amount when the rate is unavailable or non-positive.
  private suspend fun formatRewardAmount(units: Int): String {
    val money = getExchangeRateUseCase().getOrNull()?.moneyValueOf(units.toLong())
    return if (money != null && money.signum() > 0) {
      "$" + money.setScale(2, RoundingMode.HALF_UP).toPlainString()
    } else {
      PAE_DEFAULT_REWARD_AMOUNT
    }
  }

  /** @return false when nothing was sent: a claim is already on its way. */
  fun claimReward(reward: PendingPaEReward): Boolean {
    // One claim at a time (AND-964): a second tap while the first is answered sends nothing.
    if (!_claiming.compareAndSet(expect = false, update = true)) return false
    val generation = accountGeneration.get()
    val claimId = currentClaim.incrementAndGet()
    // Released on completion, even for a claim cancelled before it started; not by a claim the
    // account change already released.
    scope.launch { claim(reward, generation) }
      .invokeOnCompletion { if (currentClaim.get() == claimId) _claiming.value = false }
    return true
  }

  /**
   * Retry on the snack of [failed] (AND-1009). @return false when nothing was sent: the account
   * changed since (the snack outlived it) or a claim is already on its way.
   */
  fun retry(failed: SignInBonusNotice.Failed): Boolean =
    failed.generation == accountGeneration.get() && claimReward(failed.reward)

  private suspend fun claim(reward: PendingPaEReward, generation: Int) {
    // A refused bonus is not asked for again while the refusal holds.
    if (isRefused()) {
      _rewardState.value = RewardState.Refused
      bonusEvents.bonusRefusedOnPhone()
      return
    }
    // The backend judges the phone as the bonus is claimed, with its latest report (AND-960).
    // It suspends: this (main) thread is not blocked.
    deviceReport.sendBeforeAction()
    // Register the sign in reward claim as a Play & Earn event. No Play Integrity token, by
    // product decision (AND-969): the bonus is most of the activity and would spend the shared
    // daily quota of tokens. The backend treats a missing token as unknown.
    val result = eventsRepository.submitEvent(
      eventType = EventType.FIRST_SIGN_IN,
      integrity = null,
    ).also {
      // AND-1003: one result per request sent, whichever surface claimed.
      bonusEvents.bonusEnded(it.exceptionOrNull())
    }
    // An answer for the account that has since signed out or in is not this one's: it changes
    // nothing and says nothing (AND-1009: a collected bonus did end the next account's offer).
    if (generation != accountGeneration.get()) return
    result.onSuccess {
      // Claiming grants units on the backend — refresh the toolbar balance.
      walletUnitsRefresher.invalidate()
      _rewardState.value = RewardState.Claimed
      _claimSuccessEvent.emit(reward)
      // The first reward starts the first-redeem wait (plan §3.5): the status is asked again.
      accountRestriction.reload()
    }.onFailure { error -> onFailed(error, reward, generation) }
  }

  /**
   * Every failure says something (AND-1009). 409: the backend already granted this reward (stale
   * local state) — sync to Claimed so every offer surface hides, but without the success dialog.
   * A refusal with a code is told by its own snack ([refusedEvent]): a refusal that blocks Play &
   * Earn (AND-953) or the device limit (AND-964) ends the offer, as retrying cannot help; a VPN
   * (AND-964) keeps it: off, the next tap goes through. Anything else keeps the offer: a 403 with
   * no code (or a code this app does not tell) is "not available", and a network or server error
   * offers a retry.
   */
  private suspend fun onFailed(error: Throwable, reward: PendingPaEReward, generation: Int) {
    if (error is EventAlreadySubmittedException) {
      _rewardState.value = RewardState.Claimed
      _notice.emit(SignInBonusNotice.AlreadyCollected)
      return
    }
    val code = error.toPaERefusal()?.code
    if (code != null && onRefused(code, generation)) return
    // The account may have changed while a refusal was written: then it says nothing.
    if (generation != accountGeneration.get()) return
    _notice.emit(
      if (code != null || error is EventForbiddenException) {
        SignInBonusNotice.NotAvailable
      } else {
        SignInBonusNotice.Failed(reward, generation)
      }
    )
  }

  /**
   * @return true when the refusal snack tells [code]; false for a code it does not tell (a limit,
   * e.g. too many attempts: claimable, like any failure) and when the account changed meanwhile.
   */
  private suspend fun onRefused(code: PaERefusalCode, generation: Int): Boolean {
    val told = when {
      // Told, but the offer stays: with the VPN off, the next tap goes through. The network
      // limit (AND-1007) is for today only: told, and offered again.
      code == PaERefusalCode.VPN_NOT_ALLOWED -> true
      code == PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT -> true
      code == PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT ->
        endBonus(generation) { bonusRefusal.recordDeviceLimit() }

      code.blocksPlay -> endBonus(generation) { bonusRefusal.record() }
      else -> false
    }
    if (told) _refusedEvent.emit(code)
    return told
  }

  /**
   * Ends the bonus and remembers why with [remember].
   * @return false when the account changed while it was written: the refusal was the last
   * account's, and that change may have cleared the store before this write landed, so it is
   * cleared again and nothing is told.
   */
  private suspend fun endBonus(generation: Int, remember: suspend () -> Unit): Boolean {
    _rewardState.value = RewardState.Refused
    // Not remembered: the offer still ends for this session.
    softly("remember the sign-in bonus refusal", Unit) { remember() }
    if (generation == accountGeneration.get()) return true
    softly("forget the sign-in bonus refusal", Unit) { bonusRefusal.clear() }
    return false
  }

  // A store that cannot be read refuses nothing: the bonus is offered and asked for as before.
  private suspend fun isRefused(): Boolean =
    softly("read the sign-in bonus refusal", false) { bonusRefusal.isRefused() }

  // The refusal store is a convenience: when it fails, the claim flow goes on as without it.
  private suspend fun <T> softly(what: String, fallback: T, block: suspend () -> T): T = try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "Couldn't $what")
    fallback
  }
}

// Reads the `event_type` argument of an event mission, mapping it to a known EventType (or null).
private fun PaEMission.eventType(): EventType? =
  arguments.get("event_type")
    ?.takeIf { !it.isJsonNull }
    ?.asString
    ?.let { runCatching { EventType.valueOf(it) }.getOrNull() }
