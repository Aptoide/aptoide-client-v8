package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.feature_apps.data.Aab
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.Obb
import cm.aptoide.pt.feature_apps.data.Split
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource

// The new services list apps they cannot yet serve files for, and the installer names and
// verifies every file by its checksum. An app is installable when everything it lists can
// be downloaded, checked and put where Android looks for it.
internal class InstallabilityTest {

  @Test
  fun `An app with a base apk and its splits can be installed`() = scenario {
    m Given "an app of the new services with a base apk and a split, both well-formed"

    m When "it is asked why it could not be installed"
    val reason = app.unavailableReason(deviceSdk = DEVICE_SDK)

    m Then "there is no reason"
    assertNull(reason)
  }

  @Test
  fun `An app with named expansion files can be installed`() = scenario {
    m Given "an app whose expansion files come with the names the game looks for"
    val expanded = app.copy(
      obb = Obb(
        main = file("main").copy(_fileName = "main.9.com.spotify.music.obb"),
        patch = file("patch").copy(_fileName = "patch.9.com.spotify.music.obb"),
      )
    )

    m When "it is asked why it could not be installed"
    val reason = expanded.unavailableReason(deviceSdk = DEVICE_SDK)

    m Then "there is no reason"
    assertNull(reason)
  }

  // An expansion file saved under its checksum is one the game never finds
  @Test
  fun `An app with an unnamed expansion file is not installable yet`() = scenario {
    m Given "an app whose main expansion file has no name of its own"
    val expanded = app.copy(obb = Obb(main = file("main"), patch = null))

    m When "it is asked why it could not be installed"
    val reason = expanded.unavailableReason(deviceSdk = DEVICE_SDK)

    m Then "it is not installable yet"
    assertEquals(UnavailableReason.NOT_INSTALLABLE_YET, reason)
  }

  @Test
  fun `An app with an unnamed expansion patch is not installable yet`() = scenario {
    m Given "an app whose expansion patch has no name of its own"
    val expanded = app.copy(
      obb = Obb(
        main = file("main").copy(_fileName = "main.9.com.spotify.music.obb"),
        patch = file("patch"),
      )
    )

    m When "it is asked why it could not be installed"
    val reason = expanded.unavailableReason(deviceSdk = DEVICE_SDK)

    m Then "it is not installable yet"
    assertEquals(UnavailableReason.NOT_INSTALLABLE_YET, reason)
  }

  // The check sits where every install passes, so that no way into one skips it: the app
  // view says it before the tap, a card finds out at the tap

  @Test
  fun `An install of an app that cannot be installed is refused, with the reason`() = scenario {
    m Given "an app of the new services listed before its files are"
    val sentinel = app.copy(versionCode = 0, file = noFile, aab = null)

    m When "it is about to be installed"
    val refusal = runCatching { sentinel.requireInstallable(deviceSdk = DEVICE_SDK) }
      .exceptionOrNull()

    m Then "the install is refused, and says why"
    assertEquals(
      UnavailableReason.NOT_INSTALLABLE_YET,
      (refusal as NotInstallableException).reason,
    )
  }

  @Test
  fun `An install of an app that can be installed goes on`() = scenario {
    m Given "an app of the new services with a base apk and a split, both well-formed"

    m When "it is about to be installed"
    val refusal = runCatching { app.requireInstallable(deviceSdk = DEVICE_SDK) }.exceptionOrNull()

    m Then "nothing stops it"
    assertNull(refusal)
  }

  @Test
  fun `An install of a v7 app is never judged by this rule`() = scenario {
    m Given "a v7 app with a file the rule for the new services would refuse"
    val v7 = app.copy(origin = AppOrigin.V7, file = file("base").copy(path = "http://dl/base"))

    m When "it is about to be installed"
    val refusal = runCatching { v7.requireInstallable(deviceSdk = DEVICE_SDK) }.exceptionOrNull()

    m Then "nothing stops it: v7 installs as it always did"
    assertNull(refusal)
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("notInstallable")
  fun `An app whose files cannot be installed says why`(
    case: String,
    listed: App,
    expected: UnavailableReason,
  ) = scenario {
    m Given "an app of the new services with $case"

    m When "it is asked why it could not be installed"
    val reason = listed.unavailableReason(deviceSdk = DEVICE_SDK)

    m Then "it says why"
    assertEquals(expected, reason)
  }

  companion object {
    private const val DEVICE_SDK = 30

    private fun file(name: String) = File(
      md5 = "%032x".format(name.hashCode().toLong() and 0xffffffffL),
      size = 10,
      path = "https://dl/$name",
      path_alt = "",
    )

    private val noFile = File(md5 = "", size = 0, path = "", path_alt = "")

    private val app = emptyApp.copy(
      packageName = "com.spotify.music",
      versionCode = 9,
      file = file("base"),
      aab = Aab(
        requiredSplitTypes = emptyList(),
        baseSplits = listOf(Split(type = "arm64", file = file("arm64"))),
      ),
      origin = AppOrigin.DEVICE_API,
      minSdk = 24,
    )

    @JvmStatic
    fun notInstallable() = listOf(
      arrayOf(
        "no version and no files, as an app listed before its files are",
        app.copy(versionCode = 0, file = noFile, aab = null),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        "a base apk without a checksum",
        app.copy(file = file("base").copy(md5 = "")),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        "a split served over http",
        app.copy(
          aab = app.aab!!.copy(
            baseSplits = listOf(Split("arm64", file("arm64").copy(path = "http://dl/arm64")))
          )
        ),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        "two files with the same checksum",
        app.copy(aab = app.aab!!.copy(baseSplits = listOf(Split("arm64", file("base"))))),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        // The installer compares checksums as text, against one it computes in lower case
        "a checksum in upper case, which the installer would never match",
        app.copy(file = file("base").copy(md5 = "ABCDEF0123456789ABCDEF0123456789")),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        "two expansion files under one name, where the second would replace the first",
        app.copy(
          obb = Obb(
            main = file("main").copy(_fileName = "main.9.com.spotify.music.obb"),
            patch = file("patch").copy(_fileName = "main.9.com.spotify.music.obb"),
          )
        ),
        UnavailableReason.NOT_INSTALLABLE_YET,
      ),
      arrayOf(
        "a minimum Android above the device's",
        app.copy(minSdk = DEVICE_SDK + 1),
        UnavailableReason.MIN_SDK,
      ),
      arrayOf(
        "an unnamed expansion file and a minimum Android above the device's",
        app.copy(obb = Obb(main = file("main"), patch = null), minSdk = DEVICE_SDK + 1),
        UnavailableReason.MIN_SDK,
      ),
      arrayOf(
        "splits but no base apk",
        app.copy(file = noFile),
        UnavailableReason.NO_COMPATIBLE_SPLIT,
      ),
    )
  }
}
