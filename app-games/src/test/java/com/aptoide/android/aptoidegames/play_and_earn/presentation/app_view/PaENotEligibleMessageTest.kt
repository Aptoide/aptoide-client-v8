package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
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
    m When "its message is made"
    val message = paeNotEligibleMessage("prior_install")

    m Then "another account played the game is the title, the rule is the body (AND-1031)"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_not_eligible_prior_install_title,
        body = R.string.play_and_earn_not_eligible_prior_install_body,
        unitsSafe = true,
        action = PaEBlockedAction.OTHER_GAMES,
      ),
      message
    )
  }

  @ParameterizedTest(name = "{0}")
  @NullSource
  @ValueSource(strings = ["rejected_fraud", "", "something_new"])
  fun `Any other reason says the game did not accept the install`(reason: String?) = scenario {
    m Given "an install rejected for the reason '$reason'"
    m When "its message is made"
    val message = paeNotEligibleMessage(reason)

    m Then "the general text is the title, with no body and the Why? link (AND-1031)"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_not_eligible_rejected_body,
        unitsSafe = true,
        action = PaEBlockedAction.OTHER_GAMES,
        link = PaEBlockedAction.WHY,
      ),
      message
    )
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
