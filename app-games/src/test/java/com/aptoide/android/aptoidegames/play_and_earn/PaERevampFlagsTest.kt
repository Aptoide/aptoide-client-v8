package com.aptoide.android.aptoidegames.play_and_earn

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

// AND-1003: a wait set wrong in Remote Config falls back to the plan's value, never to a wait
// that would tell a user "could not confirm" at once.
internal class PaERevampFlagsTest {

  @ParameterizedTest(name = "\"{0}\" gives 24 hours")
  @NullSource
  @ValueSource(strings = ["", "0", "-3", "abc", "1.5", "   "])
  fun `An unreadable or non-positive wait gives 24 hours`(raw: String?) {
    assertEquals(24, confirmWaitHours(raw))
  }

  @ParameterizedTest(name = "\"{0}\" gives {1} hours")
  @CsvSource("12,12", "' 6 ',6", "1,1")
  fun `A positive wait is kept`(raw: String, hours: Int) {
    assertEquals(hours, confirmWaitHours(raw))
  }

  @ParameterizedTest(name = "\"{0}\" gives 60 minutes")
  @NullSource
  @ValueSource(strings = ["", "0", "-1", "x", "2.5"])
  fun `An unreadable or non-positive grace gives 60 minutes`(raw: String?) {
    assertEquals(60, confirmGraceMinutes(raw))
  }

  @ParameterizedTest(name = "\"{0}\" gives {1} minutes")
  @CsvSource("15,15", "' 90 ',90")
  fun `A positive grace is kept`(raw: String, minutes: Int) {
    assertEquals(minutes, confirmGraceMinutes(raw))
  }

  @Test
  fun `The waits are read from their remote keys`() = runTest {
    val flags = object : FeatureFlags {
      override suspend fun getFlagAsString(key: String): String? = when (key) {
        "pae_confirm_wait_hours" -> "36"
        "pae_confirm_grace_minutes" -> "-5"
        else -> null
      }
    }

    assertEquals(36, flags.paeConfirmWaitHours())
    assertEquals(60, flags.paeConfirmGraceMinutes())
  }
}
