package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.campaigns.domain.tracking
import cm.aptoide.pt.campaigns.presentation.PaEMissionsUiState
import cm.aptoide.pt.campaigns.presentation.rememberPaEMissions
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAppViewHint
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberShownOnce
import com.aptoide.android.aptoidegames.play_and_earn.rememberIsSignedIn
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaEInstallStatesEnabled
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import java.math.BigDecimal
import java.util.Locale

/*
 * The lines under the install button of a Play & Earn game (AND-1006, plan section 3.10,
 * mock-up 5a): what the game pays, and for games confirmed by a tracking partner that only new
 * installs are paid, with "Why?".
 */

/** How much "earn up to" says: the campaign total (decision P11), in money or units. */
sealed interface PaEEarnAmount {
  data class Money(val value: BigDecimal) : PaEEarnAmount
  data class Units(val units: Int) : PaEEarnAmount
}

/**
 * The campaign total as "earn up to" shows it: the money the Play button shows when there is a
 * rate, the units when there is none, nothing when the campaign pays nothing.
 */
fun paeEarnUpToAmount(totalUnits: Int?, money: BigDecimal?): PaEEarnAmount? {
  if (totalUnits == null || totalUnits <= 0) return null
  return money?.takeIf { it.signum() > 0 }?.let { PaEEarnAmount.Money(it) }
    ?: PaEEarnAmount.Units(totalUnits)
}

/**
 * Money as the Play button writes it (`$%1$.2f`): two decimals rounded half up, with the phone's
 * decimal separator, so the line and the button read the same.
 */
fun formatPaEMoney(value: BigDecimal, locale: Locale = Locale.getDefault()): String =
  String.format(locale, "$%.2f", value)

/** The first line under the install button. */
enum class PaEInstallHintLine {
  /** "Install and complete the missions to earn up to {amount}." */
  INSTALL,

  /** "Open {game} to be able to earn up to {amount}." */
  OPEN,
}

data class PaEInstallHint(
  val line: PaEInstallHintLine?,
  val amount: PaEEarnAmount?,
  /** "For new installs only. Why?" */
  val newInstallsLine: Boolean,
) {
  val analyticsHint: PaEAppViewHint
    get() = when (line) {
      PaEInstallHintLine.INSTALL -> PaEAppViewHint.INSTALL
      PaEInstallHintLine.OPEN -> PaEAppViewHint.OPEN
      null -> PaEAppViewHint.NONE
    }
}

/**
 * What the lines say.
 * @param stage the Rewards tab's install stage; null while unknown or with the stages switched off.
 * @param attributionStatus null when the missions are not loaded or the user is a guest.
 */
fun paeInstallHint(
  isInstalled: Boolean,
  stage: PaEInstallStage?,
  tracking: PaETracking?,
  attributionStatus: PaEAttributionStatus?,
  amount: PaEEarnAmount?,
): PaEInstallHint {
  val line = when {
    amount == null -> null
    !isInstalled -> PaEInstallHintLine.INSTALL
    // Opening pays nothing by itself: the line only says what comes next.
    stage == PaEInstallStage.WAITING_ON_USER || stage == PaEInstallStage.WAITING_ON_GAME ->
      PaEInstallHintLine.OPEN

    else -> null
  }
  val confirmed = attributionStatus == PaEAttributionStatus.ACTIVE ||
    attributionStatus == PaEAttributionStatus.COMPLETED
  return PaEInstallHint(
    line = line,
    amount = amount,
    newInstallsLine = tracking == PaETracking.MMP && !confirmed,
  )
}

/**
 * The lines, placed after the install button and outside its cleared semantics, so screen
 * readers read them.
 * @param rewardAmount the money the Play button shows; null without a rate.
 * @param isInstalled as the install button sees it; null until it knows.
 */
@Composable
fun PaEInstallHintView(
  packageName: String,
  appName: String,
  totalUnits: Int?,
  rewardAmount: BigDecimal?,
  isInstalled: Boolean?,
  showBottomSheet: ((BottomSheetContent?) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  isInstalled ?: return
  val (missionsState, _) = rememberPaEMissions(packageName)
  val missions = (missionsState as? PaEMissionsUiState.Idle)?.paeMissions
  val installStatesEnabled = rememberPaEInstallStatesEnabled()
  // The same stage as the Rewards tab, from the same model; only needed once installed.
  val stage = rememberPaEInstallStage(
    packageName = packageName,
    missions = missions?.takeIf { installStatesEnabled && isInstalled },
    isInstalled = isInstalled,
  ).result?.stage
  val tracking = missions?.tracking()
  val hint = paeInstallHint(
    isInstalled = isInstalled,
    stage = stage,
    tracking = tracking,
    attributionStatus = missions?.attribution?.status,
    amount = paeEarnUpToAmount(totalUnits, rewardAmount),
  )

  val analytics = rememberPaEAnalytics()
  val signedIn = rememberIsSignedIn()
  // Once per visit, when the missions have answered (the tracking is known by then).
  if (missionsState !is PaEMissionsUiState.Loading) {
    rememberShownOnce(packageName) {
      analytics.sendPaEAppViewShown(
        packageName = packageName,
        installed = isInstalled,
        tracking = tracking,
        signedIn = signedIn,
        hint = hint.analyticsHint,
        newInstallsLine = hint.newInstallsLine,
      )
    }
  }

  if (hint.line == null && !hint.newInstallsLine) return
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (hint.line != null && hint.amount != null) {
      val amount = earnAmountText(hint.amount)
      val text = when (hint.line) {
        PaEInstallHintLine.INSTALL ->
          boldPart(stringResource(R.string.play_and_earn_appview_hint_install, amount), amount)

        PaEInstallHintLine.OPEN -> boldPart(
          stringResource(R.string.play_and_earn_appview_hint_open, appName, amount),
          amount,
        )
      }
      Text(text = text, style = AGTypography.DescriptionGames, color = Palette.White)
    }
    if (hint.newInstallsLine) {
      NewInstallsLine(
        onWhy = {
          analytics.sendPaEAppViewWhyClick(packageName)
          showBottomSheet?.invoke(PaEWhyNewInstallsSheet(appName))
        },
      )
    }
  }
}

// One line as in the mock-up, wrapping "Why?" under it when the text is large.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewInstallsLine(onWhy: () -> Unit) {
  val why = stringResource(R.string.play_and_earn_appview_why_button)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = stringResource(R.string.play_and_earn_appview_new_installs_only),
      style = AGTypography.Body,
      color = Palette.GreyLight,
    )
    // Its own button, with its own label, so it is reachable on its own.
    Text(
      text = why,
      style = AGTypography.BodyBold.copy(textDecoration = TextDecoration.Underline),
      color = Palette.SecondaryAccentText,
      modifier = Modifier.clickable(role = Role.Button, onClick = onWhy),
    )
  }
}

/** "$3.50", or "350 units" without a rate. */
@Composable
fun earnAmountText(amount: PaEEarnAmount): String = when (amount) {
  is PaEEarnAmount.Money -> formatPaEMoney(amount.value)
  is PaEEarnAmount.Units ->
    pluralStringResource(R.plurals.play_and_earn_units_count, amount.units, amount.units)
}

/** [text] with [part] in bold, wherever the translation put it. */
internal fun boldPart(text: String, part: String): AnnotatedString {
  val start = text.indexOf(part)
  return buildAnnotatedString {
    if (start < 0) {
      append(text)
    } else {
      append(text.substring(0, start))
      withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
      append(text.substring(start + part.length))
    }
  }
}
