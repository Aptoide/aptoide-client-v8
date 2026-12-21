package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

// AND-953: a bonus refused right after the user's claim says why. AND-964 adds the VPN (the
// bonus stays claimable) and the device limit (the bonus ends). AND-1007: the texts of the
// revamp's blocked screens, Try again for the VPN, and the network limit (B3).
internal class SignInBonusRefusedMessageTest {

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    names = [
      "ACCOUNT_RESTRICTED", "REGION_NOT_SUPPORTED", "DEVICE_NOT_SUPPORTED", "UPDATE_REQUIRED",
      "VPN_NOT_ALLOWED", "SIGN_IN_BONUS_DEVICE_LIMIT", "SIGN_IN_BONUS_NETWORK_LIMIT",
    ]
  )
  fun `Each refusal of the bonus has its own text`(code: PaERefusalCode) = scenario {
    m Given "a sign-in bonus refused with ${code.name}"
    m When "its text is chosen"
    val message = signInBonusRefusedMessage(code)

    m Then "it is that refusal's short text, with Try again only for the VPN"
    val expected = when (code) {
      PaERefusalCode.ACCOUNT_RESTRICTED -> R.string.play_and_earn_bonus_refused_hold
      PaERefusalCode.REGION_NOT_SUPPORTED -> R.string.play_and_earn_bonus_refused_region
      PaERefusalCode.DEVICE_NOT_SUPPORTED -> R.string.play_and_earn_bonus_refused_device
      PaERefusalCode.UPDATE_REQUIRED -> R.string.play_and_earn_bonus_refused_update
      PaERefusalCode.VPN_NOT_ALLOWED -> R.string.play_and_earn_bonus_refused_vpn
      PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT ->
        R.string.play_and_earn_refused_bonus_device_limit_body

      PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT ->
        R.string.play_and_earn_bonus_refused_network_limit

      else -> error("not a refusal of the bonus: $code")
    }
    assertEquals(
      SignInBonusRefusedMessage(
        text = expected,
        tryAgain = code == PaERefusalCode.VPN_NOT_ALLOWED,
      ),
      message,
    )
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    mode = EnumSource.Mode.EXCLUDE,
    names = [
      "ACCOUNT_RESTRICTED", "REGION_NOT_SUPPORTED", "DEVICE_NOT_SUPPORTED", "UPDATE_REQUIRED",
      "VPN_NOT_ALLOWED", "SIGN_IN_BONUS_DEVICE_LIMIT", "SIGN_IN_BONUS_NETWORK_LIMIT",
    ]
  )
  fun `A refusal that is not about the bonus has no text`(code: PaERefusalCode) = scenario {
    m Given "a ${code.name} refusal, which keeps the bonus claimable"
    m When "its text is chosen"
    val message = signInBonusRefusedMessage(code)

    m Then "there is none"
    assertNull(message)
  }

  // AND-1024: each bonus refusal snack is told; only the VPN's offers Try again.
  @Test
  fun `A bonus refusal snack is told with its code, and Try again for a VPN`() = scenario {
    m Given "a VPN and a region refusal of the bonus"
    val codes = listOf(PaERefusalCode.VPN_NOT_ALLOWED, PaERefusalCode.REGION_NOT_SUPPORTED)

    m When "their snacks are told"
    val shown = codes.map { signInBonusBlockedShown(it, signInBonusRefusedMessage(it)!!) }

    m Then "both are on the bonus, the VPN with Try again, the region with nothing"
    assertEquals(
      listOf(
        PaEBlockedShown(
          PaEBlockedSurface.BONUS, PaERefusalCode.VPN_NOT_ALLOWED, PaEBlockedAction.TRY_AGAIN
        ),
        PaEBlockedShown(PaEBlockedSurface.BONUS, PaERefusalCode.REGION_NOT_SUPPORTED, null),
      ),
      shown,
    )
  }
}
