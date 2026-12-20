package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import androidx.lifecycle.ViewModel
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class SignInRewardViewModel @Inject constructor(
  private val signInRewardRepository: SignInRewardRepository,
) : ViewModel() {

  val rewardState: StateFlow<RewardState> = signInRewardRepository.rewardState

  val claimSuccessEvent: SharedFlow<PendingPaEReward> = signInRewardRepository.claimSuccessEvent

  val refusedEvent: SharedFlow<PaERefusalCode> = signInRewardRepository.refusedEvent

  /** How a claim ended when it was neither collected nor refused with a code (AND-1009). */
  val notice: SharedFlow<SignInBonusNotice> = signInRewardRepository.notice

  /** True while a claim is on its way: the card shows progress (AND-1009). */
  val claiming: StateFlow<Boolean> = signInRewardRepository.claiming

  // Reward types whose games-feed impression has already been logged, so recomposition / LazyRow
  // item re-entry doesn't re-fire the `shown` event for the same card.
  private val shownLogged = mutableSetOf<PaERewardType>()

  fun claim(reward: PendingPaEReward) {
    signInRewardRepository.claimReward(reward)
  }

  /** @return true when the retry was sent (AND-1009). */
  fun retry(failed: SignInBonusNotice.Failed): Boolean = signInRewardRepository.retry(failed)

  /** Retries the mission fetch if the reward state is still unresolved (no-op otherwise). */
  fun refresh() {
    signInRewardRepository.refresh()
  }

  /** Runs [log] only the first time the card for [rewardType] is shown this session. */
  fun onRewardCardShown(rewardType: PaERewardType, log: () -> Unit) {
    if (shownLogged.add(rewardType)) log()
  }
}
