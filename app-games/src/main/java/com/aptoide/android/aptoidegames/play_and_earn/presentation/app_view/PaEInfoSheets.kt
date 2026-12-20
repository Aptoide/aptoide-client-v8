package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.play_and_earn.exchange.presentation.rememberExchangeRate
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/*
 * The two sheets of the game page (AND-1006, plan section 3.10): "Why new installs only?"
 * (mock-up 5b) and a mission's full text (mock-up 5c).
 */

/** What the mission sheet shows: the full title and description, never cut. */
data class PaEMissionSheetContent(
  val title: String,
  /** Null when the mission has none: the sheet shows title and reward only. */
  val description: String?,
  val units: Int,
)

fun missionSheetContent(mission: PaEMission) = PaEMissionSheetContent(
  title = mission.title,
  description = mission.description?.takeIf { it.isNotBlank() },
  units = mission.units,
)

/** "Why new installs only?", opened from the game page's "Why?". */
class PaEWhyNewInstallsSheet(private val appName: String) : BottomSheetContent {
  @Composable
  override fun Draw(dismiss: () -> Unit, navigate: (String) -> Unit) = PaEInfoSheet(
    title = stringResource(R.string.play_and_earn_why_new_installs_title),
    dismiss = dismiss,
  ) {
    SheetBody(stringResource(R.string.play_and_earn_why_new_installs_body, appName))
  }
}

/** A mission's full title, reward and description, opened from its row. */
class PaEMissionDetailSheet(private val content: PaEMissionSheetContent) : BottomSheetContent {
  @Composable
  override fun Draw(dismiss: () -> Unit, navigate: (String) -> Unit) = PaEInfoSheet(
    title = content.title,
    dismiss = dismiss,
  ) {
    Text(
      text = missionRewardText(content.units),
      style = AGTypography.InputsS,
      color = Palette.SecondaryAccentText,
      textAlign = TextAlign.End,
      modifier = Modifier.fillMaxWidth(),
    )
    content.description?.let { SheetBody(it) }
  }
}

/**
 * A sheet with a heading, a body that scrolls once the sheet reaches 80% of the screen, and
 * "Got it", which stays visible under the body.
 */
@Composable
private fun PaEInfoSheet(
  title: String,
  dismiss: () -> Unit,
  body: @Composable () -> Unit,
) {
  val maxHeight = (LocalConfiguration.current.screenHeightDp * MAX_SHEET_SHARE).dp
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(max = maxHeight)
      .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(24.dp),
  ) {
    Column(
      modifier = Modifier
        .weight(1f, fill = false)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = title,
        style = AGTypography.Title,
        color = Palette.White,
        modifier = Modifier.semantics { heading() },
      )
      body()
    }
    AccentButton(
      onClick = dismiss,
      title = stringResource(R.string.play_and_earn_sheet_got_it_button),
      modifier = Modifier
        .fillMaxWidth()
        .align(Alignment.CenterHorizontally),
    )
  }
}

@Composable
private fun SheetBody(text: String) =
  Text(text = text, style = AGTypography.DescriptionGames, color = Palette.White)

/**
 * A reward as the game page shows it: money then units ("$1.00 · 100 units"), or the units alone
 * when there is no rate.
 */
@Composable
fun missionRewardText(units: Int): String {
  val unitsText = pluralStringResource(R.plurals.play_and_earn_units_count, units, units)
  val money = rememberExchangeRate(units.toLong())?.takeIf { it.signum() > 0 }
    ?: return unitsText
  return stringResource(R.string.play_and_earn_reward_money_units, formatPaEMoney(money), unitsText)
}

private const val MAX_SHEET_SHARE = 0.8f
