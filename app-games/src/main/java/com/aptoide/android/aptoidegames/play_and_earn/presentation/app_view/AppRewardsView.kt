package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionProgress
import cm.aptoide.pt.campaigns.domain.PaEMissionProgressType
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaERewardsState
import cm.aptoide.pt.campaigns.domain.firstOpenMission
import cm.aptoide.pt.campaigns.domain.isTimeBased
import cm.aptoide.pt.campaigns.domain.paeRewardsState
import cm.aptoide.pt.campaigns.presentation.PaEMissionsUiState
import cm.aptoide.pt.campaigns.presentation.rememberPaEMissions
import cm.aptoide.pt.campaigns.presentation.rememberPaEMissionsRefresh
import cm.aptoide.pt.extensions.getPackageInfo
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getMissionHexagonCompletedIcon
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getSmallCoinIcon
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListEmpty
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListError
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListLoading
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListNoConnection
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEProgressIndicator
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGate
import com.aptoide.android.aptoidegames.play_and_earn.rememberIsPaEUsageTrackingEnabled
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaEInstallStatesEnabled
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The game page's Rewards tab.
 * @param appName the game's name, which the install stages (AND-1005) say.
 */
@Composable
fun AppRewardsView(
  packageName: String,
  appName: String,
  navigate: (String) -> Unit = {},
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) {
  // AND-951: a restricted account sees the restricted screen instead, whatever the session says.
  // The game page around it already scrolls.
  PaERestrictedGate(scrollable = false) {
    AppRewardsContent(
      packageName = packageName,
      appName = appName,
      navigate = navigate,
      showBottomSheet = showBottomSheet,
    )
  }
}

@Composable
private fun AppRewardsContent(
  packageName: String,
  appName: String,
  navigate: (String) -> Unit,
  showBottomSheet: ((BottomSheetContent?) -> Unit)?,
) {
  val (missionsState, reload) = rememberPaEMissions(packageName)
  val refresh = rememberPaEMissionsRefresh(packageName)
  // AND-1005: the install stages in place of "Rewards paused"; off, the tab is as in 1.23.4.
  val installStatesEnabled = rememberPaEInstallStatesEnabled()
  val refusal = rememberPaESessionRefusal(packageName)
  val refusalCode = rememberPaESessionRefusalCode(packageName)
  val funnel = rememberPaERewardsFunnel()
  val isUsageTrackingEnabled = rememberIsPaEUsageTrackingEnabled()
  val analytics = rememberPaEAnalytics()
  // AND-1006: a mission row opens its full text.
  val openMission: (PaEMission) -> Unit = { mission ->
    analytics.sendPaEMissionDetailClick(mission.type)
    showBottomSheet?.invoke(PaEMissionDetailSheet(missionSheetContent(mission)))
  }
  val lifecycleOwner = LocalLifecycleOwner.current
  val packageManager = LocalContext.current.packageManager
  val readInstalled = { packageManager.getPackageInfo(packageName) != null }
  var isInstalled by remember(packageName) { mutableStateOf(readInstalled()) }

  DisposableEffect(lifecycleOwner, packageName) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        // Back from the game or from installing it: the install and its
        // confirmation may both have changed.
        isInstalled = readInstalled()
        reload()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val loadedMissions = (missionsState as? PaEMissionsUiState.Idle)?.paeMissions
  val stage = rememberPaEInstallStage(
    packageName = packageName,
    missions = loadedMissions?.takeIf { installStatesEnabled },
    isInstalled = isInstalled,
  )

  // AND-1000: tell the analytics what the tab shows, once per state while it is on screen.
  val attribution = loadedMissions?.attribution
  val showsRefusal = refusal != null
  val showsMissions = missionsState is PaEMissionsUiState.Idle
  // AND-1005: with the switch on, told once the stage is known, with it.
  val stageResult = stage.result.takeIf { installStatesEnabled }
  val stageReady = !installStatesEnabled || stageResult != null
  LaunchedEffect(
    packageName, refusalCode, showsRefusal, showsMissions, attribution, isInstalled, stageResult,
  ) {
    if (showsRefusal || (showsMissions && stageReady)) {
      funnel?.shown(
        packageName = packageName,
        attribution = attribution,
        isInstalled = isInstalled,
        refusal = refusalCode.takeIf { showsRefusal },
        stage = stageResult,
      )
    }
  }

  // AND-950: the backend refused the game's session, so its missions would not count.
  if (refusal != null) {
    PaERefusedView(packageName = packageName, navigate = navigate)
    return
  }

  when (missionsState) {
    is PaEMissionsUiState.Idle -> if (installStatesEnabled) {
      val missions = missionsState.paeMissions.shownMissions(isUsageTrackingEnabled)
      PaEInstallStageView(
        packageName = packageName,
        appName = appName,
        holder = stage,
        firstOpenMission = firstOpenMission(missionsState.paeMissions.checkpoints, missions),
        refresh = refresh,
        navigate = navigate,
        notEligibleReason = missionsState.paeMissions.attribution?.reason,
      ) {
        PaEMissionsList(missionsState.paeMissions, isUsageTrackingEnabled, openMission, reload)
      }
    } else {
      when (
        val state = paeRewardsState(missionsState.paeMissions.attribution, isInstalled)
      ) {
        PaERewardsState.MISSIONS -> {
          // AND-878: time-based missions need the usage-tracking service, so they are hidden
          // with it.
          PaEMissionsList(missionsState.paeMissions, isUsageTrackingEnabled, openMission, reload)
        }

        PaERewardsState.PAUSED,
        PaERewardsState.NOT_ELIGIBLE -> PaERewardsBlockedView(
          packageName = packageName,
          state = state,
          navigate = navigate,
          reason = missionsState.paeMissions.attribution?.reason,
        )
      }
    }

    // AND-1013: never a blank tab. The missions' own answer falls back to the cache when the
    // network fails, so these show only when there is nothing cached for the game.
    PaEMissionsUiState.Loading -> PaEListLoading()
    PaEMissionsUiState.Empty -> PaEMissionsEmpty(onRetry = reload)
    PaEMissionsUiState.NoConnection -> PaEListNoConnection(onRetry = reload)
    PaEMissionsUiState.Error -> PaEListError(onRetry = reload)
  }
}

/** The checkpoints and the shown missions, or, with none of either, says so (AND-1013). */
@Composable
private fun PaEMissionsList(
  answer: PaEMissions,
  isUsageTrackingEnabled: Boolean,
  onOpen: (PaEMission) -> Unit,
  onRetry: () -> Unit,
) {
  if (answer.hasNothingToShow(isUsageTrackingEnabled)) {
    PaEMissionsEmpty(onRetry = onRetry)
  } else {
    Column {
      CheckpointsSection(answer.checkpoints)
      MissionsSection(answer.shownMissions(isUsageTrackingEnabled), onOpen = onOpen)
    }
  }
}

@Composable
private fun PaEMissionsEmpty(onRetry: () -> Unit) = PaEListEmpty(
  title = stringResource(R.string.play_and_earn_missions_empty_title),
  subtitle = stringResource(R.string.play_and_earn_missions_empty_body),
  onRetry = onRetry,
)

/**
 * AND-1013: no checkpoint and no mission the tab would list, so the missions' place says so
 * rather than staying blank.
 */
internal fun PaEMissions.hasNothingToShow(isUsageTrackingEnabled: Boolean): Boolean =
  checkpoints.isEmpty() && shownMissions(isUsageTrackingEnabled).isEmpty()

/**
 * The missions the tab lists. AND-878: time-based missions need the usage-tracking service, so
 * they are hidden with it.
 */
private fun PaEMissions.shownMissions(isUsageTrackingEnabled: Boolean): List<PaEMission> =
  if (isUsageTrackingEnabled) missions else missions.filterNot { it.isTimeBased() }

@Composable
private fun MissionsSection(missions: List<PaEMission>, onOpen: (PaEMission) -> Unit) {
  if (missions.isNotEmpty()) {
    RewardsSection(
      title = stringResource(R.string.play_and_earn_missions_title),
      items = missions,
      itemContent = { mission -> MissionItem(mission, onOpen = { onOpen(mission) }) }
    )
  }
}

@Composable
private fun CheckpointsSection(checkpoints: List<PaEMission>) {
  if (checkpoints.isNotEmpty()) {
    RewardsSection(
      title = stringResource(R.string.play_and_earn_checkpoints_title),
      items = checkpoints,
      itemContent = { checkpoint -> CheckpointItem(checkpoint) },
    )
  }
}

@Composable
private fun RewardsSection(
  title: String,
  items: List<PaEMission>,
  itemContent: @Composable (PaEMission) -> Unit
) {
  Column(
    modifier = Modifier.padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    RewardsSectionHeader(title)
    Column {
      items.forEachIndexed { index, item ->
        itemContent(item)

        if (index < items.size - 1) {
          val isCurrentCompleted = item.progress?.status == PaEMissionStatus.COMPLETED
          val isNextCompleted =
            items[index + 1].progress?.status == PaEMissionStatus.COMPLETED

          if (isCurrentCompleted && isNextCompleted) {
            Divider(
              modifier = Modifier.padding(vertical = 4.dp),
              color = Palette.GreyDark,
              thickness = 1.dp
            )
          } else {
            Spacer(modifier = Modifier.height(16.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun CheckpointItem(checkpoint: PaEMission) {
  val isCompleted = checkpoint.progress?.status == PaEMissionStatus.COMPLETED

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .background(if (isCompleted) Color.Transparent else Palette.GreyDark),
    contentAlignment = Alignment.Center
  ) {
    Row(
      modifier = Modifier.padding(all = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      AptoideAsyncImage(
        modifier = Modifier
          .size(64.dp)
          .graphicsLayer {
            alpha = if (isCompleted) 0.5f else 1f
          },
        data = checkpoint.icon ?: R.drawable.checkpoint_icon,
        contentDescription = null,
        colorFilter = if (isCompleted) ColorFilter.colorMatrix(
          ColorMatrix().apply { setToSaturation(0f) }
        ) else null
      )

      if (isCompleted) {
        Column(
          modifier = Modifier.weight(1f),
        ) {
          Text(
            text = checkpoint.title,
            style = AGTypography.InputsM,
            color = Palette.Grey
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = missionRewardText(checkpoint.units),
            style = AGTypography.InputsS,
            color = Palette.SecondaryAccentText
          )
          Image(
            imageVector = getMissionHexagonCompletedIcon(),
            contentDescription = null,
            modifier = Modifier
              .size(21.dp, 24.dp)
              .shadow(
                elevation = 6.dp,
                shape = CircleShape,
                spotColor = Color(0x80C279FF),
                clip = false
              )
          )
        }
      } else {
        Column(
          modifier = Modifier.padding(top = 5.dp, bottom = 5.dp, end = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = checkpoint.title,
            style = AGTypography.InputsM,
            color = Palette.White
          )
          PaEProgressIndicator(
            progress = checkpoint.progress?.getNormalizedProgress() ?: 0f,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
          ) {
            Text(
              text = missionRewardText(checkpoint.units),
              style = AGTypography.InputsS,
              color = Palette.SecondaryAccentText
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MissionItem(mission: PaEMission, onOpen: () -> Unit) {
  // AND-1006: the row is a button that opens the mission's full text; screen readers announce
  // it with "Open details".
  val modifier = Modifier.clickable(
    role = Role.Button,
    onClickLabel = stringResource(R.string.play_and_earn_mission_open_details),
    onClick = onOpen,
  )
  when (mission.progress?.status) {
    PaEMissionStatus.IN_PROGRESS -> OngoingMissionItem(mission, modifier)
    PaEMissionStatus.COMPLETED -> CompletedMissionItem(mission, modifier)

    PaEMissionStatus.PENDING,
    null -> PendingMissionItem(mission, modifier)
  }
}

/** The row's arrow: says it opens; screen readers skip it. */
@Composable
private fun MissionChevron() {
  Icon(
    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
    contentDescription = null,
    tint = Palette.GreyLight,
    modifier = Modifier.size(20.dp),
  )
}

@Composable
private fun PendingMissionItem(mission: PaEMission, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(Palette.GreyDark),
    contentAlignment = Alignment.Center
  ) {
    Row(
      modifier = Modifier.padding(all = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      AptoideAsyncImage(
        modifier = Modifier.size(64.dp),
        data = mission.icon ?: R.drawable.book,
        contentDescription = null,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = mission.title,
          style = AGTypography.InputsM,
          color = Palette.White
        )
        Text(
          text = mission.description ?: "",
          style = AGTypography.Body,
          color = Palette.GreyLight,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      MissionReward(units = mission.units)
      MissionChevron()
    }
  }
}

@Composable
private fun OngoingMissionItem(mission: PaEMission, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(Palette.GreyDark),
    contentAlignment = Alignment.Center
  ) {
    Row(
      modifier = Modifier.padding(all = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      AptoideAsyncImage(
        modifier = Modifier.size(64.dp),
        data = mission.icon ?: R.drawable.book,
        contentDescription = null,
      )
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Column {
          Text(
            text = mission.title,
            style = AGTypography.InputsM,
            color = Palette.White
          )
          Text(
            text = mission.description ?: "",
            style = AGTypography.Body,
            color = Palette.GreyLight,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }

        PaEProgressIndicator(
          progress = mission.progress?.getNormalizedProgress() ?: 0f,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          val timeLeft = missionTimeLeftText(mission.progress)
          if (timeLeft != null) {
            Text(
              modifier = Modifier.weight(1f),
              text = timeLeft,
              style = AGTypography.Body,
              color = Palette.AccentText
            )
          } else {
            Spacer(modifier = Modifier.weight(1f))
          }

          MissionReward(units = mission.units)
        }
      }
      MissionChevron()
    }
  }
}

/** AND-1006: money then units, "$0.50 · 50 units"; the units alone without a rate. */
@Composable
private fun MissionReward(
  modifier: Modifier = Modifier,
  units: Int
) {
  Text(
    modifier = modifier,
    text = missionRewardText(units),
    style = AGTypography.InputsS,
    color = Palette.SecondaryAccentText,
    textAlign = TextAlign.End,
  )
}

// "X seconds left"/"X minutes left" for seconds-based missions; null for other progress types.
@Composable
private fun missionTimeLeftText(progress: PaEMissionProgress?): String? {
  if (progress?.type != PaEMissionProgressType.SECONDS) return null
  val secondsLeft = (progress.target - (progress.current ?: 0)).coerceAtLeast(0)
  return if (secondsLeft < 60) {
    stringResource(R.string.play_and_earn_mission_seconds_left, secondsLeft)
  } else {
    stringResource(R.string.play_and_earn_mission_minutes_left, secondsLeft / 60)
  }
}

@Composable
private fun CompletedMissionItem(mission: PaEMission, modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxWidth(),
    contentAlignment = Alignment.Center
  ) {
    Row(
      modifier = Modifier.padding(all = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      AptoideAsyncImage(
        modifier = Modifier
          .size(64.dp)
          .graphicsLayer { alpha = 0.5f },
        data = mission.icon ?: R.drawable.book,
        contentDescription = null,
        colorFilter = ColorFilter.colorMatrix(
          ColorMatrix().apply { setToSaturation(0f) }
        )
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = mission.title,
          style = AGTypography.InputsM,
          color = Palette.Grey
        )
        Text(
          text = mission.description ?: "",
          style = AGTypography.Body,
          color = Palette.Grey,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MissionReward(units = mission.units)
        MissionChevron()
        Image(
          imageVector = getMissionHexagonCompletedIcon(),
          contentDescription = null,
          modifier = Modifier
            .size(21.dp, 24.dp)
            .shadow(
              elevation = 6.dp,
              shape = CircleShape,
              spotColor = Color(0x80C279FF),
              clip = false
            )
        )
      }
    }
  }
}

@Composable
private fun RewardsSectionHeader(title: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp)
  ) {
    Image(
      imageVector = getSmallCoinIcon(),
      contentDescription = null
    )
    Text(
      text = title,
      style = AGTypography.InputsL,
      color = Palette.White
    )
  }
}

@Preview
@Composable
fun AppRewardsViewPreview() {
  AppRewardsView(packageName = randomApp.packageName, appName = randomApp.name)
}