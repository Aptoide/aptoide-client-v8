package com.aptoide.android.aptoidegames.play_and_earn.domain

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalReason
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionReason
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatus
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusAnswer
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusRepository
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction.Companion.REFRESH_INTERVAL_MS
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction.Companion.RETRY_AFTER_FAILURE_MS
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState.NOT_RESTRICTED
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState.RESTRICTED
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState.UNKNOWN
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.time.Duration
import java.time.Instant

// AND-951: one in-memory answer to "is this account restricted?", for every Play & Earn screen.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEAccountRestrictionTest {

  private class FakeAccountStatus : PaEAccountStatusRepository {
    var calls = 0
    var answer = PaEAccountStatus.NOT_RESTRICTED
    var firstRedeemAt: Instant? = null

    // What a restricted answer says of the restriction (AND-1008): null with the switch off.
    var info: PaERestrictionInfo? = null

    // Answers waiting to be given, in call order; each one ignores cancellation, like an answer
    // that is already on its way back when its caller gives up on it.
    val pending = ArrayDeque<CompletableDeferred<PaEAccountStatus>>()

    override suspend fun getStatus(): PaEAccountStatusAnswer {
      calls++
      val next = pending.removeFirstOrNull()
      val status = next?.let { withContext(NonCancellable) { it.await() } } ?: answer
      return PaEAccountStatusAnswer(
        status = status,
        restriction = info.takeIf { status == PaEAccountStatus.RESTRICTED },
        firstRedeemAt = firstRedeemAt,
      )
    }

    fun holdNextAnswer() = CompletableDeferred<PaEAccountStatus>().also { pending += it }
  }

  private val accountStatus = FakeAccountStatus()
  private val refusals = MutableSharedFlow<PaERefusal>(extraBufferCapacity = 8)
  private var signedIn: () -> Boolean = { true }
  private var now = 0L

  @Test
  fun `A restricted answer restricts the account`() = coScenario { scope ->
    m Given "the backend says the signed-in account is restricted"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the account is restricted, and that is settled"
    assertEquals(RESTRICTED, restriction.state.value)
    assertTrue(restriction.settled.value)
  }

  @Test
  fun `A not restricted answer opens the account`() = coScenario { scope ->
    m Given "the backend says the signed-in account is fine"
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the account is not restricted"
    assertEquals(NOT_RESTRICTED, restriction.state.value)
  }

  @Test
  fun `Nothing is known while the first answer is on its way`() = coScenario { scope ->
    m Given "a status call that has not answered yet"
    accountStatus.holdNextAnswer()
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the state is unknown and not settled: a held screen waits"
    assertEquals(UNKNOWN, restriction.state.value)
    assertFalse(restriction.settled.value)
  }

  @Test
  fun `A failed first call leaves the account unknown but settled`() = coScenario { scope ->
    m Given "a status call that cannot tell"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "nothing is known, and a held screen stops waiting"
    assertEquals(UNKNOWN, restriction.state.value)
    assertTrue(restriction.settled.value)
  }

  @Test
  fun `A failed call keeps a restriction`() = coScenario { scope ->
    m Given "an account restricted a minute ago"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the next status call a minute later cannot tell (flaky network)"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the account stays restricted"
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A failed call keeps an account in good standing`() = coScenario { scope ->
    m Given "an account the backend said is fine a minute ago"
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the next status call a minute later cannot tell"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the account stays not restricted"
    assertEquals(NOT_RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A failed call is tried again after a short while, not a minute`() = coScenario { scope ->
    m Given "a status call that could not tell"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    val restriction = scope.restriction()
    restriction.refresh()

    m When "screens open just before and just after the short retry delay"
    now += RETRY_AFTER_FAILURE_MS - 1
    restriction.refresh()
    now += 1
    restriction.refresh()

    m Then "the backend was asked twice: the second try came after the short delay"
    assertEquals(2, accountStatus.calls)
  }

  @Test
  fun `An account refusal from any call restricts the account`() = coScenario { scope ->
    m Given "an account nobody asked the status of yet, the backend saying it is restricted"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()

    m When "a Play & Earn call is refused because the account is restricted"
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the account is restricted"
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `An account refusal is confirmed with the backend at once`() = coScenario { scope ->
    m Given "an account asked about a moment ago, so a screen would not ask again yet"
    val restriction = scope.restriction()
    restriction.refresh()

    m When "a Play & Earn call is refused because the account is restricted"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the backend is asked again at once, and its answer holds"
    assertEquals(2, accountStatus.calls)
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A refusal the backend cannot confirm still restricts`() = coScenario { scope ->
    m Given "a status call that cannot tell"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    val restriction = scope.restriction()

    m When "a Play & Earn call is refused because the account is restricted"
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the refusal's word stands"
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A stale refusal for the last account is undone by the backend`() = coScenario { scope ->
    m Given "the last account's refusal still on its way when another account signs in"
    val restriction = scope.restriction()
    restriction.forget()

    m When "the refusal arrives for the new account, which the backend says is fine"
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the backend is asked at once and the new account is not restricted"
    assertEquals(1, accountStatus.calls)
    assertEquals(NOT_RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A refusal while a call is on its way wins over that call's answer`() =
    coScenario { scope ->
      m Given "a status call asked before the ban, still on its way"
      val beforeBan = accountStatus.holdNextAnswer()
      val restriction = scope.restriction()
      restriction.refresh()

      m When "a refusal arrives, then the old call answers 'not restricted'"
      accountStatus.answer = PaEAccountStatus.RESTRICTED
      refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
      beforeBan.complete(PaEAccountStatus.NOT_RESTRICTED)

      m Then "a fresh call was made, and the old answer did not lift the restriction"
      assertEquals(2, accountStatus.calls)
      assertEquals(RESTRICTED, restriction.state.value)
    }

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    names = ["ACCOUNT_RESTRICTED"],
    mode = EnumSource.Mode.EXCLUDE,
  )
  fun `Any other refusal leaves the account alone`(code: PaERefusalCode) = coScenario { scope ->
    m Given "an account the backend says is fine"
    val restriction = scope.restriction()
    restriction.refresh()

    m When "a Play & Earn call is refused with $code"
    refusals.emit(PaERefusal(code))

    m Then "the account is still not restricted, and nothing more was asked"
    assertEquals(NOT_RESTRICTED, restriction.state.value)
    assertEquals(1, accountStatus.calls)
  }

  @Test
  fun `A later not restricted answer lifts the restriction`() = coScenario { scope ->
    m Given "an account restricted a minute ago"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()
    restriction.refresh()

    m When "support un-bans it and a Play & Earn screen opens a minute later"
    accountStatus.answer = PaEAccountStatus.NOT_RESTRICTED
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the account gets in again"
    assertEquals(NOT_RESTRICTED, restriction.state.value)
  }

  @Test
  fun `Screens opened within a minute ask once`() = coScenario { scope ->
    m Given "the status asked when a Play & Earn screen opened"
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user opens other Play & Earn screens within the minute"
    now += REFRESH_INTERVAL_MS - 1
    restriction.refresh()
    restriction.refresh()

    m Then "the backend was asked once"
    assertEquals(1, accountStatus.calls)
  }

  @Test
  fun `A screen opened after the minute asks again`() = coScenario { scope ->
    m Given "the status asked when a Play & Earn screen opened"
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user opens a Play & Earn screen a minute later"
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the backend is asked again"
    assertEquals(2, accountStatus.calls)
  }

  @Test
  fun `A screen opened while the status is on its way asks nothing more`() = coScenario { scope ->
    m Given "a status call that has not answered yet"
    accountStatus.holdNextAnswer()
    val restriction = scope.restriction()
    restriction.refresh()

    m When "another Play & Earn screen opens"
    restriction.refresh()

    m Then "the backend was asked once"
    assertEquals(1, accountStatus.calls)
  }

  @Test
  fun `A signed-out user is never asked about`() = coScenario { scope ->
    m Given "nobody signed in"
    signedIn = { false }
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens and a stray account refusal arrives"
    restriction.refresh()
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "nothing is asked and nothing is restricted"
    assertEquals(0, accountStatus.calls)
    assertEquals(UNKNOWN, restriction.state.value)
  }

  @Test
  fun `An unreadable sign-in is treated as signed out`() = coScenario { scope ->
    m Given "the stored wallet cannot be read"
    signedIn = { throw IllegalStateException("DataStore broken") }
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens and an account refusal arrives"
    restriction.refresh()
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "nothing crashes, nothing is asked and nothing is restricted"
    assertEquals(0, accountStatus.calls)
    assertEquals(UNKNOWN, restriction.state.value)
  }

  @Test
  fun `Refusals are still heard after one could not be handled`() = coScenario { scope ->
    m Given "a refusal arriving while the stored wallet cannot be read"
    var broken = true
    signedIn = { if (broken) throw IllegalStateException("DataStore broken") else true }
    val restriction = scope.restriction()
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m When "the wallet can be read again and another account refusal arrives"
    broken = false
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the account is restricted"
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `Signing in after browsing signed out asks at once`() = coScenario { scope ->
    m Given "a Play & Earn screen opened while signed out"
    signedIn = { false }
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user signs in and opens a Play & Earn screen within the minute"
    signedIn = { true }
    restriction.forget()
    restriction.refresh()

    m Then "the backend is asked and the restriction applies"
    assertEquals(1, accountStatus.calls)
    assertEquals(RESTRICTED, restriction.state.value)
  }

  @Test
  fun `An account change forgets the restriction`() = coScenario { scope ->
    m Given "a restricted account"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user signs out or another account signs in"
    restriction.forget()

    m Then "nothing is known about the next account, and a held screen waits for it"
    assertEquals(UNKNOWN, restriction.state.value)
    assertFalse(restriction.settled.value)
  }

  @Test
  fun `The next account is asked at once after an account change`() = coScenario { scope ->
    m Given "a restricted account asked a moment ago"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()
    restriction.refresh()

    m When "another account signs in and opens a Play & Earn screen within the minute"
    restriction.forget()
    accountStatus.answer = PaEAccountStatus.NOT_RESTRICTED
    restriction.refresh()

    m Then "the backend is asked about the new account, which is fine"
    assertEquals(2, accountStatus.calls)
    assertEquals(NOT_RESTRICTED, restriction.state.value)
  }

  @Test
  fun `A late answer for the last account does not mark the new one`() = coScenario { scope ->
    m Given "a status call for the last account still on its way"
    val lastAnswer = accountStatus.holdNextAnswer()
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the account changes and only then the last account's answer arrives: restricted"
    restriction.forget()
    lastAnswer.complete(PaEAccountStatus.RESTRICTED)

    m Then "the new account is not marked restricted"
    assertEquals(UNKNOWN, restriction.state.value)
  }

  // AND-1011 (plan section 3.5): the first-redeem time, for the hub's balance card.
  @Test
  fun `The first-redeem time comes with the status`() = coScenario { scope ->
    m Given "the backend says the account may first redeem tomorrow"
    val tomorrow = Instant.parse("2026-12-21T10:00:00Z")
    accountStatus.firstRedeemAt = tomorrow
    val restriction = scope.restriction()

    m When "the status is asked"
    restriction.refresh()

    m Then "the time is kept"
    assertEquals(tomorrow, restriction.firstRedeemAt.value)
  }

  @Test
  fun `A refused redeem's retry_at stands when the status has no time`() = coScenario { scope ->
    m Given "a backend whose status has no first-redeem time (older), and a known account"
    val retryAt = Instant.parse("2026-12-21T10:00:00Z")
    val restriction = scope.restriction()
    restriction.refresh()
    assertNull(restriction.firstRedeemAt.value)

    m When "a redeem is refused for the first-redeem wait, then the status is asked again"
    refusals.emit(
      PaERefusal(PaERefusalCode.REDEEM_LIMIT, retryAt, PaERefusalReason.FIRST_REDEEM_WAIT)
    )
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the refusal's time is what the card reads, even after the status answer"
    assertEquals(2, accountStatus.calls)
    assertEquals(retryAt, restriction.firstRedeemAt.value)
  }

  @Test
  fun `Other limits do not set the first-redeem time`() = coScenario { scope ->
    m Given "a signed-in account"
    val restriction = scope.restriction()

    m When "a redeem is refused for the daily limit, with a retry time"
    refusals.emit(PaERefusal(PaERefusalCode.REDEEM_LIMIT, Instant.parse("2026-12-21T10:00:00Z")))

    m Then "there is no first-redeem time"
    assertNull(restriction.firstRedeemAt.value)
  }

  @Test
  fun `The first-redeem time is forgotten with the account`() = coScenario { scope ->
    m Given "an account with a first-redeem time"
    accountStatus.firstRedeemAt = Instant.parse("2026-12-21T10:00:00Z")
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the account changes"
    restriction.forget()

    m Then "nothing is known about the next one's"
    assertNull(restriction.firstRedeemAt.value)
  }

  // AND-1008, found on the device: the restricted screen rechecks every minute, and reading the
  // stored wallet takes a few milliseconds. The minute counts from when the screen asked, so
  // the next tick is not skipped (it was: a lifted ban took two minutes to show).
  @Test
  fun `A refresh a minute after the last one asks, however long the wallet read took`() =
    coScenario { scope ->
      m Given "a restricted account asked once, the wallet read taking 5 ms"
      accountStatus.answer = PaEAccountStatus.RESTRICTED
      signedIn = { now += 5; true }
      val restriction = scope.restriction()
      restriction.refresh()

      m When "support lifts the ban and the screen's next tick comes exactly a minute later"
      accountStatus.answer = PaEAccountStatus.NOT_RESTRICTED
      now = REFRESH_INTERVAL_MS
      restriction.refresh()

      m Then "the backend is asked again and the account is open"
      assertEquals(2, accountStatus.calls)
      assertEquals(NOT_RESTRICTED, restriction.state.value)
    }

  // --- AND-1008: why the account is on hold and until when (backend B1).

  @Test
  fun `A restricted answer tells why and until when`() = coScenario { scope ->
    m Given "the backend says the account is restricted for country changes for a day"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(COUNTRY_CHANGES, START.plus(ONE_DAY), false)
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the restriction's reason and end are known"
    assertEquals(RESTRICTED, restriction.state.value)
    assertEquals(
      PaERestrictionInfo(COUNTRY_CHANGES, START.plus(ONE_DAY), false),
      restriction.info.value
    )
  }

  @Test
  fun `A restricted answer without details tells nothing more`() = coScenario { scope ->
    m Given "the backend, with the switch off, only says the account is restricted"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the account is restricted, with nothing known of why: the generic sentence"
    assertEquals(RESTRICTED, restriction.state.value)
    assertNull(restriction.info.value)
  }

  @Test
  fun `A permanent restriction is kept as permanent`() = coScenario { scope ->
    m Given "the backend says the account is restricted for good"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(MANUAL, endsAt = null, permanent = true)
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens and a long time passes"
    restriction.refresh()
    scope.advanceTimeBy(ONE_DAY.toMillis() * 400)

    m Then "it is permanent, and nothing was asked again on its own"
    assertEquals(PaERestrictionInfo(MANUAL, null, true), restriction.info.value)
    assertEquals(1, accountStatus.calls)
  }

  @Test
  fun `A refusal tells why and until when`() = coScenario { scope ->
    m Given "a signed-in account, and a backend that has not answered the next status call yet"
    val pendingAnswer = accountStatus.holdNextAnswer()
    val restriction = scope.restriction()

    m When "a call is refused for the account, with its reason and end"
    refusals.emit(
      PaERefusal(
        code = PaERefusalCode.ACCOUNT_RESTRICTED,
        restriction = PaERestrictionInfo(MULTIPLE_DEVICES, START.plus(ONE_DAY), false),
      )
    )

    m Then "the hold shows the refusal's reason and end until the backend answers"
    assertEquals(RESTRICTED, restriction.state.value)
    assertEquals(
      PaERestrictionInfo(MULTIPLE_DEVICES, START.plus(ONE_DAY), false),
      restriction.info.value
    )

    m And "once the backend answers, its word is the one kept: the status is the authority"
    accountStatus.info = PaERestrictionInfo(MANUAL, null, true)
    pendingAnswer.complete(PaEAccountStatus.RESTRICTED)
    assertEquals(PaERestrictionInfo(MANUAL, null, true), restriction.info.value)
  }

  @Test
  fun `An end too far away to wait for is no crash`() = coScenario { scope ->
    m Given "a restriction whose end is the largest time the backend could write"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info =
      PaERestrictionInfo(MANUAL, Instant.parse("+999999999-12-31T23:59:59Z"), false)
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens"
    restriction.refresh()

    m Then "the account is restricted with that end, and nothing crashed"
    assertEquals(RESTRICTED, restriction.state.value)
    assertEquals(accountStatus.info, restriction.info.value)
  }

  @Test
  fun `A refusal without details keeps what is known`() = coScenario { scope ->
    m Given "a restriction known with its reason"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(MANUAL, null, true)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "a call is refused for the account without details, and the next status is held"
    accountStatus.holdNextAnswer()
    refusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))

    m Then "the reason already known stays"
    assertEquals(PaERestrictionInfo(MANUAL, null, true), restriction.info.value)
  }

  @Test
  fun `Lifting a restriction forgets why`() = coScenario { scope ->
    m Given "a restriction known with its reason"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(MANUAL, null, true)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "support lifts it and the backend is asked a minute later"
    accountStatus.answer = PaEAccountStatus.NOT_RESTRICTED
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "nothing is known of a restriction any more"
    assertEquals(NOT_RESTRICTED, restriction.state.value)
    assertNull(restriction.info.value)
  }

  @Test
  fun `A call that cannot tell keeps why`() = coScenario { scope ->
    m Given "a restriction known with its reason"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(MANUAL, null, true)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the next status call a minute later cannot tell"
    accountStatus.answer = PaEAccountStatus.UNKNOWN
    now += REFRESH_INTERVAL_MS
    restriction.refresh()

    m Then "the reason stays"
    assertEquals(PaERestrictionInfo(MANUAL, null, true), restriction.info.value)
  }

  @Test
  fun `An account change forgets why`() = coScenario { scope ->
    m Given "a restriction known with its reason"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(MANUAL, null, true)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user signs out or another account signs in"
    restriction.forget()

    m Then "nothing is known of the next account's restriction"
    assertNull(restriction.info.value)
  }

  @Test
  fun `The restriction lifts at its end without a resume`() = coScenario { scope ->
    m Given "an account restricted for one day, and no screen asking again"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(COUNTRY_CHANGES, START.plus(ONE_DAY), false)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the backend lifts it at its end, and the day (and a second's margin) passes"
    accountStatus.answer = PaEAccountStatus.NOT_RESTRICTED
    val askAt = ONE_DAY.toMillis() + PaEAccountRestriction.END_MARGIN_MS
    scope.advanceTimeBy(askAt - 1)
    val beforeEnd = restriction.state.value
    scope.advanceTimeBy(1)
    scope.runCurrent()

    m Then "the backend was asked just after the end, once, and the account is open again"
    assertEquals(RESTRICTED, beforeEnd)
    assertEquals(2, accountStatus.calls)
    assertEquals(NOT_RESTRICTED, restriction.state.value)
    assertNull(restriction.info.value)
  }

  @Test
  fun `An end already past asks nothing more`() = coScenario { scope ->
    m Given "a restriction whose end is already past (a phone clock ahead, the cache)"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(COUNTRY_CHANGES, START.minusSeconds(5), false)
    val restriction = scope.restriction()

    m When "a Play & Earn screen opens and time passes"
    restriction.refresh()
    scope.advanceTimeBy(ONE_DAY.toMillis())

    m Then "the backend is not asked in a loop: the screens' own recheck takes over"
    assertEquals(1, accountStatus.calls)
  }

  @Test
  fun `An account change stops the end timer`() = coScenario { scope ->
    m Given "an account restricted for one day"
    accountStatus.answer = PaEAccountStatus.RESTRICTED
    accountStatus.info = PaERestrictionInfo(COUNTRY_CHANGES, START.plus(ONE_DAY), false)
    val restriction = scope.restriction()
    restriction.refresh()

    m When "the user signs out and the day passes"
    signedIn = { false }
    restriction.forget()
    scope.advanceTimeBy(ONE_DAY.toMillis() + PaEAccountRestriction.END_MARGIN_MS + 1)

    m Then "nothing was asked for the last account"
    assertEquals(1, accountStatus.calls)
  }

  private fun TestScope.restriction() = PaEAccountRestriction(
    accountStatus = accountStatus,
    isSignedIn = { signedIn() },
    refusals = refusals,
    nowMillis = { now },
    wallNow = { START + Duration.ofMillis(testScheduler.currentTime) },
    scope = CoroutineScope(
      backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
    ),
  )

  companion object {
    private val START: Instant = Instant.parse("2026-12-20T10:00:00Z")
    private val ONE_DAY: Duration = Duration.ofDays(1)
    private val COUNTRY_CHANGES = PaERestrictionReason.COUNTRY_CHANGES
    private val MULTIPLE_DEVICES = PaERestrictionReason.MULTIPLE_DEVICES
    private val MANUAL = PaERestrictionReason.MANUAL
  }
}
