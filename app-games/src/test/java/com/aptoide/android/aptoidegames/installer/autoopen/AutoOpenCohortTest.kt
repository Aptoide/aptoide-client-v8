package com.aptoide.android.aptoidegames.installer.autoopen

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// APT-300: no flag, no tag. Only a user the config answered is counted in a cohort.
internal class AutoOpenCohortTest {

  @Test
  fun `A download is tagged only for an app in the test and a user the config answered`() =
    scenario {
      m Given "apps in the test and outside it, users answered on, off and not at all, and" +
        " two downloads that have no medium"
      val cases = listOf<Pair<Triple<String?, Boolean?, Boolean>, String?>>(
        Triple("home", true, true) to "home-open-on",
        Triple("home", false, true) to "home-open-off",
        Triple("home", null, true) to null,
        Triple("home", true, false) to null,
        Triple("home", false, false) to null,
        Triple("home", null, false) to null,
        Triple(null, true, true) to null,
        Triple("", false, true) to null,
      )

      m When "the medium of each download is decided"
      val media = cases.map { (case, _) ->
        val (medium, answer, eligible) = case
        autoOpenUtmMedium(medium = medium, answer = answer, eligible = eligible)
      }

      m Then "the cohort follows the medium for the first two, and the others keep theirs"
      assertEquals(cases.map { it.second }, media)
    }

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
