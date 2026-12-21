package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.drawables.backgrounds.getBadgeGiftBackground
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.UnitsBadge
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.animations.PaEAnimatedGift
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubInputs
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubRateRetry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.text
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.canRedeemByUnits
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn

/**
 * The top bar chip (AND-1011): a signed-in user's balance, in money with a rate ("$3.10"), with
 * the gift once a reward can be had; a guest's "Earn $5" ("Earn rewards" without a rate). Opens
 * the hub. No chip while the balance is not known.
 */
@Composable
fun PlayAndEarnTopBarBadge(onClick: () -> Unit) {
  val shouldShowPlayAndEarn = rememberShouldShowPlayAndEarn()
  val paeAnalytics = rememberPaEAnalytics()
  val (balance, _) = rememberPaEBalance()
  val (inputs, _) = rememberPaEHubInputs()
  // The top bar's inputs live as long as the app: a rate that could not be read is asked again
  // each time the app comes to the front, so the chip does not stay in units for good.
  val retryRate = rememberPaEHubRateRetry()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { retryRate() }
  }
  if (!shouldShowPlayAndEarn) return
  val chip = paEChip(balance, inputs.threshold, inputs.rate, inputs.configuredReward) ?: return

  val hasUnitsToExchange = (balance as? PaEBalance.Loaded)
    ?.let { canRedeemByUnits(it.units, inputs.threshold) } == true

  Row(
    modifier = Modifier.clickable(
      role = Role.Button,
      onClick = {
        when (chip) {
          is PaEChip.Balance -> paeAnalytics.sendPaEActionBarBadgeClick()
          is PaEChip.Guest -> paeAnalytics.sendPaEActionBarGuestChipClick()
        }
        onClick()
      }
    ),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UnitsBadge(
      when (chip) {
        is PaEChip.Balance -> chip.value.text()
        is PaEChip.Guest -> chip.reward
          ?.let { stringResource(R.string.play_and_earn_chip_earn, it) }
          ?: stringResource(R.string.play_and_earn_chip_earn_rewards)
      }
    )

    if (hasUnitsToExchange) {
      Box(
        modifier = Modifier.offset(x = (-6).dp, y = (-4).dp),
        contentAlignment = Alignment.Center
      ) {
        Image(
          imageVector = getBadgeGiftBackground(),
          contentDescription = null
        )
        PaEAnimatedGift(
          modifier = Modifier.size(24.dp, 30.dp)
        )
      }
    }
  }
}

@Preview
@Composable
fun PlayAndEarnTopBarBadgePreview() {
  PlayAndEarnTopBarBadge(onClick = {})
}
