package com.aptoide.android.aptoidegames.feature_rtb.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeSuggested
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBApp
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBAppsListUiState
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.theme.AptoideTheme

@Composable
fun RTBSectionView(
  bundle: Bundle,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
  onShowLoading: (Boolean) -> Unit = {}
) {
  WithUTM(
    medium = "rtb",
    campaign = "regular",
    content = "home-bundle",
    navigate = navigate,
    shouldSendClickEvents = true
  ) { navigate ->
    ExperimentSlot(
      experiment = homeSuggested,
      surface = "home",
      navigate = navigate,
      // Only on a first launch, until the config answers: today's loading block
      placeholder = { RTBSectionLoading(spaceBy = spaceBy) },
    ) { arm, navigateTo, seen ->
      val look = homeSuggestedLook(arm)
      if (look.columns) {
        RTBSuggestedSectionContent(
          bundle = bundle,
          look = look,
          navigate = navigateTo,
          spaceBy = spaceBy,
          onShowLoading = onShowLoading,
          modifier = seen,
        )
      } else {
        RTBSectionViewContent(
          bundle = bundle,
          navigate = navigateTo,
          spaceBy = spaceBy,
          onShowLoading = onShowLoading,
          modifier = seen,
        )
      }
    }
  }
}

@Composable
private fun RTBSectionViewContent(
  bundle: Bundle,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
  onShowLoading: (Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val (uiState, _) = rememberRTBApps("home-bundle", bundle.timestamp)

  when (uiState) {
    is RTBAppsListUiState.Idle -> {
      Column(modifier = modifier) {
        BundleHeader(
          title = bundle.title,
          icon = bundle.bundleIcon,
          hasMoreAction = true,
          onClick =
            getRTBMoreRouteNavigation(
              bundle = bundle,
              navigate = navigate
            )
        )
        RTBBundleView(
          navigate = navigate,
          apps = uiState.apps,
          onShowLoading = onShowLoading
        )
        Spacer(Modifier.size(spaceBy.dp))
      }
    }

    RTBAppsListUiState.Empty,
    RTBAppsListUiState.Error,
    RTBAppsListUiState.NoConnection,
      -> Unit

    RTBAppsListUiState.Loading -> RTBSectionLoading(spaceBy = spaceBy)
  }
}

@Composable
private fun RTBSectionLoading(spaceBy: Int) {
  LoadingBundleView(height = 184.dp)
  Spacer(Modifier.size(spaceBy.dp))
}

@Composable
fun RTBBundleView(
  navigate: (String) -> Unit,
  apps: List<RTBApp>,
  onShowLoading: (Boolean) -> Unit = {}
) {
  val homeApps = apps.take(9)
  RTBAppsRowView(
    rtbAppsList = homeApps,
    navigate = navigate,
    onShowLoading = onShowLoading
  )
}

@PreviewDark
@Composable
private fun RealBonusBundlePreview() {
  AptoideTheme {
    RTBSectionView(
      bundle = randomBundle,
      navigate = {},
      onShowLoading = {}
    )
  }
}

fun AnalyticsUIContext.isRTB() =
  this.bundleMeta?.tag?.lowercase()?.contains("rtb") ?: false
