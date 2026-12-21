package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.play_and_earn.exchange.domain.UNITS_EXCHANGE_THRESHOLD
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.drawables.backgrounds.getExchangeSuccessBackground
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.home.rememberRewardsDestination
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberShownOnce
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.paEBlockedShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGate
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.iconRes
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.rememberPreferredPaEReward
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.REDEEM_AMOUNT
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceTryAgain
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiStateProvider
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberRedeemRewardAmount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceTryAgain
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsExchangeThreshold
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import java.math.BigDecimal
import java.math.RoundingMode

const val redeemRewardRoute = "redeemReward"

/** The amount as the redeem flow writes it, e.g. "$5.00". */
internal fun formattedRedeemAmount(amount: BigDecimal): String =
  "$${amount.setScale(2, RoundingMode.HALF_UP).toPlainString()}"

/**
 * How many units are still missing to redeem; zero when there are enough. This screen and Level
 * Up's card, which opens it, must agree, so both count with this.
 */
internal fun unitsToRedeem(availableUnits: Long, targetUnits: Long): Long =
  (targetUnits - availableUnits).coerceAtLeast(0L)

fun redeemRewardScreen(
  navigateToPickReward: (String) -> Unit,
) = ScreenData.withAnalytics(
  route = redeemRewardRoute,
  screenAnalyticsName = "RedeemReward",
) { _, navigate, navigateBack ->
  // AND-951: a restricted account sees the restricted screen instead, with the back arrow this
  // screen draws for itself.
  PaERestrictedGate(navigateBack = navigateBack) {
    val rewardType = rememberPreferredPaEReward()
    val uiState = rememberUnitsBalanceUiState()
    val vpnTryAgain = rememberUnitsBalanceTryAgain()
    val rewardsDestination = rememberRewardsDestination()
    val paeAnalytics = rememberPaEAnalytics()

    // Once per visit: not again after a rotation (AND-1003).
    rememberShownOnce { paeAnalytics.sendPaEBalanceScreenShown() }

    RedeemRewardScreen(
      rewardType = rewardType,
      uiState = uiState,
      targetUnits = rememberUnitsExchangeThreshold(),
      // AND-1011: the client config's amount, or the constant (P6). Level Up's card shows the same.
      redeemAmount = rememberRedeemRewardAmount(),
      navigateBack = navigateBack,
      onRedeem = {
        paeAnalytics.sendPaERedeemClick()
        navigateToPickReward(it)
      },
      onEarnMore = {
        paeAnalytics.sendPaERedeemEarnMoreClick()
        navigate(rewardsDestination)
      },
      vpnTryAgain = vpnTryAgain,
    )
  }
}

@Composable
fun RedeemRewardScreen(
  rewardType: PaERewardType,
  uiState: UnitsBalanceUiState,
  targetUnits: Long,
  redeemAmount: BigDecimal,
  navigateBack: () -> Unit,
  onRedeem: (String) -> Unit,
  onEarnMore: () -> Unit,
  vpnTryAgain: UnitsBalanceTryAgain? = null,
) {
  ExchangeFlowBackground {
    Column(modifier = Modifier.fillMaxSize()) {
      AppGamesTopBar(
        navigateBack = navigateBack,
        title = stringResource(R.string.play_and_earn_title),
        iconColor = Palette.Black,
        arrowColor = Palette.White,
      )

      when (uiState) {
        UnitsBalanceUiState.Loading -> LoadingContent()

        // Palette.White reads on this flow's own background; the error view's default does
        // not in Vanilla (same as the email screen).
        // AND-1007: refused for a VPN, the balance says so; Try again checks the phone first.
        is UnitsBalanceUiState.Error -> if (uiState.vpn) {
          PaEBlockedShownEvent(
            paEBlockedShown(
              PaEBlockedSurface.REDEEM,
              PaERefusalCode.VPN_NOT_ALLOWED,
              PaEBlockedMessage.Vpn,
            )
          )
          PaEBlockedView(
            message = PaEBlockedMessage.Vpn,
            units = null,
            tryAgain = vpnTryAgain?.state,
            onAction = { vpnTryAgain?.tryAgain?.invoke() ?: uiState.retry() },
            modifier = Modifier.verticalScroll(rememberScrollState()),
          )
        } else {
          GenericErrorView(
            onRetryClick = uiState.retry,
            contentColor = Palette.White,
          )
        }

        is UnitsBalanceUiState.Idle -> RedeemRewardContent(
          rewardType = rewardType,
          availableUnits = uiState.availableUnits,
          targetUnits = targetUnits,
          redeemAmount = redeemAmount,
          onRedeem = onRedeem,
          onEarnMore = onEarnMore,
        )
      }
    }
  }
}

@Composable
private fun LoadingContent() {
  Column(
    modifier = Modifier.fillMaxSize(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

@Composable
private fun RedeemRewardContent(
  rewardType: PaERewardType,
  availableUnits: Long,
  targetUnits: Long,
  redeemAmount: BigDecimal,
  onRedeem: (String) -> Unit,
  onEarnMore: () -> Unit,
) {
  val hasEnough = availableUnits >= targetUnits
  val unitsToGo = unitsToRedeem(availableUnits, targetUnits)
  val formattedRedeem = formattedRedeemAmount(redeemAmount)

  Column(modifier = Modifier.fillMaxSize()) {
    Spacer(modifier = Modifier.height(24.dp))

    Text(
      modifier = Modifier.align(Alignment.CenterHorizontally),
      text = stringResource(R.string.play_and_earn_exchange_your_balance_label),
      style = AGTypography.InputsL,
      color = Palette.White,
    )

    Spacer(modifier = Modifier.height(8.dp))

    UnitsHexagonHero(units = availableUnits, isComplete = hasEnough)

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .verticalScroll(rememberScrollState())
    ) {
      Spacer(modifier = Modifier.height(24.dp))

      RedeemOfferCard(
        rewardType = rewardType,
        formattedRedeem = formattedRedeem,
        costUnits = targetUnits,
        balanceAfter = (availableUnits - targetUnits).coerceAtLeast(0L),
        unitsToGo = unitsToGo,
        hasEnough = hasEnough,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp),
      )

      Spacer(modifier = Modifier.weight(1f))

      AccentButton(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 24.dp)
          .padding(bottom = 24.dp),
        title = if (hasEnough) {
          stringResource(R.string.play_and_earn_exchange_redeem_button, formattedRedeem)
        } else {
          stringResource(R.string.play_and_earn_earn_more_button)
        },
        enabled = true,
        onClick = { if (hasEnough) onRedeem(formattedRedeem) else onEarnMore() },
      )
    }
  }
}

@Composable
private fun UnitsHexagonHero(units: Long, isComplete: Boolean = false) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 64.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (isComplete) {
      Image(
        imageVector = getExchangeSuccessBackground(Palette.Yellow50),
        contentDescription = null,
        modifier = Modifier
          .size(0.dp)
          .wrapContentSize(unbounded = true),
        contentScale = ContentScale.Fit,
      )
    }
    Image(
      painter = painterResource(R.drawable.exchange_screen_icon),
      contentDescription = null,
      contentScale = ContentScale.Fit,
    )
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = units.toString(),
        style = AGTypography.Title.copy(fontSize = 35.sp),
        color = FixedColors.Dark, // on the fixed yellow hexagon
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.play_and_earn_exchange_units_label),
        style = AGTypography.Body.copy(fontSize = 14.sp),
        color = FixedColors.Dark,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun RedeemOfferCard(
  rewardType: PaERewardType,
  formattedRedeem: String,
  costUnits: Long,
  balanceAfter: Long,
  unitsToGo: Long,
  hasEnough: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .background(FixedColors.PaeExchangePurple.copy(alpha = 0.5f))
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Image(
        painter = painterResource(rewardType.iconRes),
        contentDescription = null,
        modifier = Modifier.size(40.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(
            R.string.play_and_earn_redeem_amount_in,
            formattedRedeem,
            rewardType.exchangeDisplayName,
          ),
          style = AGTypography.SubHeadingM,
          color = Palette.White,
        )
        Text(
          text = stringResource(R.string.play_and_earn_exchange_redeem_cost, costUnits),
          style = AGTypography.InputsM,
          color = Palette.White,
        )
      }
    }

    Divider(color = Palette.White.copy(alpha = 0.1f), thickness = 1.dp)

    if (hasEnough) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.play_and_earn_exchange_balance_after),
          style = AGTypography.InputsL,
          color = Palette.White,
        )
        Text(
          text = stringResource(R.string.play_and_earn_exchange_units_value, balanceAfter),
          style = AGTypography.InputsL,
          color = Palette.Yellow100,
        )
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.play_and_earn_exchange_not_enough_balance),
          style = AGTypography.InputsL,
          color = Palette.White,
        )
        Text(
          text = stringResource(R.string.play_and_earn_exchange_units_to_go, unitsToGo),
          style = AGTypography.InputsL,
          color = Palette.Yellow100,
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

@PreviewDark
@Composable
private fun RedeemRewardScreenPreview(
  @PreviewParameter(UnitsBalanceUiStateProvider::class) uiState: UnitsBalanceUiState.Idle,
) {
  RedeemRewardScreen(
    rewardType = PaERewardType.ROBUX,
    uiState = uiState,
    targetUnits = UNITS_EXCHANGE_THRESHOLD,
    redeemAmount = REDEEM_AMOUNT,
    navigateBack = {},
    onRedeem = {},
    onEarnMore = {},
  )
}
