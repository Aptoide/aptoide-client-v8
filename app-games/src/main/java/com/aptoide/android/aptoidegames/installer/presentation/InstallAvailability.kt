package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.UnavailableReason
import cm.aptoide.pt.feature_apps.domain.unavailableReason
import com.aptoide.android.aptoidegames.apkfy.isFreeFire
import com.aptoide.android.aptoidegames.apkfy.isRoblox
import com.aptoide.android.aptoidegames.installer.CatalogStatus
import com.aptoide.android.aptoidegames.installer.excludedFromPlayCatalog

/** Whether an install can be offered at all. */
enum class InstallAvailability {
  AVAILABLE,

  /** The catalog is being looked up; the answer decides. */
  CHECKING,

  /** Play cannot install the app and nothing else may, so no install is offered. */
  NOT_OFFERED,

  /** The new services list the app, but not files this build can install it from. */
  NOT_INSTALLABLE_YET,

  /** The release needs a newer Android than the device runs. */
  NEEDS_NEWER_ANDROID,
}

/**
 * Whether this state loses its action when the app is [availability]. Installing and updating
 * both need what is missing - Play's consent, or files to install from - so both are withheld;
 * an installed app keeps its Open button, and anything in progress keeps its progress.
 */
fun DownloadUiState?.isWithheldBy(availability: InstallAvailability): Boolean =
  availability != InstallAvailability.AVAILABLE &&
    (this is DownloadUiState.Install || this is DownloadUiState.Outdated)

/**
 * An app of the new services that Play's catalog does not hold is not offered: it installs
 * through Play only, and Play cannot install it. Everything else is available - v7 apps
 * install through Aptoide when Play cannot, apps that install through Aptoide never needed
 * a token, and the overlay titles install through Play's overlay.
 *
 * Only decided on the app view, which looks the catalog up: cards do not, and never withhold
 * an install. A [status] of null means there is no catalog to ask on this build. A lookup
 * that failed keeps the app available, so a flaky connection never hides an install: the tap
 * looks the catalog up again.
 *
 * Where there is no catalog to ask, this build installs the app itself, from the files the new
 * services list - and they can list an app before its files, or with a file the installer
 * cannot check. Such an app is shown without an install, on a device running [deviceSdk].
 * Only an app read whole is judged: a card carries no files, they are read when it installs.
 */
fun installAvailability(
  app: App,
  status: CatalogStatus?,
  onAppView: Boolean,
  deviceSdk: Int,
): InstallAvailability {
  if (status == null) return app.availabilityOfItsFiles(deviceSdk)
  val decidedByCatalog = onAppView &&
    app.origin == AppOrigin.DEVICE_API &&
    !app.excludedFromPlayCatalog() &&
    !app.isRoblox() &&
    !app.isFreeFire()
  if (!decidedByCatalog) return InstallAvailability.AVAILABLE
  return when (status) {
    CatalogStatus.UNKNOWN -> InstallAvailability.CHECKING
    CatalogStatus.NOT_IN_CATALOG -> InstallAvailability.NOT_OFFERED
    CatalogStatus.IN_CATALOG, CatalogStatus.FAILED -> InstallAvailability.AVAILABLE
  }
}

private fun App.availabilityOfItsFiles(deviceSdk: Int): InstallAvailability {
  if (origin != AppOrigin.DEVICE_API || !hasMeta) return InstallAvailability.AVAILABLE
  return when (unavailableReason(deviceSdk)) {
    null -> InstallAvailability.AVAILABLE
    UnavailableReason.MIN_SDK -> InstallAvailability.NEEDS_NEWER_ANDROID
    UnavailableReason.NOT_INSTALLABLE_YET,
    UnavailableReason.NO_COMPATIBLE_SPLIT,
      -> InstallAvailability.NOT_INSTALLABLE_YET
  }
}
