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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionReason
import cm.aptoide.pt.extensions.PreviewAll
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedBox
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedLayout
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.toPluralCount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.formatLimitEnd
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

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
 * @param info why and until when, as the backend said (AND-1008); null for the generic hold.
 */
@Composable
fun PaERestrictedView(
  info: PaERestrictionInfo?,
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
          info = info,
          modifier = Modifier
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
        )
      }
    } else {
      RestrictedContent(info = info)
    }
  }
}

@Composable
private fun RestrictedContent(info: PaERestrictionInfo?, modifier: Modifier = Modifier) {
  val units = (rememberUnitsBalanceUiState() as? UnitsBalanceUiState.Idle)?.availableUnits
  PaERestrictedHold(units = units, info = info, modifier = modifier)
}

/**
 * The hold itself (AND-1007, mock-up 7): the rewards are on hold, why (the user's own reason
 * when the backend says it, AND-1008, else the generic sentence), until when, that the units are
 * kept and every game can still be installed and played. No button (decided 2026-11-30): the
 * last line sends the user to Support in Settings, whose form marks a restricted account's
 * e-mail (AND-984).
 *
 * @param units the balance; while not known the line says the units are kept without a number.
 * @param info why and until when ([paEHoldTextOf]); null for the generic hold, without an end.
 * @param onSeeHistory the "See your history" link (P10), once History exists (C8).
 */
@Composable
fun PaERestrictedHold(
  units: Long?,
  info: PaERestrictionInfo?,
  modifier: Modifier = Modifier,
  onSeeHistory: (() -> Unit)? = null,
) {
  // Read again every minute: an end that passes while the hold stays up (the backend not yet
  // lifted, a phone clock ahead) loses its "Until" line instead of naming a past time.
  val now by produceState(initialValue = Instant.now(), info) {
    while (true) {
      value = Instant.now()
      delay(NOW_TICK_MS)
    }
  }
  val text = paEHoldTextOf(info, now)
  PaEBlockedLayout(
    title = stringResource(R.string.play_and_earn_hold_title),
    body = stringResource(text.body),
    support = stringResource(R.string.play_and_earn_hold_support),
    modifier = modifier,
  ) {
    PaEBlockedBox {
      text.note?.let {
        Text(
          text = stringResource(it),
          style = AGTypography.DescriptionGames,
          color = Palette.White,
        )
      }
      holdEndLine(text.end, now)?.let {
        Text(
          text = it,
          style = AGTypography.DescriptionGames,
          color = Palette.White,
        )
      }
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
    onSeeHistory?.let { PaESeeHistoryLink(onClick = it) }
  }
}

/** The "See your history" link, under the hold and under a redeem being checked (AND-1025). */
@Composable
fun PaESeeHistoryLink(onClick: () -> Unit) {
  Text(
    text = stringResource(R.string.play_and_earn_hold_see_history),
    // A full touch target, the text centred in it.
    modifier = Modifier
      .clickable(role = Role.Button, onClick = onClick)
      .heightIn(min = 48.dp)
      .wrapContentHeight(),
    style = AGTypography.DescriptionGames,
    color = Palette.Primary,
    textDecoration = TextDecoration.Underline,
  )
}

private const val NOW_TICK_MS = 60_000L

/** "Until {date and time}", "This restriction is permanent." or nothing. */
@Composable
private fun holdEndLine(end: PaEHoldEnd, now: Instant): String? {
  val locale = LocalConfiguration.current.locales[0]
  return when (end) {
    PaEHoldEnd.None -> null
    PaEHoldEnd.Permanent -> stringResource(R.string.play_and_earn_hold_permanent)
    is PaEHoldEnd.Until -> stringResource(
      R.string.play_and_earn_hold_until,
      formatLimitEnd(end.endsAt, now, ZoneId.systemDefault(), locale, timeOnlyToday = false),
    )
  }
}

@PreviewAll
@Composable
private fun PaERestrictedViewPreview() {
  AptoideTheme {
    PaERestrictedView(info = null, navigateBack = {})
  }
}

@PreviewAll
@Composable
private fun PaERestrictedViewReasonPreview() {
  AptoideTheme {
    PaERestrictedHold(
      units = 1250,
      info = PaERestrictionInfo(
        reason = PaERestrictionReason.MULTIPLE_ACCOUNTS,
        endsAt = Instant.now().plus(Duration.ofDays(3)),
        permanent = false,
      ),
      modifier = Modifier.background(Palette.Black),
    )
  }
}

@PreviewAll
@Composable
private fun PaERestrictedViewPermanentPreview() {
  AptoideTheme {
    PaERestrictedHold(
      units = null,
      info = PaERestrictionInfo(PaERestrictionReason.MANUAL, endsAt = null, permanent = true),
      modifier = Modifier.background(Palette.Black),
    )
  }
}
