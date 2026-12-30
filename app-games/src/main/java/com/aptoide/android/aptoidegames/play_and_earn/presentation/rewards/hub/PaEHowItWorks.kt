package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoney
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.PaEStageCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import java.math.BigDecimal

/**
 * The hub's three steps (AND-1011). The last names the reward: "Swap 500 units for a $5.00
 * code", or, without a rate, the codes themselves (no money anywhere without one).
 *
 * @param reward the reward's amount; null without a rate.
 * @param firstStep the first step when it is not the general one: the sign-in screen names
 *   the game being installed (AND-1039).
 * @param showTitle false where the steps stand without their "How it works" title.
 */
@Composable
fun PaEHowItWorks(
  threshold: Long,
  reward: BigDecimal?,
  modifier: Modifier = Modifier,
  firstStep: String? = null,
  showTitle: Boolean = true,
) {
  val units = PaEValue.Units(threshold).text()
  val steps = listOf(
    firstStep ?: stringResource(R.string.play_and_earn_hub_how_install),
    stringResource(R.string.play_and_earn_hub_how_missions),
    reward
      ?.let { stringResource(R.string.play_and_earn_hub_how_swap, units, formatMoney(it)) }
      ?: stringResource(R.string.play_and_earn_hub_how_swap_no_rate, units),
  )
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (showTitle) {
      Text(
        text = stringResource(R.string.play_and_earn_how_it_works_title),
        style = AGTypography.InputsL,
        color = Palette.White,
      )
    }
    steps.forEachIndexed { index, step ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clip(PaEStageCardShape)
          .background(Palette.GreyDark)
          .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Plain yellow numbers, as in the mock-up; darkened in Vanilla light to stay readable.
        Text(
          text = "${index + 1}",
          modifier = Modifier.widthIn(min = 16.dp),
          style = AGTypography.Title,
          color = Palette.AccentText,
        )
        Text(text = step, style = AGTypography.DescriptionGames, color = Palette.White)
      }
    }
  }
}

@Preview
@Composable
private fun PaEHowItWorksPreview() {
  PaEHowItWorks(threshold = 500, reward = BigDecimal("5.00"))
}
