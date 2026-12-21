package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.campaigns.domain.tracking
import cm.aptoide.pt.campaigns.presentation.PaEMissionsUiState
import cm.aptoide.pt.campaigns.presentation.rememberPaEMissions
import cm.aptoide.pt.extensions.getPackageInfo
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAppViewHint
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.rememberIsSignedIn
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaEInstallStatesEnabled
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

/*
 * The lines under the install button of a Play & Earn game (AND-1006, plan section 3.10,
 * mock-up 5a): what the game pays, and for games confirmed by a tracking partner that only new
 * installs are paid, with "Why?".
 */

/** How much "earn up to" says: the campaign total (decision P11), in money or units. */
internal sealed interface PaEEarnAmount {
  data class Money(val value: BigDecimal) : PaEEarnAmount
  data class Units(val units: Int) : PaEEarnAmount
}

/**
 * The money worth showing for [money]: null when there is none, or when it is less than a cent
 * once written ("$0.00" says nothing; the units say more).
 */
internal fun paeMoneyShown(money: BigDecimal?): BigDecimal? =
  money?.takeIf { it.setScale(2, RoundingMode.HALF_UP).signum() > 0 }

/**
 * The campaign total as "earn up to" shows it: the money the Play button shows when there is a
 * rate, the units when there is none, nothing when the campaign pays nothing.
 */
internal fun paeEarnUpToAmount(totalUnits: Int?, money: BigDecimal?): PaEEarnAmount? {
  if (totalUnits == null || totalUnits <= 0) return null
  return paeMoneyShown(money)?.let { PaEEarnAmount.Money(it) } ?: PaEEarnAmount.Units(totalUnits)
}

/**
 * Money as the Play button writes it (`play_and_earn_play_and_earn_up_to_button`, `$%1$.2f`): two
 * decimals rounded half up, with the phone's decimal separator, so the line and the button read
 * the same. Change both together.
 */
internal fun formatPaEMoney(value: BigDecimal, locale: Locale = Locale.getDefault()): String =
  String.format(locale, "$%.2f", value)

/** The first line under the install button. */
internal enum class PaEInstallHintLine {
  /** "Install and complete the missions to earn up to {amount}." */
  INSTALL,

  /** "Open {game} to be able to earn up to {amount}." */
  OPEN,
}

internal data class PaEInstallHint(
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
internal fun paeInstallHint(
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

/** Where the game's missions request stands, for when the page view is told. */
internal enum class PaEMissionsLoad { LOADING, LOADED, FAILED }

/**
 * Whether `pae_appview_shown` can be told: once the missions answered (the tracking is known),
 * and for an installed game with the stages on, once its stage is known too, so an "Open" line
 * is never told as none.
 */
internal fun paeAppViewShownReady(
  missions: PaEMissionsLoad,
  isInstalled: Boolean,
  stagesEnabled: Boolean,
  stageKnown: Boolean,
): Boolean = when (missions) {
  PaEMissionsLoad.LOADING -> false
  // Failed missions give no stage to wait for.
  PaEMissionsLoad.FAILED -> true
  PaEMissionsLoad.LOADED -> !(isInstalled && stagesEnabled) || stageKnown
}

/**
 * `pae_appview_shown` once per visit (plan section 4.1): kept with the screen's saved state, so
 * a reload, a recomposition or a rotation do not tell it again; a new visit does.
 */
internal class PaEAppViewShownOnce(told: Boolean = false) {
  var told: Boolean = told
    private set

  fun tellWhen(ready: Boolean, tell: () -> Unit) {
    if (told || !ready) return
    told = true
    tell()
  }
}

private val PaEAppViewShownOnceSaver = Saver<PaEAppViewShownOnce, Boolean>(
  save = { it.told },
  restore = { PaEAppViewShownOnce(told = it) },
)

/**
 * The lines, placed after the install button and outside its cleared semantics, so screen
 * readers read them.
 * @param rewardAmount the money the Play button shows; null without a rate.
 * @param buttonInstalled whether the install button shows the game installed; null until it
 * knows. A change re-reads the phone, which the Rewards tab reads too, so both compute the
 * same stage.
 */
@Composable
fun PaEInstallHintView(
  packageName: String,
  appName: String,
  totalUnits: Int?,
  rewardAmount: BigDecimal?,
  buttonInstalled: Boolean?,
  showBottomSheet: ((BottomSheetContent?) -> Unit)?,
  modifier: Modifier = Modifier,
) {
  buttonInstalled ?: return
  val packageManager = LocalContext.current.packageManager
  val lifecycleOwner = LocalLifecycleOwner.current
  // Back from the game or from another app: re-read the phone and the stage, as the tab does.
  var resumes by remember(packageName) { mutableIntStateOf(0) }
  DisposableEffect(lifecycleOwner, packageName) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) resumes++
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }
  val isInstalled = remember(packageName, buttonInstalled, resumes) {
    packageManager.getPackageInfo(packageName) != null
  }

  val (missionsState, _) = rememberPaEMissions(packageName)
  val missions = (missionsState as? PaEMissionsUiState.Idle)?.paeMissions
  val stagesEnabled = rememberPaEInstallStatesEnabled()
  // The same stage as the Rewards tab, from the same model; only needed once installed.
  val stageHolder = rememberPaEInstallStage(
    packageName = packageName,
    missions = missions?.takeIf { stagesEnabled && isInstalled },
    isInstalled = isInstalled,
  )
  LaunchedEffect(resumes) { if (resumes > 0) stageHolder.recompute() }
  val stage = stageHolder.result?.stage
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
  val shown = rememberSaveable(packageName, saver = PaEAppViewShownOnceSaver) {
    PaEAppViewShownOnce()
  }
  val ready = paeAppViewShownReady(
    missions = when (missionsState) {
      PaEMissionsUiState.Loading -> PaEMissionsLoad.LOADING
      is PaEMissionsUiState.Idle -> PaEMissionsLoad.LOADED
      else -> PaEMissionsLoad.FAILED
    },
    isInstalled = isInstalled,
    stagesEnabled = stagesEnabled,
    stageKnown = stage != null,
  )
  val currentHint by rememberUpdatedState(hint)
  LaunchedEffect(ready) {
    shown.tellWhen(ready) {
      analytics.sendPaEAppViewShown(
        packageName = packageName,
        installed = isInstalled,
        tracking = tracking,
        signedIn = signedIn,
        hint = currentHint.analyticsHint,
        newInstallsLine = currentHint.newInstallsLine,
      )
    }
  }

  if (hint.line == null && !hint.newInstallsLine) return
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (hint.line != null && hint.amount != null) {
      val amount = PAE_BOLD_MARK + earnAmountText(hint.amount) + PAE_BOLD_MARK
      val text = when (hint.line) {
        PaEInstallHintLine.INSTALL ->
          stringResource(R.string.play_and_earn_appview_hint_install, amount)

        PaEInstallHintLine.OPEN ->
          stringResource(R.string.play_and_earn_appview_hint_open, appName, amount)
      }
      Text(text = boldMarked(text), style = AGTypography.DescriptionGames, color = Palette.White)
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
  FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      text = stringResource(R.string.play_and_earn_appview_new_installs_only),
      style = AGTypography.Body,
      color = Palette.GreyLight,
    )
    // Its own button, with its own label, so it is reachable on its own.
    Text(
      text = stringResource(R.string.play_and_earn_appview_why_button),
      style = AGTypography.BodyBold.copy(textDecoration = TextDecoration.Underline),
      color = Palette.SecondaryAccentText,
      modifier = Modifier.clickable(role = Role.Button, onClick = onWhy),
    )
  }
}

/** "$3.50", or "350 units" without a rate. */
@Composable
internal fun earnAmountText(amount: PaEEarnAmount): String = when (amount) {
  is PaEEarnAmount.Money -> formatPaEMoney(amount.value)
  is PaEEarnAmount.Units ->
    pluralStringResource(R.plurals.play_and_earn_units_count, amount.units, amount.units)
}

/**
 * Marks the part of a formatted string to draw in bold. A character no translation or game name
 * holds, so the amount is found by its place in the sentence, not by its text: a game whose name
 * contains the amount still gets only the amount in bold.
 */
internal const val PAE_BOLD_MARK = "\uE000"

/** [text] with what sits between two [PAE_BOLD_MARK]s in bold, the marks removed. */
internal fun boldMarked(text: String): AnnotatedString {
  val start = text.indexOf(PAE_BOLD_MARK)
  val end = text.indexOf(PAE_BOLD_MARK, startIndex = start + 1)
  if (start < 0 || end < 0) return AnnotatedString(text.replace(PAE_BOLD_MARK, ""))
  return buildAnnotatedString {
    append(text.substring(0, start))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
      append(text.substring(start + PAE_BOLD_MARK.length, end))
    }
    append(text.substring(end + PAE_BOLD_MARK.length))
  }
}
