package cm.aptoide.pt.feature_apkfy.domain

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.UnavailableReason

/** How apkfy's title resolved, and so what the user sees and what gets reported. */
sealed interface ApkfyResolution {

  /**
   * The title, from the catalog its [App.origin] names. With an [unavailableReason] it is
   * shown but cannot be installed.
   */
  data class Resolved(
    val app: App,
    val unavailableReason: UnavailableReason? = null,
  ) : ApkfyResolution

  /** No catalog holds the title. */
  data class NotFound(val packageName: String?) : ApkfyResolution

  /** The lookup in [source] failed with [error], so whether the title exists is unknown. */
  data class Failed(val source: AppOrigin, val error: Throwable) : ApkfyResolution
}
