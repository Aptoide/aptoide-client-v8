package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

// AND-1007: the tracking partner's reason for not accepting an install is read for the first
// time, so the user learns which of the two it was (decision P5).
internal class PaENotEligibleMessageTest {

  @Test
  fun `A game played before by another account says so`() = scenario {
    m Given "an install the partner rejected as a prior install"
    m When "its text is chosen"
    val text = paeNotEligibleText("prior_install")

    m Then "it says another account on this phone already played the game"
    assertEquals(R.string.play_and_earn_not_eligible_prior_install_body, text)
  }

  @ParameterizedTest(name = "{0}")
  @NullSource
  @ValueSource(strings = ["rejected_fraud", "", "something_new"])
  fun `Any other reason says the game did not accept the install`(reason: String?) = scenario {
    m Given "an install rejected for the reason '$reason'"
    m When "its text is chosen"
    val text = paeNotEligibleText(reason)

    m Then "it is the general text"
    assertEquals(R.string.play_and_earn_not_eligible_rejected_body, text)
  }

  @Test
  fun `An install the game did not accept links to why, a prior install does not`() = scenario {
    m Given "an install rejected for no known reason, and one rejected as a prior install"
    m When "their messages are made"
    val rejected = paeNotEligibleMessage("rejected_fraud")
    val prior = paeNotEligibleMessage("prior_install")

    m Then "only the unexplained one has the Why? link, both keep See other games (AND-1026)"
    assertEquals(PaEBlockedAction.WHY, rejected.link)
    assertEquals(null, prior.link)
    assertEquals(PaEBlockedAction.OTHER_GAMES, rejected.action)
    assertEquals(PaEBlockedAction.OTHER_GAMES, prior.action)
  }
}
