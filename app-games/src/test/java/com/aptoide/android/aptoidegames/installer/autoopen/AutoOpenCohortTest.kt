package com.aptoide.android.aptoidegames.installer.autoopen

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// APT-300: no flag, no tag. Only a user the config answered is counted in a cohort.
internal class AutoOpenCohortTest {

  @Test
  fun `A user the config answered on is tagged open-on`() = scenario {
    m Given "the config answered the auto-open flag with on"
    val answer = true

    m When "the cohort is decided"
    val cohort = autoOpenCohort(answer)

    m Then "the user is in the open-on cohort"
    assertEquals("open-on", cohort)
  }

  @Test
  fun `A user the config answered off is tagged open-off`() = scenario {
    m Given "the config answered the auto-open flag with off"
    val answer = false

    m When "the cohort is decided"
    val cohort = autoOpenCohort(answer)

    m Then "the user is in the open-off cohort"
    assertEquals("open-off", cohort)
  }

  @Test
  fun `A user with no answer gets no tag`() = scenario {
    m Given "no answer for the flag: key absent, config not loaded yet or value unreadable"
    val answer: Boolean? = null

    m When "the cohort is decided"
    val cohort = autoOpenCohort(answer)

    m Then "there is no cohort, so the download is not counted in either arm"
    assertNull(cohort)
  }
}
