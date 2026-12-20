package com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedBox
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedLayout
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.toPluralCount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

/**
 * Shown instead of a Play & Earn screen to an account the backend restricted for fraud
 * (AND-951): the rewards are on hold (AND-1007), the app is not. It has no button: its text
 * sends the user to Support in Settings.
 *
 * It paints its own background, the theme's screen colour ([Palette.Black]), and writes on it in
 * the theme's text colours ([Palette.White], [Palette.AccentText]): it replaces screens drawn on
 * the usual background, on the redeem flow's purple gradient and full-bleed, and reads the same
 * on each, in Aptoide Games and in both Vanilla themes. It fills what it is given: the whole
 * screen, or the height of its content inside a scrolling one (the game's Rewards tab).
 *
 * @param fullBleed it replaces a screen drawn behind the system bars: its content keeps clear of
 * them, its background does not.
 * @param scrollable it scrolls on its own (a full screen, so large fonts never clip the text);
 * false inside a parent that already scrolls.
 * @param navigateBack draws the app's back arrow above it, when non-null.
 */
@Composable
fun PaERestrictedView(
  modifier: Modifier = Modifier,
  fullBleed: Boolean = false,
  scrollable: Boolean = true,
  navigateBack: (() -> Unit)? = null,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .background(Palette.Black)
      .then(if (fullBleed) Modifier.systemBarsPadding() else Modifier)
  ) {
    navigateBack?.let { AppGamesTopBar(navigateBack = it, title = "") }
    if (scrollable) {
      // Centred while it fits, scrolling when it does not (small screens, large fonts).
      BoxWithConstraints(modifier = Modifier.weight(1f)) {
        RestrictedContent(
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
        )
      }
    } else {
      RestrictedContent()
    }
  }
}

@Composable
private fun RestrictedContent(modifier: Modifier = Modifier) {
  val units = (rememberUnitsBalanceUiState() as? UnitsBalanceUiState.Idle)?.availableUnits
  PaERestrictedHold(units = units, modifier = modifier)
}

/**
 * The hold itself (AND-1007, mock-up 7): the rewards are on hold, why (the generic sentence
 * until the backend says the reason, C4b), that the units are kept and every game can still be
 * installed and played. No button (decided 2026-11-30): the last line sends the user to Support
 * in Settings, whose form marks a restricted account's e-mail (AND-984).
 *
 * @param units the balance; while not known the line says the units are kept without a number.
 * @param onSeeHistory the "See your history" link (P10), once History exists (C8).
 */
@Composable
fun PaERestrictedHold(
  units: Long?,
  modifier: Modifier = Modifier,
  onSeeHistory: (() -> Unit)? = null,
) {
  PaEBlockedLayout(
    title = stringResource(R.string.play_and_earn_hold_title),
    body = stringResource(R.string.play_and_earn_hold_generic_body),
    support = stringResource(R.string.play_and_earn_hold_support),
    modifier = modifier,
  ) {
    PaEBlockedBox {
      Text(
        text = units
          ?.let {
            pluralStringResource(R.plurals.play_and_earn_hold_units_kept, it.toPluralCount(), it)
          }
          ?: stringResource(R.string.play_and_earn_hold_units_kept_no_count),
        style = AGTypography.DescriptionGames,
        color = Palette.White,
      )
      Text(
        text = stringResource(R.string.play_and_earn_hold_can_still_play),
        style = AGTypography.DescriptionGames,
        color = Palette.White,
      )
    }
    onSeeHistory?.let {
      Text(
        text = stringResource(R.string.play_and_earn_hold_see_history),
        // A full touch target, the text centred in it.
        modifier = Modifier
          .clickable(role = Role.Button, onClick = it)
          .heightIn(min = 48.dp)
          .wrapContentHeight(),
        style = AGTypography.DescriptionGames,
        color = Palette.Primary,
        textDecoration = TextDecoration.Underline,
      )
    }
  }
}

@PreviewAll
@Composable
private fun PaERestrictedViewPreview() {
  AptoideTheme {
    PaERestrictedView(navigateBack = {})
  }
}
