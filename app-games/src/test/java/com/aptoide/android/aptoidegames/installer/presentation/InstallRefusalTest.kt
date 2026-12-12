package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.feature_apps.domain.NotInstallableException
import cm.aptoide.pt.feature_apps.domain.UnavailableReason
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

// A row of a list only learns that the new services refuse its app when its install is
// tapped. Trying again cannot work, and the app view is where the reason is told, so the row
// sends the user there: once for the tap that was refused, and from its button afterwards.
// Anything trying again can fix - a connection, a server - keeps its retry.
internal class InstallRefusalTest {

  private val navigateToAppView: () -> Unit = {}

  private val refusals: List<Throwable> = listOf(
    DeviceApiException.NotInVariant("not in the catalog"),
    DeviceApiException.Removed("removed by its developer"),
    DeviceApiException.CountryUnavailable("not served here"),
    DeviceApiException.AgeRestricted(ageRating = 18, reason = "for adults"),
  ) + UnavailableReason.entries.map { NotInstallableException(it, "com.example.game") }

  private val otherFailures: List<Throwable?> = listOf(
    IOException("no connection"),
    DeviceApiException.Upstream("the source is down"),
    DeviceApiException.Generic(500, "server error"),
    IllegalStateException("anything else"),
    null,
  )

  private fun failedWith(cause: Throwable?) = DownloadUiState.Error(retryWith = {}, cause = cause)

  @Test
  fun `Every refusal of the new services is one the app view explains`() = scenario {
    m Given "each way the new services refuse an app, or list it with nothing to install"

    m When "each is asked whether the app view explains it"
    val explained = refusals.map { it.isExplainedByAppView() }

    m Then "all of them are"
    explained.forEachIndexed { index, result ->
      assertTrue(result) { "${refusals[index]} should be explained by the app view" }
    }
  }

  @Test
  fun `A failure that trying again can fix is not one the app view explains`() = scenario {
    m Given "a lost connection, a server that failed, an unknown failure and no failure at all"

    m When "each is asked whether the app view explains it"
    val explained = otherFailures.map { it.isExplainedByAppView() }

    m Then "none of them is"
    explained.forEachIndexed { index, result ->
      assertFalse(result) { "${otherFailures[index]} should keep its retry" }
    }
  }

  @Test
  fun `A refused install on a row that can open the app view opens it`() = scenario {
    m Given "a row that can open the app view, whose install was refused"
    val states = refusals.map(::failedWith)

    m When "the row asks what its button does instead of retrying"
    val results = states.map {
      it.refusalDiversion(onNavigateToAppView = navigateToAppView, alreadyDiverted = false)
    }

    m Then "it opens the app view"
    results.forEach { assertSame(navigateToAppView, it) }
  }

  @Test
  fun `An install that failed for another reason keeps its retry`() = scenario {
    m Given "a row that can open the app view, whose install failed without being refused"
    val states = otherFailures.map(::failedWith)

    m When "the row asks what its button does instead of retrying"
    val results = states.map {
      it.refusalDiversion(onNavigateToAppView = navigateToAppView, alreadyDiverted = false)
    }

    m Then "nothing replaces the retry"
    results.forEach(::assertNull)
  }

  @Test
  fun `A row that cannot open the app view keeps its retry even when refused`() = scenario {
    m Given "a row with no app view to open, whose install was refused"
    val states = refusals.map(::failedWith)

    m When "the row asks what its button does instead of retrying"
    val results = states.map {
      it.refusalDiversion(onNavigateToAppView = null, alreadyDiverted = false)
    }

    m Then "nothing replaces the retry"
    results.forEach(::assertNull)
  }

  @Test
  fun `A row already diverted to the app view is left as it is`() = scenario {
    m Given "a row of a Play build, which sends every install to the app view before the tap"
    val states = refusals.map(::failedWith)

    m When "the row asks what its button does instead of retrying"
    val results = states.map {
      it.refusalDiversion(onNavigateToAppView = navigateToAppView, alreadyDiverted = true)
    }

    m Then "the refusal adds nothing of its own"
    results.forEach(::assertNull)
  }

  @Test
  fun `A Play build's row, which diverts a failed install, takes nothing from the refusal`() =
    scenario {
      m Given "a row of a Play build whose shared install state is a refusal"
      val state = failedWith(refusals.first())
      val divert = state.appViewDiversion(
        onNavigateToAppView = navigateToAppView,
        divertsToAppView = true,
      )

      m When "the row asks what the refusal changes"
      val result = state.refusalDiversion(
        onNavigateToAppView = navigateToAppView,
        alreadyDiverted = divert != null,
      )

      m Then "its button is the diversion it always had, and nothing else"
      assertSame(navigateToAppView, divert)
      assertNull(result)
    }

  @Test
  fun `Only a failed install can be a refusal`() = scenario {
    m Given "every state of a row that is not a failed install"
    val states = DownloadUiStateFixtures.all.filterNot { it is DownloadUiState.Error }

    m When "each is asked what its button does instead of retrying"
    val results = states.map {
      it.refusalDiversion(onNavigateToAppView = navigateToAppView, alreadyDiverted = false)
    }

    m Then "none of them opens the app view"
    results.forEach(::assertNull)
  }

  @Test
  fun `The tap that was refused opens the app view once`() = scenario {
    m Given "a row whose install button was tapped"
    val tap = RowTap()
    tap.tapped()

    m When "the tap ends refused, and the row is asked again afterwards"
    val first = tap.answeredBy(refusal = navigateToAppView)
    val second = tap.answeredBy(refusal = navigateToAppView)

    m Then "the app view opens for the tap, and not a second time"
    assertSame(navigateToAppView, first)
    assertNull(second)
  }

  @Test
  fun `A row that was not tapped does not open the app view by itself`() = scenario {
    m Given "a row shown again after the user came back, its install still refused"
    val tap = RowTap()

    m When "the row is asked whether to open the app view now"
    val result = tap.answeredBy(refusal = navigateToAppView)

    m Then "it does not: the user opens it from the button"
    assertNull(result)
  }

  @Test
  fun `A tap that ended another way is forgotten`() = scenario {
    m Given "a row whose tap started a download"
    val tap = RowTap()
    tap.tapped()
    val started = tap.answeredBy(refusal = null)

    m When "a refusal shows up later without a new tap"
    val later = tap.answeredBy(refusal = navigateToAppView)

    m Then "neither opens the app view"
    assertEquals(listOf<(() -> Unit)?>(null, null), listOf(started, later))
  }

  @Test
  fun `A tap answered late, but within a minute, still opens the app view`() = scenario {
    m Given "a row tapped on a slow connection"
    var now = 0L
    val tap = RowTap(now = { now })
    tap.tapped()

    m When "the refusal arrives 59 seconds later"
    now = 59_000
    val result = tap.answeredBy(refusal = navigateToAppView)

    m Then "it is still the answer to that tap"
    assertSame(navigateToAppView, result)
  }

  @Test
  fun `A tap that got no answer is forgotten after a minute`() = scenario {
    m Given "a row whose tap changed nothing, as when the user dismisses a dialog"
    var now = 0L
    val tap = RowTap(now = { now })
    tap.tapped()

    m When "a refusal shows up more than a minute later, from another row of the same app"
    now = 61_000
    val result = tap.answeredBy(refusal = navigateToAppView)

    m Then "this row does not open the app view for it"
    assertNull(result)
  }
}
