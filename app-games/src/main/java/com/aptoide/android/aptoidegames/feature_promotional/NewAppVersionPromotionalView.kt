package com.aptoide.android.aptoidegames.feature_promotional

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.download_view.presentation.rememberDownloadState
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.presentation.AppUiState
import cm.aptoide.pt.feature_apps.presentation.rememberApp
import cm.aptoide.pt.feature_home.domain.Bundle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

@Composable
fun NewAppVersionPromotionalView(
  bundle: Bundle,
  navigate: (String) -> Unit,
  spaceBy: Int = 0
) {
  bundle.view?.let {
    val (uiState, _) = rememberApp(it)

    when (uiState) {
      is AppUiState.Idle -> {
        NewAppVersionPromotional(uiState.app, bundle.title, navigate)
        Spacer(Modifier.size(spaceBy.dp))
      }

      is AppUiState.Loading -> {
        LoadingView()
        Spacer(Modifier.size(spaceBy.dp))
      }
      is AppUiState.NoConnection,
      is AppUiState.Error,
      is AppUiState.Unavailable -> Unit
    }
  }
}

@Composable
private fun NewAppVersionPromotional(app: App, label: String, navigate: (String) -> Unit) {
  val downloadState = rememberDownloadState(app)
  val isDownloading = remember(downloadState) {
    isDownloading(downloadState)
  }

  Column(
    modifier = Modifier
      .padding(horizontal = 16.dp)
      .clickable(onClick = { navigate(buildAppViewRoute(app)) })
  ) {
    AptoidePromotionalFeatureGraphicImage(app.featureGraphic, label)
    Row(
      modifier = Modifier.padding(top = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      AppIconWProgress(
        app = app,
        contentDescription = null,
        modifier = Modifier.size(40.dp),
      )
      Column(
        modifier = Modifier
          .padding(start = 8.dp, end = 8.dp)
          .weight(1f),
        verticalArrangement = Arrangement.Center
      ) {
        Text(
          text = app.name,
          modifier = Modifier
            .clearAndSetSemantics {}
            .wrapContentHeight(unbounded = true),
          color = Palette.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = AGTypography.DescriptionGames
        )
        if (isDownloading) {
          ProgressText(
            modifier = Modifier.wrapContentHeight(unbounded = true, align = Alignment.Top),
            app = app,
            showVersionName = false
          )
        } else {
          AppInfo(app)
        }
      }
      // No diversion or prefetch: Type.NEW_APP_VERSION is in EXCLUDED_HOME_BUNDLE_TYPES for the
      // gplay source set, so this never renders where an inline install can happen. Adding
      // it back to the feed means wiring onNavigateToAppView here too, or the Play
      // attribution goes missing.
      InstallViewShort(app = app)
    }
  }
}

@Composable
private fun AppInfo(app: App) {
  Row(
    modifier = Modifier
      .wrapContentHeight(
        unbounded = true,
        align = Alignment.Top
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      modifier = Modifier
        .padding(end = 8.dp),
      text = stringResource(R.string.promotional_new_version),
      maxLines = 1,
      color = Palette.Primary,
      style = AGTypography.InputsXS,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      modifier = Modifier
        .padding(end = 8.dp),
      text = app.versionName,
      color = Palette.GreyLight,
      maxLines = 1,
      style = AGTypography.InputsXS,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
