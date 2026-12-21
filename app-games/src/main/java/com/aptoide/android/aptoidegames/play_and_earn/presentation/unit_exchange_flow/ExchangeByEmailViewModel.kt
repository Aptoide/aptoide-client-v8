package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalReason
import cm.aptoide.pt.aptoide_network.play_and_earn.reportUnlessPaERefusal
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.exception_handler.runCatchingAndRecord
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeUnitsUseCase
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingRedeems
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaEIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.redeemRequestHash
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.tokenForAccount
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.CODE_NONE
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.CODE_OTHER
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.paeErrorCode
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgain
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgainState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.toRedeemType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

sealed interface ExchangeEmailUiState {
  data object Idle : ExchangeEmailUiState
  data object Loading : ExchangeEmailUiState
  data object Success : ExchangeEmailUiState
  /**
   * @param retryAt when a limit ends ([ExchangeErrorKind.hasEnd]); null when unknown.
   * @param code the refusal behind a kind that stands for several ([ExchangeErrorKind.Refused],
   * [ExchangeErrorKind.BeingChecked]), for its message and the analytics (AND-1026); null for
   * the others, whose kind already says it.
   */
  data class Error(
    val kind: ExchangeErrorKind,
    val retryAt: Instant? = null,
    val code: PaERefusalCode? = null,
  ) : ExchangeEmailUiState
}

/** The refusal behind the error on screen, if any: what a blocked view's tap is told with. */
val ExchangeEmailUiState.errorCode: PaERefusalCode?
  get() = (this as? ExchangeEmailUiState.Error)?.code

/**
 * What the user is told when a redeem fails (AND-952).
 * @param canRetry retrying can help: the others are final answers, and retrying a redeem whose
 * outcome is being checked would only put it under review.
 * @param hasEnd a limit that ends: the backend says when, and the message shows it.
 */
enum class ExchangeErrorKind(val canRetry: Boolean, val hasEnd: Boolean = false) {
  Generic(canRetry = true),
  Limit(canRetry = false, hasEnd = true),

  /**
   * The 24h wait after the account's first reward (AND-982): a redeem limit the backend names,
   * with a screen of its own that counts down to its end.
   */
  FirstRedeemWait(canRetry = false, hasEnd = true),
  TooManyAttempts(canRetry = false, hasEnd = true),
  BeingChecked(canRetry = false),
  Restricted(canRetry = false),

  /** The phone reports a VPN (AND-964): turned off, the same redeem goes through. */
  Vpn(canRetry = true),

  /**
   * A final refusal that is not about redeeming: the region, the phone, an old app, or a limit
   * of another kind (AND-1026). Its message is the refusal's own ([exchangeRefusedMessage]).
   */
  Refused(canRetry = false),
}

/**
 * Redeems units for a code sent by email. Each redeem carries a request id (AND-952), kept by
 * [PaEPendingRedeems] until the answer is final: the backend answers a repeated id once, so
 * sending a redeem again after a lost answer, even from a new screen, never redeems twice. The
 * email and reward of the last redeem stay in [SavedStateHandle] for [retry].
 */
@HiltViewModel
class ExchangeByEmailViewModel internal constructor(
  private val exchangeUnitsUseCase: ExchangeUnitsUseCase,
  private val exceptionHandler: ExceptionHandler,
  private val refreshWalletUnits: () -> Unit,
  private val pendingRedeems: PaEPendingRedeems,
  private val savedStateHandle: SavedStateHandle,
  private val deviceReport: PaEDeviceReport,
  private val walletAddress: suspend () -> String?,
  private val integrityTokens: PaEIntegrityTokens,
  private val exchangeResult: (success: Boolean, rewardType: PaERewardType, code: String) -> Unit,
  vpnCheck: PaEVpnCheck,
  private val blockedClicked: (PaEBlockedSurface, String?, PaEBlockedAction) -> Unit =
    { _, _, _ -> },
  blockedRetryEnded: (PaEBlockedSurface, String?, PaEBlockedRetryResult) -> Unit = { _, _, _ -> },
) : ViewModel() {

  @Inject
  constructor(
    exchangeUnitsUseCase: ExchangeUnitsUseCase,
    exceptionHandler: ExceptionHandler,
    walletUnitsRefresher: WalletUnitsRefresher,
    pendingRedeems: PaEPendingRedeems,
    savedStateHandle: SavedStateHandle,
    deviceReport: PaEDeviceReport,
    walletCoreDataSource: WalletCoreDataSource,
    integrityTokens: PaEIntegrityTokens,
    analytics: PaEAnalytics,
    vpnCheck: PaEVpnCheck,
  ) : this(
    exchangeUnitsUseCase = exchangeUnitsUseCase,
    exceptionHandler = exceptionHandler,
    refreshWalletUnits = walletUnitsRefresher::invalidate,
    pendingRedeems = pendingRedeems,
    savedStateHandle = savedStateHandle,
    deviceReport = deviceReport,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    integrityTokens = integrityTokens,
    exchangeResult = analytics::sendPaEExchangeResult,
    vpnCheck = vpnCheck,
    blockedClicked = analytics::sendPaEBlockedActionClick,
    blockedRetryEnded = analytics::sendPaEBlockedRetryResult,
  )

  private val _uiState = MutableStateFlow<ExchangeEmailUiState>(ExchangeEmailUiState.Idle)
  val uiState: StateFlow<ExchangeEmailUiState> = _uiState.asStateFlow()

  fun exchange(email: String, rewardType: PaERewardType) {
    // One request at a time: a second tap must not send the redeem twice.
    if (_uiState.value == ExchangeEmailUiState.Loading) return
    _uiState.update { ExchangeEmailUiState.Loading }
    savedStateHandle[KEY_EMAIL] = email
    savedStateHandle[KEY_REWARD_TYPE] = rewardType.name

    viewModelScope.launch { redeem(email, rewardType) }
  }

  fun retry() {
    val email = savedStateHandle.get<String>(KEY_EMAIL)
    val rewardType = savedStateHandle.get<String>(KEY_REWARD_TYPE)
      ?.let { runCatching { PaERewardType.valueOf(it) }.getOrNull() }
    if (email != null && rewardType != null) {
      exchange(email, rewardType)
    } else {
      _uiState.update { ExchangeEmailUiState.Idle }
    }
  }

  private val tryAgain = PaETryAgain(
    scope = viewModelScope,
    vpnCheck = vpnCheck,
    surface = PaEBlockedSurface.REDEEM,
    clicked = blockedClicked,
    ended = blockedRetryEnded,
  )

  /** The VPN error's "Try again" check (AND-1007). */
  val tryAgainState: StateFlow<PaETryAgainState> = tryAgain.state

  /**
   * "Try again" on a VPN error (AND-1007, T8): the redeem is sent again only once the phone no
   * longer reports a VPN. Sent with the VPN on it would be refused again, and every refused
   * redeem counts toward the ten attempts an hour.
   */
  fun tryAgainVpn() = tryAgain.tryAgain(PaERefusalCode.VPN_NOT_ALLOWED.name) { retry() }

  /** Keep earning on a limit (AND-1007), told as tapped; the screen navigates. */
  fun keepEarningClicked(kind: ExchangeErrorKind, code: PaERefusalCode? = null) =
    blockedActionClicked(kind, PaEBlockedAction.KEEP_EARNING, code)

  /** "See your history" on a redeem being checked (AND-1025), told as tapped. */
  fun seeHistoryClicked(code: PaERefusalCode? = null) =
    blockedActionClicked(ExchangeErrorKind.BeingChecked, PaEBlockedAction.SEE_HISTORY, code)

  /**
   * A tap on a blocked redeem's button or link, told as it happens; the screen acts. The code
   * is the one of the error on screen, passed by the screen when it carries one (AND-1026), else
   * the one its kind stands for.
   */
  fun blockedActionClicked(
    kind: ExchangeErrorKind,
    action: PaEBlockedAction,
    code: PaERefusalCode? = null,
  ) = blockedClicked(PaEBlockedSurface.REDEEM, (code ?: kind.refusalCode)?.name, action)

  // Clears the success state once the navigation to the success screen has been handled,
  // so returning to this screen doesn't re-trigger the navigation.
  fun resetState() {
    _uiState.update { ExchangeEmailUiState.Idle }
  }

  private suspend fun redeem(email: String, rewardType: PaERewardType) {
    val requestId = try {
      pendingRedeems.idFor(email, rewardType)
    } catch (e: IOException) {
      // The preferences could not be read or written: no id is safe to send.
      exceptionHandler.recordException(e)
      // Nothing was sent: a failure on the phone, not the network's.
      exchangeResult(false, rewardType, CODE_OTHER)
      _uiState.update { ExchangeEmailUiState.Error(ExchangeErrorKind.Generic) }
      return
    }

    // AND-960: the phone's report goes with a redeem, for the record. The backend does not
    // judge a redeem by it, so the redeem does not wait for it.
    viewModelScope.launch {
      runCatchingAndRecord(exceptionHandler) { deviceReport.sendBeforeAction() }
    }
    val integrity = integrityTokenFor(requestId)
    exchangeUnitsUseCase(email, rewardType.toRedeemType(), requestId, integrity).fold(
      onSuccess = {
        // The redeem went through: nothing after it may keep the screen from saying so.
        runCatchingAndRecord(exceptionHandler) { pendingRedeems.clear(requestId) }
        runCatchingAndRecord(exceptionHandler) { refreshWalletUnits() }
        // AND-1003: told here, once per redeem; the screen drawn again does not tell it again.
        exchangeResult(true, rewardType, CODE_NONE)
        _uiState.update { ExchangeEmailUiState.Success }
      },
      onFailure = { error ->
        // AND-950: a refusal is expected: logged, not reported as a crash.
        val refusal = reportUnlessPaERefusal(error, exceptionHandler::recordException)
        if (refusal.endsRequest()) {
          runCatchingAndRecord(exceptionHandler) { pendingRedeems.clear(requestId) }
        }
        val kind = refusal.toErrorKind()
        val retryAt = refusal?.retryAt?.takeIf { kind.hasEnd }
        val code = refusal?.code?.takeIf { kind.carriesCode }
        exchangeResult(false, rewardType, paeErrorCode(error))
        _uiState.update { ExchangeEmailUiState.Error(kind, retryAt, code) }
      }
    )
  }

  /**
   * AND-961: a new Play Integrity token for every redeem, a retry included (Google answers a
   * token once), bound to its request id. The screen is loading meanwhile, for 10 seconds at
   * most; without a token the redeem goes all the same.
   */
  private suspend fun integrityTokenFor(requestId: String): PaEIntegrityToken? =
    integrityTokens.tokenForAccount(walletAddress) { redeemRequestHash(it, requestId) }

  private companion object {
    const val KEY_EMAIL = "exchange_email"
    const val KEY_REWARD_TYPE = "exchange_reward_type"
  }
}

/** The refusal behind a limit, for the analytics. */
internal val ExchangeErrorKind.refusalCode: PaERefusalCode?
  get() = when (this) {
    ExchangeErrorKind.Limit,
    ExchangeErrorKind.FirstRedeemWait -> PaERefusalCode.REDEEM_LIMIT

    ExchangeErrorKind.TooManyAttempts -> PaERefusalCode.TOO_MANY_ATTEMPTS
    ExchangeErrorKind.Vpn -> PaERefusalCode.VPN_NOT_ALLOWED
    ExchangeErrorKind.Restricted -> PaERefusalCode.ACCOUNT_RESTRICTED
    ExchangeErrorKind.Generic,
    ExchangeErrorKind.BeingChecked,
    ExchangeErrorKind.Refused -> null
  }

/** The kinds that stand for several refusals: their error carries which one (AND-1026). */
private val ExchangeErrorKind.carriesCode: Boolean
  get() = this == ExchangeErrorKind.Refused || this == ExchangeErrorKind.BeingChecked

/**
 * Whether the redeem's id is done with: the backend refused it for good without taking it, or
 * said the id belongs to other data. Any other failure may have redeemed (or still be
 * redeeming), so the id is kept and a retry replays it.
 *
 * A VPN refusal (AND-964) comes before anything is deducted, and the backend marks that redeem
 * failed: its id is done with too, so the retry once the VPN is off is a new redeem rather than
 * the replay of a failed one. So are the final refusals of AND-1026 (region, phone, update, the
 * other limits): after an update, say, the next redeem is a new one.
 */
private fun PaERefusal?.endsRequest(): Boolean = when (this?.code) {
  PaERefusalCode.REDEEM_LIMIT,
  PaERefusalCode.TOO_MANY_ATTEMPTS,
  PaERefusalCode.ACCOUNT_RESTRICTED,
  PaERefusalCode.VPN_NOT_ALLOWED,
  PaERefusalCode.REGION_NOT_SUPPORTED,
  PaERefusalCode.DEVICE_NOT_SUPPORTED,
  PaERefusalCode.UPDATE_REQUIRED,
  PaERefusalCode.INSTALL_LIMIT,
  PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT,
  PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT,
  PaERefusalCode.REDEEM_REQUEST_MISMATCH -> true

  else -> false
}

/**
 * In progress and mismatch read as a generic error: Retry is the fix, with the same id while in
 * progress and a new one after a mismatch. AND-1026: the refusals Retry cannot change (region,
 * phone, update, other limits) say their own reason instead.
 */
private fun PaERefusal?.toErrorKind(): ExchangeErrorKind = when (this?.code) {
  PaERefusalCode.REDEEM_LIMIT -> when (this?.reason) {
    PaERefusalReason.FIRST_REDEEM_WAIT -> ExchangeErrorKind.FirstRedeemWait
    null -> ExchangeErrorKind.Limit
  }

  PaERefusalCode.TOO_MANY_ATTEMPTS -> ExchangeErrorKind.TooManyAttempts
  PaERefusalCode.REDEEM_OUTCOME_UNKNOWN,
  PaERefusalCode.REDEEM_UNDER_REVIEW -> ExchangeErrorKind.BeingChecked

  PaERefusalCode.ACCOUNT_RESTRICTED -> ExchangeErrorKind.Restricted
  PaERefusalCode.VPN_NOT_ALLOWED -> ExchangeErrorKind.Vpn
  PaERefusalCode.REGION_NOT_SUPPORTED,
  PaERefusalCode.DEVICE_NOT_SUPPORTED,
  PaERefusalCode.UPDATE_REQUIRED,
  PaERefusalCode.INSTALL_LIMIT,
  PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT,
  PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT -> ExchangeErrorKind.Refused

  PaERefusalCode.REDEEM_IN_PROGRESS,
  PaERefusalCode.REDEEM_REQUEST_MISMATCH,
  null -> ExchangeErrorKind.Generic
}
