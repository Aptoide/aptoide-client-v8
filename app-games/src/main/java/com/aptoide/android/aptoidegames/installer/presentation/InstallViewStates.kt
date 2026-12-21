package com.aptoide.android.aptoidegames.installer.presentation

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.download_view.presentation.ConstraintsResolver
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.download_view.presentation.ExecutionBlocker.CONNECTION
import cm.aptoide.pt.download_view.presentation.ExecutionBlocker.QUEUE
import cm.aptoide.pt.download_view.presentation.ExecutionBlocker.UNMETERED
import cm.aptoide.pt.download_view.presentation.rememberConsumeInlineFallback
import cm.aptoide.pt.download_view.presentation.rememberDownloadState
import cm.aptoide.pt.extensions.hidable
import cm.aptoide.pt.extensions.isActiveNetworkMetered
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.extensions.toMb
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.toMMPLinkerCampaign
import cm.aptoide.pt.install_manager.dto.Constraints
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.dto.InstallAction
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.apkfy.isFreeFire
import com.aptoide.android.aptoidegames.apkfy.isRoblox
import com.aptoide.android.aptoidegames.feature_oos.OutOfSpaceDialog
import com.aptoide.android.aptoidegames.installer.CatalogStatus
import com.aptoide.android.aptoidegames.installer.analytics.AnalyticsInstallPackageInfoMapper
import com.aptoide.android.aptoidegames.installer.analytics.InstallAnalytics
import com.aptoide.android.aptoidegames.installer.analytics.getNetworkType
import com.aptoide.android.aptoidegames.installer.analytics.rememberInstallAnalytics
import com.aptoide.android.aptoidegames.installer.analytics.rememberScheduledInstalls
import com.aptoide.android.aptoidegames.installer.installConstraints
import com.aptoide.android.aptoidegames.installer.notifications.rememberInstallerNotifications
import com.aptoide.android.aptoidegames.installer.rememberInstallerQueueHandler
import com.aptoide.android.aptoidegames.installer.wifiInstallConstraints
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.network.presentation.NetworkPreferencesViewModel
import com.aptoide.android.aptoidegames.network.presentation.WifiPromptDialog
import com.aptoide.android.aptoidegames.network.presentation.WifiPromptType
import com.aptoide.android.aptoidegames.network.rememberDownloadOverWifi
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.installs.rememberPaEPlayInstallStarted
import com.aptoide.android.aptoidegames.play_and_earn.presentation.permissions.hasOverlayPermission
import com.aptoide.android.aptoidegames.play_and_earn.presentation.permissions.hasUsageStatsPermissionStatus

const val MAX_APP_SIZE_METERED_DOWNLOAD = 500

/**
 * Whether an install asks before it downloads: on a [metered] network, when the user chose
 * to download over Wi-Fi only or the app ([appSize], in bytes) is over the limit.
 */
internal fun asksBeforeMeteredDownload(metered: Boolean, wifiOnly: Boolean, appSize: Long) =
  metered && (wifiOnly || appSize.toMb() > MAX_APP_SIZE_METERED_DOWNLOAD)

data class InstallViewState(
  val uiState: DownloadUiState?,
  val contentDescription: String,
  val stateDescription: String,
  val actionLabel: String?,
  val showPlayAttribution: Boolean = false,
  val availability: InstallAvailability = InstallAvailability.AVAILABLE,
)

@Composable
fun installViewStates(
  app: App,
  onInstallStarted: () -> Unit = {},
  onCancel: () -> Unit = {},
  autoOpenAfterInstall: Boolean? = null,
  prefetchPlayCatalog: Boolean = false,
  judgedByFiles: Boolean = false,
): InstallViewState {
  val catalogStatus = rememberCatalogStatus(app = app, prefetch = prefetchPlayCatalog)
  val isPlayCatalog = catalogStatus == CatalogStatus.IN_CATALOG
  // Only the app view looks the catalog up, which is also the only place that may withhold
  // an install
  // [judgedByFiles] is for a view that has somewhere to say why there is no install, on a
  // build that installs from the files the new services list; such a build has no catalog
  val availability = if (judgedByFiles) {
    fileAvailability(app, deviceSdk = Build.VERSION.SDK_INT)
  } else {
    installAvailability(app, catalogStatus, onAppView = prefetchPlayCatalog)
  }
  val context = LocalContext.current
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val installAnalytics = rememberInstallAnalytics()
  val paePlayInstallStarted = rememberPaEPlayInstallStarted()
  val downloadUiState = rememberDownloadState(
    app = app,
    onInlineInstallLaunched = { isUpdate ->
      installAnalytics.sendClickEvent(
        app = app,
        networkType = context.getNetworkType(),
        analyticsContext = analyticsContext.copy(
          installAction = if (isUpdate) InstallAction.UPDATE else InstallAction.INSTALL
        ),
        autoOpenAfterInstall = autoOpenAfterInstall,
        installMethod = if (app.isFreeFire() || app.isRoblox()) {
          // Overlay-only titles: a Play details referral, not a Catalog Access install
          InstallAnalytics.METHOD_PLAY_OVERLAY
        } else {
          InstallAnalytics.METHOD_PLAY_INLINE
        },
      )
      if (analyticsContext.currentScreen != "AppView") {
        app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo = utmContext)
      }
      app.campaigns?.toAptoideMMPCampaign()?.sendDownloadEvent(utmInfo = utmContext)
      app.campaigns?.toMMPLinkerCampaign()?.sendDownloadEvent()
      // AND-954: a Play & Earn game installed by Google Play sends its install click here; the
      // install manager tells the others.
      if (!isUpdate) paePlayInstallStarted(app.packageName)

      // The regular path reports install start when the constraints resolver resolves,
      // which diverted installs never reach - without this, screens reacting to install
      // start (e.g. apkfy's Play & Earn reward routing) miss Play-side installs entirely
      onInstallStarted()
    }
  )
  // True exactly once when a rejected inline install continues through the regular path:
  // that start was already reported at the inline launch above, so the click/campaign
  // analytics and onInstallStarted must not fire a second time for the same user action
  val consumeInlineFallback = rememberConsumeInlineFallback(app)
  val installerNotifications = rememberInstallerNotifications()
  val (saveAppDetails) = rememberSaveAppDetails()
  val downloadOnlyOverWifi = rememberDownloadOverWifi()
  val scheduledInstallListener = rememberScheduledInstalls()
  val installerQueueHandler = rememberInstallerQueueHandler()
  val paeAnalytics = rememberPaEAnalytics()

  var canceled by remember { mutableStateOf(false) }
  LaunchedEffect(key1 = downloadUiState) {
    if (downloadUiState is DownloadUiState.Install && canceled) {
      onCancel()
    }
  }

  val resolver: ConstraintsResolver = installWithChecksResolver(app)

  val uiState: DownloadUiState? by remember(key1 = downloadUiState) {
    derivedStateOf {
      when (downloadUiState) {
        null -> null
        is DownloadUiState.Install -> DownloadUiState.Install(
          resolver = resolver.onResolvedNotNull {
            if (!consumeInlineFallback()) {
              installAnalytics.sendClickEvent(
                app = app,
                networkType = context.getNetworkType(),
                analyticsContext = analyticsContext.copy(installAction = InstallAction.INSTALL),
                autoOpenAfterInstall = autoOpenAfterInstall,
              )

              if (analyticsContext.currentScreen != "AppView") {
                app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo = utmContext)
              }
              app.campaigns?.toAptoideMMPCampaign()?.sendDownloadEvent(utmInfo = utmContext)
              app.campaigns?.toMMPLinkerCampaign()?.sendDownloadEvent()

              onInstallStarted()
            }
            scheduledInstallListener.listenToWifiStart(app.packageName)
            saveAppDetails(app) {
              installerNotifications.onInstallationQueued(app.packageName)
            }
          },
          installWith = {
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext =
              analyticsContext.copy(installAction = InstallAction.INSTALL)
            downloadUiState.installWith(it)
          }
        )

        is DownloadUiState.Outdated -> DownloadUiState.Outdated(
          open = downloadUiState.open,
          resolver = resolver.onResolvedNotNull {
            if (!consumeInlineFallback()) {
              installAnalytics.sendClickEvent(
                app = app,
                networkType = context.getNetworkType(),
                analyticsContext = analyticsContext.copy(installAction = InstallAction.UPDATE),
              )

              if (analyticsContext.currentScreen != "AppView") {
                app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo = utmContext)
              }
              app.campaigns?.toAptoideMMPCampaign()?.sendDownloadEvent(utmInfo = utmContext)
              app.campaigns?.toMMPLinkerCampaign()?.sendDownloadEvent()

              onInstallStarted()
            }
            scheduledInstallListener.listenToWifiStart(app.packageName)
            saveAppDetails(app) {
              installerNotifications.onInstallationQueued(app.packageName)
            }
          },
          updateWith = {
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.UPDATE)
            downloadUiState.updateWith(it)
          },
          uninstall = {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.UNINSTALL),
            )
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.UNINSTALL)
            downloadUiState.uninstall()
          }
        )

        is DownloadUiState.Migrate -> DownloadUiState.Migrate(
          open = downloadUiState.open,
          resolver = resolver.onResolvedNotNull {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.MIGRATE),
            )

            if (analyticsContext.currentScreen != "AppView") {
              app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo = utmContext)
            }
            app.campaigns?.toAptoideMMPCampaign()?.sendDownloadEvent(utmInfo = utmContext)
            app.campaigns?.toMMPLinkerCampaign()?.sendDownloadEvent()

            onInstallStarted()
            scheduledInstallListener.listenToWifiStart(app.packageName)
            saveAppDetails(app) {
              installerNotifications.onInstallationQueued(app.packageName)
            }
          },
          migrateWith = {
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.MIGRATE)
            downloadUiState.migrateWith(it)
          },
          uninstall = {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.UNINSTALL),
            )
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.UNINSTALL)
            downloadUiState.uninstall()
          }
        )

        is DownloadUiState.MigrateAlias -> DownloadUiState.MigrateAlias(
          resolver = resolver.onResolvedNotNull {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.MIGRATE_ALIAS),
            )

            if (analyticsContext.currentScreen != "AppView") {
              app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo = utmContext)
            }
            app.campaigns?.toAptoideMMPCampaign()?.sendDownloadEvent(utmInfo = utmContext)
            app.campaigns?.toMMPLinkerCampaign()?.sendDownloadEvent()
            
            onInstallStarted()
            scheduledInstallListener.listenToWifiStart(app.packageName)
            saveAppDetails(app) {
              installerNotifications.onInstallationQueued(app.packageName)
            }
          },
          migrateAliasWith = {
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.MIGRATE_ALIAS)
            downloadUiState.migrateAliasWith(it)
          }
        )

        is DownloadUiState.Waiting -> DownloadUiState.Waiting(
          installPackageInfo = downloadUiState.installPackageInfo,
          blocker = downloadUiState.blocker,
          action = downloadUiState.action?.let { cancel ->
            when (downloadUiState.blocker) {
              UNMETERED -> { ->
                installAnalytics.sendResumeDownloadClick(
                  app = app,
                  downloadOnlyOverWifiSetting = downloadOnlyOverWifi
                )
                cancel()
                installerQueueHandler.clearRemainingQueue(app.packageName)
              }

              else -> { ->
                canceled = true
                installAnalytics.sendOnInstallationRemovedFromQueue(
                  packageName = app.packageName,
                  installPackageInfo = downloadUiState.installPackageInfo
                )
                installAnalytics.sendDownloadCancel(app, analyticsContext)
                // While task is the queue the Package Downloader will not be called and cancellation
                // will not be caught by the  Package Downloader probe.
                // So we need to call this event here
                installAnalytics.sendDownloadCanceledInQueueEvent(
                  packageName = app.packageName,
                  installPackageInfo = downloadUiState.installPackageInfo
                )
                cancel()
                installerQueueHandler.clearRemainingQueue(app.packageName)
              }
            }
          }
        )

        is DownloadUiState.Downloading -> DownloadUiState.Downloading(
          installPackageInfo = downloadUiState.installPackageInfo,
          downloadProgress = downloadUiState.downloadProgress,
          cancel = {
            canceled = true
            installAnalytics.sendDownloadCancel(app, analyticsContext)
            downloadUiState.cancel()
          }
        )

        is DownloadUiState.ReadyToInstall -> DownloadUiState.ReadyToInstall(
          cancel = {
            canceled = true
            installAnalytics.sendDownloadCancel(app, analyticsContext)
            downloadUiState.cancel()
          }
        )

        is DownloadUiState.Installing,
        is DownloadUiState.Uninstalling,
          -> downloadUiState

        is DownloadUiState.Installed -> DownloadUiState.Installed(
          open = {
            installAnalytics.sendOpenClick(
              packageName = app.packageName,
              hasAPPCBilling = app.isAppCoins,
              analyticsContext = analyticsContext,
            )
            runCatching {
              if (analyticsContext.isPlayAndEarn) {
                paeAnalytics.sendPaEPlayClick(app.packageName, analyticsContext)

                if (context.hasUsageStatsPermissionStatus() && context.hasOverlayPermission()) {
                  paeAnalytics.sendPaEAppLaunched(app.packageName, analyticsContext)
                }
              }
            }

            downloadUiState.open()
          },
          uninstall = {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.UNINSTALL),
            )
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext = analyticsContext
              .copy(installAction = InstallAction.UNINSTALL)
            downloadUiState.uninstall()
          }
        )

        // A copy, so that what the failure carries - its cause - is not lost on the way
        is DownloadUiState.Error -> downloadUiState.copy(
          resolver = resolver.onResolvedNotNull {
            installAnalytics.sendClickEvent(
              app = app,
              networkType = context.getNetworkType(),
              analyticsContext = analyticsContext.copy(installAction = InstallAction.RETRY),
            )
            onInstallStarted()
            scheduledInstallListener.listenToWifiStart(app.packageName)
            saveAppDetails(app) {
              installerNotifications.onInstallationQueued(app.packageName)
            }
          },
          retryWith = {
            AnalyticsInstallPackageInfoMapper.currentAnalyticsUIContext =
              analyticsContext.copy(installAction = InstallAction.RETRY)
            downloadUiState.retryWith(it)
          },
        )
      }
    }
  }

  // Folded here so no render site can show the label outside the pre-tap states, nor offer
  // an install that is withheld
  return uiState.toInstallViewState(app)
    .copy(showPlayAttribution = isPlayCatalog && uiState.canTriggerInlineInstall())
    .withheldWhen(availability, app)
}

// An install or update that is not offered has no action to take, and one still being checked
// none yet - see isWithheldBy for which states this reaches
@Composable
private fun InstallViewState.withheldWhen(
  availability: InstallAvailability,
  app: App,
): InstallViewState {
  if (!uiState.isWithheldBy(availability)) return this
  val stateDescription = availability.messageRes()?.let { stringResource(it) }
    ?: stateDescription
  return copy(
    availability = availability,
    actionLabel = null,
    stateDescription = stateDescription,
    contentDescription = stringResource(R.string.appview_installer_talkback, app.name),
  )
}

@Composable
fun DownloadUiState?.toInstallViewState(app: App): InstallViewState {
  val stateDescription: String = when (this) {
    null -> ""
    is DownloadUiState.Install -> stringResource(R.string.appview_status_not_installed_talkback)
    is DownloadUiState.Outdated -> stringResource(R.string.appview_status_outdated_talkback)
    is DownloadUiState.Waiting -> getStateDescription()
    is DownloadUiState.Downloading -> getProgressString(R.string.notification_downloading_body)
    is DownloadUiState.ReadyToInstall -> stringResource(
      R.string.install_waiting_installation_message
    )

    is DownloadUiState.Installing -> stringResource(R.string.install_installing_message)
    is DownloadUiState.Uninstalling -> stringResource(R.string.uninstalling)
    is DownloadUiState.Installed -> stringResource(R.string.appview_status_installed_talkback)
    is DownloadUiState.Error,
      -> stringResource(R.string.appview_status_failed_talkback)

    is DownloadUiState.Migrate -> stringResource(R.string.appview_status_outdated_talkback)
    is DownloadUiState.MigrateAlias -> stringResource(R.string.appview_status_outdated_talkback)
  }

  val actionDescription: String? = when (this) {
    is DownloadUiState.Install -> stringResource(R.string.button_install_title)
    is DownloadUiState.Outdated -> stringResource(R.string.button_update_title)
    is DownloadUiState.Waiting -> getActionDescription()
      .takeUnless { action == null }

    is DownloadUiState.Downloading,
    is DownloadUiState.ReadyToInstall,
      -> stringResource(R.string.appview_action_cancel_talkback)

    is DownloadUiState.Installing,
    is DownloadUiState.Uninstalling,
      -> null

    is DownloadUiState.Installed -> stringResource(R.string.button_open_app_title)
    is DownloadUiState.Error -> stringResource(R.string.retry_button)
    is DownloadUiState.Migrate -> stringResource(R.string.button_update_title)
    is DownloadUiState.MigrateAlias -> stringResource(R.string.button_update_title)
    null -> null
  }

  val contentDescription: String = stringResource(R.string.appview_installer_talkback, app.name)
    .plus(
      actionDescription
        ?.let { stringResource(R.string.appview_action_double_tap_talkback, it) }
        ?: ""
    )

  return InstallViewState(
    uiState = this,
    contentDescription = contentDescription,
    stateDescription = stateDescription,
    actionLabel = actionDescription
  )
}

@Composable
private fun installWithChecksResolver(app: App): ConstraintsResolver = runPreviewable(
  preview = {
    { _, _ -> }
  },
  real = {
    installWithRealChecks(app = app)
  }
)

@Composable
private fun installWithRealChecks(app: App): ConstraintsResolver {
  val context = LocalContext.current
  val installAnalytics = rememberInstallAnalytics()

  val networkPreferencesViewModel = hiltViewModel<NetworkPreferencesViewModel>()
  val downloadOnlyOverWifi by networkPreferencesViewModel.downloadOnlyOverWifi.collectAsState()

  val (showOutOfSpace) = hidable<Unit> { hide, _ ->
    OutOfSpaceDialog(
      app = app,
      onDismiss = hide
    )
  }

  val (showWifiPromptDialog) = hidable<(constraints: Constraints) -> Unit> { hide, installWith ->
    LaunchedEffect(Unit) {
      installAnalytics.sendWifiPromptShown(
        app = app,
        downloadOnlyOverWifiSetting = downloadOnlyOverWifi
      )
    }
    WifiPromptDialog(
      type = if (downloadOnlyOverWifi) {
        WifiPromptType.UNMETERED_WIFI_ONLY
      } else {
        WifiPromptType.UNMETERED_LARGE_FILE
      },
      size = app.appSize,
      onWaitForWifi = {
        hide()
        installAnalytics.sendWaitForWifiClicked(
          app = app,
          downloadOnlyOverWifi = downloadOnlyOverWifi
        )
        installWith(wifiInstallConstraints)
      },
      onDownloadNow = {
        hide()
        installAnalytics.sendDownloadNowClicked(
          packageName = app.packageName,
          appSize = app.appSize,
          promptType = "overlay",
          downloadOnlyOverWifi = downloadOnlyOverWifi
        )
        installWith(installConstraints)
      },
      onDismiss = hide
    )
  }

  return { missingSpace, resolve ->
    if (missingSpace > 0) {
      showOutOfSpace(Unit)
    } else {
      if (
        asksBeforeMeteredDownload(
          metered = context.isActiveNetworkMetered,
          wifiOnly = downloadOnlyOverWifi,
          appSize = app.appSize
        )
      ) {
        showWifiPromptDialog(resolve)
      } else if (downloadOnlyOverWifi) {
        resolve(wifiInstallConstraints)
      } else {
        resolve(installConstraints)
      }
    }
  }
}

@Composable
fun DownloadUiState.Waiting.getActionDescription() = stringResource(
  when (blocker) {
    UNMETERED -> R.string.resume_button
    else -> R.string.appview_action_cancel_talkback
  }
)

@Composable
fun DownloadUiState.Waiting.getStateDescription() = stringResource(
  when (blocker) {
    QUEUE -> R.string.install_waiting_download_message
    CONNECTION -> R.string.waiting_for_connection
    UNMETERED -> R.string.notification_waiting_for_wifi_title
  }
)

@Composable
fun DownloadUiState.Downloading.getProgressString(
  @StringRes resourceId: Int = R.string.downloading_percentage_body,
) = if (downloadProgress < 0) {
  stringResource(R.string.install_downloading_message)
} else {
  stringResource(
    resourceId,
    downloadProgress.toString(),
    TextFormatter.formatBytes(installPackageInfo.filesSize)
  )
}

fun ConstraintsResolver.onResolvedNotNull(onResolved: () -> Unit): ConstraintsResolver =
  { canInstall, resolve ->
    invoke(canInstall) {
      resolve(it)
      onResolved()
    }
  }

/** What is shown in the place of an install that is not to be had; null when it is. */
@StringRes
fun InstallAvailability.messageRes(): Int? = when (this) {
  InstallAvailability.AVAILABLE, InstallAvailability.CHECKING -> null
  InstallAvailability.NOT_OFFERED -> R.string.install_not_available_message
  InstallAvailability.NOT_INSTALLABLE_YET -> R.string.apkfy_not_available_yet
  InstallAvailability.NEEDS_NEWER_ANDROID -> R.string.apkfy_not_available_min_sdk
}
