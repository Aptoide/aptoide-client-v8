package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.play_and_earn.exchange.domain.GetExchangeRateUseCase
import cm.aptoide.pt.play_and_earn.exchange.domain.UNITS_EXCHANGE_THRESHOLD
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPreferencesRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.RewardState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInRewardRepository
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.moneyMatchesReward
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rewardAmount
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/** What the hub's cards and the top bar chip are drawn from, besides the balance (AND-1011). */
data class PaEHubInputs(
  val rate: ExchangeRate?,
  val threshold: Long,
  val configuredReward: BigDecimal?,
  val firstRedeemAt: Instant?,
  val bonusUnits: Int?,
)

@HiltViewModel
class PaEHubViewModel @Inject constructor(
  private val getExchangeRateUseCase: GetExchangeRateUseCase,
  private val paEPreferencesRepository: PaEPreferencesRepository,
  private val accountRestriction: PaEAccountRestriction,
  private val signInRewardRepository: SignInRewardRepository,
  private val exceptionHandler: ExceptionHandler,
) : ViewModel() {

  // Kept for the process by the exchange repository: asked again only while it has none.
  private val rate = MutableStateFlow<ExchangeRate?>(null)
  private var rateJob: Job? = null

  val inputs: StateFlow<PaEHubInputs> = combine(
    rate,
    paEPreferencesRepository.observeRedeemUnitsAmount(),
    paEPreferencesRepository.observeRedeemRewardUsd(),
    accountRestriction.firstRedeemAt,
    signInRewardRepository.rewardState.map { (it as? RewardState.Unclaimed)?.reward?.units },
    ::PaEHubInputs,
  ).stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000L),
    initialValue = PaEHubInputs(
      rate = null,
      threshold = UNITS_EXCHANGE_THRESHOLD,
      configuredReward = null,
      firstRedeemAt = null,
      bonusUnits = null,
    ),
  )

  init {
    loadRate()
    reportMismatch()
  }

  /**
   * On each visit: the account's status again (the first-redeem time, at most once a minute
   * across the app), the bonus if it is still not known, and the rate if it could not be read.
   */
  fun refresh() {
    accountRestriction.refresh()
    signInRewardRepository.refresh()
    loadRate()
  }

  /** Asks the rate again if it could not be read; nothing once it has one. */
  fun loadRate() {
    if (rate.value != null || rateJob?.isActive == true) return
    rateJob = viewModelScope.launch {
      getExchangeRateUseCase().getOrNull()?.let { rate.value = it }
    }
  }

  /**
   * The threshold's money and the reward amount disagree (a config mistake): the hub shows
   * progress in units, and the team hears of it once per process.
   */
  private fun reportMismatch() {
    viewModelScope.launch {
      val rate = rate.filterNotNull().first()
      val threshold = paEPreferencesRepository.observeRedeemUnitsAmount().first()
      val reward = rewardAmount(paEPreferencesRepository.observeRedeemRewardUsd().first())
      if (moneyMatchesReward(threshold, rate, reward)) return@launch
      if (mismatchReported.compareAndSet(false, true)) {
        exceptionHandler.recordException(
          IllegalStateException(
            "P&E reward mismatch: $threshold units at ${rate.rate}/${rate.creditsAmount} " +
              "are not the reward $reward"
          )
        )
      }
    }
  }

  private companion object {
    val mismatchReported = AtomicBoolean(false)
  }
}

/** Asks the rate again where it is missing (the top bar chip, on each resume). */
@Composable
fun rememberPaEHubRateRetry(): () -> Unit = runPreviewable(
  preview = { {} },
  real = {
    val viewModel = hiltViewModel<PaEHubViewModel>()
    viewModel::loadRate
  }
)

/** The hub's inputs; the chip reads the same, so the two say the same amounts. */
@Composable
fun rememberPaEHubInputs(): Pair<PaEHubInputs, () -> Unit> = runPreviewable(
  preview = {
    PaEHubInputs(
      rate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 100),
      threshold = UNITS_EXCHANGE_THRESHOLD,
      configuredReward = null,
      firstRedeemAt = null,
      bonusUnits = 50,
    ) to {}
  },
  real = {
    val viewModel = hiltViewModel<PaEHubViewModel>()
    val inputs by viewModel.inputs.collectAsState()
    inputs to viewModel::refresh
  }
)
