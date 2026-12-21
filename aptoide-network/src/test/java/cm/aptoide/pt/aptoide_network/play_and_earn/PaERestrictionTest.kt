package cm.aptoide.pt.aptoide_network.play_and_earn

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant

// AND-1008: the backend's public words for why an account is on hold (B1), and what is kept of
// them. Anything this app does not know reads as no reason: the generic sentence.
internal class PaERestrictionTest {

  @ParameterizedTest(name = "{0}")
  @CsvSource(
    "multiple_accounts, MULTIPLE_ACCOUNTS",
    "multiple_devices, MULTIPLE_DEVICES",
    "country_changes, COUNTRY_CHANGES",
    "anonymous_network, ANONYMOUS_NETWORK",
    "manual, MANUAL",
    "MANUAL, MANUAL",
  )
  fun `Reads each public reason`(word: String, reason: PaERestrictionReason) = scenario {
    m Given "the backend's word $word"
    m When "it is read"
    val read = PaERestrictionReason.fromApi(word)

    m Then "it is $reason"
    assertEquals(reason, read)
  }

  @ParameterizedTest(name = "\"{0}\"")
  @ValueSource(strings = ["GEO_VELOCITY", "rule_42", "", " "])
  fun `An unknown word is no reason`(word: String) = scenario {
    m Given "the word \"$word\", which is not one of the five"
    m When "it is read"
    m Then "it is no reason"
    assertNull(PaERestrictionReason.fromApi(word))
    assertNull(PaERestrictionReason.fromApi(null))
  }

  @Test
  fun `Nothing sent is nothing known`() = scenario {
    m Given "a backend with the switch off: no reason, no end, no permanent flag"
    m When "the restriction is read"
    m Then "nothing is known"
    assertNull(paERestrictionInfoOf(reason = null, endsAt = null, permanent = null))
  }

  @Test
  fun `A restriction without a reason keeps its end`() = scenario {
    m Given "a ban from a rule with no public word, ending at a time"
    m When "the restriction is read"
    val info = paERestrictionInfoOf(null, "2026-12-21T10:00:00Z", permanent = false)

    m Then "its end is known, its reason is not"
    assertEquals(PaERestrictionInfo(null, Instant.parse("2026-12-21T10:00:00Z"), false), info)
  }

  @Test
  fun `A permanent restriction ignores any end`() = scenario {
    m Given "a permanent ban that still carries an end"
    m When "the restriction is read"
    val info = paERestrictionInfoOf("manual", "2026-12-21T10:00:00Z", permanent = true)

    m Then "it is permanent, without an end"
    assertEquals(PaERestrictionInfo(PaERestrictionReason.MANUAL, null, true), info)
  }

  @Test
  fun `An unreadable end is no end`() = scenario {
    m Given "a ban whose end cannot be read"
    m When "the restriction is read"
    val info = paERestrictionInfoOf("manual", "tomorrow", permanent = false)

    m Then "the reason is kept, without an end"
    assertEquals(PaERestrictionInfo(PaERestrictionReason.MANUAL, null, false), info)
  }
}
