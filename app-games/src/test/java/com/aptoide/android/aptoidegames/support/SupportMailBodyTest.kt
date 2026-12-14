package com.aptoide.android.aptoidegames.support

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGateState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-984: one contact form; the e-mail says what it is about, and whose it is when support
// needs to find the account.
internal class SupportMailBodyTest {

  @Test
  fun `The subject carries the category`() = scenario {
    m Given "a user who chose Play and Earn"
    m When "the e-mail subject is built"
    val subject = supportMailSubject(SupportCategory.PLAY_AND_EARN)

    m Then "support can filter on it, whatever the phone's language"
    assertEquals("[Play and Earn] Contact support", subject)
  }

  @Test
  fun `The e-mail starts with the category`() = scenario {
    m Given "a signed-in user asking for an app"
    m When "the e-mail body is built"
    val body = supportMailBody(
      text = "Please add it",
      deviceInfo = "Pixel 9",
      category = SupportCategory.APP_REQUEST,
      walletAddress = "0xabc",
      restricted = false,
    )

    m Then "it is the category, the message, the device and the signature, without the account"
    assertEquals(
      "Category: App Request\n\nPlease add it\n\n\nMy Hardware specs are\nPixel 9" +
        "\n\nPowered by Aptoide",
      body
    )
  }

  @Test
  fun `Play and Earn and Account Delete carry the wallet address`() = scenario {
    m Given "a signed-in user writing about their account"
    m When "the e-mail body is built for each of those categories"
    val bodies = listOf(SupportCategory.PLAY_AND_EARN, SupportCategory.ACCOUNT_DELETE).map {
      supportMailBody("Help", "Pixel 9", it, walletAddress = "0xabc", restricted = false)
    }

    m Then "the address follows the device details"
    assertEquals(
      "Category: Play and Earn\n\nHelp\n\n\nMy Hardware specs are\nPixel 9" +
        "\n\nMy account is\n0xabc\n\nPowered by Aptoide",
      bodies[0]
    )
    assertEquals(
      "Category: Account Delete\n\nHelp\n\n\nMy Hardware specs are\nPixel 9" +
        "\n\nMy account is\n0xabc\n\nPowered by Aptoide",
      bodies[1]
    )
  }

  @Test
  fun `No one signed in, no account`() = scenario {
    m Given "a user who is not signed in writing about Play and Earn"
    m When "the e-mail body is built"
    val body = supportMailBody(
      "Help", "Pixel 9", SupportCategory.PLAY_AND_EARN, walletAddress = null, restricted = false
    )

    m Then "there is no account block"
    assertEquals(
      "Category: Play and Earn\n\nHelp\n\n\nMy Hardware specs are\nPixel 9" +
        "\n\nPowered by Aptoide",
      body
    )
  }

  @Test
  fun `A restricted account is marked whatever the category`() = scenario {
    m Given "a restricted account writing under Others"
    m When "the e-mail body is built"
    val body = supportMailBody(
      "Please review", "Pixel 9", SupportCategory.OTHERS, walletAddress = "0xabc",
      restricted = true
    )

    m Then "the address and the status follow the device details"
    assertEquals(
      "Category: Others\n\nPlease review\n\n\nMy Hardware specs are\nPixel 9" +
        "\n\nMy account is\n0xabc\n\nAccount status: Restricted\n\nPowered by Aptoide",
      body
    )
  }

  @Test
  fun `Send needs a long enough message, a category and the account's status`() = scenario {
    m Given "a message of 50 characters"
    val message = "a".repeat(50)

    m When "the form decides whether Send is enabled"
    m Then "it can be sent once a category is chosen and the restriction is known"
    assertTrue(canSendSupportMail(message, SupportCategory.OTHERS, restrictionKnown = true))

    m And "not without a category"
    assertFalse(canSendSupportMail(message, category = null, restrictionKnown = true))

    m And "not while the restriction is still being checked"
    assertFalse(canSendSupportMail(message, SupportCategory.OTHERS, restrictionKnown = false))

    m And "not with a shorter message"
    assertFalse(canSendSupportMail("a".repeat(49), SupportCategory.OTHERS, true))
  }

  @Test
  fun `The form waits for the account's status, but not for ever`() = scenario {
    m Given "the restriction check"
    m When "the form reads its answer"
    m Then "a restricted account is marked and an open one is not"
    assertEquals(true, supportRestrictionOf(PaERestrictedGateState.RESTRICTED, false))
    assertEquals(false, supportRestrictionOf(PaERestrictedGateState.OPEN, false))

    m And "while it is loading the answer is not known"
    assertEquals(null, supportRestrictionOf(PaERestrictedGateState.LOADING, waitedEnough = false))

    m And "after waiting long enough the form goes on unmarked"
    assertEquals(false, supportRestrictionOf(PaERestrictedGateState.LOADING, waitedEnough = true))
  }
}
