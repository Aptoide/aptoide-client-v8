package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.feature_apps.data.Aab
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.Split
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.apkfy.ROBLOX_PACKAGE
import com.aptoide.android.aptoidegames.installer.CatalogStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// An app of the new services that has no Play catalog token is not offered: it installs
// through Play only, and Play cannot install it. Everything else keeps its Install button,
// above all when the lookup merely failed - a flaky connection must never hide an install.
internal class InstallAvailabilityTest {

  // randomApp may come flagged for billing, which would make it install through Aptoide
  private val playApp =
    randomApp.copy(origin = AppOrigin.DEVICE_API, isAppCoins = false, bdsFlags = null)

  @Test
  fun `An app not in the Play catalog is not offered`() = scenario {
    m Given "an app of the new services whose lookup says it is not in the catalog"

    m When "its availability is decided on the app view"
    val availability = availabilityOf(playApp, CatalogStatus.NOT_IN_CATALOG, onAppView = true)

    m Then "it is not offered"
    assertEquals(InstallAvailability.NOT_OFFERED, availability)
  }

  @Test
  fun `An app still being looked up is checking`() = scenario {
    m Given "an app of the new services whose lookup has not answered"

    m When "its availability is decided on the app view"
    val availability = availabilityOf(playApp, CatalogStatus.UNKNOWN, onAppView = true)

    m Then "it is being checked, so the button does not flash from Install to unavailable"
    assertEquals(InstallAvailability.CHECKING, availability)
  }

  @Test
  fun `An app in the Play catalog is available`() = scenario {
    m Given "an app of the new services with a token"

    m When "its availability is decided on the app view"
    val availability = availabilityOf(playApp, CatalogStatus.IN_CATALOG, onAppView = true)

    m Then "it is available"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `A failed lookup keeps the app available`() = scenario {
    m Given "an app of the new services whose lookup failed"

    m When "its availability is decided on the app view"
    val availability = availabilityOf(playApp, CatalogStatus.FAILED, onAppView = true)

    m Then "it stays available, and the tap retries the lookup"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `A v7 app is always available`() = scenario {
    m Given "a v7 app whose lookup says it is not in the catalog"
    val v7App = randomApp.copy(origin = AppOrigin.V7)

    m When "its availability is decided on the app view"
    val availability = availabilityOf(v7App, CatalogStatus.NOT_IN_CATALOG, onAppView = true)

    m Then "it is available, as it installs through Aptoide when Play cannot"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `An app that installs through Aptoide is always available`() = scenario {
    m Given "an app of the new services flagged for Aptoide billing, not in the Play catalog"
    val flagged = playApp.copy(isAppCoins = true)

    m When "its availability is decided on the app view"
    val availability = availabilityOf(flagged, CatalogStatus.NOT_IN_CATALOG, onAppView = true)

    m Then "it is available, as it never needed a token"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `An overlay title is always available`() = scenario {
    m Given "Roblox read from the new services, whatever the lookup says"
    val roblox = playApp.copy(packageName = ROBLOX_PACKAGE)

    m When "its availability is decided on the app view"
    val availability = availabilityOf(roblox, CatalogStatus.NOT_IN_CATALOG, onAppView = true)

    m Then "it is available, as it installs through Play's overlay"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `A card outside the app view never withholds the install`() = scenario {
    m Given "an app of the new services not in the catalog, shown on a card"

    m When "its availability is decided off the app view"
    val availability = availabilityOf(playApp, CatalogStatus.NOT_IN_CATALOG, onAppView = false)

    m Then "it is available, as cards do not look up the catalog"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `Without a catalog to ask the app is available`() = scenario {
    m Given "an app of the new services on a build that binds no catalog checker"

    m When "its availability is decided on the app view"
    val availability = availabilityOf(playApp, status = null, onAppView = true)

    m Then "it is available"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  // A direct build installs every app itself, from the files the new services list. An app
  // can be listed before its files are, and a file the installer cannot check is one it must
  // not install: such an app is shown, without an Install button.

  @Test
  fun `An app of the new services with files to install is available`() = scenario {
    m Given "a build with no Play catalog and an app read whole from the new services"

    m When "its availability is decided"
    val availability = availabilityOf(listed, status = null, onAppView = true)

    m Then "it is available"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `An app listed before its files are is not installable yet`() = scenario {
    m Given "an app the new services list with no version and no files"
    val sentinel = listed.copy(versionCode = 0, file = noFile, aab = null)

    m When "its availability is decided"
    val availability = availabilityOf(sentinel, status = null, onAppView = true)

    m Then "it is not installable yet"
    assertEquals(InstallAvailability.NOT_INSTALLABLE_YET, availability)
  }

  @Test
  fun `An app with a file that has no checksum is not installable yet`() = scenario {
    m Given "an app whose split comes without the checksum the installer checks it by"
    val unchecked = listed.copy(
      aab = Aab(
        requiredSplitTypes = emptyList(),
        baseSplits = listOf(Split("arm64", file("arm64").copy(md5 = ""))),
      )
    )

    m When "its availability is decided"
    val availability = availabilityOf(unchecked, status = null, onAppView = true)

    m Then "it is not installable yet"
    assertEquals(InstallAvailability.NOT_INSTALLABLE_YET, availability)
  }

  @Test
  fun `An app with splits and no base apk is not installable yet`() = scenario {
    m Given "an app whose release lists a split and no base apk to install it on"
    val baseless = listed.copy(
      file = noFile,
      aab = Aab(
        requiredSplitTypes = emptyList(),
        baseSplits = listOf(Split("arm64", file("arm64"))),
      ),
    )

    m When "its availability is decided"
    val availability = availabilityOf(baseless, status = null, onAppView = true)

    m Then "it is not installable yet"
    assertEquals(InstallAvailability.NOT_INSTALLABLE_YET, availability)
  }

  @Test
  fun `An app that needs a newer Android says so`() = scenario {
    m Given "an app whose release needs a newer Android than the device runs"
    val newer = listed.copy(minSdk = DEVICE_SDK + 1)

    m When "its availability is decided"
    val availability = availabilityOf(newer, status = null, onAppView = true)

    m Then "it needs a newer Android"
    assertEquals(InstallAvailability.NEEDS_NEWER_ANDROID, availability)
  }

  @Test
  fun `An app whose files are not known yet is available`() = scenario {
    m Given "an app of the new services on a card, which carries no files"
    val card = listed.copy(hasMeta = false, versionCode = 0, file = noFile)

    m When "its availability is decided"
    val availability = availabilityOf(card, status = null, onAppView = false)

    m Then "it is available: its files are read when it is installed"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `A v7 app is never judged by its files`() = scenario {
    m Given "a v7 app read whole, with a file the rule for the new services would refuse"
    val v7 = listed.copy(origin = AppOrigin.V7, file = file("base").copy(md5 = "not-an-md5"))

    m When "its availability is decided"
    val availability = availabilityOf(v7, status = null, onAppView = true)

    m Then "it is available, as it always was"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `An app Play installs is not judged by its files`() = scenario {
    m Given "the Play build, and an app in Play's catalog that lists no files"
    val sentinel = listed.copy(versionCode = 0, file = noFile, isAppCoins = false, bdsFlags = null)

    m When "its availability is decided on the app view"
    val availability = availabilityOf(sentinel, CatalogStatus.IN_CATALOG, onAppView = true)

    m Then "it is available: Play installs it, from files of its own"
    assertEquals(InstallAvailability.AVAILABLE, availability)
  }

  @Test
  fun `An app that is not installable loses its install and update actions alone`() = scenario {
    m Given "an app that is not installable yet"
    val availability = InstallAvailability.NOT_INSTALLABLE_YET

    m When "each state of its button is asked whether it is withheld"
    val install = DownloadUiState.Install(installWith = {}).isWithheldBy(availability)
    val update = DownloadUiState.Outdated(open = {}, updateWith = {}, uninstall = {})
      .isWithheldBy(availability)
    val installed = DownloadUiState.Installed(open = {}, uninstall = {}).isWithheldBy(availability)

    m Then "install and update are, and an installed app keeps its Open button"
    assertTrue(install)
    assertTrue(update)
    assertFalse(installed)
  }

  private fun availabilityOf(app: App, status: CatalogStatus?, onAppView: Boolean) =
    installAvailability(app, status, onAppView, deviceSdk = DEVICE_SDK)

  private companion object {
    const val DEVICE_SDK = 30

    fun file(name: String) = File(
      md5 = "%032x".format(name.hashCode().toLong() and 0xffffffffL),
      size = 10,
      path = "https://dl/$name",
      path_alt = "",
    )

    val noFile = File(md5 = "", size = 0, path = "", path_alt = "")

    // An app as the app view has it from the new services: read whole, files included
    val listed = emptyApp.copy(
      packageName = "com.example.game",
      versionCode = 9,
      file = file("base"),
      origin = AppOrigin.DEVICE_API,
      minSdk = 24,
      hasMeta = true,
    )
  }
}
