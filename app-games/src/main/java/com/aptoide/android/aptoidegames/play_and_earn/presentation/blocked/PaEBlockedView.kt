package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaELargeTextButton
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaETextLink
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * A blocked Play & Earn screen (AND-1007): what happened, that the units are safe and what to
 * do, as [message] says. Drawn on the surface's own background, in the theme's text colours,
 * so it reads the same in Aptoide Games and in both Aptoide themes.
 *
 * @param units the balance, for "Your {n} units are safe."; null while not known, and the line
 * then says so without a number.
 * @param gameName the title's and the body's `%1$s`, for the texts that name the game.
 * @param tryAgain the state of the "Try again" check, when the action is
 *   [PaEBlockedAction.TRY_AGAIN].
 */
@Composable
fun PaEBlockedView(
  message: PaEBlockedMessage,
  units: Long?,
  onAction: (PaEBlockedAction) -> Unit,
  modifier: Modifier = Modifier,
  gameName: String? = null,
  tryAgain: PaETryAgainState? = null,
) {
  PaEBlockedLayout(
    title = blockedText(message.title, gameName),
    body = message.body?.let { blockedText(it, gameName) },
    support = message.support?.let { stringResource(it) },
    modifier = modifier,
  ) {
    if (message.unitsSafe || message.hint != null) {
      PaEBlockedBox {
        if (message.unitsSafe) {
          Text(
            text = paeUnitsSafeText(units),
            style = AGTypography.DescriptionGames.copy(fontWeight = FontWeight.Bold),
            color = Palette.White,
          )
        }
        message.hint?.let {
          Text(
            text = stringResource(it),
            style = AGTypography.DescriptionGames,
            color = Palette.White,
          )
        }
      }
    }
    message.action?.let { action ->
      PaELargeTextButton(
        title = stringResource(action.buttonText),
        onClick = { onAction(action) },
        enabled = action != PaEBlockedAction.TRY_AGAIN || tryAgain?.enabled != false,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    message.link?.let { link ->
      PaETextLink(text = stringResource(link.buttonText), onClick = { onAction(link) })
    }
    tryAgain?.lastResult?.noteText?.let {
      Text(
        text = stringResource(it),
        // Read out when it appears: it is the only answer a tap gets.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = AGTypography.DescriptionGames,
        color = Palette.AccentText,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun blockedText(@StringRes text: Int, gameName: String?): String =
  gameName?.let { stringResource(text, it) } ?: stringResource(text)

/** "Your {n} units are safe.", or without the number while the balance is not known. */
@Composable
fun paeUnitsSafeText(units: Long?): String = units
  ?.let { pluralStringResource(R.plurals.play_and_earn_blocked_units_safe, it.toPluralCount(), it) }
  ?: stringResource(R.string.play_and_earn_blocked_units_safe_no_count)

/** A count past what an Int holds picks the plural of a large number. */
internal fun Long.toPluralCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/**
 * The frame every blocked screen shares (mock-ups 6 and 7): a warning badge, the title, the
 * body, then [content] (the box, the button), and the small support line last.
 */
@Composable
internal fun PaEBlockedLayout(
  title: String,
  body: String?,
  support: String?,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Box(
      modifier = Modifier
        .size(64.dp)
        .background(Palette.GreyDark, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      // Text, not an icon: no new drawable for one glyph. Decoration only: TalkBack skips it.
      // AccentText, not Yellow100: yellow as text must stay readable on Vanilla light's grey.
      Text(
        text = "!",
        modifier = Modifier.clearAndSetSemantics {},
        style = AGTypography.Title,
        color = Palette.AccentText,
      )
    }
    Text(
      text = title,
      modifier = Modifier.semantics { heading() },
      style = AGTypography.Title,
      color = Palette.White,
      textAlign = TextAlign.Center,
    )
    body?.takeIf { it.isNotEmpty() }?.let {
      Text(
        text = it,
        style = AGTypography.DescriptionGames,
        color = Palette.White,
        textAlign = TextAlign.Center,
      )
    }
    content()
    support?.let {
      Text(
        text = it,
        style = AGTypography.SmallGames,
        color = Palette.GreyLight,
        textAlign = TextAlign.Center,
      )
    }
  }
}

/** The box under the body, for the units line and how to fix it. */
@Composable
internal fun PaEBlockedBox(content: @Composable ColumnScope.() -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Palette.GreyDark)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
  )
}

private val PaEBlockedAction.buttonText: Int
  get() = when (this) {
    PaEBlockedAction.TRY_AGAIN -> R.string.play_and_earn_blocked_try_again_button
    PaEBlockedAction.OTHER_GAMES -> R.string.play_and_earn_blocked_other_games_button
    PaEBlockedAction.UPDATE -> R.string.play_and_earn_blocked_update_button
    PaEBlockedAction.KEEP_EARNING ->
      R.string.play_and_earn_exchange_first_redeem_keep_earning_button

    PaEBlockedAction.SEE_HISTORY -> R.string.play_and_earn_hold_see_history
    PaEBlockedAction.WHY -> R.string.play_and_earn_blocked_why_link
  }

private val PaEVpnCheckResult.noteText: Int?
  get() = when (this) {
    PaEVpnCheckResult.OFF -> null
    PaEVpnCheckResult.STILL_ON -> R.string.play_and_earn_blocked_vpn_still_on
    PaEVpnCheckResult.UNKNOWN -> R.string.play_and_earn_blocked_check_failed
  }

@PreviewAll
@Composable
private fun PaEBlockedVpnPreview() {
  AptoideTheme {
    PaEBlockedView(
      message = PaEBlockedMessage.Vpn,
      units = 310,
      onAction = {},
      tryAgain = PaETryAgainState(lastResult = PaEVpnCheckResult.STILL_ON),
    )
  }
}
