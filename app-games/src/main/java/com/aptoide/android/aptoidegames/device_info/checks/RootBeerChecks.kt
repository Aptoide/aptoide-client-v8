package com.aptoide.android.aptoidegames.device_info.checks

import android.content.Context
import com.scottyab.rootbeer.RootBeer

/**
 * One check of the RootBeer root-detection library (AND-960). Only reported: see
 * [DeviceCheckGroup.ROOT_LIBRARY].
 */
class RootBeerCheck(
  override val name: String,
  private val probe: () -> Boolean,
) : DeviceCheck {
  override val group = DeviceCheckGroup.ROOT_LIBRARY

  override fun fired(): Boolean = probe()
}

/**
 * What RootBeer looks for, each under the name it is reported with. The names go to the backend
 * and to the `pae_device_checks` remote config list: they must never be renamed.
 */
interface RootBeerProbes {
  fun testKeys(): Boolean
  fun rootApps(): Boolean
  fun dangerousApps(): Boolean
  fun cloakingApps(): Boolean
  fun suBinary(): Boolean
  fun magiskBinary(): Boolean
  fun busyBoxBinary(): Boolean
  fun dangerousProps(): Boolean
  fun rwPaths(): Boolean
  fun suExists(): Boolean
  fun nativeCheck(): Boolean
}

fun rootBeerChecks(probes: RootBeerProbes): List<DeviceCheck> = listOf(
  RootBeerCheck("rootbeer_test_keys", probes::testKeys),
  RootBeerCheck("rootbeer_root_apps", probes::rootApps),
  RootBeerCheck("rootbeer_dangerous_apps", probes::dangerousApps),
  RootBeerCheck("rootbeer_cloaking_apps", probes::cloakingApps),
  RootBeerCheck("rootbeer_su_binary", probes::suBinary),
  RootBeerCheck("rootbeer_magisk_binary", probes::magiskBinary),
  RootBeerCheck("rootbeer_busybox_binary", probes::busyBoxBinary),
  RootBeerCheck("rootbeer_dangerous_props", probes::dangerousProps),
  RootBeerCheck("rootbeer_rw_paths", probes::rwPaths),
  RootBeerCheck("rootbeer_su_exists", probes::suExists),
  RootBeerCheck("rootbeer_native", probes::nativeCheck),
)

/** The library itself, built when the first check runs and never on the main thread. */
class LibraryRootBeerProbes(context: Context) : RootBeerProbes {
  private val rootBeer by lazy { RootBeer(context.applicationContext).apply { setLogging(false) } }

  override fun testKeys() = rootBeer.detectTestKeys()
  override fun rootApps() = rootBeer.detectRootManagementApps()
  override fun dangerousApps() = rootBeer.detectPotentiallyDangerousApps()
  override fun cloakingApps() = rootBeer.detectRootCloakingApps()
  override fun suBinary() = rootBeer.checkForSuBinary()
  override fun magiskBinary() = rootBeer.checkForMagiskBinary()
  override fun busyBoxBinary() = rootBeer.checkForBusyBoxBinary()
  override fun dangerousProps() = rootBeer.checkForDangerousProps()
  override fun rwPaths() = rootBeer.checkForRWPaths()
  override fun suExists() = rootBeer.checkSuExists()
  override fun nativeCheck() = rootBeer.checkForRootNative()
}
