package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.campaigns.presentation.PaEBundlesUiState
import cm.aptoide.pt.campaigns.presentation.rememberPaEBundles
import cm.aptoide.pt.extensions.toAnnotatedString
import com.aptoide.android.aptoidegames.AppIconImage
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEPendingInstallHolder.PendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PAE_DEFAULT_REWARD_AMOUNT
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.featureGraphicRes
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubInputs
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.text
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoney
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.PaEStageCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.theme.RewardBadgeShape
import java.math.BigDecimal

/**
 * The `prizes` arm of a sign-in screen (AND-1039), with what it reads: the rate and the welcome
 * bonus as the Rewards screen has them, and the games that pay. The games are asked for here and
 * not by the screen, so today's screen, the other arm, asks for nothing new. They are asked once
 * per visit; the Google button is drawn with the screen and never waits for them.
 *
 * @param pending the install the guest asked for, on [PaESignInVariant.INSTALL].
 * @param bonusAmount the amount the [PaESignInVariant.BONUS] sentence names, written as today.
 * @param title the screen's title, the slot of the title test; null on the screen with none.
 */
@Composable
internal fun PaESignInPrizesIdle(
  variant: PaESignInVariant,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
  pending: PendingInstall? = null,
  bonusAmount: String = PAE_DEFAULT_REWARD_AMOUNT,
  title: (@Composable () -> Unit)? = null,
) {
  val (inputs, refresh) = rememberPaEHubInputs()
  // As on the Rewards screen: the bonus and the rate, asked again if they are not known.
  LaunchedEffect(Unit) { refresh() }
  val apps = when (val games = rememberPaEBundles().first) {
    is PaEBundlesUiState.Idle -> games.bundles.trending?.apps.orEmpty()
    PaEBundlesUiState.Loading -> null
    PaEBundlesUiState.Empty, PaEBundlesUiState.NoConnection, PaEBundlesUiState.Error -> emptyList()
  }
  PaESignInPrizes(
    info = paESignInInfo(variant, apps, pending, inputs.bonusUnits, inputs.rate),
    onSignInClick = onSignInClick,
    modifier = modifier,
    bonusAmount = bonusAmount,
    title = title,
  )
}

/**
 * The `prizes` sign-in screen: the reward codes, games that pay, the title, the welcome bonus,
 * a sentence, the Google button and a line on why Google. It scrolls, for a small screen or a
 * large font, and is sized so the button needs no scrolling on an ordinary phone.
 */
@Composable
internal fun PaESignInPrizes(
  info: PaESignInInfo,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
  bonusAmount: String = PAE_DEFAULT_REWARD_AMOUNT,
  title: (@Composable () -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          Brush.verticalGradient(
            listOf(Palette.Secondary.copy(alpha = 0.35f), Palette.Secondary.copy(alpha = 0f))
          )
        )
        .padding(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RewardTile(PaERewardType.ROBUX, R.string.play_and_earn_history_reward_robux)
        RewardTile(PaERewardType.DIAMONDS, R.string.play_and_earn_history_reward_free_fire)
      }
      // Its place is kept while the games load, so they push nothing when they arrive.
      if (info.showGamesRow) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = GAMES_ROW_HEIGHT),
          horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.Top,
        ) {
          info.games.forEach { GameItem(it) }
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      title?.invoke()

      info.bonus?.let { bonus ->
        Text(
          text = stringResource(R.string.play_and_earn_sign_in_bonus_chip, bonus.text()),
          style = AGTypography.BodyBold,
          // Dark on yellow in both themes: Palette.Black would turn white in vanilla light.
          color = FixedColors.Dark,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .background(Palette.Yellow100, RewardBadgeShape)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        )
      }

      when (val body = info.body) {
        is PaESignInBody.Rewards -> Sentence(
          body.unitsPerMoney
            ?.let { stringResource(R.string.play_and_earn_hub_sign_in_body, it.units, it.money) }
            ?: stringResource(R.string.play_and_earn_hub_sign_in_body_no_rate)
        )

        is PaESignInBody.Install -> Sentence(
          if (body.appName.isNullOrBlank()) {
            stringResource(R.string.play_and_earn_install_sign_in_body_generic)
          } else {
            stringResource(R.string.play_and_earn_install_sign_in_body, body.appName)
          }
        )

        PaESignInBody.Bonus -> Text(
          text = stringResource(R.string.play_and_earn_sign_in_reward_body, bonusAmount)
            // AccentText, not Yellow100: yellow on vanilla's light background cannot be read.
            .toAnnotatedString(SpanStyle(color = Palette.AccentText)),
          style = AGTypography.SubHeadingM,
          color = Palette.White,
          textAlign = TextAlign.Center,
        )
      }

      Image(
        painter = painterResource(R.drawable.google_sign_in_button),
        contentDescription = stringResource(R.string.play_and_earn_hub_sign_in_button),
        modifier = Modifier
          .padding(top = 8.dp)
          .clickable(role = Role.Button, onClick = onSignInClick),
        contentScale = ContentScale.Fit,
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

@Composable
private fun Sentence(text: String) {
  Text(
    text = text,
    style = AGTypography.DescriptionGames,
    color = Palette.White,
    textAlign = TextAlign.Center,
  )
}

/** One of the two rewards: its picture, named on a scrim so the name reads on any picture. */
@Composable
private fun RowScope.RewardTile(type: PaERewardType, @StringRes label: Int) {
  Box(
    modifier = Modifier
      .weight(1f)
      .height(REWARD_TILE_HEIGHT)
      .clip(PaEStageCardShape),
    contentAlignment = Alignment.BottomCenter,
  ) {
    Image(
      painter = painterResource(type.featureGraphicRes),
      contentDescription = null,
      modifier = Modifier.fillMaxSize(),
      contentScale = ContentScale.Crop,
    )
    Text(
      text = stringResource(label),
      style = AGTypography.InputsXS,
      // On a scrim over a picture: must not invert with the theme.
      color = FixedColors.White,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier
        .fillMaxWidth()
        .background(FixedColors.Scrim.copy(alpha = 0.62f))
        .padding(horizontal = 6.dp, vertical = 4.dp),
    )
  }
}

/**
 * A game that pays: its icon and what it pays at most. Nothing here can be tapped, and it is
 * no app card, so the icon has no AppCoins gift over it. The badge is the amount alone, written
 * as the bonus chip writes it: "Earn {amount}" does not fit under an icon in most languages
 * when there are four games.
 */
@Composable
private fun RowScope.GameItem(game: PaESignInGame) {
  Column(
    modifier = Modifier
      .weight(1f, fill = false)
      .widthIn(max = 84.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    AppIconImage(
      modifier = Modifier.size(GAME_ICON_SIZE),
      data = game.icon,
      contentDescription = game.name,
    )
    game.amount?.let { amount ->
      Text(
        text = formatMoney(amount),
        style = AGTypography.InputsXS,
        // Dark on yellow in both themes: Palette.Black would turn white in vanilla light.
        color = FixedColors.Dark,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
          .background(Palette.Yellow100, RewardBadgeShape)
          .padding(horizontal = 5.dp, vertical = 2.dp),
      )
    }
  }
}

private val REWARD_TILE_HEIGHT = 80.dp
private val GAME_ICON_SIZE = 56.dp

// An icon and its badge, at the default font size.
private val GAMES_ROW_HEIGHT = 80.dp

private val previewGames = listOf("6.20", "4.50", "3.10").mapIndexed { index, amount ->
  PaESignInGame("game$index", "Game $index", icon = null, amount = BigDecimal(amount))
}

@Preview
@Composable
private fun PaESignInPrizesStartPreview() {
  PaESignInPrizes(
    info = PaESignInInfo(
      games = previewGames,
      showGamesRow = true,
      bonus = PaEValue.Money(BigDecimal("0.50")),
      body = PaESignInBody.Rewards(PaEUnitsPerMoney(100, "$1")),
    ),
    onSignInClick = {},
    title = {
      Text(
        text = stringResource(R.string.play_and_earn_level_up_rewards_title),
        style = AGTypography.Title,
        color = Palette.Yellow100,
      )
    },
  )
}

@Preview
@Composable
private fun PaESignInPrizesInstallPreview() {
  PaESignInPrizes(
    info = PaESignInInfo(
      games = listOf(PaESignInGame("dice", "Dice Roll", null, BigDecimal("10.68"))) + previewGames,
      showGamesRow = true,
      bonus = PaEValue.Units(50),
      body = PaESignInBody.Install("Dice Roll"),
    ),
    onSignInClick = {},
    title = {
      Text(
        text = stringResource(R.string.play_and_earn_install_sign_in_title),
        style = AGTypography.Title,
        color = Palette.Yellow100,
      )
    },
  )
}

@Preview
@Composable
private fun PaESignInPrizesBonusPreview() {
  PaESignInPrizes(
    info = PaESignInInfo(
      games = emptyList(),
      showGamesRow = false,
      bonus = null,
      body = PaESignInBody.Bonus,
    ),
    onSignInClick = {},
  )
}
