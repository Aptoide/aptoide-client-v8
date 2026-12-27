package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.drawables.backgrounds.getBadgeGiftBackground
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.UnitsBadge
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.paeMoneyFirst
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHubEntry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.animations.PaEAnimatedGift
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.buildPlayAndEarnRewardsRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.canRedeemByUnits
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberRedeemRewardAmount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsExchangeThreshold
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn

/**
 * The top bar chip (AND-1011): a signed-in user's balance in units, with the gift once a reward
 * can be had; "Earn" for a guest, or "Earn $5" in the money arm of the AND-1035 test. A balance is
 * never in money there (a legal risk). Opens the hub. No chip while the balance is not known.
 */
@Composable
fun PlayAndEarnTopBarBadge(navigate: (String) -> Unit) {
  val shouldShowPlayAndEarn = rememberShouldShowPlayAndEarn()
  val (balance, _) = rememberPaEBalance()
  if (!shouldShowPlayAndEarn) return
  val reward = rememberRedeemRewardAmount()

  if (balance == PaEBalance.Guest) {
    // Only around the guest's chip: a signed-in user is not in the test.
    ExperimentSlot(
      experiment = paeMoneyFirst,
      surface = "top_bar",
      navigate = navigate,
    ) { arm, slotNavigate, seen ->
      PaEChipView(chip = paEChip(balance, arm, reward), navigate = slotNavigate, modifier = seen)
    }
  } else {
    PaEChipView(chip = paEChip(balance, paeMoneyFirst.control, reward), navigate = navigate)
  }
}

@Composable
private fun PaEChipView(
  chip: PaEChip?,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val paeAnalytics = rememberPaEAnalytics()
  val exchangeThreshold = rememberUnitsExchangeThreshold()
  if (chip == null) return

  val hasUnitsToExchange =
    chip is PaEChip.Balance && canRedeemByUnits(chip.units, exchangeThreshold)

  Row(
    modifier = modifier.clickable(
      role = Role.Button,
      onClick = {
        when (chip) {
          is PaEChip.Balance -> paeAnalytics.sendPaEActionBarBadgeClick()
          is PaEChip.Guest -> paeAnalytics.sendPaEActionBarGuestChipClick()
        }
        // AND-1011: the chip opens the hub, which tells the balance and the way to a reward.
        navigate(buildPlayAndEarnRewardsRoute(PaEHubEntry.CHIP))
      }
    ),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    UnitsBadge(
      when (chip) {
        is PaEChip.Balance -> chip.units.toString()
        is PaEChip.Guest -> chip.amount
          ?.let { stringResource(R.string.play_and_earn_chip_earn_amount, it) }
          ?: stringResource(R.string.play_and_earn_chip_earn)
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
  PlayAndEarnTopBarBadge(navigate = {})
}
