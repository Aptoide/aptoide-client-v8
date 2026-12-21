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
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.animations.PaEAnimatedGift
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEChip
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.canRedeemByUnits
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsExchangeThreshold
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn

/**
 * The top bar chip (AND-1011): a signed-in user's balance in units, with the gift once a reward
 * can be had; "Earn" for a guest. Never money (a legal risk there). Opens the hub. No chip while
 * the balance is not known.
 */
@Composable
fun PlayAndEarnTopBarBadge(onClick: () -> Unit) {
  val shouldShowPlayAndEarn = rememberShouldShowPlayAndEarn()
  val paeAnalytics = rememberPaEAnalytics()
  val (balance, _) = rememberPaEBalance()
  val exchangeThreshold = rememberUnitsExchangeThreshold()
  if (!shouldShowPlayAndEarn) return
  val chip = paEChip(balance) ?: return

  val hasUnitsToExchange =
    chip is PaEChip.Balance && canRedeemByUnits(chip.units, exchangeThreshold)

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
        is PaEChip.Balance -> chip.units.toString()
        PaEChip.Guest -> stringResource(R.string.play_and_earn_chip_earn)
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
