package com.aptoide.android.aptoidegames.installer.analytics

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.UTMInfo
import com.aptoide.android.aptoidegames.installer.InstallCampaigns
import com.aptoide.android.aptoidegames.installer.ff.PreApprovalExperiment
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AnalyticsInjectionsProvider @Inject constructor(
  val installAnalytics: InstallAnalytics,
  val preApprovalExperiment: PreApprovalExperiment,
  val installCampaigns: InstallCampaigns,
) : ViewModel()

@Composable
fun rememberInstallAnalytics(): InstallAnalytics = runPreviewable(
  preview = { object : InstallAnalytics {} },
  real = {
    val vm = hiltViewModel<AnalyticsInjectionsProvider>()
    vm.installAnalytics
  }
)

@Composable
fun rememberPreApprovalExperiment(): PreApprovalExperiment? = runPreviewable(
  preview = { null },
  real = {
    val vm = hiltViewModel<AnalyticsInjectionsProvider>()
    vm.preApprovalExperiment
  }
)

/**
 * Reports the start of an install to the campaign of its app, with the UTM of where it
 * started and whether that was the page of the app: see [InstallCampaigns].
 */
@Composable
fun rememberInstallCampaigns(): (App, UTMInfo, Boolean) -> Unit = runPreviewable(
  preview = { { _: App, _: UTMInfo, _: Boolean -> } },
  real = {
    val vm = hiltViewModel<AnalyticsInjectionsProvider>()
    vm.installCampaigns::onInstallStarted
  }
)
