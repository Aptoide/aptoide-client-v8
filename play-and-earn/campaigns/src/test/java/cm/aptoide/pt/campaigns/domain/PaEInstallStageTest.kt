package cm.aptoide.pt.campaigns.domain

import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.ACTIVE
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.COMPLETED
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.EXPIRED
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.NOT_ELIGIBLE
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.NOT_STARTED
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.ALREADY_INSTALLED
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.CONFIRMED
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.MISSIONS
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.NOT_CONFIRMED
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.WAITING_ON_GAME
import cm.aptoide.pt.campaigns.domain.PaEInstallStage.WAITING_ON_USER
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.concurrent.TimeUnit

// AND-1005 (plan section 3.3): what the Rewards tab of a game confirmed by a tracking partner
// shows, from the backend's answer and what the phone knows of the install. Rules 1 to 11 in
// their order, then the transitions, then the edges.
internal class PaEInstallStageTest {

  private val installedAt = 1_800_000_000_000L

  private fun at(hours: Double) = installedAt + (hours * HOUR).toLong()

  private fun evidence(
    knownInstall: Boolean = true,
    installedAt: Long? = this.installedAt,
    openedAt: Long? = null,
    confirmedSeen: Boolean = false,
    firstOpenedAt: Long? = null,
  ) = PaEInstallEvidence(knownInstall, installedAt, openedAt, confirmedSeen, firstOpenedAt)

  private fun stage(
    status: PaEAttributionStatus?,
    tracking: PaETracking? = PaETracking.MMP,
    isInstalled: Boolean = true,
    evidence: PaEInstallEvidence = evidence(),
    now: Long = at(1.0),
  ) = paeInstallStage(
    attribution = status?.let { PaEAttribution(it) },
    tracking = tracking,
    isInstalled = isInstalled,
    evidence = evidence,
    nowMillis = now,
    waitHours = 24,
    graceMinutes = 60,
  )

  // ---------------------------------------------------------------------------- Rules 1 to 11

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaETracking::class)
  fun `Rule 1 - the backend refusing the install wins over everything`(tracking: PaETracking) =
    scenario {
      m Given "an install the backend says is not eligible, whoever tracks it"
      m When "the stage is computed, installed and known, long after the limit"
      val result = stage(NOT_ELIGIBLE, tracking = tracking, now = at(100.0))

      m Then "it is not eligible"
      assertEquals(PaEInstallStage.NOT_ELIGIBLE, result.stage)
    }

  @Test
  fun `Rule 2 - a confirmed install of ours shows the confirmed card once`() = scenario {
    m Given "the backend confirmed an install this app started, its card not yet seen"
    m When "the stage is computed"
    val result = stage(ACTIVE, evidence = evidence(confirmedSeen = false))

    m Then "the confirmed card shows"
    assertEquals(CONFIRMED, result.stage)
    assertNull(result.changesAt)
  }

  @Test
  fun `Rule 2 - a confirmation older than the install is a reinstall, missions not the card`() =
    scenario {
      m Given "a game the backend confirmed before this install, and one confirmed after it"
      fun confirmedAt(time: Long) = paeInstallStage(
        attribution = PaEAttribution(ACTIVE, confirmedAt = time),
        tracking = PaETracking.MMP,
        isInstalled = true,
        evidence = evidence(confirmedSeen = false),
        nowMillis = at(1.0),
        waitHours = 24,
        graceMinutes = 60,
      )

      m When "their stages are computed"
      val reinstall = confirmedAt(installedAt - HOUR)
      val thisInstall = confirmedAt(at(0.5))

      m Then "the reinstall goes to the missions, this install's confirmation shows the card"
      assertEquals(MISSIONS, reinstall.stage)
      assertEquals(CONFIRMED, thisInstall.stage)
    }

  @Test
  fun `Rule 3 - a confirmed install whose card was seen, or of no install of ours, is missions`() =
    scenario {
      m Given "a confirmed install whose card was seen, and one this app did not start"
      m When "their stages are computed"
      val seen = stage(ACTIVE, evidence = evidence(confirmedSeen = true))
      val unknown = stage(ACTIVE, evidence = evidence(knownInstall = false))

      m Then "both show the missions"
      assertEquals(MISSIONS, seen.stage)
      assertEquals(MISSIONS, unknown.stage)
    }

  @Test
  fun `Rule 4 - completed, expired or no answer is missions`() = scenario {
    m Given "an installed known game with each of those answers"
    m When "the stages are computed after the limit"
    val stages = listOf(COMPLETED, EXPIRED, null).map { stage(it, now = at(30.0)).stage }

    m Then "all show the missions"
    assertEquals(listOf(MISSIONS, MISSIONS, MISSIONS), stages)
  }

  @Test
  fun `Rule 5 - a game tracked by Aptoide never waits`() = scenario {
    m Given "a game tracked by Aptoide, not started, installed by this app, never opened"
    m When "the stage is computed before and after the limit"
    val before = stage(NOT_STARTED, tracking = PaETracking.APTOIDE, now = at(1.0))
    val after = stage(NOT_STARTED, tracking = PaETracking.APTOIDE, now = at(30.0))

    m Then "both show the missions"
    assertEquals(MISSIONS, before.stage)
    assertEquals(MISSIONS, after.stage)
  }

  @Test
  fun `Rule 5 - an unknown tracking does not wait either`() = scenario {
    m Given "no tracking known for the game"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, tracking = null)

    m Then "it shows the missions, as before the revamp for a game no one confirms"
    assertEquals(MISSIONS, result.stage)
  }

  @Test
  fun `Rule 6 - a game not on the phone is missions`() = scenario {
    m Given "an MMP game, not started, not installed"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, isInstalled = false)

    m Then "it shows the missions: the game page lines speak"
    assertEquals(MISSIONS, result.stage)
  }

  @Test
  fun `Rule 7 - a game on the phone with no install of ours was already installed`() = scenario {
    m Given "an MMP game, not started, installed, with no install fact"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, evidence = evidence(knownInstall = false, installedAt = null))

    m Then "it says so at once"
    assertEquals(ALREADY_INSTALLED, result.stage)
    assertNull(result.changesAt)
  }

  @Test
  fun `Rule 8 - installed by us and never opened before the limit waits on the user`() =
    scenario {
      m Given "an install of ours, no proof of an open, one hour in"
      m When "the stage is computed"
      val result = stage(NOT_STARTED, now = at(1.0))

      m Then "it waits on the user until the limit"
      assertEquals(WAITING_ON_USER, result.stage)
      assertFalse(result.opened)
      assertEquals(at(24.0), result.changesAt)
      assertEquals(installedAt, result.installedAt)
    }

  @Test
  fun `Rule 9 - opened before the limit waits on the game`() = scenario {
    m Given "an install of ours opened at minute 10, one hour in"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, evidence = evidence(openedAt = at(1.0 / 6)), now = at(1.0))

    m Then "it waits on the game until the limit, and says when it was opened"
    assertEquals(WAITING_ON_GAME, result.stage)
    assertTrue(result.opened)
    assertEquals(at(24.0), result.changesAt)
    assertEquals(at(1.0 / 6), result.openedAt)
  }

  @Test
  fun `Rule 10 - opened and past the limit could not confirm, opened`() = scenario {
    m Given "an install of ours opened at hour 1, 25 hours in"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, evidence = evidence(openedAt = at(1.0)), now = at(25.0))

    m Then "it could not confirm, and the game was opened"
    assertEquals(NOT_CONFIRMED, result.stage)
    assertTrue(result.opened)
    assertNull(result.changesAt)
  }

  @Test
  fun `Rule 11 - never opened and past the limit could not confirm, not opened`() = scenario {
    m Given "an install of ours never opened from Play & Earn, 25 hours in"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, now = at(25.0))

    m Then "it could not confirm, and no open was seen"
    assertEquals(NOT_CONFIRMED, result.stage)
    assertFalse(result.opened)
  }

  // ------------------------------------------------------------------------------ Transitions

  @Test
  fun `Not installed to waiting on the user when our install finishes`() = scenario {
    m Given "a game not installed shows the missions"
    assertEquals(MISSIONS, stage(NOT_STARTED, isInstalled = false).stage)

    m When "the install from the Play & Earn view finishes"
    val result = stage(NOT_STARTED, isInstalled = true)

    m Then "it waits on the user"
    assertEquals(WAITING_ON_USER, result.stage)
  }

  @Test
  fun `Not installed to already installed when it appears with no fact of ours`() = scenario {
    m Given "a game not installed"
    m When "it appears installed with no install fact"
    val result = stage(NOT_STARTED, evidence = evidence(knownInstall = false, installedAt = null))

    m Then "it was already installed"
    assertEquals(ALREADY_INSTALLED, result.stage)
  }

  @Test
  fun `Waiting on the user to waiting on the game when a launch is proven`() = scenario {
    m Given "an install waiting on the user at hour 2"
    assertEquals(WAITING_ON_USER, stage(NOT_STARTED, now = at(2.0)).stage)

    m When "a launch from our button, or a session, proves an open at hour 2"
    val result = stage(NOT_STARTED, evidence = evidence(openedAt = at(2.0)), now = at(2.0))

    m Then "it waits on the game"
    assertEquals(WAITING_ON_GAME, result.stage)
  }

  @Test
  fun `Waiting on the user to could not confirm when the limit passes`() = scenario {
    m Given "an install never opened"
    m When "the limit passes"
    val result = stage(NOT_STARTED, now = at(24.0))

    m Then "it could not confirm, not opened"
    assertEquals(NOT_CONFIRMED, result.stage)
    assertFalse(result.opened)
  }

  @Test
  fun `Waiting on the game to could not confirm when the limit passes`() = scenario {
    m Given "an install opened at hour 3"
    m When "the limit passes"
    val result = stage(NOT_STARTED, evidence = evidence(openedAt = at(3.0)), now = at(24.0))

    m Then "it could not confirm, opened"
    assertEquals(NOT_CONFIRMED, result.stage)
    assertTrue(result.opened)
  }

  @Test
  fun `Could not confirm and never opened, then opened late - an hour of waiting, then state 4`() =
    scenario {
      m Given "an install never opened, past the limit"
      assertEquals(NOT_CONFIRMED, stage(NOT_STARTED, now = at(30.0)).stage)

      m When "it is launched from our button at hour 30"
      val opened = evidence(openedAt = at(30.0))
      val during = stage(NOT_STARTED, evidence = opened, now = at(30.5))
      val justBefore = stage(NOT_STARTED, evidence = opened, now = at(31.0) - 1)
      val atEnd = stage(NOT_STARTED, evidence = opened, now = at(31.0))

      m Then "it waits on the game until hour 31, then could not confirm, opened"
      assertEquals(WAITING_ON_GAME, during.stage)
      assertEquals(at(31.0), during.changesAt)
      assertEquals(WAITING_ON_GAME, justBefore.stage)
      assertEquals(NOT_CONFIRMED, atEnd.stage)
      assertTrue(atEnd.opened)
    }

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEInstallStage::class, names = ["WAITING_ON_USER", "WAITING_ON_GAME", "NOT_CONFIRMED"])
  fun `A confirmation wins from any waiting stage, however late`(from: PaEInstallStage) =
    scenario {
      m Given "an install in $from"
      val evidence = when (from) {
        WAITING_ON_USER -> evidence()
        WAITING_ON_GAME -> evidence(openedAt = at(0.5))
        else -> evidence()
      }
      val now = if (from == NOT_CONFIRMED) at(200.0) else at(1.0)
      assertEquals(from, stage(NOT_STARTED, evidence = evidence, now = now).stage)

      m When "the backend answers active"
      val result = stage(ACTIVE, evidence = evidence, now = now)

      m Then "the confirmed card shows"
      assertEquals(CONFIRMED, result.stage)
    }

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEAttributionStatus::class, names = ["NOT_STARTED", "ACTIVE"])
  fun `Any stage goes to not eligible when the backend refuses`(from: PaEAttributionStatus) =
    scenario {
      m Given "an install the backend answered $from for"
      m When "it answers not eligible"
      val result = stage(NOT_ELIGIBLE)

      m Then "it is not eligible"
      assertEquals(PaEInstallStage.NOT_ELIGIBLE, result.stage)
    }

  @Test
  fun `Confirmed to missions when the card is consumed`() = scenario {
    m Given "a confirmed install showing its card"
    assertEquals(CONFIRMED, stage(ACTIVE).stage)

    m When "the card is consumed"
    val result = stage(ACTIVE, evidence = evidence(confirmedSeen = true))

    m Then "it shows the missions"
    assertEquals(MISSIONS, result.stage)
  }

  @Test
  fun `Any stage goes back to missions when the game is uninstalled`() = scenario {
    m Given "an install that could not confirm"
    m When "the game is uninstalled"
    val result = stage(NOT_STARTED, isInstalled = false, now = at(30.0))

    m Then "it shows the missions"
    assertEquals(MISSIONS, result.stage)
  }

  @Test
  fun `Installed again from our app - a new cycle from waiting on the user`() = scenario {
    m Given "a new install fact: new start, no proof of an open, card not consumed"
    val fresh = evidence(installedAt = at(100.0))

    m When "the stage is computed an hour later"
    val result = stage(NOT_STARTED, evidence = fresh, now = at(101.0))

    m Then "it waits on the user, with a new limit"
    assertEquals(WAITING_ON_USER, result.stage)
    assertEquals(at(124.0), result.changesAt)
  }

  @Test
  fun `Installed again outside our app - the clock restarts and an older open is ignored`() =
    scenario {
      m Given "an install opened at hour 1, then reinstalled elsewhere at hour 50"
      val reinstallAt = at(50.0)
      val installedAt = resolveInstalledAt(
        firstInstallTime = reinstallAt,
        finishedAt = at(0.0),
        startedAt = at(0.0),
        nowMillis = at(51.0),
      )
      val evidence = evidence(installedAt = installedAt, openedAt = at(1.0))

      m When "the stage is computed at hour 51"
      val result = stage(NOT_STARTED, evidence = evidence, now = at(51.0))

      m Then "it waits on the user until 24 hours after the new install"
      assertEquals(WAITING_ON_USER, result.stage)
      assertFalse(result.opened)
      assertEquals(at(74.0), result.changesAt)
    }

  @Test
  fun `Account changed - an installed not started game reads already installed`() = scenario {
    m Given "the facts were cleared by an account change"
    m When "the stage is computed for an installed game"
    val result = stage(NOT_STARTED, evidence = evidence(knownInstall = false, installedAt = null))

    m Then "it was already installed"
    assertEquals(ALREADY_INSTALLED, result.stage)
  }

  // ------------------------------------------------------------------------------------ Edges

  @Test
  fun `Exactly at the limit is could not confirm, a millisecond before is waiting`() = scenario {
    m Given "an install never opened"
    m When "the stage is computed at the limit and just before it"
    val before = stage(NOT_STARTED, now = at(24.0) - 1)
    val atLimit = stage(NOT_STARTED, now = at(24.0))

    m Then "the limit belongs to could not confirm"
    assertEquals(WAITING_ON_USER, before.stage)
    assertEquals(NOT_CONFIRMED, atLimit.stage)
  }

  @Test
  fun `An open older than the install proves nothing`() = scenario {
    m Given "an open recorded before the install time"
    val evidence = evidence(openedAt = installedAt - HOUR)

    m When "the stage is computed"
    val result = stage(NOT_STARTED, evidence = evidence, now = at(1.0))

    m Then "it waits on the user"
    assertEquals(WAITING_ON_USER, result.stage)
    assertFalse(result.opened)
    assertNull(result.openedAt)
  }

  @Test
  fun `Opened again after the limit stays could not confirm`() = scenario {
    m Given "an install first opened at hour 1, and again at hour 30"
    val evidence = evidence(firstOpenedAt = at(1.0), openedAt = at(30.0))

    m When "the stage is computed right after the second open"
    val result = stage(NOT_STARTED, evidence = evidence, now = at(30.0))

    m Then "no new hour of waiting starts (AND-1032)"
    assertEquals(NOT_CONFIRMED, result.stage)
    assertNull(result.changesAt)
    assertEquals(at(30.0), result.openedAt)
  }

  @Test
  fun `First opened after the limit waits an hour from that open only`() = scenario {
    m Given "an install first opened at hour 30, and again half an hour later"
    val evidence = evidence(firstOpenedAt = at(30.0), openedAt = at(30.5))

    m When "the stage is computed before and at hour 31"
    val during = stage(NOT_STARTED, evidence = evidence, now = at(30.5))
    val atEnd = stage(NOT_STARTED, evidence = evidence, now = at(31.0))

    m Then "it waits on the game until hour 31, then could not confirm"
    assertEquals(WAITING_ON_GAME, during.stage)
    assertEquals(at(31.0), during.changesAt)
    assertEquals(NOT_CONFIRMED, atEnd.stage)
  }

  @Test
  fun `A first open older than the install gives way to the last open`() = scenario {
    m Given "a first open of an earlier install, and an open of this one at hour 30"
    val evidence = evidence(firstOpenedAt = installedAt - HOUR, openedAt = at(30.0))

    m When "the stage is computed at hour 30"
    val result = stage(NOT_STARTED, evidence = evidence, now = at(30.0))

    m Then "it waits an hour from the last open"
    assertEquals(WAITING_ON_GAME, result.stage)
    assertEquals(at(31.0), result.changesAt)
  }

  @Test
  fun `A clock moved back counts as no time elapsed`() = scenario {
    m Given "the phone's clock now reads before the install"
    m When "the stage is computed"
    val result = stage(NOT_STARTED, now = installedAt - 5 * HOUR)

    m Then "it waits on the user, with the limit unchanged"
    assertEquals(WAITING_ON_USER, result.stage)
    assertEquals(at(24.0), result.changesAt)
  }

  @Test
  fun `No install time at all keeps waiting and never reaches state 4`() = scenario {
    m Given "a known install whose time cannot be read"
    val evidence = evidence(installedAt = null)

    m When "the stage is computed much later, with and without an open"
    val user = stage(NOT_STARTED, evidence = evidence, now = at(500.0))
    val game = stage(
      NOT_STARTED,
      evidence = evidence.copy(openedAt = at(1.0)),
      now = at(500.0),
    )

    m Then "it keeps waiting, with no time to change"
    assertEquals(WAITING_ON_USER, user.stage)
    assertNull(user.changesAt)
    assertEquals(WAITING_ON_GAME, game.stage)
    assertNull(game.changesAt)
  }

  @Test
  fun `A longer remote wait moves the limit`() = scenario {
    m Given "a wait of 48 hours"
    m When "the stage is computed at hour 30"
    val result = paeInstallStage(
      attribution = PaEAttribution(NOT_STARTED),
      tracking = PaETracking.MMP,
      isInstalled = true,
      evidence = evidence(),
      nowMillis = at(30.0),
      waitHours = 48,
      graceMinutes = 60,
    )

    m Then "it still waits on the user until hour 48"
    assertEquals(WAITING_ON_USER, result.stage)
    assertEquals(at(48.0), result.changesAt)
  }

  // --------------------------------------------------------------------------- Install time

  @Test
  fun `The install time is the phone's first install time when it is sane`() = scenario {
    m Given "a first install time in the past"
    m When "the install time is resolved"
    val resolved = resolveInstalledAt(at(1.0), at(2.0), at(0.0), nowMillis = at(3.0))

    m Then "it is the first install time"
    assertEquals(at(1.0), resolved)
  }

  @Test
  fun `A zero or future first install time falls back to the fact`() = scenario {
    m Given "a first install time of zero, and one in the future"
    m When "the install time is resolved"
    val zero = resolveInstalledAt(0L, at(2.0), at(0.0), nowMillis = at(3.0))
    val future = resolveInstalledAt(at(10.0), at(2.0), at(0.0), nowMillis = at(3.0))
    val noFinish = resolveInstalledAt(null, null, at(0.0), nowMillis = at(3.0))
    val nothing = resolveInstalledAt(-1L, null, null, nowMillis = at(3.0))

    m Then "the fact's finish, else its start, else nothing"
    assertEquals(at(2.0), zero)
    assertEquals(at(2.0), future)
    assertEquals(at(0.0), noFinish)
    assertNull(nothing)
  }

  // ---------------------------------------------------------------------- First open mission

  @Test
  fun `The first mission named is the first not completed in the tab's order`() = scenario {
    m Given "a completed checkpoint, then a pending mission and an in-progress one"
    val checkpoints = listOf(mission("Reach level 1", PaEMissionStatus.COMPLETED))
    val missions = listOf(
      mission("Finish the tutorial", PaEMissionStatus.IN_PROGRESS),
      mission("Win a match", null),
    )

    m When "the first open mission is picked"
    val first = firstOpenMission(checkpoints, missions)

    m Then "it is the first not completed"
    assertEquals("Finish the tutorial", first?.title)
  }

  @Test
  fun `With every mission completed there is no first mission`() = scenario {
    m Given "only completed missions"
    val missions = listOf(mission("Done", PaEMissionStatus.COMPLETED))

    m When "the first open mission is picked"
    m Then "there is none"
    assertNull(firstOpenMission(emptyList(), missions))
  }

  private fun mission(title: String, status: PaEMissionStatus?) = PaEMission(
    title = title,
    description = null,
    icon = null,
    type = PaEMissionType.EVENT,
    arguments = JsonObject(),
    units = 10,
    progress = status?.let {
      PaEMissionProgress(current = 0, target = 1, type = PaEMissionProgressType.COUNT, status = it)
    },
  )

  private companion object {
    val HOUR = TimeUnit.HOURS.toMillis(1)
  }
}
