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
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.CODE_NONE
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.CODE_OTHER
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.paeErrorCode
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
  /** @param retryAt when a limit ends ([ExchangeErrorKind.hasEnd]); null when unknown. */
  data class Error(
    val kind: ExchangeErrorKind,
    val retryAt: Instant? = null,
  ) : ExchangeEmailUiState
}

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
        exchangeResult(false, rewardType, paeErrorCode(error))
        _uiState.update { ExchangeEmailUiState.Error(kind, retryAt) }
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

/**
 * Whether the redeem's id is done with: the backend refused it for good without taking it, or
 * said the id belongs to other data. Any other failure may have redeemed (or still be
 * redeeming), so the id is kept and a retry replays it.
 *
 * A VPN refusal (AND-964) comes before anything is deducted, and the backend marks that redeem
 * failed: its id is done with too, so the retry once the VPN is off is a new redeem rather than
 * the replay of a failed one.
 */
private fun PaERefusal?.endsRequest(): Boolean = when (this?.code) {
  PaERefusalCode.REDEEM_LIMIT,
  PaERefusalCode.TOO_MANY_ATTEMPTS,
  PaERefusalCode.ACCOUNT_RESTRICTED,
  PaERefusalCode.VPN_NOT_ALLOWED,
  PaERefusalCode.REDEEM_REQUEST_MISMATCH -> true

  else -> false
}

/**
 * In progress and mismatch read as a generic error: Retry is the fix, with the same id while in
 * progress and a new one after a mismatch.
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
  else -> ExchangeErrorKind.Generic
}
