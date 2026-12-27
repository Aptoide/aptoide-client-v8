package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Divider
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.download_view.presentation.ExecutionBlocker.UNMETERED
import cm.aptoide.pt.download_view.presentation.downloadUiStates
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import java.math.BigDecimal
import com.aptoide.android.aptoidegames.R.string
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallButton
import com.aptoide.android.aptoidegames.design_system.SecondaryOutlinedButton
import com.aptoide.android.aptoidegames.design_system.SecondarySmallOutlinedButton
import com.aptoide.android.aptoidegames.drawables.icons.getError
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewState
import com.aptoide.android.aptoidegames.installer.presentation.PlayAttributionLabel
import com.aptoide.android.aptoidegames.installer.presentation.getProgressString
import com.aptoide.android.aptoidegames.installer.presentation.installViewStates
import com.aptoide.android.aptoidegames.installer.presentation.toInstallViewState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEInstallClickEntry
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

@PreviewDark
@Composable
private fun PaEInstallViewProcessingPreview() {
  // A contrast divider to highlight items boundaries
  val divider = @Composable {
    Divider(
      color = Color.Green.copy(alpha = 0.2f),
      thickness = 8.dp
    )
  }
  val states = remember { downloadUiStates }
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Column(
      modifier = Modifier.verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.Center,
    ) {
      states.forEach {
        divider()
        PaEInstallViewContent(
          installViewState = it.toInstallViewState(randomApp),
          packageName = randomApp.packageName,
        )
      }
      divider()
    }
  }
}

@Composable
fun PaEInstallView(
  app: App,
  modifier: Modifier = Modifier,
  rewardAmount: BigDecimal? = null,
  onInstallStarted: () -> Unit = {},
  onCancel: () -> Unit = {},
  navigate: ((String) -> Unit)? = null,
  showUninstall: Boolean = false,
  /** AND-1006: whether the game is on the phone, as this button sees it, on each change. */
  onInstalledChange: (Boolean) -> Unit = {},
) {
  val mmpInstallClick = rememberPaEMmpInstallClick(
    packageName = app.packageName,
    entry = PaEInstallClickEntry.APPVIEW,
    // The card the user opened this game from, when they came from a list.
    position = AnalyticsContext.current.itemPosition,
  )
  val installViewState = installViewStates(
    app = app,
    onInstallStarted = mmpInstallClick.onInstallStarted(onInstallStarted),
    onCancel = onCancel,
    prefetchPlayCatalog = true,
  )
  TrackPaEMmpInstallState(mmpInstallClick = mmpInstallClick, uiState = installViewState.uiState)
  installViewState.uiState?.let { uiState ->
    val installed = uiState is DownloadUiState.Installed || uiState is DownloadUiState.Outdated
    val currentOnInstalledChange by rememberUpdatedState(onInstalledChange)
    LaunchedEffect(installed) { currentOnInstalledChange(installed) }
  }
  val uninstallLabel = stringResource(string.uninstall_button)

  // A Play & Earn game is only downloaded by a signed-in user (AND-876): logged-out taps go to
  // sign-in first and the install resumes on return.
  val installLoginGate = rememberPaEInstallLoginGate(
    app = app,
    navigate = navigate,
    rewardAmount = rewardAmount,
  )
  ResumePendingPaEInstall(app = app, uiState = installViewState.uiState)

  PaEInstallViewContent(
    installViewState = installViewState,
    packageName = app.packageName,
    navigate = navigate,
    rewardAmount = rewardAmount,
    showUninstall = showUninstall,
    installLoginGate = installLoginGate,
    modifier = modifier.clearAndSetSemantics {
      installViewState.actionLabel?.let {
        onClick(label = it) {
          when (val uiState = installViewState.uiState) {
            is DownloadUiState.Install -> installLoginGate.guard(uiState.install)
            is DownloadUiState.Outdated -> installLoginGate.guard(uiState.update)
            is DownloadUiState.Waiting -> uiState.action
            is DownloadUiState.Downloading -> uiState.cancel
            is DownloadUiState.Installed -> uiState.open
            is DownloadUiState.Error -> uiState.retry
            else -> null
          }?.invoke()
          true
        }
      }
      if (showUninstall) {
        when (val uiState = installViewState.uiState) {
          is DownloadUiState.Outdated -> uiState.uninstall
          is DownloadUiState.Installed -> uiState.uninstall
          else -> null
        }?.let { uninstall ->
          customActions = listOf(
            CustomAccessibilityAction(label = uninstallLabel) {
              uninstall()
              true
            }
          )
        }
      }
      this.contentDescription = installViewState.contentDescription
      stateDescription = installViewState.stateDescription
      liveRegion = LiveRegionMode.Assertive
    },
  )
}

@Composable
private fun PaEInstallViewContent(
  installViewState: InstallViewState,
  packageName: String,
  modifier: Modifier = Modifier,
  navigate: ((String) -> Unit)? = null,
  rewardAmount: BigDecimal? = null,
  verticalSpacing: Dp = 8.dp,
  horizontalSpacing: Dp = 24.dp,
  showUninstall: Boolean = false,
  installLoginGate: PaEInstallLoginGate = PaEInstallLoginGate.None,
) = Column(
  modifier = modifier
    .fillMaxWidth()
    .wrapContentHeight(),
  horizontalAlignment = Alignment.CenterHorizontally,
) {
  when (val state = installViewState.uiState) {
    null -> Unit
    is DownloadUiState.Install -> PaELargeCoinButton(
      title = installViewState.actionLabel ?: "",
      onClick = installLoginGate.guard(state.install),
      modifier = Modifier.fillMaxWidth(),
    )

    is DownloadUiState.Migrate -> PaELargeCoinButton(
      title = installViewState.actionLabel ?: "",
      onClick = installLoginGate.guard(state.migrate),
      modifier = Modifier.fillMaxWidth(),
    )

    is DownloadUiState.MigrateAlias -> PaELargeCoinButton(
      title = installViewState.actionLabel ?: "",
      onClick = installLoginGate.guard(state.migrateAlias),
      modifier = Modifier.fillMaxWidth(),
    )

    is DownloadUiState.Outdated -> if (showUninstall) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PaELargeCoinButton(
          title = installViewState.actionLabel ?: "",
          onClick = installLoginGate.guard(state.update),
          modifier = Modifier.fillMaxWidth(),
        )
        SecondaryOutlinedButton(
          title = stringResource(string.uninstall_button),
          onClick = state.uninstall,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    } else {
      PaELargeCoinButton(
        title = installViewState.actionLabel ?: "",
        onClick = installLoginGate.guard(state.update),
        modifier = Modifier.fillMaxWidth(),
      )
    }

    is DownloadUiState.Waiting -> PaEProgressView(
      title = installViewState.stateDescription,
      verticalSpacing = verticalSpacing,
      horizontalSpacing = horizontalSpacing,
    ) {
      state.action?.let {
        if (state.blocker == UNMETERED) {
          PrimarySmallButton(
            title = installViewState.actionLabel,
            onClick = it,
          )
        } else {
          SecondarySmallOutlinedButton(
            title = installViewState.actionLabel,
            onClick = it,
          )
        }
      }
    }

    is DownloadUiState.Downloading -> PaEProgressView(
      title = state.getProgressString(),
      progressValue = state.downloadProgress,
      verticalSpacing = verticalSpacing,
      horizontalSpacing = horizontalSpacing,
    ) {
      SecondarySmallOutlinedButton(
        title = installViewState.actionLabel,
        onClick = state.cancel,
      )
    }

    is DownloadUiState.ReadyToInstall -> PaEProgressView(
      title = installViewState.stateDescription,
      verticalSpacing = verticalSpacing,
      horizontalSpacing = horizontalSpacing,
    ) {
      SecondarySmallOutlinedButton(
        title = installViewState.actionLabel,
        onClick = state.cancel,
      )
    }

    is DownloadUiState.Installing -> PaEProgressView(
      title = installViewState.stateDescription,
      verticalSpacing = verticalSpacing,
      horizontalSpacing = horizontalSpacing,
    )

    is DownloadUiState.Uninstalling -> PaEProgressView(
      title = installViewState.stateDescription,
      verticalSpacing = verticalSpacing,
      horizontalSpacing = horizontalSpacing,
    )

    is DownloadUiState.Installed -> if (showUninstall) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PaEPlayButton(
          onClick = state.open,
          packageName = packageName,
          navigate = navigate,
          rewardAmount = rewardAmount,
          modifier = Modifier.fillMaxWidth(),
        )
        SecondaryOutlinedButton(
          title = stringResource(string.uninstall_button),
          onClick = state.uninstall,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    } else {
      PaEPlayButton(
        onClick = state.open,
        packageName = packageName,
        navigate = navigate,
        rewardAmount = rewardAmount,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    is DownloadUiState.Error -> Row(
      modifier = Modifier
        .fillMaxWidth()
        .wrapContentHeight(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
    ) {
      PaEInstallViewError(
        modifier = Modifier
          .padding(end = 16.dp)
          .weight(1f)
      )
      PrimaryButton(
        modifier = Modifier.width(136.dp),
        title = installViewState.actionLabel,
        onClick = state.retry,
      )
    }
  }
  if (installViewState.showPlayAttribution) {
    PlayAttributionLabel(modifier = Modifier.padding(top = 4.dp))
  }
}

@Composable
private fun PaEPlayButton(
  onClick: () -> Unit,
  packageName: String,
  navigate: ((String) -> Unit)?,
  modifier: Modifier = Modifier,
  rewardAmount: BigDecimal? = null,
) {
  // AND-901: the service mode (usage tracking or status heartbeats) is picked per game at tap
  // time; Play never asks for permissions, only for sign-in.
  val playTap = rememberPaEPlayTap(packageName = packageName, navigate = navigate)

  val title = if (rewardAmount != null) {
    stringResource(string.play_and_earn_play_and_earn_up_to_button, rewardAmount.toDouble())
  } else {
    stringResource(string.play_and_earn_play_button)
  }

  PaELargeCoinButton(
    title = title,
    onClick = playTap.guard(onClick),
    modifier = modifier,
  )
}

@Composable
private fun PaEInstallViewError(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Image(
      contentScale = ContentScale.Inside,
      imageVector = getError(Palette.Error),
      contentDescription = null,
      modifier = Modifier
        .padding(end = 4.dp)
        .size(16.dp)
    )
    Text(
      text = stringResource(string.install_error_short_message),
      style = AGTypography.InputsM,
      color = Palette.Error
    )
  }
}

@Composable
private fun PaEProgressView(
  title: String,
  progressValue: Int? = null,
  verticalSpacing: Dp,
  horizontalSpacing: Dp,
  content: @Composable RowScope.() -> Unit = {},
) {
  val tintColor = Palette.Primary
  Row(
    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
    verticalAlignment = Alignment.Bottom,
  ) {
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(verticalSpacing),
    ) {
      Text(
        text = title,
        style = AGTypography.InputsS,
        color = tintColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      LinearProgress(
        progress = progressValue?.takeIf { it >= 0 },
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp)
          .height(8.dp),
        backgroundColor = Palette.Grey,
        color = tintColor
      )
    }
    content()
  }
}

@Composable
private fun LinearProgress(
  progress: Int?,
  backgroundColor: Color,
  color: Color,
  modifier: Modifier = Modifier,
) = progress?.let {
  LinearProgressIndicator(
    progress = it / 100f,
    modifier = modifier,
    backgroundColor = backgroundColor,
    color = color
  )
} ?: LinearProgressIndicator(
  modifier = modifier,
  backgroundColor = backgroundColor,
  color = color
)
