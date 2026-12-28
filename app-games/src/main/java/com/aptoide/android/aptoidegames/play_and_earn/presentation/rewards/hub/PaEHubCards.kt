package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.SecondaryOutlinedButton
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaERedeemBlockedBy
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgainState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.toPluralCount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEProgressIndicator
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.formatLimitEnd
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoney
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.PaEStageCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** A value as the hub says it: "$3.10", or "310 units". */
@Composable
fun PaEValue.text(): String = when (this) {
  is PaEValue.Money -> formatMoney(amount)
  is PaEValue.Units ->
    pluralStringResource(R.plurals.play_and_earn_hub_units, units.toPluralCount(), units)
}

@Composable
private fun PaEUnitsPerMoney.text(): String =
  stringResource(R.string.play_and_earn_hub_units_per_money, units, money)

/** The frame every top card of the hub is drawn in. */
@Composable
internal fun PaEHubCardFrame(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier = modifier
      .padding(horizontal = 16.dp)
      .fillMaxWidth()
      .clip(PaEStageCardShape)
      .background(Palette.GreyDark)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    content = content,
  )
}

/**
 * The hub's top card for a guest or a signed-in user (AND-1011).
 *
 * @param onRedeemClick told whether the button could be pressed, and what held it.
 * @param onHistoryClick the balance card's History button (AND-1012); null hides it (the switch
 * `pae_history_enabled` is off).
 * @param onBlockedAction a refused balance's button (AND-1026): Try again for a VPN, Update.
 * @param tryAgain the VPN's Try again check.
 */
@Composable
fun PaEHubCardView(
  card: PaEHubCard,
  now: Instant,
  onRetry: () -> Unit,
  onRedeemClick: (enabled: Boolean, blockedBy: PaERedeemBlockedBy) -> Unit,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
  onHistoryClick: (() -> Unit)? = null,
  onBlockedAction: (PaERefusalCode, PaEBlockedAction) -> Unit = { _, _ -> },
  tryAgain: PaETryAgainState? = null,
) {
  // AND-1024: a blocked balance card is told once per time it shows.
  paEHubBlockedShown(card)?.let { PaEBlockedShownEvent(it) }
  when (card) {
    is PaEHubCard.Guest -> PaESignInCardView(card, onSignInClick, modifier)
    PaEHubCard.BalanceLoading -> PaEHubCardFrame(modifier) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 120.dp),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = Palette.Primary)
      }
    }

    PaEHubCard.BalanceFailed -> PaEHubCardFrame(modifier) {
      Text(
        text = stringResource(R.string.play_and_earn_hub_balance_failed),
        style = AGTypography.InputsL,
        color = Palette.White,
      )
      PrimaryButton(
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth(),
        title = stringResource(R.string.play_and_earn_blocked_try_again_button),
      )
    }

    // The units are not known: the line says they are safe without a number.
    is PaEHubCard.BalanceRefused -> PaEHubCardFrame(modifier) {
      PaEBlockedView(
        message = paEHubBalanceMessage(card.code),
        units = null,
        tryAgain = tryAgain,
        onAction = { onBlockedAction(card.code, it) },
      )
    }

    is PaEHubCard.Balance ->
      PaEBalanceCardView(card, now, onRedeemClick, onHistoryClick, modifier)
  }
}

@Composable
private fun PaEBalanceCardView(
  card: PaEHubCard.Balance,
  now: Instant,
  onRedeemClick: (enabled: Boolean, blockedBy: PaERedeemBlockedBy) -> Unit,
  onHistoryClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  PaEHubCardFrame(modifier) {
    Row(
      verticalAlignment = Alignment.Bottom,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = card.headline.text(), style = AGTypography.Title, color = Palette.White)
      Text(
        text = stringResource(R.string.play_and_earn_hub_of_target, card.target.text()),
        style = AGTypography.InputsM,
        color = Palette.GreyLight,
        modifier = Modifier.padding(bottom = 2.dp),
      )
    }
    PaEProgressIndicator(progress = card.progress)
    Text(
      text = balanceDetails(card),
      style = AGTypography.DescriptionGames,
      color = Palette.GreyLight,
    )
    card.firstRedeemAt?.let { at ->
      val locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0]
        ?: Locale.getDefault()
      Text(
        text = stringResource(
          R.string.play_and_earn_hub_first_redeem_on,
          formatLimitEnd(at, now, ZoneId.systemDefault(), locale, timeOnlyToday = false),
        ),
        style = AGTypography.DescriptionGames,
        color = Palette.White,
      )
    }
    val redeem = card.redeem
    val title = when (redeem.label) {
      PaERedeemLabel.REDEEM -> R.string.play_and_earn_hub_redeem_button
      PaERedeemLabel.REDEEM_AT -> R.string.play_and_earn_hub_redeem_at_button
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      // A tap on the held button is told too (pae_hub_click_redeem enabled=no): the box takes the
      // taps a disabled button leaves.
      Box(
        modifier = Modifier
          .weight(1f)
          .clickable(enabled = !redeem.enabled, role = Role.Button) {
            onRedeemClick(false, redeem.blockedBy)
          }
          // Held: said as not available, though a tap is still told to the analytics.
          .then(if (redeem.enabled) Modifier else Modifier.semantics { disabled() }),
      ) {
        // The redeem flow's own colour (RedeemRewardScreen), not the brand's.
        AccentButton(
          onClick = { onRedeemClick(true, redeem.blockedBy) },
          modifier = Modifier.fillMaxWidth(),
          enabled = redeem.enabled,
          title = stringResource(title, redeem.reward.text()),
        )
      }
      // Beside Redeem, as in mock-up 1: History is there whatever the balance (AND-1012).
      onHistoryClick?.let {
        SecondaryOutlinedButton(
          onClick = it,
          title = stringResource(R.string.play_and_earn_history_button),
        )
      }
    }
  }
}

/** "310 units · 100 units = $1 · $1.90 to your reward", each part only when there is one. */
@Composable
private fun balanceDetails(card: PaEHubCard.Balance): String = listOfNotNull(
  // The headline says the units already when it is in units.
  PaEValue.Units(card.units).takeIf { card.headline is PaEValue.Money }?.text(),
  card.unitsPerMoney?.text(),
  card.toGo?.let { stringResource(R.string.play_and_earn_hub_to_your_reward, it.text()) },
).joinToString(separator = " · ")

@Composable
private fun PaESignInCardView(
  card: PaEHubCard.Guest,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  PaEHubCardFrame(modifier) {
    Text(
      text = when (val bonus = card.bonus) {
        // Named as the bonus: the guest's chip may promise a full reward, a larger amount.
        is PaEValue.Money ->
          stringResource(R.string.play_and_earn_hub_sign_in_welcome_bonus_title, bonus.text())
        is PaEValue.Units ->
          stringResource(R.string.play_and_earn_hub_sign_in_get_title, bonus.text())
        null -> stringResource(R.string.play_and_earn_hub_sign_in_start_title)
      },
      style = AGTypography.Title,
      color = Palette.White,
    )
    Text(
      text = card.unitsPerMoney
        ?.let { stringResource(R.string.play_and_earn_hub_sign_in_body, it.units, it.money) }
        ?: stringResource(R.string.play_and_earn_hub_sign_in_body_no_rate),
      style = AGTypography.DescriptionGames,
      color = Palette.GreyLight,
    )
    // As in the guest mock-up: the Play & Earn accent, like Redeem.
    AccentButton(
      onClick = onSignInClick,
      modifier = Modifier.fillMaxWidth(),
      title = stringResource(R.string.play_and_earn_hub_sign_in_button),
    )
  }
}

@Preview
@Composable
private fun PaEBalanceCardPreview() {
  PaEHubCardView(
    card = PaEHubCard.Balance(
      headline = PaEValue.Money(BigDecimal("3.10")),
      target = PaEValue.Money(BigDecimal("5.00")),
      progress = 0.62f,
      units = 310,
      unitsPerMoney = PaEUnitsPerMoney(100, "$1"),
      toGo = PaEValue.Units(190L),
      firstRedeemAt = Instant.now().plusSeconds(86_400),
      redeem = PaERedeemButton(
        enabled = false,
        label = PaERedeemLabel.REDEEM_AT,
        reward = PaEValue.Money(BigDecimal("5.00")),
        blockedBy = PaERedeemBlockedBy.UNITS,
      ),
      nextChangeAt = null,
    ),
    now = Instant.now(),
    onRetry = {},
    onRedeemClick = { _, _ -> },
    onSignInClick = {},
    onHistoryClick = {},
  )
}

@Preview
@Composable
private fun PaESignInCardPreview() {
  PaEHubCardView(
    card = PaEHubCard.Guest(
      bonus = PaEValue.Money(BigDecimal("0.50")),
      unitsPerMoney = PaEUnitsPerMoney(100, "$1"),
    ),
    now = Instant.now(),
    onRetry = {},
    onRedeemClick = { _, _ -> },
    onSignInClick = {},
  )
}
