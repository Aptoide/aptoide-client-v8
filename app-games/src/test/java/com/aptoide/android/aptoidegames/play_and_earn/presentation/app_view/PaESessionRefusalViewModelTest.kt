package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import app.cash.turbine.test
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

// AND-950: the game's Rewards tab says why its session was refused. AND-1007: what to do.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaESessionRefusalViewModelTest {

  private val refusals = PaESessionRefusals()
  private val clicks = mutableListOf<PaEBlockedAction>()
  private val codes = mutableListOf<String?>()
  private val results = mutableListOf<PaEBlockedRetryResult>()

  private fun viewModel(
    packageName: String = GAME,
    vpn: PaEVpnCheckResult = PaEVpnCheckResult.OFF,
  ) = PaESessionRefusalViewModel(
    packageName = packageName,
    paESessionRefusals = refusals,
    vpnCheck = { vpn },
    clicked = { _, code, action ->
      codes += code
      clicks += action
    },
    ended = { _, _, result -> results += result },
  )

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `A region refusal says the game has no rewards in the country and offers other games`() =
    coScenario {
      m Given "the game's session refused for the user's region"
      refusals.record(GAME, PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))

      m When "the Rewards tab reads its message"
      val message = viewModel().uiState.value

      m Then "it is the region message, units safe, with See other games (AND-1007)"
      assertEquals(
        PaEBlockedMessage(
          title = R.string.play_and_earn_refused_title,
          body = R.string.play_and_earn_blocked_region_body,
          unitsSafe = true,
          action = PaEBlockedAction.OTHER_GAMES,
        ),
        message
      )
    }

  @Test
  fun `A device refusal says why rewards stay off, with See other games but no Try again`() =
    coScenario {
    m Given "the game's session refused for the user's device"
    refusals.record(GAME, PaERefusal(PaERefusalCode.DEVICE_NOT_SUPPORTED))

    m When "the Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "it is the device message, rewards off on this phone, with See other games (AND-1025)"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_refused_title,
        body = R.string.play_and_earn_blocked_device_body,
        unitsSafe = true,
        hint = R.string.play_and_earn_blocked_device_hint,
        support = R.string.play_and_earn_blocked_support_help,
        action = PaEBlockedAction.OTHER_GAMES,
      ),
      message
    )
  }

  @Test
  fun `An update refusal asks for an update, with Update now`() = coScenario {
    m Given "the game's session refused because the app is too old"
    refusals.record(GAME, PaERefusal(PaERefusalCode.UPDATE_REQUIRED))

    m When "the Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "it is today's update text, with the update action"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_refused_title,
        body = R.string.play_and_earn_refused_update_body,
        unitsSafe = true,
        action = PaEBlockedAction.UPDATE,
      ),
      message
    )
  }

  @Test
  fun `A VPN refusal asks to turn the VPN off, on every game, with Try again`() = coScenario {
    m Given "another game's session refused because the phone reports a VPN"
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.VPN_NOT_ALLOWED))

    m When "this game's Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "it is the VPN message, units safe, with Try again and the support line"
    assertEquals(VPN_MESSAGE, message)
  }

  @Test
  fun `A restricted account says the rewards are on hold, on every game`() = coScenario {
    m Given "another game's session refused for a restricted account"
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m When "this game's Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "it is the hold screen's words, with no button"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_hold_title,
        body = R.string.play_and_earn_hold_generic_body,
        unitsSafe = false,
        support = R.string.play_and_earn_hold_support,
        action = null,
      ),
      message
    )
  }

  @Test
  fun `Try again with the VPN still on keeps the refusal and clears nothing`() = coScenario {
    m Given "a VPN refusal, and the phone still reporting a VPN"
    refusals.record(GAME, PaERefusal(PaERefusalCode.VPN_NOT_ALLOWED))
    val viewModel = viewModel(vpn = PaEVpnCheckResult.STILL_ON)

    m When "the user taps Try again"
    viewModel.tryAgain()

    m Then "the VPN message stays with its note, one click and a still-blocked result"
    assertEquals(VPN_MESSAGE, viewModel.uiState.value)
    assertEquals(PaEVpnCheckResult.STILL_ON, viewModel.tryAgainState.value.lastResult)
    assertEquals(listOf(PaEBlockedAction.TRY_AGAIN), clicks)
    assertEquals(listOf<String?>("VPN_NOT_ALLOWED"), codes)
    assertEquals(listOf(PaEBlockedRetryResult.STILL_BLOCKED), results)
  }

  @Test
  fun `Try again with the VPN off clears only the VPN refusal`() = coScenario {
    m Given "a VPN refusal on every game and this game's own region refusal"
    refusals.record(GAME, PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.VPN_NOT_ALLOWED))
    val other = viewModel(OTHER_GAME, vpn = PaEVpnCheckResult.OFF)

    m When "the user, on the other game, taps Try again with the VPN off"
    other.tryAgain()

    m Then "the other game's missions return; this game keeps its region refusal"
    assertNull(other.uiState.value)
    assertEquals(
      PaERefusalCode.REGION_NOT_SUPPORTED,
      refusals.shownRefusalOf(GAME)?.code,
    )
    assertEquals(listOf(PaEBlockedRetryResult.CLEARED), results)
  }

  @Test
  fun `Try again that cannot read the VPN keeps the refusal`() = coScenario {
    m Given "a VPN refusal, and a phone whose network cannot be read"
    refusals.record(GAME, PaERefusal(PaERefusalCode.VPN_NOT_ALLOWED))
    val viewModel = viewModel(vpn = PaEVpnCheckResult.UNKNOWN)

    m When "the user taps Try again"
    viewModel.tryAgain()

    m Then "the refusal stays and the result is an error"
    assertEquals(VPN_MESSAGE, viewModel.uiState.value)
    assertEquals(listOf(PaEBlockedRetryResult.ERROR), results)
  }

  @Test
  fun `Another action is told once, as tapped`() = coScenario {
    m Given "a region refusal"
    refusals.record(GAME, PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))
    val viewModel = viewModel()

    m When "the user taps See other games"
    viewModel.actionClicked(PaEBlockedAction.OTHER_GAMES)

    m Then "one click with that action, and no retry result"
    assertEquals(listOf(PaEBlockedAction.OTHER_GAMES), clicks)
    assertEquals(emptyList<PaEBlockedRetryResult>(), results)
  }

  @Test
  fun `A device refusal shows on every game`() = coScenario {
    m Given "another game's session refused for the device"
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.DEVICE_NOT_SUPPORTED))

    m When "this game's Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "it is the device message"
    assertEquals(R.string.play_and_earn_blocked_device_body, message?.body)
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    mode = EnumSource.Mode.EXCLUDE,
    names = [
      "ACCOUNT_RESTRICTED", "REGION_NOT_SUPPORTED", "DEVICE_NOT_SUPPORTED", "UPDATE_REQUIRED",
      "VPN_NOT_ALLOWED",
    ]
  )
  fun `A refusal that does not block play shows nothing`(code: PaERefusalCode) = coScenario {
    m Given "the game's session answered with $code"
    refusals.record(GAME, PaERefusal(code))

    m When "the Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "there is none: the missions show as before"
    assertNull(message)
  }

  @Test
  fun `Without a refusal there is no message`() = coScenario {
    m Given "another game refused, this one not"
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))

    m When "this game's Rewards tab reads its message"
    val message = viewModel().uiState.value

    m Then "there is none: the missions show as before"
    assertNull(message)
  }

  @Test
  fun `The message follows the refusal as it comes and goes`() = coScenario {
    m Given "the game's Rewards tab open with no refusal"
    val viewModel = viewModel()

    m When "the session is refused, then accepted"
    viewModel.uiState.test {
      assertNull(awaitItem())
      refusals.record(GAME, PaERefusal(PaERefusalCode.DEVICE_NOT_SUPPORTED))
      val refused = awaitItem()
      refusals.onSessionStarted(GAME)
      val accepted = awaitItem()

      m Then "the device message shows, then goes"
      assertEquals(R.string.play_and_earn_blocked_device_body, refused?.body)
      assertNull(accepted)
    }
  }

  private companion object {
    const val GAME = "com.game"
    const val OTHER_GAME = "com.other.game"

    val VPN_MESSAGE = PaEBlockedMessage(
      title = R.string.play_and_earn_blocked_vpn_title,
      body = R.string.play_and_earn_blocked_vpn_body,
      unitsSafe = true,
      hint = R.string.play_and_earn_blocked_vpn_hint,
      support = R.string.play_and_earn_blocked_support_still,
      action = PaEBlockedAction.TRY_AGAIN,
    )
  }
}
