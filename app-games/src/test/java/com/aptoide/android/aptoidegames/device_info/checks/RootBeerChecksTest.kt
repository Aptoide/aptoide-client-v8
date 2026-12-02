package com.aptoide.android.aptoidegames.device_info.checks

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.device_info.DeviceSecurityChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

// AND-960: what the RootBeer library finds is reported by name and hides nothing on the phone.
@OptIn(ExperimentalCoroutinesApi::class)
internal class RootBeerChecksTest {

  private class FakeProbes(
    private val fires: Set<String> = emptySet(),
    private val throws: Set<String> = emptySet(),
  ) : RootBeerProbes {
    private fun probe(name: String): Boolean {
      if (name in throws) throw UnsatisfiedLinkError("no native library")
      return name in fires
    }

    override fun testKeys() = probe("test_keys")
    override fun rootApps() = probe("root_apps")
    override fun dangerousApps() = probe("dangerous_apps")
    override fun cloakingApps() = probe("cloaking_apps")
    override fun suBinary() = probe("su_binary")
    override fun magiskBinary() = probe("magisk_binary")
    override fun busyBoxBinary() = probe("busybox_binary")
    override fun dangerousProps() = probe("dangerous_props")
    override fun rwPaths() = probe("rw_paths")
    override fun suExists() = probe("su_exists")
    override fun nativeCheck() = probe("native")
  }

  @Test
  fun `The names reported to the backend never change`() {
    assertEquals(
      listOf(
        "rootbeer_test_keys",
        "rootbeer_root_apps",
        "rootbeer_dangerous_apps",
        "rootbeer_cloaking_apps",
        "rootbeer_su_binary",
        "rootbeer_magisk_binary",
        "rootbeer_busybox_binary",
        "rootbeer_dangerous_props",
        "rootbeer_rw_paths",
        "rootbeer_su_exists",
        "rootbeer_native",
      ),
      rootBeerChecks(FakeProbes()).map { it.name }
    )
  }

  @Test
  fun `Each name is one the backend accepts`() {
    val accepted = Regex("[a-z0-9_]{1,40}")
    assertEquals(
      emptyList<String>(),
      rootBeerChecks(FakeProbes()).map { it.name }.filterNot(accepted::matches)
    )
  }

  @Test
  fun `What RootBeer finds is reported and hides nothing`() = coScenario {
    m Given "a phone where RootBeer finds a busybox binary and a magisk binary"
    val checker = DeviceSecurityChecker(
      checks = rootBeerChecks(FakeProbes(fires = setOf("busybox_binary", "magisk_binary"))),
      featureFlags = NoFlags,
      dispatcher = Dispatchers.Unconfined,
    )

    m When "the checks run"
    val report = checker.runChecks(withRootLibrary = true)

    m Then "both are reported as fired, and Play & Earn is not hidden for them"
    assertEquals(listOf("rootbeer_busybox_binary", "rootbeer_magisk_binary"), report.firedNames)
    assertFalse(report.hidesPlayAndEarn)
    assertFalse(report.firedIn(DeviceCheckGroup.ROOT))
  }

  @Test
  fun `RootBeer only runs when the backend report asks for it`() = coScenario {
    m Given "a phone where every RootBeer check would fire"
    var probed = 0
    val checker = DeviceSecurityChecker(
      checks = listOf(RootBeerCheck("rootbeer_su_binary") { probed++; true }),
      featureFlags = NoFlags,
      dispatcher = Dispatchers.Unconfined,
    )

    m When "the checks run as they do at the app start and for the analytics"
    val report = checker.runChecks()

    m Then "RootBeer did not run and is not in that report"
    assertEquals(0, probed)
    assertEquals(emptyList<DeviceCheckResult>(), report.results)
  }

  @Test
  fun `A RootBeer check that cannot run is reported as failed`() = coScenario {
    m Given "a phone where the native library cannot be loaded"
    val checker = DeviceSecurityChecker(
      checks = rootBeerChecks(FakeProbes(throws = setOf("native"))),
      featureFlags = NoFlags,
      dispatcher = Dispatchers.Unconfined,
    )

    m When "the checks run"
    val report = checker.runChecks(withRootLibrary = true)

    m Then "that one is failed and the others are clear"
    assertEquals(
      DeviceCheckOutcome.FAILED,
      report.results.single { it.name == "rootbeer_native" }.outcome
    )
    assertEquals(10, report.results.count { it.outcome == DeviceCheckOutcome.CLEAR })
  }
}

private object NoFlags : FeatureFlags
