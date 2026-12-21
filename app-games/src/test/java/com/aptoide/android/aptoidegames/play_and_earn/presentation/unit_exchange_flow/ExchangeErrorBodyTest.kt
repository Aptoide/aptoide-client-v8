package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.toMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.FirstRedeemWaitCard
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.firstRedeemWaitCard
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.millisUntilFirstRedeemWaitChanges
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DecimalStyle
import java.util.Locale

// AND-952: a limit's message says when it ends, as the phone writes a date and time.
internal class ExchangeErrorBodyTest {

  private val lisbon = ZoneId.of("Europe/Lisbon")
  private val plusTwo = ZoneId.of("Europe/Athens") // UTC+2 in December
  private val now = Instant.parse("2026-12-01T10:00:00Z")
  private val end = Instant.parse("2026-12-01T14:30:00Z")

  @Test
  fun `The redeem limit's end is a date and time in the phone's language`() = scenario {
    m Given "a redeem limit ending on 1 December 2026 at 14:30 in Lisbon"

    m When "it is written in British English and in Portuguese"
    val uk = formatLimitEnd(end, now, lisbon, Locale.UK, timeOnlyToday = false)
    val pt = formatLimitEnd(end, now, lisbon, Locale("pt", "PT"), timeOnlyToday = false)

    m Then "each locale writes its own date and time"
    assertEquals("1 Dec 2026, 14:30", uk)
    assertEquals("01/12/2026, 14:30", pt)
  }

  @Test
  fun `The end is written in the language's own digits`() = scenario {
    m Given "a language that does not write with 0 to 9"
    val locale = Locale.forLanguageTag("fa-IR")
    val zero = DecimalStyle.of(locale).zeroDigit
    assertNotEquals('0', zero)

    m When "the end is written for it"
    val text = formatLimitEnd(
      end = Instant.parse("2026-12-01T14:30:00Z"),
      now = Instant.parse("2026-11-30T10:00:00Z"),
      zone = ZoneId.of("UTC"),
      locale = locale,
      timeOnlyToday = false,
    )

    m Then "it has that language's digits and none of 0 to 9"
    assertTrue(text.any { it in zero..(zero + 9) }, text)
    assertFalse(text.any { it in '0'..'9' }, text)
  }

  @Test
  fun `A late UTC end is the next day where the phone is`() = scenario {
    m Given "a limit ending at 23:30 UTC on 1 December, read in a UTC+2 zone"
    val lateEnd = Instant.parse("2026-12-01T23:30:00Z")

    m When "it is written"
    val text = formatLimitEnd(lateEnd, now, plusTwo, Locale.UK, timeOnlyToday = false)

    m Then "it is 2 December at 01:30"
    assertEquals("2 Dec 2026, 01:30", text)
  }

  @Test
  fun `Too many attempts ending today shows only the time`() = scenario {
    m Given "too many attempts ending later today"

    m When "it is written"
    val text = formatLimitEnd(end, now, lisbon, Locale.UK, timeOnlyToday = true)

    m Then "the time is enough"
    assertEquals("14:30", text)
  }

  @Test
  fun `Too many attempts ending on another local day shows the date too`() = scenario {
    m Given "at 22:00 in a UTC+2 zone, too many attempts ending at 01:30 local time"
    val lateNow = Instant.parse("2026-12-01T20:00:00Z")
    val lateEnd = Instant.parse("2026-12-01T23:30:00Z")

    m When "it is written there, and in UTC where both are on the same day"
    val local = formatLimitEnd(lateEnd, lateNow, plusTwo, Locale.UK, timeOnlyToday = true)
    val utc = formatLimitEnd(lateEnd, lateNow, ZoneId.of("UTC"), Locale.UK, timeOnlyToday = true)

    m Then "the date is shown only where the end is tomorrow"
    assertEquals("2 Dec 2026, 01:30", local)
    assertEquals("23:30", utc)
  }

  @Test
  fun `A limit with a future end says when it ends`() = scenario {
    m Given "a redeem limit and too many attempts, both ending later"

    m When "their bodies are chosen"
    val limit = body(ExchangeErrorKind.Limit, end)
    val attempts = body(ExchangeErrorKind.TooManyAttempts, end)

    m Then "each uses its text with the end"
    val limitText = R.string.play_and_earn_exchange_error_limit_body_until
    val attemptsText = R.string.play_and_earn_exchange_error_too_many_attempts_body_until
    assertEquals(ExchangeErrorBody(limitText, "1 Dec 2026, 14:30"), limit)
    assertEquals(ExchangeErrorBody(attemptsText, "14:30"), attempts)
  }

  @Test
  fun `A limit with no end or an end already gone keeps the plain text`() = scenario {
    m Given "limits without an end, and limits whose end has passed"
    val past = Instant.parse("2026-12-01T09:59:00Z")

    m When "their bodies are chosen"
    val bodies = listOf(
      body(ExchangeErrorKind.Limit, null),
      body(ExchangeErrorKind.Limit, past),
      body(ExchangeErrorKind.Limit, now),
      body(ExchangeErrorKind.TooManyAttempts, null),
      body(ExchangeErrorKind.TooManyAttempts, past),
    )

    m Then "no time is shown"
    assertEquals(
      listOf(
        ExchangeErrorBody(R.string.play_and_earn_exchange_error_limit_body),
        ExchangeErrorBody(R.string.play_and_earn_exchange_error_limit_body),
        ExchangeErrorBody(R.string.play_and_earn_exchange_error_limit_body),
        ExchangeErrorBody(R.string.play_and_earn_exchange_error_too_many_attempts_body),
        ExchangeErrorBody(R.string.play_and_earn_exchange_error_too_many_attempts_body),
      ),
      bodies
    )
  }

  @Test
  fun `Errors without an end have no limit body`() = scenario {
    m Given "the errors that are not limits"
    val kinds = ExchangeErrorKind.entries.filterNot { it.hasEnd }

    m When "their limit bodies are asked for"
    val bodies = kinds.map { body(it, end) }

    m Then "there are none"
    bodies.forEach { assertNull(it) }
  }

  @Test
  fun `Being checked says the units are held, without a time`() = scenario {
    m Given "a redeem being checked"
    m When "its fixed text is asked for"
    val text = exchangeFixedErrorText(ExchangeErrorKind.BeingChecked)

    m Then "it is its own title and body, with the held-units line (AND-1025)"
    assertEquals(
      ExchangeErrorText(
        title = R.string.play_and_earn_exchange_error_being_checked_title,
        body = R.string.play_and_earn_exchange_error_being_checked_body,
        hint = R.string.play_and_earn_exchange_error_being_checked_units,
      ),
      text
    )
  }

  @Test
  fun `A restricted account has no fixed text, it is the hold screen`() = scenario {
    m Given "a redeem refused for a restricted account"
    m When "its fixed text is asked for"
    val text = exchangeFixedErrorText(ExchangeErrorKind.Restricted)

    m Then "there is none: the full hold is drawn instead (AND-1025)"
    assertNull(text)
  }

  @Test
  fun `A VPN error asks to turn the VPN off`() = scenario {
    m Given "a redeem refused because the phone reports a VPN"
    val kind = ExchangeErrorKind.Vpn

    m When "its fixed text is asked for"
    val text = exchangeFixedErrorText(kind)

    m Then "it is the Rewards tab's VPN title and message (AND-1007)"
    assertEquals(
      ExchangeErrorText(
        title = R.string.play_and_earn_blocked_vpn_title,
        body = R.string.play_and_earn_blocked_vpn_body,
      ),
      text
    )
  }

  @Test
  fun `Only the generic error, the limits, the hold and refusals have no fixed text`() =
    scenario {
    m Given "every kind of redeem error"
    val kinds = ExchangeErrorKind.entries

    m When "each one's fixed text is asked for"
    val withoutText = kinds.filter { exchangeFixedErrorText(it) == null }

    m Then "the generic one keeps its default text, the limits say when they end, the hold is drawn"
    assertEquals(
      listOf(
        ExchangeErrorKind.Generic,
        ExchangeErrorKind.Limit,
        ExchangeErrorKind.FirstRedeemWait,
        ExchangeErrorKind.TooManyAttempts,
        ExchangeErrorKind.Restricted,
        ExchangeErrorKind.Refused,
      ),
      withoutText
    )
  }

  // AND-982: the 24h wait before a first redeem counts down on a card.
  @Test
  fun `The first-redeem wait card counts the hours and minutes left`() = scenario {
    m Given "a first-redeem wait ending tomorrow, 19 hours and 42 minutes from now"
    val waitEnd = Instant.parse("2026-12-02T05:42:00Z")

    m When "its card is made"
    val card = firstRedeemWaitCard(waitEnd, now, lisbon, Locale.UK)

    m Then "it says 19h 42m, and the day and time it ends where the phone is"
    assertEquals(FirstRedeemWaitCard(hours = 19, minutes = 42, endsAt = "2 Dec 2026, 05:42"), card)
  }

  @Test
  fun `A wait ending today shows only the time under the countdown`() = scenario {
    m Given "a first-redeem wait ending later today"

    m When "its card is made"
    val card = firstRedeemWaitCard(end, now, lisbon, Locale.UK)

    m Then "it is 4h 30m, until 14:30"
    assertEquals(FirstRedeemWaitCard(hours = 4, minutes = 30, endsAt = "14:30"), card)
  }

  @Test
  fun `The countdown never shows less time than is left`() = scenario {
    m Given "waits ending 1 second, 60 seconds, 61 seconds and just under an hour from now"
    val ends = listOf(1_000L, 60_000L, 61_000L, 3_599_500L).map { now.plusMillis(it) }

    m When "their cards are made"
    val left = ends.map { firstRedeemWaitCard(it, now, lisbon, Locale.UK) }
      .map { it?.hours to it?.minutes }

    m Then "a started minute counts as a whole one, so 0m is never shown while waiting"
    assertEquals(listOf(0 to 1, 0 to 1, 0 to 2, 1 to 0), left)
  }

  @Test
  fun `The countdown rolls minutes into hours`() = scenario {
    m Given "waits of exactly 1 hour, 1 hour and a second, 24 hours, and 24 hours and a second"
    val ends = listOf(3_600L, 3_601L, 86_400L, 86_401L).map { now.plusSeconds(it) }

    m When "their cards are made"
    val left = ends.map { firstRedeemWaitCard(it, now, lisbon, Locale.UK) }
      .map { it?.hours to it?.minutes }

    m Then "they are 1h 0m, 1h 1m, 24h 0m and 24h 1m"
    assertEquals(listOf(1 to 0, 1 to 1, 24 to 0, 24 to 1), left)
  }

  @Test
  fun `An end absurdly far away has no card and breaks nothing`() = scenario {
    m Given "ends a week and a second away, and as far as a date can be written"
    val ends = listOf(now.plusSeconds(7 * 86_400L + 1), Instant.MAX)

    m When "their cards and the time to the next change are asked for"
    val cards = ends.map { firstRedeemWaitCard(it, now, lisbon, Locale.UK) }
    val waits = ends.map { millisUntilFirstRedeemWaitChanges(it, now) }

    m Then "there are none: the wait is a day, so such an end is not one to count down to"
    assertEquals(listOf<Any?>(null, null, null, null), cards + waits)
  }

  @Test
  fun `The card is looked at again exactly when its minutes change`() = scenario {
    m Given "waits with 1 ms, a minute, a minute and a millisecond and 2.5 minutes left"
    val ends = listOf(1L, 60_000L, 60_001L, 150_000L).map { now.plusMillis(it) }

    m When "the time until each card changes is asked for"
    val waits = ends.map { millisUntilFirstRedeemWaitChanges(it, now) }

    m Then "it is what is left of the minute that has started"
    assertEquals(listOf<Long?>(1L, 60_000L, 1L, 30_000L), waits)
  }

  @Test
  fun `A wait that is over has nothing left to look at`() = scenario {
    m Given "a wait with no end, one ending now and one already over"
    val ends = listOf(null, now, now.minusMillis(1))

    m When "the time until each card changes is asked for"
    val waits = ends.map { millisUntilFirstRedeemWaitChanges(it, now) }

    m Then "there is none"
    assertEquals(listOf<Long?>(null, null, null), waits)
  }

  @Test
  fun `A wait with no end or an end already gone has no card`() = scenario {
    m Given "a first-redeem wait without an end, one ending now and one already over"
    val ends = listOf(null, now, now.minusSeconds(60))

    m When "their cards are asked for"
    val cards = ends.map { firstRedeemWaitCard(it, now, lisbon, Locale.UK) }

    m Then "there are none"
    cards.forEach { assertNull(it) }
  }

  @Test
  fun `A first-redeem wait without a card reads as the redeem limit`() = scenario {
    m Given "a first-redeem wait whose end is unknown, and one with an end"

    m When "the plain limit bodies are chosen for them"
    val bodies = listOf(null, end).map { body(ExchangeErrorKind.FirstRedeemWait, it) }

    m Then "they are the redeem limit's own, so the screen falls back to today's message"
    assertEquals(
      listOf(body(ExchangeErrorKind.Limit, null), body(ExchangeErrorKind.Limit, end)),
      bodies
    )
  }

  @Test
  fun `A redeem refused for the device or an update says what the Rewards tab says`() =
    scenario {
      m Given "a redeem refused for the phone, and one for an old app"
      val codes = listOf(PaERefusalCode.DEVICE_NOT_SUPPORTED, PaERefusalCode.UPDATE_REQUIRED)

      m When "their messages are made"
      val messages = codes.map(::exchangeRefusedMessage)

      m Then "they are the game Rewards tab's messages, with their actions (AND-1026)"
      assertEquals(codes.map { PaERefusal(it).toMessage() }, messages)
      assertEquals(
        listOf(PaEBlockedAction.OTHER_GAMES, PaEBlockedAction.UPDATE),
        messages.map { it.action }
      )
    }

  @Test
  fun `A redeem refused for the region says redeeming is not available there`() = scenario {
    m Given "a redeem refused for the user's country"
    m When "its message is made"
    val message = exchangeRefusedMessage(PaERefusalCode.REGION_NOT_SUPPORTED)

    m Then "it speaks of redeeming, not of a game, with units safe and Keep earning"
    assertEquals(
      PaEBlockedMessage(
        title = R.string.play_and_earn_refused_title,
        body = R.string.play_and_earn_exchange_error_region_body,
        unitsSafe = true,
        action = PaEBlockedAction.KEEP_EARNING,
      ),
      message
    )
  }

  @Test
  fun `Other final refusals of a redeem are never Retry`() = scenario {
    m Given "a redeem refused for a limit that has nothing to do with redeeming, or no code"
    val codes = listOf(
      PaERefusalCode.INSTALL_LIMIT,
      PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT,
      PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT,
      null,
    )

    m When "their messages are made"
    val messages = codes.map(::exchangeRefusedMessage).toSet()

    m Then "they all say the redeem could not go through, units safe, with Keep earning"
    assertEquals(
      setOf(
        PaEBlockedMessage(
          title = R.string.play_and_earn_refused_title,
          body = R.string.play_and_earn_exchange_error_refused_body,
          unitsSafe = true,
          action = PaEBlockedAction.KEEP_EARNING,
        )
      ),
      messages
    )
  }

  private fun body(kind: ExchangeErrorKind, retryAt: Instant?) =
    exchangeLimitBody(kind, retryAt, now, lisbon, Locale.UK)

  // AND-1024: every redeem error is told with its code and what it offers.
  @Test
  fun `Each redeem error is told with its code and its button`() = scenario {
    m Given "every kind of redeem error, the final refusals with their code"
    val errors = listOf(
      ExchangeErrorKind.Generic to null,
      ExchangeErrorKind.Vpn to null,
      ExchangeErrorKind.Limit to null,
      ExchangeErrorKind.FirstRedeemWait to null,
      ExchangeErrorKind.TooManyAttempts to null,
      ExchangeErrorKind.BeingChecked to PaERefusalCode.REDEEM_OUTCOME_UNKNOWN,
      ExchangeErrorKind.Restricted to null,
      ExchangeErrorKind.Refused to PaERefusalCode.UPDATE_REQUIRED,
      ExchangeErrorKind.Refused to PaERefusalCode.REGION_NOT_SUPPORTED,
    )

    m When "they are told"
    val shown = errors.map { (kind, code) -> exchangeBlockedShown(kind, code) }

    m Then "each is on the redeem, with the code behind it and the button it shows"
    m And "a restricted account is not: its hold is told by pae_restricted_shown"
    val redeem = PaEBlockedSurface.REDEEM
    assertEquals(
      listOf(
        PaEBlockedShown(redeem, null, PaEBlockedAction.TRY_AGAIN),
        PaEBlockedShown(redeem, PaERefusalCode.VPN_NOT_ALLOWED, PaEBlockedAction.TRY_AGAIN),
        PaEBlockedShown(redeem, PaERefusalCode.REDEEM_LIMIT, PaEBlockedAction.KEEP_EARNING),
        PaEBlockedShown(redeem, PaERefusalCode.REDEEM_LIMIT, PaEBlockedAction.KEEP_EARNING),
        PaEBlockedShown(redeem, PaERefusalCode.TOO_MANY_ATTEMPTS, PaEBlockedAction.KEEP_EARNING),
        PaEBlockedShown(
          redeem, PaERefusalCode.REDEEM_OUTCOME_UNKNOWN, PaEBlockedAction.KEEP_EARNING
        ),
        null,
        PaEBlockedShown(redeem, PaERefusalCode.UPDATE_REQUIRED, PaEBlockedAction.UPDATE),
        PaEBlockedShown(
          redeem, PaERefusalCode.REGION_NOT_SUPPORTED, PaEBlockedAction.KEEP_EARNING
        ),
      ),
      shown,
    )
  }
}
