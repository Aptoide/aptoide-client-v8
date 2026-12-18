package com.aptoide.android.aptoidegames.installer.presentation

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Downloading
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Error
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Install
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Installed
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Installing
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Migrate
import cm.aptoide.pt.download_view.presentation.DownloadUiState.MigrateAlias
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Outdated
import cm.aptoide.pt.download_view.presentation.DownloadUiState.ReadyToInstall
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Uninstalling
import cm.aptoide.pt.download_view.presentation.DownloadUiState.Waiting
import cm.aptoide.pt.download_view.presentation.randomInstallPackageInfo
import cm.aptoide.pt.download_view.presentation.rememberDownloadState
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.R.string
import com.aptoide.android.aptoidegames.appview.AppRatingAndDownloads
import com.aptoide.android.aptoidegames.appview.showsDownloads
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import kotlin.random.Random

/**
 * The line under an app's name: what the app's download or install is doing, or, while there
 * is none, the app's rating or [idle] in its place.
 *
 * @param idle what the line says while the app is not being downloaded or installed, in place
 *   of the rating; null for the rating.
 */
@Composable
fun ProgressText(
  modifier: Modifier = Modifier,
  app: App,
  showVersionName: Boolean = false,
  idle: (@Composable () -> Unit)? = null,
) {
  val state = rememberDownloadState(app = app)

  ProgressTextContent(
    modifier = modifier,
    app = app,
    state = state,
    showVersionName = showVersionName,
    idle = idle,
  )
}

@Composable
fun ProgressTextWithDownloads(
  modifier: Modifier = Modifier,
  app: App,
) {
  val state = rememberDownloadState(app = app)

  ProgressTextContent(
    modifier = modifier,
    app = app,
    state = state,
    showVersionName = false,
    showDownloads = true
  )
}

@Composable
private fun ProgressTextContent(
  modifier: Modifier = Modifier,
  app: App,
  state: DownloadUiState?,
  showVersionName: Boolean,
  showDownloads: Boolean = false,
  idle: (@Composable () -> Unit)? = null,
) {
  val text = when (state) {
    is Install,
    is Outdated,
    is Installed,
    is Migrate,
      -> app.versionName

    is Waiting -> state.getStateDescription()
    is Downloading -> state.getProgressString()
    is ReadyToInstall -> stringResource(string.install_waiting_installation_message)
    is Installing -> stringResource(string.install_installing_message)
    is Uninstalling -> stringResource(string.uninstalling)

    else -> ""
  }

  when (state) {
    null -> Unit
    is Install,
    is Outdated,
    is Installed,
    is Migrate,
    is MigrateAlias,
      -> if (showVersionName) {
      Text(
        modifier = modifier,
        text = text,
        style = AGTypography.InputsS,
        color = Palette.GreyLight,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1
      )
    } else if (idle != null) {
      idle()
    } else {
      AppRatingAndDownloads(
        rating = app.pRating,
        downloads = if (showDownloads && app.showsDownloads) app.pDownloads else null,
        showRating = app.showsRating,
      )
    }

    is Waiting,
    is Downloading,
    is ReadyToInstall,
    is Installing,
    is Uninstalling,
      -> Text(
      modifier = modifier,
      text = text,
      style = AGTypography.InputsS,
      color = Palette.Primary,
      overflow = TextOverflow.Ellipsis,
      maxLines = 1
    )

    is Error,
      -> GenericErrorLabel(modifier = modifier)
  }
}

@Composable
fun GenericErrorLabel(modifier: Modifier = Modifier) {
  Text(
    modifier = modifier,
    text = stringResource(string.install_error_short_message),
    style = AGTypography.InputsS,
    color = Palette.Error,
    overflow = TextOverflow.Ellipsis,
    maxLines = 1
  )
}

@PreviewDark
@Composable
fun ProgressTextContentInstalledPreview() {
  AptoideTheme {
    ProgressTextContent(
      app = randomApp,
      state = Installed({}, {}),
      showVersionName = true
    )
  }
}

@PreviewDark
@Composable
fun ProgressTextContentInstallingPreview() {
  AptoideTheme {
    ProgressTextContent(
      app = randomApp,
      state = Downloading(randomInstallPackageInfo, Random.nextInt(0, 100), {}),
      showVersionName = Random.nextBoolean()
    )
  }
}

@PreviewDark
@Composable
fun ProgressTextContentErrorPreview() {
  AptoideTheme {
    ProgressTextContent(
      app = randomApp,
      state = Error(retryWith = {}),
      showVersionName = Random.nextBoolean()
    )
  }
}
