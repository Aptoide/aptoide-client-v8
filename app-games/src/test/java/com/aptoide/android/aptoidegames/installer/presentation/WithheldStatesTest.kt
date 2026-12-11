package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

// Which states an unavailable app loses its action in. Installing and updating both go
// through Play, so both are withheld; anything already installed keeps its Open button, and
// anything in progress keeps its progress.
internal class WithheldStatesTest {

  @Test
  fun `A pending install is withheld`() = scenario {
    m Given "an app waiting to be installed, not offered"
    val state = DownloadUiState.Install(installWith = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(InstallAvailability.NOT_OFFERED)

    m Then "it is"
    assertTrue(withheld)
  }

  @Test
  fun `A pending update is withheld`() = scenario {
    m Given "an installed app with an update Play cannot deliver"
    val state = DownloadUiState.Outdated(open = {}, updateWith = {}, uninstall = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(InstallAvailability.NOT_OFFERED)

    m Then "it is, so the user is not sent into an update that can only fail"
    assertTrue(withheld)
  }

  @Test
  fun `An installed app keeps its open button`() = scenario {
    m Given "an installed app that the catalog no longer holds"
    val state = DownloadUiState.Installed(open = {}, uninstall = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(InstallAvailability.NOT_OFFERED)

    m Then "it is not"
    assertFalse(withheld)
  }

  @Test
  fun `An available app is never withheld`() = scenario {
    m Given "an app waiting to be installed, available"
    val state = DownloadUiState.Install(installWith = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(InstallAvailability.AVAILABLE)

    m Then "it is not"
    assertFalse(withheld)
  }

  @Test
  fun `An app still being checked is withheld until the answer`() = scenario {
    m Given "an app waiting to be installed, still being looked up"
    val state = DownloadUiState.Install(installWith = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(InstallAvailability.CHECKING)

    m Then "it is, for now"
    assertTrue(withheld)
  }

  // An app whose files cannot be installed has nothing to install, but one that is already
  // on the device is left as it was: its update is refused at the tap, and it stays usable

  @ParameterizedTest(name = "{0}")
  @EnumSource(names = ["NOT_INSTALLABLE_YET", "NEEDS_NEWER_ANDROID"])
  fun `An install of files that cannot be installed is withheld`(
    availability: InstallAvailability,
  ) = scenario {
    m Given "an app waiting to be installed, whose files cannot be"
    val state = DownloadUiState.Install(installWith = {})

    m When "it is asked whether the action is withheld"
    val withheld = state.isWithheldBy(availability)

    m Then "it is"
    assertTrue(withheld)
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(names = ["NOT_INSTALLABLE_YET", "NEEDS_NEWER_ANDROID"])
  fun `An installed app keeps its buttons whatever its new files are`(
    availability: InstallAvailability,
  ) = scenario {
    m Given "an installed app, with and without an update, whose listed files cannot be installed"
    val outdated = DownloadUiState.Outdated(open = {}, updateWith = {}, uninstall = {})
    val installed = DownloadUiState.Installed(open = {}, uninstall = {})

    m When "each is asked whether the action is withheld"
    val update = outdated.isWithheldBy(availability)
    val open = installed.isWithheldBy(availability)

    m Then "neither is"
    assertFalse(update)
    assertFalse(open)
  }
}
