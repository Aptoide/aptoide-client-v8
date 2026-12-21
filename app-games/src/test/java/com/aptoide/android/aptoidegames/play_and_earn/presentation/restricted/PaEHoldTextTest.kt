package com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionReason
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.Duration
import java.time.Instant

// AND-1008 (plan §3.7): the hold screen says only the user's own reason, and when it ends; any
// gap in what the backend said falls back to the generic screen of C4a.
internal class PaEHoldTextTest {

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaERestrictionReason::class)
  fun `Each reason has its own sentence`(reason: PaERestrictionReason) = scenario {
    m Given "a restriction for $reason"
    val info = PaERestrictionInfo(reason, endsAt = null, permanent = false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "it is that reason's sentence"
    assertEquals(SENTENCES.getValue(reason), text.body)
  }

  @Test
  fun `Each reason's sentence is different`() = scenario {
    m Given "the five reasons and the generic sentence"
    m When "their sentences are listed"
    val all = SENTENCES.values + R.string.play_and_earn_hold_generic_body

    m Then "no two are the same, and every reason has one"
    assertEquals(PaERestrictionReason.entries.size, SENTENCES.size)
    assertEquals(all.size, all.toSet().size)
  }

  @Test
  fun `Nothing known is the generic hold`() = scenario {
    m Given "a restriction the backend said nothing more about (switch off, older backend)"
    m When "the hold's text is chosen"
    val text = paEHoldTextOf(null, NOW)

    m Then "it is the generic sentence, without an end, saying the hold is checked (AND-1025)"
    assertEquals(
      PaEHoldText(R.string.play_and_earn_hold_generic_body, PaEHoldEnd.None, CHECKED_NOTE),
      text
    )
  }

  @Test
  fun `An unknown reason is the generic sentence, with its end`() = scenario {
    m Given "a restriction whose reason this app does not know, ending tomorrow"
    val info = PaERestrictionInfo(null, NOW.plus(ONE_DAY), permanent = false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "it is the generic sentence, until tomorrow"
    assertEquals(
      PaEHoldText(R.string.play_and_earn_hold_generic_body, PaEHoldEnd.Until(NOW.plus(ONE_DAY))),
      text
    )
  }

  @Test
  fun `A future end is shown`() = scenario {
    m Given "a restriction for multiple accounts ending tomorrow"
    val info = PaERestrictionInfo(PaERestrictionReason.MULTIPLE_ACCOUNTS, NOW.plus(ONE_DAY), false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "it says until tomorrow"
    assertEquals(PaEHoldEnd.Until(NOW.plus(ONE_DAY)), text.end)
  }

  @Test
  fun `A permanent restriction says so, whatever its end`() = scenario {
    m Given "a permanent restriction that still carries an end"
    val info = PaERestrictionInfo(PaERestrictionReason.MANUAL, NOW.plus(ONE_DAY), permanent = true)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "it says it is permanent"
    assertEquals(PaEHoldText(R.string.play_and_earn_hold_reason_manual, PaEHoldEnd.Permanent), text)
  }

  @Test
  fun `An end already past is not shown`() = scenario {
    m Given "a restriction whose end is already past (the screen not yet rechecked)"
    val info = PaERestrictionInfo(PaERestrictionReason.MANUAL, NOW.minusSeconds(1), false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "there is no end line"
    assertEquals(PaEHoldEnd.None, text.end)
  }

  @Test
  fun `A restriction without an end has no end line`() = scenario {
    m Given "a timed restriction whose end is not known"
    val info = PaERestrictionInfo(PaERestrictionReason.MANUAL, endsAt = null, permanent = false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "there is no end line"
    assertEquals(PaEHoldEnd.None, text.end)
  }

  @Test
  fun `A reason without an end says the hold is checked automatically`() = scenario {
    m Given "a restriction for multiple accounts whose end is not known"
    val info = PaERestrictionInfo(PaERestrictionReason.MULTIPLE_ACCOUNTS, null, permanent = false)

    m When "the hold's text is chosen"
    val text = paEHoldTextOf(info, NOW)

    m Then "it adds the checked-automatically line (AND-1025)"
    assertEquals(CHECKED_NOTE, text.note)
  }

  @Test
  fun `An end already past says the hold is checked, unless the team set it`() = scenario {
    m Given "two holds whose end is already past: one for several countries, one by the team"
    val infos = listOf(
      PaERestrictionInfo(PaERestrictionReason.COUNTRY_CHANGES, NOW.minusSeconds(1), false),
      PaERestrictionInfo(PaERestrictionReason.MANUAL, NOW.minusSeconds(1), false),
    )

    m When "their texts are chosen"
    val notes = infos.map { paEHoldTextOf(it, NOW).note }

    m Then "only the automatic hold says it is checked automatically"
    assertEquals(listOf(CHECKED_NOTE, null), notes)
  }

  @Test
  fun `A known end, a permanent hold or the team's own hold have no such line`() = scenario {
    m Given "a hold ending tomorrow, a permanent one, and one set by the team without an end"
    val infos = listOf(
      PaERestrictionInfo(PaERestrictionReason.COUNTRY_CHANGES, NOW.plus(ONE_DAY), false),
      PaERestrictionInfo(PaERestrictionReason.MULTIPLE_DEVICES, null, permanent = true),
      PaERestrictionInfo(PaERestrictionReason.MANUAL, endsAt = null, permanent = false),
    )

    m When "their texts are chosen"
    val notes = infos.map { paEHoldTextOf(it, NOW).note }

    m Then "none says it is checked automatically: the end line or the reason already tells"
    assertEquals(listOf(null, null, null), notes)
  }

  companion object {
    private val CHECKED_NOTE = R.string.play_and_earn_hold_checked_automatically
    private val NOW: Instant = Instant.parse("2026-12-20T10:00:00Z")
    private val ONE_DAY: Duration = Duration.ofDays(1)

    private val SENTENCES = mapOf(
      PaERestrictionReason.MULTIPLE_ACCOUNTS to
        R.string.play_and_earn_hold_reason_multiple_accounts,
      PaERestrictionReason.MULTIPLE_DEVICES to R.string.play_and_earn_hold_reason_multiple_devices,
      PaERestrictionReason.COUNTRY_CHANGES to R.string.play_and_earn_hold_reason_country_changes,
      PaERestrictionReason.ANONYMOUS_NETWORK to
        R.string.play_and_earn_hold_reason_anonymous_network,
      PaERestrictionReason.MANUAL to R.string.play_and_earn_hold_reason_manual,
    )
  }
}
