package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaEInstallStageResult
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaERewardsState
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.design_system.SecondaryOutlinedButton
import com.aptoide.android.aptoidegames.drawables.icons.getCheck
import com.aptoide.android.aptoidegames.home.rememberRewardsDestination
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStateAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStateCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.rememberPaEPlayTap
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberWalletUnits
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnRewardsPausedInfoRoute
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.PaEStageCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date
import javax.inject.Inject

/*
 * The install stages of a game's Rewards tab (AND-1005, plan section 3.3, mock-ups 4a and 4b),
 * shown in place of "Rewards paused" while the `pae_install_states_enabled` switch is on.
 */

@HiltViewModel
class PaEInstallStageViewModel @Inject constructor(
  val model: PaEInstallStageModel,
  private val analytics: PaEAnalytics,
) : ViewModel() {

  val check = PaEStageCheck(viewModelScope)

  private val _checkFailed = MutableStateFlow(false)

  /** The last "Check now" failed: the stage stays, with a line saying so. */
  val checkFailed: StateFlow<Boolean> = _checkFailed.asStateFlow()

  fun checkNow(packageName: String, refresh: suspend () -> Result<PaEMissions>) {
    val started = check.check(refresh) { result ->
      analytics.sendPaEStateCheckResult(packageName, result)
      _checkFailed.value = result == PaEStateCheckResult.ERROR
    }
    if (started) _checkFailed.value = false
  }
}

/** What the screen needs of the install stage; null until the first computation. */
class PaEInstallStageHolder internal constructor(
  val result: PaEInstallStageResult?,
  val recompute: () -> Unit,
  val viewModel: PaEInstallStageViewModel?,
)

/**
 * The install stage of [packageName], recomputed whenever the missions, the install or the
 * time change, and when the screen comes back to the front. It never draws the missions for a
 * frame while the first computation runs: the result is null until then.
 */
@Composable
fun rememberPaEInstallStage(
  packageName: String,
  missions: PaEMissions?,
  isInstalled: Boolean,
): PaEInstallStageHolder = runPreviewable(
  preview = { PaEInstallStageHolder(null, {}, null) },
  real = {
    val vm = hiltViewModel<PaEInstallStageViewModel>(key = "paeInstallStage/$packageName")
    var tick by remember(packageName) { mutableIntStateOf(0) }
    val result by produceState<PaEInstallStageResult?>(null, packageName, missions, isInstalled, tick) {
      missions?.let { value = vm.model.compute(packageName, it, isInstalled) }
    }
    // The limit passes while the screen is open: computed again at that instant. Keyed on the
    // tick too, so a wake-up that came early (the clock moved) waits again for what is left.
    LaunchedEffect(result?.changesAt, tick) {
      val changesAt = result?.changesAt ?: return@LaunchedEffect
      delay((changesAt - System.currentTimeMillis()).coerceAtLeast(0))
      tick++
    }
    PaEInstallStageHolder(result = result, recompute = { tick++ }, viewModel = vm)
  },
)

/**
 * The Rewards tab's content for an install stage.
 * @param refresh asks the backend again, one request at a time (shared by "Check now" and the
 * poll of state 2).
 * @param missionsContent the missions as the tab draws them, under the confirmed card.
 */
@Composable
fun PaEInstallStageView(
  packageName: String,
  appName: String,
  holder: PaEInstallStageHolder,
  firstOpenMission: PaEMission?,
  refresh: suspend () -> Result<PaEMissions>,
  navigate: (String) -> Unit,
  /** Why the backend found the install not eligible (`prior_install`, …), for its text. */
  notEligibleReason: String? = null,
  missionsContent: @Composable () -> Unit,
) {
  val computed = holder.result ?: return
  val vm = holder.viewModel
  val analytics = rememberPaEAnalytics()
  val lifecycleOwner = LocalLifecycleOwner.current

  // The confirmed card stays until the user leaves the screen (plan section 3.3).
  var latched by rememberSaveable(packageName) { mutableStateOf(false) }
  SideEffect { if (computed.stage == PaEInstallStage.CONFIRMED) latched = true }
  val result = latchedStage(computed, latched)
  val currentLatched by rememberUpdatedState(latched)
  DisposableEffect(lifecycleOwner, packageName) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP && currentLatched) {
        vm?.model?.consumeConfirmedLater(packageName)
      }
      // Back from the game: the open it proved is read at once, not after the reload.
      if (event == Lifecycle.Event.ON_RESUME) holder.recompute()
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      if (currentLatched) vm?.model?.consumeConfirmedLater(packageName)
    }
  }

  // State 2: the backend is asked again every 30 seconds while the screen is in front, for at
  // most 10 minutes per visit, so a confirmation shows without a tap.
  val waitingOnGame = result.stage == PaEInstallStage.WAITING_ON_GAME
  val pollsLeft = remember(packageName) { mutableIntStateOf(MAX_POLLS) }
  LaunchedEffect(waitingOnGame, lifecycleOwner) {
    if (!waitingOnGame) return@LaunchedEffect
    lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (pollsLeft.intValue > 0) {
        delay(POLL_MILLIS)
        pollsLeft.intValue--
        refresh()
      }
    }
  }

  val playTap = rememberPaEPlayTap(packageName = packageName, navigate = navigate)
  val context = LocalContext.current
  val otherGames = rememberRewardsDestination()
  val stageParam = result.stage.toParam()
  fun action(kind: PaEStateAction, then: () -> Unit): () -> Unit = {
    analytics.sendPaEStateActionClick(packageName, stageParam, kind)
    then()
  }
  val openGame = playTap.guard { context.openGame(packageName) }

  when (result.stage) {
    PaEInstallStage.MISSIONS -> missionsContent()

    PaEInstallStage.CONFIRMED -> Column {
      ConfirmedCard(
        firstMission = firstOpenMission?.title,
        onPlay = action(PaEStateAction.PLAY) {
          vm?.model?.consumeConfirmedLater(packageName)
          openGame()
        },
      )
      missionsContent()
    }

    PaEInstallStage.WAITING_ON_USER -> WaitingOnUserCard(
      appName = appName,
      onOpen = action(PaEStateAction.OPEN, openGame),
    )

    PaEInstallStage.WAITING_ON_GAME -> {
      val busy by (vm?.check?.busy ?: MutableStateFlow(false)).collectAsState()
      val failed by (vm?.checkFailed ?: MutableStateFlow(false)).collectAsState()
      WaitingOnGameCard(
        appName = appName,
        startedAt = computed.openedAtText(context),
        checking = busy,
        checkFailed = failed,
        onCheck = action(PaEStateAction.CHECK_NOW) { vm?.checkNow(packageName, refresh) },
        onLearnMore = {
          analytics.sendPaERewardsBlockedLearnMoreClick(packageName, STATE_PAUSED)
          navigate(playAndEarnRewardsPausedInfoRoute)
        },
      )
    }

    PaEInstallStage.NOT_CONFIRMED -> {
      val waitHours by produceState(DEFAULT_WAIT_HOURS, vm) {
        vm?.model?.confirmWaitHours()?.let { value = it }
      }
      NotConfirmedCard(
        appName = appName,
        opened = result.opened,
        waitHours = waitHours,
        units = rememberWalletUnits(),
        onOpen = action(PaEStateAction.OPEN, openGame),
        onOtherGames = action(PaEStateAction.OTHER_GAMES) { navigate(otherGames) },
      )
    }

    PaEInstallStage.ALREADY_INSTALLED -> AlreadyInstalledCard(
      appName = appName,
      onOtherGames = action(PaEStateAction.OTHER_GAMES) { navigate(otherGames) },
    )

    PaEInstallStage.NOT_ELIGIBLE -> PaERewardsBlockedView(
      packageName = packageName,
      state = PaERewardsState.NOT_ELIGIBLE,
      navigate = navigate,
      reason = notEligibleReason,
    )
  }
}

/** Opens [packageName]; throws when it has no launch screen, which then proves no open. */
private fun Context.openGame(packageName: String) {
  val intent = packageManager.getLaunchIntentForPackage(packageName)
    ?: throw IllegalStateException("No launch screen for $packageName")
  startActivity(intent)
}

/** When the wait on the game started: the open that proved it, in the phone's time format. */
private fun PaEInstallStageResult.openedAtText(context: Context): String? =
  openedAt?.let { DateFormat.getTimeFormat(context).format(Date(it)) }

// ------------------------------------------------------------------------------------- Cards

@Composable
private fun WaitingOnUserCard(appName: String, onOpen: () -> Unit) = StageCard(
  label = stageLabel(1, R.string.play_and_earn_stage_waiting_user_label),
  icon = { WarningIcon() },
  title = stringResource(R.string.play_and_earn_stage_waiting_user_title, appName),
) {
  Body(stringResource(R.string.play_and_earn_stage_waiting_user_body, appName))
  Note(stringResource(R.string.play_and_earn_stage_consent_note))
  PrimaryAction(stringResource(R.string.play_and_earn_stage_open_button, appName), onOpen)
}

@Composable
private fun WaitingOnGameCard(
  appName: String,
  startedAt: String?,
  checking: Boolean,
  checkFailed: Boolean,
  onCheck: () -> Unit,
  onLearnMore: () -> Unit,
) = StageCard(
  label = stageLabel(2, R.string.play_and_earn_stage_waiting_game_label),
  icon = {
    CircularProgressIndicator(
      modifier = Modifier.size(20.dp),
      color = Palette.Yellow100,
      strokeWidth = 3.dp,
    )
  },
  title = stringResource(R.string.play_and_earn_stage_waiting_game_title),
) {
  Body(stringResource(R.string.play_and_earn_stage_waiting_game_body, appName))
  startedAt?.let { Note(stringResource(R.string.play_and_earn_stage_waiting_game_started, it)) }
  if (checkFailed) Note(stringResource(R.string.play_and_earn_stage_check_failed))
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(contentAlignment = Alignment.Center) {
      SecondaryOutlinedButton(
        onClick = onCheck,
        enabled = !checking,
        title = stringResource(R.string.play_and_earn_stage_check_now_button),
      )
      if (checking) {
        CircularProgressIndicator(
          modifier = Modifier.size(20.dp),
          color = Palette.White,
          strokeWidth = 2.dp,
        )
      }
    }
    SecondaryOutlinedButton(
      onClick = onLearnMore,
      title = stringResource(R.string.play_and_earn_rewards_blocked_learn_more_button),
    )
  }
}

@Composable
private fun ConfirmedCard(firstMission: String?, onPlay: () -> Unit) = StageCard(
  label = stageLabel(3, R.string.play_and_earn_stage_confirmed_label),
  icon = {
    Box(
      modifier = Modifier
        .size(24.dp)
        .clip(CircleShape)
        .background(Palette.Green),
      contentAlignment = Alignment.Center,
    ) {
      Image(
        imageVector = getCheck(FixedColors.White),
        contentDescription = null,
        modifier = Modifier.size(16.dp),
      )
    }
  },
  title = stringResource(R.string.play_and_earn_stage_confirmed_title),
) {
  val text = if (firstMission != null) {
    boldArgument(R.string.play_and_earn_stage_confirmed_first_mission, firstMission)
  } else {
    AnnotatedString(stringResource(R.string.play_and_earn_stage_confirmed_no_mission))
  }
  Text(text = text, style = AGTypography.DescriptionGames, color = Palette.White)
  PrimaryAction(stringResource(R.string.play_and_earn_stage_play_button), onPlay)
}

@Composable
private fun NotConfirmedCard(
  appName: String,
  opened: Boolean,
  waitHours: Int,
  units: Long?,
  onOpen: () -> Unit,
  onOtherGames: () -> Unit,
) = StageCard(
  label = stageLabel(4, R.string.play_and_earn_stage_not_confirmed_label),
  icon = { WarningIcon() },
  title = stringResource(R.string.play_and_earn_stage_not_confirmed_title, appName),
) {
  Body(
    pluralStringResource(
      R.plurals.play_and_earn_stage_not_confirmed_body, waitHours, waitHours, appName,
    )
  )
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    // Decision P1: with no proof of an open from Play & Earn, that comes first.
    if (!opened) Bullet(stringResource(R.string.play_and_earn_stage_reason_not_opened, appName))
    Bullet(stringResource(R.string.play_and_earn_stage_reason_installed_before, appName))
    Bullet(stringResource(R.string.play_and_earn_stage_reason_prompt_declined, appName))
    Bullet(stringResource(R.string.play_and_earn_stage_reason_vpn))
  }
  units?.takeIf { it > 0 }?.let {
    val count = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    Text(
      text = pluralStringResource(R.plurals.play_and_earn_stage_units_safe, count, count),
      style = AGTypography.BodyBold,
      color = Palette.Green,
    )
  }
  Note(stringResource(R.string.play_and_earn_stage_support))
  if (opened) {
    PrimaryAction(stringResource(R.string.play_and_earn_stage_other_games_button), onOtherGames)
  } else {
    // The game can be opened from here; other games stay one tap away.
    PrimaryAction(stringResource(R.string.play_and_earn_stage_open_button, appName), onOpen)
    SecondaryOutlinedButton(
      onClick = onOtherGames,
      title = stringResource(R.string.play_and_earn_stage_other_games_button),
    )
  }
}

@Composable
private fun AlreadyInstalledCard(appName: String, onOtherGames: () -> Unit) = StageCard(
  label = null,
  icon = null,
  title = null,
) {
  Body(stringResource(R.string.play_and_earn_stage_already_installed_body, appName))
  PrimaryAction(stringResource(R.string.play_and_earn_stage_other_games_button), onOtherGames)
}

// ------------------------------------------------------------------------------ Building blocks

@Composable
private fun StageCard(
  label: String?,
  icon: (@Composable () -> Unit)?,
  title: String?,
  content: @Composable () -> Unit,
) {
  Column(
    modifier = Modifier
      .padding(16.dp)
      .fillMaxWidth()
      .clip(PaEStageCardShape)
      .background(Palette.GreyDark)
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    label?.let {
      Text(text = it, style = AGTypography.InputsXS, color = Palette.GreyLight)
    }
    if (title != null) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        icon?.invoke()
        Text(text = title, style = AGTypography.InputsL, color = Palette.White)
      }
    }
    content()
  }
}

@Composable
private fun stageLabel(number: Int, label: Int): String =
  "$number · ${stringResource(label).uppercase()}"

@Composable
private fun WarningIcon() {
  Box(
    modifier = Modifier
      .size(24.dp)
      .clip(CircleShape)
      .background(Palette.Yellow100),
    contentAlignment = Alignment.Center,
  ) {
    Text(text = "!", style = AGTypography.InputsM, color = FixedColors.Dark)
  }
}

@Composable
private fun Body(text: String) =
  Text(text = text, style = AGTypography.DescriptionGames, color = Palette.White)

@Composable
private fun Note(text: String) =
  Text(text = text, style = AGTypography.Body, color = Palette.GreyLight)

@Composable
private fun Bullet(text: String) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
  Text(text = "•", style = AGTypography.DescriptionGames, color = Palette.White)
  Text(text = text, style = AGTypography.DescriptionGames, color = Palette.White)
}

@Composable
private fun PrimaryAction(title: String, onClick: () -> Unit) =
  AccentButton(onClick = onClick, title = title)

/** [resId] with its one argument in bold, whatever its place in the translation. */
@Composable
private fun boldArgument(resId: Int, argument: String): AnnotatedString {
  val text = stringResource(resId, argument)
  val start = text.indexOf(argument)
  return buildAnnotatedString {
    if (start < 0) {
      append(text)
    } else {
      append(text.substring(0, start))
      withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(argument) }
      append(text.substring(start + argument.length))
    }
  }
}

private const val POLL_MILLIS = 30_000L
private const val MAX_POLLS = 20
private const val DEFAULT_WAIT_HOURS = 24

// ---------------------------------------------------------------------------------- Previews

@PreviewDark
@Composable
private fun PaEInstallStagesPreview() {
  AptoideTheme {
    Column {
      WaitingOnUserCard(appName = "Blockamo", onOpen = {})
      WaitingOnGameCard("Blockamo", "12:13", checking = false, checkFailed = false, {}, {})
      ConfirmedCard(firstMission = "Finish the tutorial", onPlay = {})
      NotConfirmedCard("Blockamo", opened = false, 24, 310, {}, {})
      AlreadyInstalledCard(appName = "Blockamo", onOtherGames = {})
    }
  }
}
