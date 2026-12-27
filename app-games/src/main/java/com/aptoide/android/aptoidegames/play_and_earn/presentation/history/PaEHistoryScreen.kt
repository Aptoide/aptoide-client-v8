package com.aptoide.android.aptoidegames.play_and_earn.presentation.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryRow
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.SelectableChips
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.toPluralCount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubInputs
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.formatLimitEnd
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsToMoney
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.ChipShape
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.PaEStageCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import java.time.Instant
import java.time.ZoneId

/**
 * The History screen (AND-1012), behind `pae_history_enabled`. Not wrapped in the restricted gate:
 * a restricted account reads its own history (P10) and cannot redeem from here.
 */
const val playAndEarnHistoryRoute = "playAndEarnHistory"

fun playAndEarnHistoryScreen() = ScreenData.withAnalytics(
  route = playAndEarnHistoryRoute,
  screenAnalyticsName = "PlayAndEarnHistory",
) { _, _, navigateBack ->
  PaEHistoryScreen(navigateBack = navigateBack)
}

@Composable
fun PaEHistoryScreen(navigateBack: () -> Unit) {
  val (state, retry, selectFilter) = rememberPaEHistory()
  val paeAnalytics = rememberPaEAnalytics()

  // Signed out (here, or in another screen while this one was behind): nothing to show. Closes
  // only once the screen is resumed: popping it while it is still coming back into view (back
  // from the screen where the user signed out) froze the transition half-faded.
  val currentNavigateBack by rememberUpdatedState(navigateBack)
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(state, lifecycle) {
    if (state == PaEHistoryUiState.SignedOut) lifecycle.withResumed { currentNavigateBack() }
  }
  // Once per visit, when the first request ends: not again after a Retry, an account change or a
  // rotation.
  var shownTold by rememberSaveable { mutableStateOf(false) }
  val shown = state.shownParams()
  LaunchedEffect(shown) {
    if (!shownTold && shown != null) {
      shownTold = true
      paeAnalytics.sendPaEHistoryShown(shown.result, shown.earned, shown.redeemed)
    }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(Palette.Black)
  ) {
    AppGamesTopBar(navigateBack = navigateBack, title = "")
    PaEHistoryContent(
      state = state,
      onRetry = retry,
      onFilter = { if (selectFilter(it)) paeAnalytics.sendPaEHistoryFilter(it) },
    )
  }
}

@Composable
private fun PaEHistoryContent(
  state: PaEHistoryUiState,
  onRetry: () -> Unit,
  onFilter: (PaEHistoryFilter) -> Unit,
) {
  when (state) {
    PaEHistoryUiState.Loading, PaEHistoryUiState.SignedOut -> Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator(color = Palette.Primary)
    }

    PaEHistoryUiState.NotAvailable -> GenericErrorView(
      onRetryClick = onRetry,
      modifier = Modifier.fillMaxSize(),
      title = stringResource(R.string.play_and_earn_history_not_available),
      subtitle = null,
    )

    PaEHistoryUiState.Failed -> GenericErrorView(
      onRetryClick = onRetry,
      modifier = Modifier.fillMaxSize(),
    )

    PaEHistoryUiState.Empty -> PaEHistoryList(loaded = null, onFilter = onFilter)
    is PaEHistoryUiState.Loaded -> PaEHistoryList(loaded = state, onFilter = onFilter)
  }
}

/** @param loaded null when both lists are empty. */
@Composable
private fun PaEHistoryList(
  loaded: PaEHistoryUiState.Loaded?,
  onFilter: (PaEHistoryFilter) -> Unit,
) {
  val now = remember { Instant.now() }
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp)
      .padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = stringResource(R.string.play_and_earn_history_title),
      style = AGTypography.Title,
      color = Palette.White,
      modifier = Modifier.semantics { heading() },
    )
    BalanceLine()
    if (loaded == null) {
      Text(
        text = stringResource(R.string.play_and_earn_history_empty),
        style = AGTypography.DescriptionGames,
        color = Palette.GreyLight,
        modifier = Modifier.padding(top = 16.dp),
      )
      return@Column
    }
    // Three short chips: they scroll sideways only at a large font or in a long language.
    SelectableChips(
      options = PaEHistoryFilter.entries,
      selected = loaded.filter,
      key = { it.name },
      title = { stringResource(it.title) },
      onSelect = { _, filter -> onFilter(filter) },
      contentPadding = PaddingValues(0.dp),
    )
    HistoryCard(rows = loaded.visible.rows, now = now)
    if (loaded.visible.rows.any { it is PaERedeemed }) {
      Footer(R.string.play_and_earn_history_codes_by_email)
    }
    if (loaded.visible.olderNotShown) {
      Footer(R.string.play_and_earn_history_older_not_shown)
    }
  }
}

/** "310 units · $3.10" as the hub says it; units alone while the rate is not known. */
@Composable
private fun BalanceLine() {
  val (balance, _) = rememberPaEBalance()
  val (inputs, _) = rememberPaEHubInputs()
  val units = (balance as? PaEBalance.Loaded)?.units ?: return
  val unitsText = pluralStringResource(
    R.plurals.play_and_earn_hub_units,
    units.toPluralCount(),
    units
  )
  val text = unitsToMoney(units, inputs.rate)
    ?.let {
      stringResource(R.string.play_and_earn_history_balance_money, unitsText, formatMoney(it))
    }
    ?: unitsText
  Text(text = text, style = AGTypography.InputsM, color = Palette.GreyLight)
}

@Composable
private fun HistoryCard(rows: List<PaEHistoryRow>, now: Instant) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(PaEStageCardShape)
      .background(Palette.GreyDark)
      .padding(horizontal = 16.dp, vertical = 4.dp)
  ) {
    if (rows.isEmpty()) {
      Text(
        text = stringResource(R.string.play_and_earn_history_section_empty),
        style = AGTypography.DescriptionGames,
        color = Palette.GreyLight,
        modifier = Modifier.padding(vertical = 12.dp),
      )
    }
    rows.forEachIndexed { index, row ->
      if (index > 0) Divider(color = Palette.Grey)
      when (row) {
        is PaEEarned -> EarnedRow(row, now)
        is PaERedeemed -> RedeemedRow(row, now)
      }
    }
  }
}

@Composable
private fun Footer(text: Int) {
  Text(
    text = stringResource(text),
    style = AGTypography.DescriptionGames,
    color = Palette.GreyLight,
  )
}

private val PaEHistoryFilter.title: Int
  get() = when (this) {
    PaEHistoryFilter.ALL -> R.string.play_and_earn_history_filter_all
    PaEHistoryFilter.EARNED -> R.string.play_and_earn_history_earned_title
    PaEHistoryFilter.REDEEMED -> R.string.play_and_earn_history_redeemed_title
  }

@Composable
private fun EarnedRow(earned: PaEEarned, now: Instant) {
  val title = when (val t = earnedTitleOf(earned)) {
    PaEEarnedTitle.WelcomeBonus -> stringResource(R.string.play_and_earn_history_welcome_bonus)
    is PaEEarnedTitle.Mission -> {
      val mission = t.title ?: stringResource(R.string.play_and_earn_history_mission)
      t.game?.let { stringResource(R.string.play_and_earn_history_game_mission, it, mission) }
        ?: mission
    }
  }
  HistoryRow(
    title = title,
    at = earned.at,
    now = now,
    amount = pluralStringResource(
      R.plurals.play_and_earn_history_earned_units,
      earned.units.toPluralCount(),
      earned.units
    ),
  )
}

@Composable
private fun RedeemedRow(redeemed: PaERedeemed, now: Instant) {
  val title = stringResource(
    when (redeemRewardOf(redeemed.reward)) {
      PaERewardName.ROBUX -> R.string.play_and_earn_history_reward_robux
      PaERewardName.FREE_FIRE -> R.string.play_and_earn_history_reward_free_fire
      PaERewardName.OTHER -> R.string.play_and_earn_history_reward_other
    }
  )
  HistoryRow(
    title = title,
    at = redeemed.at,
    now = now,
    amount = pluralStringResource(
      R.plurals.play_and_earn_history_redeemed_units,
      redeemed.units.toPluralCount(),
      redeemed.units
    ),
    status = { StatusChip(redeemed.status) },
    note = stringResource(R.string.play_and_earn_history_units_returned)
      .takeIf { showsUnitsReturned(redeemed) },
  )
}

@Composable
private fun HistoryRow(
  title: String,
  at: Instant?,
  now: Instant,
  amount: String,
  status: (@Composable () -> Unit)? = null,
  note: String? = null,
) {
  val locale = LocalConfiguration.current.locales[0]
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(text = title, style = AGTypography.InputsM, color = Palette.White)
      at?.let {
        Text(
          text = formatLimitEnd(it, now, ZoneId.systemDefault(), locale, timeOnlyToday = false),
          style = AGTypography.DescriptionGames,
          color = Palette.GreyLight,
        )
      }
      note?.let {
        Text(text = it, style = AGTypography.DescriptionGames, color = Palette.White)
      }
    }
    status?.invoke()
    Text(text = amount, style = AGTypography.InputsM, color = Palette.SecondaryAccentText)
  }
}

@Composable
private fun StatusChip(status: PaERedeemStatus) {
  val label = stringResource(
    when (status) {
      PaERedeemStatus.REQUESTED -> R.string.play_and_earn_history_status_requested
      PaERedeemStatus.SENT -> R.string.play_and_earn_history_status_sent
      PaERedeemStatus.BEING_CHECKED -> R.string.play_and_earn_history_status_being_checked
      PaERedeemStatus.NOT_APPROVED -> R.string.play_and_earn_history_status_not_approved
    }
  )
  Text(
    text = label,
    style = AGTypography.DescriptionGames,
    // The chip's fill is the same in both themes, so its text is a fixed dark.
    color = FixedColors.Dark,
    modifier = Modifier
      .clip(ChipShape)
      .background(statusToneOf(status).fill())
      .padding(horizontal = 8.dp, vertical = 2.dp),
  )
}

@Composable
private fun PaEStatusTone.fill(): Color = when (this) {
  PaEStatusTone.DONE -> Palette.Green
  PaEStatusTone.WAITING -> Palette.Yellow100
  PaEStatusTone.REFUSED -> Palette.Error
}

@PreviewAll
@Composable
private fun PaEHistoryLoadedPreview() {
  AptoideTheme {
    Column(modifier = Modifier.background(Palette.Black)) {
      Spacer(Modifier.padding(top = 8.dp))
      PaEHistoryContent(
        state = PaEHistoryUiState.Loaded(
          PaEHistory(
            earned = listOf(
              PaEEarned(
                "Reach level 10", "Blockamo", "com.b", 100,
                Instant.parse("2026-12-18T15:21:00Z"), PaEEarnedKind.MISSION
              ),
              PaEEarned(
                null, null, null, 50, Instant.parse("2026-12-17T18:40:00Z"),
                PaEEarnedKind.SIGN_IN_BONUS
              ),
            ),
            redeemed = listOf(
              PaERedeemed(
                "ROBLOX_ROBUX", 500, Instant.parse("2026-12-12T10:05:00Z"),
                PaERedeemStatus.SENT, false
              ),
              PaERedeemed(
                "FREE_FIRE_DIAMOND", 500, Instant.parse("2026-12-19T09:30:00Z"),
                PaERedeemStatus.NOT_APPROVED, true
              ),
            ),
            earnedHasMore = true,
            redeemedHasMore = false,
          )
        ),
        onRetry = {},
        onFilter = {},
      )
    }
  }
}
