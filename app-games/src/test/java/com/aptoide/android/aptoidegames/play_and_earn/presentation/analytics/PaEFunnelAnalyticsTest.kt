package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact.Entry
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.play_and_earn.events.data.EventException
import cm.aptoide.pt.play_and_earn.events.data.EventForbiddenException
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.PaERewardsShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

// AND-1000: the names and parameters of the funnel events, as the reports will read them.
internal class PaEFunnelAnalyticsTest {

  private val logged = mutableListOf<Pair<String, Map<String, Any?>?>>()
  private val analytics = PaEAnalytics(
    GenericAnalytics(object : AnalyticsSender {
      override fun logEvent(name: String, params: Map<String, Any?>?) {
        logged += name to params
      }
    })
  )
  private val events = PaEInstallAnalyticsEvents(analytics)

  private fun fact(entry: Entry, mmpClick: PaEMmpClickOutcome?) =
    PaEInstallFact("com.game", "0xWallet", entry, mmpClick, 1L, 2L, false)

  @Test
  fun `An install start says where it started`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install from a Play & Earn view and one from another screen start"
    events.installStarted("com.game", Entry.PAE_VIEW)
    events.installStarted("com.other", Entry.OTHER)

    m Then "each is logged with its entry"
    assertEquals(
      listOf(
        "pae_install_started" to mapOf("package_name" to "com.game", "entry" to "pae_view"),
        "pae_install_started" to mapOf("package_name" to "com.other", "entry" to "other"),
      ),
      logged,
    )
  }

  @Test
  fun `An MMP click says what became of it`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an MMP click fails for the network"
    events.mmpClick("com.game", PaEMmpClickOutcome.NETWORK_ERROR)

    m Then "it is logged with that outcome"
    assertEquals(
      listOf(
        "pae_mmp_click" to mapOf("package_name" to "com.game", "mmp_click" to "network_error")
      ),
      logged,
    )
  }

  @Test
  fun `A refused install says why`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "the backend refuses an install for the day's limit"
    events.installRefused("com.game", "install_limit")

    m Then "it is logged with that reason"
    assertEquals(
      listOf(
        "pae_install_refused" to mapOf("package_name" to "com.game", "reason" to "install_limit")
      ),
      logged,
    )
  }

  @Test
  fun `A finished install says where it started and what became of its click`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install from search, which sends no MMP click, finishes"
    events.installFinished(fact(Entry.OTHER, mmpClick = null))

    m Then "it is logged as from another screen, with no click sent"
    assertEquals(
      listOf(
        "pae_install_finished" to mapOf(
          "package_name" to "com.game",
          "entry" to "other",
          "mmp_click" to "not_sent",
        )
      ),
      logged,
    )
  }

  @Test
  fun `What the Rewards tab shows is logged in full, without what is not known`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a paused install and a refused session are shown"
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown("paused", null, "pae_view", "ok", "lt_1h"),
    )
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown("refused", "vpn_not_allowed", "unknown", "unknown", "unknown"),
    )

    m Then "each is logged with its state, and a reason only when there is one"
    assertEquals(
      listOf(
        "pae_rewards_state_shown" to mapOf(
          "package_name" to "com.game",
          "state" to "paused",
          "entry" to "pae_view",
          "mmp_click" to "ok",
          "wait" to "lt_1h",
        ),
        "pae_rewards_state_shown" to mapOf(
          "package_name" to "com.game",
          "state" to "refused",
          "reason" to "vpn_not_allowed",
          "entry" to "unknown",
          "mmp_click" to "unknown",
          "wait" to "unknown",
        ),
      ),
      logged,
    )
  }

  @Test
  fun `A confirmed install says how long it waited`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install is seen confirmed"
    analytics.sendPaEInstallConfirmed(
      "com.game",
      PaERewardsShown("after_paused", null, "pae_view", "ok", "lt_10m"),
    )

    m Then "it is logged with how it came, its entry, its click and its wait"
    assertEquals(
      listOf(
        "pae_install_confirmed" to mapOf(
          "package_name" to "com.game",
          "state" to "after_paused",
          "entry" to "pae_view",
          "mmp_click" to "ok",
          "wait" to "lt_10m",
        )
      ),
      logged,
    )
  }

  @Test
  fun `The blocked screens are logged`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "Learn more is tapped on a paused game, and the restricted screen is shown"
    analytics.sendPaERewardsBlockedLearnMoreClick("com.game", "paused")
    analytics.sendPaERestrictedShown(reason = null, permanent = false)

    m Then "both are logged, the restriction without a known reason as none (AND-1008)"
    assertEquals(
      listOf(
        "pae_rewards_blocked_click_learnmore" to
          mapOf("package_name" to "com.game", "state" to "paused"),
        "pae_restricted_shown" to mapOf("reason" to "none", "permanent" to "no"),
      ),
      logged,
    )
  }

  @Test
  fun `Learn more on an install stage tells the stage`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "Learn more is tapped on each install card that has it"
    listOf(
      PaEStageParam.WAITING_GAME,
      PaEStageParam.NOT_CONFIRMED,
      PaEStageParam.ALREADY_INSTALLED,
    ).forEach { analytics.sendPaERewardsBlockedLearnMoreClick("com.game", it.legacyState, it) }

    m Then "each tells its stage, beside the state the older reports read (AND-1032)"
    assertEquals(
      listOf(
        "paused" to "waiting_game",
        "paused" to "not_confirmed",
        "not_eligible" to "already_installed",
      ).map { (state, stage) ->
        "pae_rewards_blocked_click_learnmore" to
          mapOf("package_name" to "com.game", "state" to state, "stage" to stage)
      },
      logged,
    )
  }

  @Test
  fun `Every event name fits the analytics limit`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "every funnel event is logged"
    events.installStarted("com.game", Entry.PAE_VIEW)
    events.mmpClick("com.game", PaEMmpClickOutcome.OK)
    events.installRefused("com.game", "install_limit")
    events.installFinished(fact(Entry.PAE_VIEW, PaEMmpClickOutcome.OK))
    val shown = PaERewardsShown("paused", null, "pae_view", "ok", "lt_1h")
    analytics.sendPaERewardsStateShown("com.game", shown)
    analytics.sendPaEInstallConfirmed("com.game", shown)
    analytics.sendPaERewardsBlockedLearnMoreClick("com.game", "paused")
    analytics.sendPaERestrictedShown(reason = null, permanent = false)

    m Then "no name is longer than 40 characters"
    assertEquals(8, logged.size)
    assertTrue(logged.all { it.first.length <= 40 })
  }

  // ------------------------------------------------------------------ AND-1003: revamp events

  @Test
  fun `Every revamp event has a short name and exactly its parameters`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "every event of the revamp's measurement contract is logged once"
    analytics.sendPaENavRewardsClick(signedIn = true)
    analytics.sendPaEHubShown(signedIn = false, entry = PaEHubEntry.NAV)
    analytics.sendPaEActionBarGuestChipClick()
    analytics.sendPaEHubSignInClick()
    analytics.sendPaEHubRedeemClick(enabled = false, blockedBy = PaERedeemBlockedBy.UNITS)
    analytics.sendPaEHubHistoryClick()
    analytics.sendPaEHistoryShown(PaEHistoryResult.OK, earned = 3, redeemed = 0)
    analytics.sendPaEHistoryFilter(PaEHistoryFilter.EARNED)
    analytics.sendPaEGoogleLoginClick(PaESignInSource.HUB)
    analytics.sendPaESignInResult(
      PaESignInResult.CANCELLED, PaESignInReason.PICKER, PaESignInSource.HUB
    )
    analytics.sendPaEBonusResult(PaEBonusResult.REFUSED, code = "vpn_not_allowed")
    analytics.sendPaEAppViewShown(
      packageName = "com.game",
      installed = true,
      tracking = PaETracking.MMP,
      signedIn = true,
      hint = PaEAppViewHint.OPEN,
      newInstallsLine = false,
    )
    analytics.sendPaEAppViewWhyClick("com.game")
    analytics.sendPaEMissionDetailClick(PaEMissionType.PLAY_TIME)
    analytics.sendPaEInstallStageChanged(
      "com.game", from = null, to = PaEStageParam.WAITING_GAME, opened = false, waitHours = 2
    )
    analytics.sendPaEStateActionClick("com.game", PaEStageParam.WAITING_USER, PaEStateAction.OPEN)
    analytics.sendPaEStateCheckResult("com.game", PaEStateCheckResult.WAITING)
    analytics.sendPaERestrictedShown(reason = "MULTIPLE_ACCOUNTS", permanent = false)
    analytics.sendPaEBlockedActionClick(
      PaEBlockedSurface.REDEEM, "ACCOUNT_RESTRICTED", PaEBlockedAction.TRY_AGAIN
    )
    analytics.sendPaEBlockedRetryResult(
      PaEBlockedSurface.BONUS, "VPN_NOT_ALLOWED", PaEBlockedRetryResult.STILL_BLOCKED
    )
    analytics.sendPaEExchangeResult(success = false, PaERewardType.ROBUX, code = "network")
    analytics.sendPaEBlockedShown(PaEBlockedSurface.INSTALL, "INSTALL_LIMIT", null)
    analytics.sendPaESessionRefused("com.game", PaERefusalCode.DEVICE_NOT_SUPPORTED)

    m Then "each has its name of at most 40 characters and exactly its parameters"
    assertEquals(
      listOf(
        "pae_nav_click_rewards" to setOf("signed_in"),
        "pae_hub_shown" to setOf("signed_in", "entry"),
        "pae_actionbar_click_guestchip" to emptySet(),
        "pae_hub_click_signin" to emptySet(),
        "pae_hub_click_redeem" to setOf("enabled", "blocked_by"),
        "pae_hub_click_history" to emptySet(),
        "pae_history_shown" to setOf("result", "earned", "redeemed"),
        "pae_history_filter" to setOf("filter"),
        "pae_steps_glogin" to setOf("source"),
        "pae_signin_result" to setOf("result", "reason", "source"),
        "pae_bonus_result" to setOf("result", "code", "local"),
        "pae_appview_shown" to setOf(
          "package_name", "installed", "tracking", "signed_in", "hint", "new_installs_line"
        ),
        "pae_appview_click_why" to setOf("package_name"),
        "pae_mission_click_detail" to setOf("mission_type"),
        "pae_install_stage_changed" to
          setOf("package_name", "from", "to", "opened", "wait_hours"),
        "pae_state_click_action" to setOf("package_name", "stage", "action"),
        "pae_state_check_result" to setOf("package_name", "result"),
        "pae_restricted_shown" to setOf("reason", "permanent"),
        "pae_blocked_click_action" to setOf("surface", "code", "action"),
        "pae_blocked_retry_result" to setOf("surface", "code", "result"),
        "pae_exchange_result" to setOf("status", "reward_type", "code"),
        "pae_blocked_shown" to setOf("surface", "code", "action_offered"),
        "pae_session_refused" to setOf("package_name", "code"),
      ),
      logged.map { (name, params) -> name to params.orEmpty().keys },
    )
    assertTrue(logged.all { it.first.length <= 40 })
  }

  @Test
  fun `The revamp events carry the values of their lists`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a few revamp events are logged"
    analytics.sendPaEHubShown(signedIn = false, entry = PaEHubEntry.HOME_TAB)
    analytics.sendPaEHistoryShown(PaEHistoryResult.OK, earned = 21, redeemed = 6)
    analytics.sendPaESignInResult(PaESignInResult.SUCCESS, reason = null, PaESignInSource.REWARD)
    analytics.sendPaEAppViewShown(
      packageName = "com.game",
      installed = false,
      tracking = null,
      signedIn = false,
      hint = PaEAppViewHint.INSTALL,
      newInstallsLine = true,
    )
    analytics.sendPaEInstallStageChanged(
      "com.game",
      from = PaEStageParam.WAITING_GAME,
      to = PaEStageParam.CONFIRMED,
      opened = true,
      waitHours = 5000,
    )

    m Then "each value is a word of its list, a success has no reason and hours stop at 999"
    assertEquals(
      listOf(
        "pae_hub_shown" to mapOf("signed_in" to "no", "entry" to "home_tab"),
        "pae_history_shown" to mapOf("result" to "ok", "earned" to "21_plus", "redeemed" to "6_20"),
        "pae_signin_result" to mapOf("result" to "success", "source" to "reward"),
        "pae_appview_shown" to mapOf(
          "package_name" to "com.game",
          "installed" to "no",
          "tracking" to "unknown",
          "signed_in" to "no",
          "hint" to "install",
          "new_installs_line" to "yes",
        ),
        "pae_install_stage_changed" to mapOf(
          "package_name" to "com.game",
          "from" to "waiting_game",
          "to" to "confirmed",
          "opened" to "yes",
          "wait_hours" to 999,
        ),
      ),
      logged,
    )
  }

  @Test
  fun `A first stage comes from none, and a history that failed has no counts`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a first stage is computed and a history request fails"
    analytics.sendPaEInstallStageChanged(
      "com.game", from = null, to = PaEStageParam.WAITING_USER, opened = false, waitHours = null
    )
    analytics.sendPaEHistoryShown(PaEHistoryResult.ERROR, earned = null, redeemed = null)

    m Then "the first comes from none without hours, and the failure has only its result"
    assertEquals(
      listOf(
        "pae_install_stage_changed" to mapOf(
          "package_name" to "com.game",
          "from" to "none",
          "to" to "waiting_user",
          "opened" to "no",
        ),
        "pae_history_shown" to mapOf("result" to "error"),
      ),
      logged,
    )
  }

  // AND-1034
  @Test
  fun `The history filter is sent as the chip chosen`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "each filter is chosen"
    PaEHistoryFilter.entries.forEach(analytics::sendPaEHistoryFilter)

    m Then "each is its word"
    assertEquals(
      listOf("all", "earned", "redeemed").map { "pae_history_filter" to mapOf("filter" to it) },
      logged,
    )
  }

  @Test
  fun `Counts are sent as buckets`() {
    assertEquals(
      listOf("0", "1_5", "1_5", "6_20", "6_20", "21_plus", "0"),
      listOf(0, 1, 5, 6, 20, 21, -4).map(::countBucket),
    )
  }

  @Test
  fun `Every value of every list is a lowercase word`() {
    val values = listOf(
      PaESignInSource.entries, PaESignInResult.entries, PaESignInReason.entries,
      PaEBonusResult.entries, PaEHubEntry.entries, PaERedeemBlockedBy.entries,
      PaEHistoryResult.entries, PaEAppViewHint.entries, PaEStageParam.entries,
      PaEStateAction.entries, PaEStateCheckResult.entries, PaEBlockedSurface.entries,
      PaEBlockedAction.entries, PaEBlockedRetryResult.entries,
    ).flatten().map { it.param }

    assertTrue(values.all { it.matches(Regex("[a-z0-9]+(_[a-z0-9]+)*")) }, values.toString())
  }

  @Test
  fun `The lists hold exactly the plan's words`() {
    assertEquals(
      listOf("hub", "install", "reward", "account"),
      PaESignInSource.entries.map { it.param },
    )
    assertEquals(
      listOf(
        "picker", "consent", "no_account", "credential", "authorization", "backend", "network",
      ),
      PaESignInReason.entries.map { it.param },
    )
    assertEquals(
      listOf("collected", "already", "refused", "failed"),
      PaEBonusResult.entries.map { it.param },
    )
    assertEquals(
      listOf(
        "waiting_user", "waiting_game", "confirmed", "not_confirmed", "already_installed",
        "not_eligible", "missions",
      ),
      PaEStageParam.entries.map { it.param },
    )
    assertEquals(
      listOf("rewards_tab", "redeem", "bonus", "hub_balance", "install"),
      PaEBlockedSurface.entries.map { it.param },
    )
    assertEquals(
      listOf("try_again", "other_games", "update", "keep_earning", "see_history", "why"),
      PaEBlockedAction.entries.map { it.param },
    )
  }

  @Test
  fun `A backend code outside the known list is sent as other`() {
    assertEquals("account_restricted", paeCodeParam("ACCOUNT_RESTRICTED"))
    assertEquals("vpn_not_allowed", paeCodeParam(" vpn_not_allowed "))
    assertEquals("other", paeCodeParam("SOMETHING_NEW"))
    assertEquals("none", paeCodeParam(null))
    assertEquals("none", paeCodeParam(""))
    assertEquals("multiple_devices", paeRestrictionReasonParam("MULTIPLE_DEVICES"))
    assertEquals("other", paeRestrictionReasonParam("velocity_rule_7"))
    assertEquals("none", paeRestrictionReasonParam(null))
  }

  @Test
  fun `Unknown backend words reach the events as other`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a restriction and two blocks come with words this app does not know"
    analytics.sendPaERestrictedShown(reason = "velocity_rule_7", permanent = true)
    analytics.sendPaEBlockedActionClick(
      PaEBlockedSurface.REWARDS_TAB, "NEW_CODE", PaEBlockedAction.OTHER_GAMES
    )
    analytics.sendPaEBlockedRetryResult(
      PaEBlockedSurface.REDEEM, null, PaEBlockedRetryResult.CLEARED
    )
    analytics.sendPaEExchangeResult(false, PaERewardType.ROBUX, code = "HTTP 500 at 10.0.0.1")
    analytics.sendPaEBonusResult(PaEBonusResult.FAILED, code = "0xWallet")

    m Then "an unknown word is other, a missing one none, and free text never goes out"
    assertEquals(
      listOf(
        mapOf("reason" to "other", "permanent" to "yes"),
        mapOf("surface" to "rewards_tab", "code" to "other", "action" to "other_games"),
        mapOf("surface" to "redeem", "code" to "none", "result" to "cleared"),
        mapOf("status" to "fail", "reward_type" to "robux", "code" to "other"),
        mapOf("result" to "failed", "code" to "other", "local" to "no"),
      ),
      logged.map { it.second },
    )
  }

  @Test
  fun `Without a stage, no stage detail is sent`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a state is shown with opened and hours but no stage"
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown("paused", null, "pae_view", "ok", "lt_1h", opened = true, waitHours = 3),
    )

    m Then "the event is the 1.23.4 one"
    assertEquals(
      setOf("package_name", "state", "entry", "mmp_click", "wait"),
      logged.single().second?.keys,
    )
  }

  @Test
  fun `A failed request is told by its kind, never by its message`() {
    val http = HttpException(
      Response.error<Any>(500, "{}".toResponseBody("application/json".toMediaType()))
    )
    assertEquals("http", paeErrorCode(http))
    assertEquals("http", paeErrorCode(RuntimeException(http)))
    assertEquals("network", paeErrorCode(SocketTimeoutException()))
    val refusal = PaERefusalException(PaERefusal(PaERefusalCode.REDEEM_LIMIT))
    assertEquals("redeem_limit", paeErrorCode(refusal))
    assertEquals("network", paeErrorCode(IOException("offline at 10.0.0.1")))
    assertEquals("network", paeErrorCode(RuntimeException(IOException("wrapped"))))
    assertEquals("http", paeErrorCode(EventException("HTTP 500 for 0xWallet")))
    assertEquals("other", paeErrorCode(IllegalStateException("boom")))
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEStageParam::class)
  fun `Every stage keeps the state the reports already read`(stage: PaEStageParam) {
    val expected = when (stage) {
      PaEStageParam.WAITING_USER,
      PaEStageParam.WAITING_GAME,
      PaEStageParam.NOT_CONFIRMED -> "paused"

      PaEStageParam.ALREADY_INSTALLED,
      PaEStageParam.NOT_ELIGIBLE -> "not_eligible"

      PaEStageParam.CONFIRMED,
      PaEStageParam.MISSIONS -> "missions"
    }
    assertEquals(expected, stage.legacyState)
  }

  @Test
  fun `A shown state with a stage adds the stage and keeps its state`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a game waiting to be opened is shown, 30 hours after its install"
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown(
        state = PaEStageParam.NOT_CONFIRMED.legacyState,
        reason = null,
        entry = "pae_view",
        mmpClick = "ok",
        wait = "lt_3d",
        stage = PaEStageParam.NOT_CONFIRMED,
        opened = false,
        waitHours = 30,
      ),
    )

    m Then "state is still paused, with the three new parameters"
    assertEquals(
      listOf(
        "pae_rewards_state_shown" to mapOf(
          "package_name" to "com.game",
          "state" to "paused",
          "entry" to "pae_view",
          "mmp_click" to "ok",
          "wait" to "lt_3d",
          "stage" to "not_confirmed",
          "opened" to "no",
          "wait_hours" to 30,
        )
      ),
      logged,
    )
  }

  @Test
  fun `The sign-in bonus result says how the request ended`() = scenario {
    m Given "the bonus events, on analytics that keep what they are sent"
    val bonus = PaEBonusAnalyticsEvents(analytics)

    m When "a bonus is collected, found already granted, refused, and lost on the network"
    bonus.bonusEnded(null)
    bonus.bonusEnded(EventAlreadySubmittedException("409"))
    bonus.bonusEnded(PaERefusalException(PaERefusal(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT)))
    bonus.bonusEnded(IOException("offline"))
    bonus.bonusEnded(EventException("HTTP 500"))
    bonus.bonusEnded(EventForbiddenException("Not available"))
    bonus.bonusRefusedOnPhone()

    m Then "each is one result with its code; a 403 with no code is refused, unknown (AND-1009)"
    m And "a claim stopped on the phone is refused, unknown, and local (AND-1024)"
    assertEquals(
      listOf(
        mapOf("result" to "collected", "code" to "none", "local" to "no"),
        mapOf("result" to "already", "code" to "none", "local" to "no"),
        mapOf("result" to "refused", "code" to "sign_in_bonus_device_limit", "local" to "no"),
        mapOf("result" to "failed", "code" to "network", "local" to "no"),
        mapOf("result" to "failed", "code" to "http", "local" to "no"),
        mapOf("result" to "refused", "code" to "unknown", "local" to "no"),
        mapOf("result" to "refused", "code" to "unknown", "local" to "yes"),
      ),
      logged.map { (name, params) -> params.also { assertEquals("pae_bonus_result", name) } },
    )
  }

  // ------------------------------------------------------------------ AND-1024: impressions

  @Test
  fun `A blocked view says where, why and what it offers, in words of their lists`() =
    scenario {
      m Given "analytics that keep what they are sent"

      m When "a VPN on the redeem, a generic error, a hold, a link-only view and an odd code show"
      analytics.sendPaEBlockedShown(
        PaEBlockedSurface.REDEEM, "VPN_NOT_ALLOWED", PaEBlockedAction.TRY_AGAIN
      )
      analytics.sendPaEBlockedShown(PaEBlockedSurface.HUB_BALANCE, null, PaEBlockedAction.UPDATE)
      analytics.sendPaEBlockedShown(PaEBlockedSurface.REWARDS_TAB, "ACCOUNT_RESTRICTED", null)
      analytics.sendPaEBlockedShown(
        PaEBlockedSurface.BONUS, "REGION_NOT_SUPPORTED", PaEBlockedAction.WHY
      )
      analytics.sendPaEBlockedShown(PaEBlockedSurface.INSTALL, "free text 123", null)

      m Then "each is logged with lowercase words; a link is no offer, free text is other"
      assertEquals(
        listOf(
          mapOf(
            "surface" to "redeem", "code" to "vpn_not_allowed", "action_offered" to "try_again"
          ),
          mapOf("surface" to "hub_balance", "code" to "none", "action_offered" to "update"),
          mapOf(
            "surface" to "rewards_tab", "code" to "account_restricted", "action_offered" to "none"
          ),
          mapOf("surface" to "bonus", "code" to "region_not_supported", "action_offered" to "none"),
          mapOf("surface" to "install", "code" to "other", "action_offered" to "none"),
        ),
        logged.map { (name, params) -> params.also { assertEquals("pae_blocked_shown", name) } },
      )
    }

  @Test
  fun `The offered action is one of the plan's five words`() {
    assertEquals(
      listOf("try_again", "other_games", "update", "keep_earning", "none", "none", "none"),
      (PaEBlockedAction.entries + listOf(null)).map { paeActionOfferedParam(it) },
    )
  }

  @Test
  fun `A stopped session says its refusal, or that it was lost`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "tracking stops on an update refusal, on a lost session and with no game in front"
    analytics.sendPaESessionRefused("com.game", PaERefusalCode.UPDATE_REQUIRED)
    analytics.sendPaESessionRefused("com.game", null)
    analytics.sendPaESessionRefused(null, PaERefusalCode.ACCOUNT_RESTRICTED)

    m Then "the code is the refusal's, or session_lost; no game sends no package"
    assertEquals(
      listOf(
        "pae_session_refused" to mapOf("package_name" to "com.game", "code" to "update_required"),
        "pae_session_refused" to mapOf("package_name" to "com.game", "code" to "session_lost"),
        "pae_session_refused" to mapOf("code" to "account_restricted"),
      ),
      logged,
    )
  }
}
