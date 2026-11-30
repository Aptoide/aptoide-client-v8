package com.aptoide.android.aptoidegames

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-951 (decided 2026-11-30): the restricted screen has no button of its own and sends the
// user to Settings, so Settings is where a restricted account's appeal starts.
internal class SupportActivityTest {

  @Test
  fun `Settings opens the appeal form for a restricted account`() = scenario {
    m Given "an account Play & Earn has restricted"
    val restricted = true

    m When "the user taps send feedback in Settings"
    val type = SupportActivity.settingsSupportType(accountRestricted = restricted)

    m Then "the form is the appeal, which carries the account"
    assertEquals(SupportActivity.TYPE_RESTRICTED, type)
  }

  @Test
  fun `Settings opens the feedback form for everyone else`() = scenario {
    m Given "an account that is not restricted"
    val restricted = false

    m When "the user taps send feedback in Settings"
    val type = SupportActivity.settingsSupportType(accountRestricted = restricted)

    m Then "the form is the usual feedback one"
    assertEquals(SupportActivity.TYPE_FEEDBACK, type)
  }
}
