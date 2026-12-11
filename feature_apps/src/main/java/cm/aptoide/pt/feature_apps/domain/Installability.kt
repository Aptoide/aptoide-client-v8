package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.File

/** Why an app that is shown cannot be installed. */
enum class UnavailableReason(val analyticsValue: String) {
  /** The catalog lists the title but serves no files for it yet. */
  NOT_INSTALLABLE_YET("not_installable_yet"),

  /** The release needs a newer Android than the device runs. */
  MIN_SDK("min_sdk"),

  /** The release has splits for this device but no base apk to install them on. */
  NO_COMPATIBLE_SPLIT("no_compatible_split"),
}

/**
 * Why this app cannot be installed on a device running [deviceSdk], or null when it can.
 * The installer downloads every file from its url and names and verifies it by its checksum,
 * so a file the installer cannot trust that way is as good as missing. An expansion file is
 * looked for by the game under the name it was published with, so one that has no name of its
 * own, or shares it with the other, is as good as missing too.
 */
fun App.unavailableReason(deviceSdk: Int): UnavailableReason? {
  val hasBase = file.path.isNotBlank()
  val apks = listOfNotNull(file.takeIf { hasBase }) + aab?.baseSplits.orEmpty().map { it.file }
  val expansions = listOfNotNull(obb?.main, obb?.patch)
  val files = apks + expansions
  return when {
    versionCode == 0 || apks.isEmpty() -> UnavailableReason.NOT_INSTALLABLE_YET
    files.any { !it.isTrusted() } || files.distinctBy { it.md5 }.size < files.size ->
      UnavailableReason.NOT_INSTALLABLE_YET

    (minSdk ?: 0) > deviceSdk -> UnavailableReason.MIN_SDK
    expansions.any { !it.hasOwnName } -> UnavailableReason.NOT_INSTALLABLE_YET
    expansions.distinctBy { it.fileName.lowercase() }.size < expansions.size ->
      UnavailableReason.NOT_INSTALLABLE_YET

    !hasBase -> UnavailableReason.NO_COMPATIBLE_SPLIT
    else -> null
  }
}

/** An install that was stopped because of [reason]. */
class NotInstallableException(
  val reason: UnavailableReason,
  packageName: String,
) : IllegalStateException("$packageName cannot be installed: ${reason.analyticsValue}")

/**
 * Stops the install of an app of the new services that [unavailableReason] says cannot be
 * installed. Called where every install passes, so that none skips it; v7 apps install as
 * they always did.
 */
fun App.requireInstallable(deviceSdk: Int) {
  if (origin != AppOrigin.DEVICE_API) return
  unavailableReason(deviceSdk)?.let { throw NotInstallableException(it, packageName) }
}

// In lower case, as the installer compares it as text with the one it computes
private val MD5 = Regex("[0-9a-f]{32}")

// The checksum doubles as the file's name on disk, so it must be one and nothing else
private fun File.isTrusted() = md5.matches(MD5) && path.startsWith("https://")
