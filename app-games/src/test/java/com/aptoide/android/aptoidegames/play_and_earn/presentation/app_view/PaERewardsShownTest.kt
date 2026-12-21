package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaEInstallStageResult
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact.Entry
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStageParam
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import java.util.concurrent.TimeUnit

// AND-1000: what the analytics are told the game's Rewards tab shows, and why an install that
// waits for the MMP may never be confirmed.
internal class PaERewardsShownTest {

  private val now = TimeUnit.DAYS.toMillis(100)

  private fun fact(
    entry: Entry = Entry.PAE_VIEW,
    mmpClick: PaEMmpClickOutcome? = PaEMmpClickOutcome.OK,
    startedAt: Long = now - TimeUnit.HOURS.toMillis(2),
    finishedAt: Long? = now - TimeUnit.HOURS.toMillis(2),
  ) = PaEInstallFact("com.game", "0xWallet", entry, mmpClick, startedAt, finishedAt, false)

  @ParameterizedTest(name = "{0}, installed {1}, refused {2}: {3}")
  @MethodSource("states")
  fun `The state follows what the tab shows`(
    status: PaEAttributionStatus?,
    isInstalled: Boolean,
    refusal: PaERefusalCode?,
    expected: String,
  ) = scenario {
    m Given "the attribution, the install and the session refusal as given"
    val attribution = status?.let { PaEAttribution(it) }

    m When "the tab is shown"
    val shown = paeRewardsShown(attribution, isInstalled, refusal, fact(), now)

    m Then "the state is the one the user sees"
    assertEquals(expected, shown.state)
  }

  @Test
  fun `A refused session says which refusal`() = scenario {
    m Given "a session the backend refused for the region"
    val refusal = PaERefusalCode.REGION_NOT_SUPPORTED

    m When "the tab is shown"
    val shown = paeRewardsShown(null, true, refusal, null, now)

    m Then "the reason is the refusal's code"
    assertEquals("region_not_supported", shown.reason)
  }

  @Test
  fun `A not eligible install says the backend's reason`() = scenario {
    m Given "an install the backend marked not eligible, for a prior install"
    val attribution = PaEAttribution(PaEAttributionStatus.NOT_ELIGIBLE, "PRIOR_INSTALL")

    m When "the tab is shown"
    val shown = paeRewardsShown(attribution, true, null, fact(), now)

    m Then "the reason is the backend's, in lower case"
    assertEquals("prior_install", shown.reason)
  }

  // AND-1024: the backend's reason is free text, which may name anything; only the list is sent.
  @Test
  fun `A not eligible install with any other reason, or none, says other`() = scenario {
    m Given "installs not eligible for a free-text reason, a blank one and none"
    val reasons = listOf("Fraud suspected for user john@example.com", " ", null)

    m When "the tab is shown for each"
    val shown = reasons.map {
      paeRewardsShown(
        PaEAttribution(PaEAttributionStatus.NOT_ELIGIBLE, it), true, null, fact(), now
      ).reason
    }

    m Then "each reason is other: no free text reaches the analytics"
    assertEquals(listOf("other", "other", "other"), shown)
  }

  @Test
  fun `A paused install the app started says where, and what became of its click`() =
    scenario {
      m Given "a paused install started from search, two hours ago"
      val attribution = PaEAttribution(PaEAttributionStatus.NOT_STARTED)
      val fact = fact(entry = Entry.OTHER, mmpClick = null)

      m When "the tab is shown"
      val shown = paeRewardsShown(attribution, true, null, fact, now)

      m Then "it is paused, from another screen, with no click sent, for under a day"
      assertEquals(
        PaERewardsShown(
          state = "paused",
          reason = null,
          entry = "other",
          mmpClick = "not_sent",
          wait = "lt_24h",
        ),
        shown,
      )
    }

  @Test
  fun `A Play and Earn view install whose click has not answered is not told as not sent`() =
    scenario {
      m Given "an install from a Play & Earn view with no click outcome yet"
      val fact = fact(entry = Entry.PAE_VIEW, mmpClick = null)

      m When "the tab is shown"
      val shown = paeRewardsShown(null, true, null, fact, now)

      m Then "its click is unknown: one was tried"
      assertEquals("unknown", shown.mmpClick)
    }

  @Test
  fun `A paused game this app never installed says so`() = scenario {
    m Given "a game on the phone that this app has no install of, e.g. from another store"
    val attribution = PaEAttribution(PaEAttributionStatus.NOT_STARTED)

    m When "the tab is shown"
    val shown = paeRewardsShown(attribution, true, null, null, now)

    m Then "it is paused, with nothing known of its install"
    assertEquals(
      PaERewardsShown("paused", null, "unknown", "unknown", "unknown"),
      shown,
    )
  }

  @Test
  fun `A game that is not on the phone says nothing of an older install`() = scenario {
    m Given "a game removed from the phone, whose older install is still on record"
    val attribution = PaEAttribution(PaEAttributionStatus.NOT_STARTED)

    m When "the tab is shown"
    val shown = paeRewardsShown(attribution, false, null, fact(), now)

    m Then "it is not installed, with nothing of that install"
    assertEquals(
      PaERewardsShown("not_installed", null, "unknown", "unknown", "unknown"),
      shown,
    )
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource(
    "OK, ok",
    "HTTP_ERROR, http_error",
    "REDIRECT_ERROR, redirect_error",
    "NETWORK_ERROR, network_error",
    "NO_LINK, no_link",
    "BAD_LINK, bad_link",
    "NO_WALLET, no_wallet",
  )
  fun `The click's outcome is told in lower case`(
    outcome: PaEMmpClickOutcome,
    expected: String,
  ) = scenario {
    m Given "an install whose MMP click ended as given"
    val fact = fact(mmpClick = outcome)

    m When "the tab is shown"
    val shown = paeRewardsShown(null, true, null, fact, now)

    m Then "the click reads as expected"
    assertEquals(expected, shown.mmpClick)
  }

  @ParameterizedTest(name = "{0} minutes: {1}")
  @CsvSource(
    "0, lt_10m",
    "9, lt_10m",
    "10, lt_1h",
    "59, lt_1h",
    "60, lt_24h",
    "1439, lt_24h",
    "1440, lt_3d",
    "4319, lt_3d",
    "4320, gte_3d",
    "100000, gte_3d",
  )
  fun `The wait is the time since the install finished`(minutes: Long, expected: String) =
    scenario {
      m Given "an install that finished that many minutes ago"
      val finishedAt = now - TimeUnit.MINUTES.toMillis(minutes)

      m When "the wait is read"
      val wait = waitBucket(sinceMillis = finishedAt, nowMillis = now)

      m Then "it falls in the expected bucket"
      assertEquals(expected, wait)
    }

  @Test
  fun `An install with no finish time waits since it started`() = scenario {
    m Given "an install started five minutes ago that was never told finished"
    val fact = fact(startedAt = now - TimeUnit.MINUTES.toMillis(5), finishedAt = null)

    m When "the tab is shown"
    val shown = paeRewardsShown(null, true, null, fact, now)

    m Then "the wait counts from the start"
    assertEquals("lt_10m", shown.wait)
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource(", unknown", "-60000, unknown")
  fun `No time, or a clock set back, is an unknown wait`(agoMillis: Long?, expected: String) =
    scenario {
      m Given "no finish time, or one after now"
      val since = agoMillis?.let { now - it }

      m When "the wait is read"
      val wait = waitBucket(sinceMillis = since, nowMillis = now)

      m Then "it is unknown"
      assertEquals(expected, wait)
    }

  // AND-1005: with the revamp's stage, the event adds it beside the state the baseline reads.

  @Test
  fun `A stage adds stage, opened and the hours since the install, and keeps the state`() =
    scenario {
      m Given "an install never opened, 30 hours after its install, past the limit"
      val stage = PaEInstallStageResult(
        stage = PaEInstallStage.NOT_CONFIRMED,
        opened = false,
        changesAt = null,
        installedAt = now - TimeUnit.HOURS.toMillis(30),
      )

      m When "what the tab shows is read with that stage"
      val shown = paeRewardsShown(
        PaEAttribution(NOT_STARTED), true, null, null, now, stage = stage,
      )

      m Then "the state stays paused and the three parameters are filled"
      assertEquals("paused", shown.state)
      assertEquals(PaEStageParam.NOT_CONFIRMED, shown.stage)
      assertEquals(false, shown.opened)
      assertEquals(30, shown.waitHours)
    }

  @Test
  fun `A refusal shown is not given a stage`() = scenario {
    m Given "a session refusal on the tab, with a stage computed underneath"
    val stage = PaEInstallStageResult(PaEInstallStage.WAITING_ON_USER, false, null, now)

    m When "what the tab shows is read"
    val shown = paeRewardsShown(
      PaEAttribution(NOT_STARTED), true, PaERefusalCode.VPN_NOT_ALLOWED, null, now, stage = stage,
    )

    m Then "it is refused, with no stage"
    assertEquals("refused", shown.state)
    assertEquals(null, shown.stage)
  }

  companion object {
    private val NOT_STARTED = PaEAttributionStatus.NOT_STARTED
    private val ACTIVE = PaEAttributionStatus.ACTIVE

    @JvmStatic
    fun states(): List<Arguments> = listOf(
      Arguments.of(PaEAttributionStatus.NOT_STARTED, true, null, "paused"),
      Arguments.of(PaEAttributionStatus.NOT_STARTED, false, null, "not_installed"),
      Arguments.of(PaEAttributionStatus.NOT_ELIGIBLE, true, null, "not_eligible"),
      Arguments.of(PaEAttributionStatus.NOT_ELIGIBLE, false, null, "not_eligible"),
      Arguments.of(PaEAttributionStatus.ACTIVE, true, null, "missions"),
      Arguments.of(PaEAttributionStatus.COMPLETED, true, null, "missions"),
      Arguments.of(PaEAttributionStatus.EXPIRED, true, null, "missions"),
      Arguments.of(null, true, null, "missions"),
      Arguments.of(null, false, null, "not_installed"),
      Arguments.of(PaEAttributionStatus.ACTIVE, false, null, "not_installed"),
      Arguments.of(NOT_STARTED, true, PaERefusalCode.VPN_NOT_ALLOWED, "refused"),
      Arguments.of(ACTIVE, false, PaERefusalCode.UPDATE_REQUIRED, "refused"),
    )
  }
}
