package com.aptoide.android.aptoidegames.installer.presentation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Divider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.download_view.presentation.ExecutionBlocker.UNMETERED
import cm.aptoide.pt.download_view.presentation.downloadUiStates
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.AccentSmallButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.design_system.SecondarySmallOutlinedButton
import com.aptoide.android.aptoidegames.installer.FEED_INSTALL_DIVERTS_TO_APPVIEW
import com.aptoide.android.aptoidegames.theme.AptoideTheme

@PreviewDark
@Composable
fun InstallViewShortPreview() {
  // A contrast divider to highlight items boundaries
  val divider = @Composable {
    Divider(
      color = Color.Green.copy(alpha = 0.2f),
      thickness = 8.dp
    )
  }
  val states = remember { downloadUiStates }
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Column(verticalArrangement = Arrangement.Center) {
      states.forEach {
        divider()
        InstallViewShortContent(installViewState = it.toInstallViewState(randomApp))
      }
      divider()
    }
  }
}

@Composable
fun InstallViewShort(
  app: App,
  modifier: Modifier = Modifier,
  onInstallStarted: () -> Unit = {},
  onCancel: () -> Unit = {},
  onOpen: () -> Unit = {},
  cancelable: Boolean = true,
  prefetchPlayCatalog: Boolean = false,
  onNavigateToAppView: (() -> Unit)? = null,
) {
  val installViewState = installViewStates(
    app = app,
    onInstallStarted = onInstallStarted,
    onCancel = onCancel,
    prefetchPlayCatalog = prefetchPlayCatalog,
  )

  InstallViewShortContent(
    installViewState = installViewState,
    modifier = modifier,
    onOpen = onOpen,
    cancelable = cancelable,
    onNavigateToAppView = onNavigateToAppView,
  )
}

@Composable
private fun InstallViewShortContent(
  installViewState: InstallViewState,
  modifier: Modifier = Modifier,
  onOpen: () -> Unit = {},
  cancelable: Boolean = true,
  onNavigateToAppView: (() -> Unit)? = null,
) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
  // Non-null only where this card must hand the install over to AppView instead of starting
  // it here - see [appViewDiversion]
  val divert = installViewState.uiState.appViewDiversion(
    onNavigateToAppView = onNavigateToAppView,
    divertsToAppView = FEED_INSTALL_DIVERTS_TO_APPVIEW,
  )
  // Non-null once the new services refused this row's install, which trying again cannot
  // change: the app view tells why - see [refusalDiversion]
  val refusal = installViewState.uiState.refusalDiversion(
    onNavigateToAppView = onNavigateToAppView,
    alreadyDiverted = divert != null,
  )
  // The first change of state after a tap on this row is its answer: when it is a refusal
  // the app view opens by itself, once. Shown again, the row opens it from its button
  val rowTap = remember { RowTap() }
  LaunchedEffect(installViewState.uiState) {
    rowTap.answeredBy(refusal)?.invoke()
  }
  val tapping: (() -> Unit) -> () -> Unit = { action ->
    {
      rowTap.tapped()
      action()
    }
  }
  when (val state = installViewState.uiState) {
    is DownloadUiState.Install -> PrimarySmallButton(
      onClick = divert ?: tapping(state.install),
      modifier = modifier,
      title = installViewState.actionLabel,
    )

    is DownloadUiState.Migrate -> AccentSmallButton(
      onClick = divert ?: tapping(state.migrate),
      modifier = modifier,
      title = installViewState.actionLabel,
    )

    is DownloadUiState.MigrateAlias -> AccentSmallButton(
      onClick = divert ?: tapping(state.migrateAlias),
      modifier = modifier,
      title = installViewState.actionLabel,
    )

    is DownloadUiState.Outdated -> PrimarySmallButton(
      onClick = divert ?: tapping(state.update),
      modifier = modifier,
      title = installViewState.actionLabel,
    )

    is DownloadUiState.Waiting -> {
      state.action?.let {
        if (state.blocker != UNMETERED && cancelable) {
          SecondarySmallOutlinedButton(
            onClick = it,
            modifier = modifier,
            title = installViewState.actionLabel,
          )
        }
      }
    }

    is DownloadUiState.Downloading -> if (cancelable) {
      SecondarySmallOutlinedButton(
        onClick = state.cancel,
        modifier = modifier,
        title = installViewState.actionLabel,
      )
    }

    is DownloadUiState.ReadyToInstall -> if (cancelable) {
      SecondarySmallOutlinedButton(
        onClick = state.cancel,
        modifier = modifier,
        title = installViewState.actionLabel,
      )
    }

    is DownloadUiState.Installed -> PrimarySmallOutlinedButton(
      onClick = {
        onOpen()
        state.open()
      },
      modifier = modifier,
      title = installViewState.actionLabel,
    )

    is DownloadUiState.Error -> PrimarySmallButton(
      onClick = divert ?: refusal ?: tapping(state.retry),
      modifier = modifier,
      title = if (refusal != null) {
        stringResource(R.string.appview_details_tab_title)
      } else {
        installViewState.actionLabel
      },
    )

    null,
    is DownloadUiState.Installing,
    is DownloadUiState.Uninstalling,
      -> Unit
  }
  // A diverted button cannot start an install, so it needs no attribution - and leaving it out
  // keeps the card rendering the same whether or not the shared catalog cache is already warm
  if (installViewState.showPlayAttribution && divert == null) {
    PlayAttributionLabel(modifier = Modifier.padding(top = 2.dp))
  }
}
