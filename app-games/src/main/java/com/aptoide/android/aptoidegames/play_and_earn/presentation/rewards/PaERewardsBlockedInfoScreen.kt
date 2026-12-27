package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGate
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/** Why a game's rewards are paused: its tracking tool hasn't confirmed the install yet. */
const val playAndEarnRewardsPausedInfoRoute = "playAndEarnRewardsPausedInfo"

/** Why this device isn't eligible for a game's campaign. */
const val playAndEarnNotEligibleInfoRoute = "playAndEarnNotEligibleInfo"

fun playAndEarnRewardsPausedInfoScreen() = ScreenData.withAnalytics(
  route = playAndEarnRewardsPausedInfoRoute,
  screenAnalyticsName = "PlayAndEarnRewardsPausedInfo",
) { _, _, _ ->
  PaERewardsBlockedInfo(
    title = stringResource(R.string.play_and_earn_rewards_paused_info_title),
    body = stringResource(R.string.play_and_earn_rewards_paused_info_body),
    checklistTitle = stringResource(R.string.play_and_earn_rewards_paused_info_checklist_title),
    checklist = pausedChecklist(),
    checklistNote = stringResource(R.string.play_and_earn_rewards_paused_info_reset_ad_id),
    footer = stringResource(R.string.play_and_earn_rewards_paused_info_support),
  )
}

/** What the user can check while the install is unconfirmed, most likely cause first. */
@Composable
private fun pausedChecklist() = listOf(
  stringResource(R.string.play_and_earn_rewards_paused_info_checklist_install),
  stringResource(R.string.play_and_earn_rewards_paused_info_checklist_consent),
  stringResource(R.string.play_and_earn_rewards_paused_info_checklist_keep),
)

fun playAndEarnNotEligibleInfoScreen() = ScreenData.withAnalytics(
  route = playAndEarnNotEligibleInfoRoute,
  screenAnalyticsName = "PlayAndEarnNotEligibleInfo",
) { _, _, _ ->
  PaERewardsBlockedInfo(
    title = stringResource(R.string.play_and_earn_not_eligible_info_title),
    body = stringResource(R.string.play_and_earn_not_eligible_info_body),
  )
}

@Composable
private fun PaERewardsBlockedInfo(
  title: String,
  body: String,
  checklistTitle: String? = null,
  checklist: List<String> = emptyList(),
  checklistNote: String? = null,
  footer: String? = null,
) {
  // AND-951: a restricted account sees the restricted screen instead.
  PaERestrictedGate {
    PaERewardsBlockedInfoContent(
      title = title,
      body = body,
      checklistTitle = checklistTitle,
      checklist = checklist,
      checklistNote = checklistNote,
      footer = footer,
    )
  }
}

@Composable
private fun PaERewardsBlockedInfoContent(
  title: String,
  body: String,
  checklistTitle: String? = null,
  checklist: List<String> = emptyList(),
  checklistNote: String? = null,
  footer: String? = null,
) {
  // No screen bar of its own (the app's top bar stays): the title below is
  // the heading, so it isn't repeated; back closes it.
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 16.dp, vertical = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(text = title, style = AGTypography.Title, color = Palette.AccentText)
    Text(text = body, style = AGTypography.SubHeadingS, color = Palette.White)
    checklistTitle?.let {
      Text(text = it, style = AGTypography.SubHeadingS, color = Palette.White)
    }
    checklist.forEachIndexed { index, item ->
      // Merged so a screen reader says the number with its item.
      Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${index + 1}.",
          style = AGTypography.SubHeadingS,
          color = Palette.AccentText,
        )
        Text(text = item, style = AGTypography.SubHeadingS, color = Palette.White)
      }
    }
    checklistNote?.let {
      Text(text = it, style = AGTypography.SubHeadingS, color = Palette.White)
    }
    footer?.let {
      Text(text = it, style = AGTypography.SubHeadingS, color = Palette.White)
    }
  }
}

@PreviewDark
@Composable
private fun PaERewardsBlockedInfoPreview() {
  AptoideTheme {
    PaERewardsBlockedInfoContent(
      title = stringResource(R.string.play_and_earn_rewards_paused_info_title),
      body = stringResource(R.string.play_and_earn_rewards_paused_info_body),
      checklistTitle = stringResource(R.string.play_and_earn_rewards_paused_info_checklist_title),
      checklist = pausedChecklist(),
      checklistNote = stringResource(R.string.play_and_earn_rewards_paused_info_reset_ad_id),
      footer = stringResource(R.string.play_and_earn_rewards_paused_info_support),
    )
  }
}

@PreviewDark
@Composable
private fun PaENotEligibleInfoPreview() {
  AptoideTheme {
    PaERewardsBlockedInfoContent(
      title = stringResource(R.string.play_and_earn_not_eligible_info_title),
      body = stringResource(R.string.play_and_earn_not_eligible_info_body),
    )
  }
}
