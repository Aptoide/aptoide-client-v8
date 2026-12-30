package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEHowItWorks
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubInputs
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.text
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.theme.RewardBadgeShape
import java.math.BigDecimal

/**
 * The `steps` arm of a sign-in screen (AND-1039), with what it reads: the rate, the reward and
 * the welcome bonus, as the Rewards screen has them. They are read here and not by the screen,
 * so today's screen, the other arm, reads nothing new. The Google button is drawn with the
 * screen and never waits for them.
 *
 * @param title the screen's title: the slot of the title test.
 * @param pendingGame the name of the game the guest asked to install, on the sign-in before
 *   an install.
 */
@Composable
internal fun PaESignInStepsIdle(
  onSignInClick: () -> Unit,
  title: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  pendingGame: String? = null,
) {
  val (inputs, refresh) = rememberPaEHubInputs()
  // As on the Rewards screen: the bonus and the rate, asked again if they are not known.
  LaunchedEffect(Unit) { refresh() }
  PaESignInSteps(
    info = paESignInInfo(
      pendingGame = pendingGame,
      bonusUnits = inputs.bonusUnits,
      rate = inputs.rate,
      configuredReward = inputs.configuredReward,
    ),
    threshold = inputs.threshold,
    onSignInClick = onSignInClick,
    title = title,
    modifier = modifier,
  )
}

/**
 * The `steps` sign-in screen, in three parts spread evenly over the screen's height: the coin
 * with the title and the welcome bonus, the three steps to a reward, and the Google button with
 * a line on why Google. It scrolls when it does not fit, on a small screen or with a large font.
 */
@Composable
internal fun PaESignInSteps(
  info: PaESignInInfo,
  threshold: Long,
  onSignInClick: () -> Unit,
  title: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  val composition by rememberLottieComposition(
    LottieCompositionSpec.RawRes(R.raw.play_and_earn_login_animation)
  )
  val progress by animateLottieCompositionAsState(
    composition = composition,
    iterations = LottieConstants.IterateForever
  )

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        // At least the screen's height, so the parts spread over it; more, and it scrolls.
        .heightIn(min = maxHeight)
        .padding(vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceEvenly,
    ) {
      Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        LottieAnimation(
          composition = composition,
          progress = { progress },
          modifier = Modifier.size(COIN_SIZE),
          contentScale = ContentScale.Fit,
        )

        title()

        info.bonus?.let { bonus ->
          Text(
            text = stringResource(R.string.play_and_earn_sign_in_bonus_chip, bonus.text()),
            style = AGTypography.InputsL,
            // Dark on yellow in both themes: Palette.Black would turn white in vanilla light.
            color = FixedColors.Dark,
            textAlign = TextAlign.Center,
            modifier = Modifier
              .background(Palette.Yellow100, RewardBadgeShape)
              .padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      }

      PaEHowItWorks(
        threshold = threshold,
        reward = info.reward,
        modifier = Modifier.padding(vertical = 16.dp),
        firstStep = info.game
          ?.let { stringResource(R.string.play_and_earn_sign_in_step_install_game, it) },
        showTitle = false,
      )

      Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Image(
          painter = painterResource(R.drawable.google_sign_in_button),
          contentDescription = stringResource(R.string.play_and_earn_hub_sign_in_button),
          modifier = Modifier
            .height(GOOGLE_BUTTON_HEIGHT)
            .clickable(role = Role.Button, onClick = onSignInClick),
          contentScale = ContentScale.FillHeight,
        )

        Text(
          text = stringResource(R.string.play_and_earn_sign_in_trust_line),
          style = AGTypography.InputsXSRegular,
          color = Palette.GreyLight,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

private val COIN_SIZE = 160.dp
private val GOOGLE_BUTTON_HEIGHT = 48.dp

@Composable
private fun PreviewTitle(text: Int) {
  Text(
    text = stringResource(text),
    style = AGTypography.Title,
    color = Palette.Yellow100,
  )
}

@Preview
@Composable
private fun PaESignInStepsStartPreview() {
  PaESignInSteps(
    info = PaESignInInfo(
      bonus = PaEValue.Money(BigDecimal("0.50")),
      game = null,
      reward = BigDecimal("5.00"),
    ),
    threshold = 500,
    onSignInClick = {},
    title = { PreviewTitle(R.string.play_and_earn_level_up_rewards_title) },
  )
}

@Preview
@Composable
private fun PaESignInStepsInstallPreview() {
  PaESignInSteps(
    info = PaESignInInfo(bonus = PaEValue.Units(50), game = "Dice Roll", reward = null),
    threshold = 500,
    onSignInClick = {},
    title = { PreviewTitle(R.string.play_and_earn_install_sign_in_title) },
  )
}
