package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.play_and_earn.events.data.EventException
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.MethodSource
import java.io.IOException
import java.util.concurrent.TimeUnit

// AND-953: a sign-in bonus the backend refuses for good ends on every offer surface, says why
// once, and is not asked for again for a day; any other failure keeps it claimable, as before.
// AND-964: a VPN says why and keeps it claimable; a device limit ends it until the account
// changes.
@OptIn(ExperimentalCoroutinesApi::class)
internal class SignInRewardRepositoryRefusalTest {

  private val events = FakeEventsRepository()
  private val dataStore = FlakyPreferencesDataStore()
  private var now = 1_000_000L
  private val bonusRefusal = PaESignInBonusRefusal(dataStore = dataStore, nowMillis = { now })
  private val refusedEvents = mutableListOf<PaERefusalCode>()

  private fun TestScope.repository() = signInRewardRepository(events, bonusRefusal).also {
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      it.refusedEvent.collect { code -> refusedEvents += code }
    }
  }

  private val SignInRewardRepository.unclaimed
    get() = rewardState.value as RewardState.Unclaimed

  // ------------------------------------------------------------------------------ device report

  @Test
  fun `The device report goes before the claim`() = coScenario { scope ->
    m Given "an offered bonus"
    val claimsAtReport = mutableListOf<Int>()
    val repository = scope.signInRewardRepository(
      events = events,
      bonusRefusal = bonusRefusal,
      deviceReport = { claimsAtReport += events.sent },
    )
    val reward = repository.unclaimed.reward

    m When "the user claims it"
    repository.claimReward(reward)

    m Then "the report was asked for once, before the claim, and the bonus is claimed"
    assertEquals(listOf(0), claimsAtReport)
    assertEquals(1, events.sent)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  // --------------------------------------------------------------------- refusals end the bonus

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    names = [
      "ACCOUNT_RESTRICTED", "REGION_NOT_SUPPORTED", "DEVICE_NOT_SUPPORTED", "UPDATE_REQUIRED",
      "SIGN_IN_BONUS_DEVICE_LIMIT",
    ]
  )
  fun `A refused bonus ends, says why once and is not asked for again`(code: PaERefusalCode) =
    coScenario { scope ->
      m Given "an offered bonus the backend refuses with ${code.name}"
      val repository = scope.repository()
      val reward = repository.unclaimed.reward
      events.results += refusedFor(code)

      m When "the user claims it, then claims it again"
      repository.claimReward(reward)
      repository.claimReward(reward)

      m Then "the offer ends after one request, the reason is told once, and it is remembered"
      assertEquals(RewardState.Refused, repository.rewardState.value)
      assertEquals(1, events.sent)
      assertEquals(listOf(code), refusedEvents)
      assertTrue(bonusRefusal.isRefused())
    }

  @Test
  fun `A remembered refusal is not offered after a restart, silently`() = coScenario { scope ->
    m Given "a bonus refused an hour ago"
    bonusRefusal.record()
    now += TimeUnit.HOURS.toMillis(1)

    m When "the app starts again and the user reaches an offer surface"
    val repository = scope.repository()
    repository.refresh()

    m Then "the bonus is not offered, and nothing is told"
    assertEquals(RewardState.Refused, repository.rewardState.value)
    assertEquals(emptyList<PaERefusalCode>(), refusedEvents)
  }

  @Test
  fun `A refusal still holds at 23 hours 59 minutes`() = coScenario { scope ->
    m Given "a bonus refused by the backend"
    val repository = scope.repository()
    events.results += refusedFor(PaERefusalCode.ACCOUNT_RESTRICTED)
    repository.claimReward(repository.unclaimed.reward)

    m When "23 hours 59 minutes later the user reaches an offer surface and claims"
    now += TimeUnit.HOURS.toMillis(24) - TimeUnit.MINUTES.toMillis(1)
    repository.refresh()
    repository.claimReward(PendingPaEReward(PaERewardType.ROBUX, "$1.00", 100))

    m Then "it is still not offered, nothing is sent, and the reason was told only once"
    assertEquals(RewardState.Refused, repository.rewardState.value)
    assertEquals(1, events.sent)
    assertEquals(listOf(PaERefusalCode.ACCOUNT_RESTRICTED), refusedEvents)
  }

  @Test
  fun `A refusal ends after 24 hours and the bonus is offered again`() = coScenario { scope ->
    m Given "a bonus refused by the backend"
    val repository = scope.repository()
    events.results += refusedFor(PaERefusalCode.REGION_NOT_SUPPORTED)
    repository.claimReward(repository.unclaimed.reward)

    m When "24 hours later the user reaches an offer surface and claims"
    now += TimeUnit.HOURS.toMillis(24)
    repository.refresh()
    val offered = repository.rewardState.value is RewardState.Unclaimed
    repository.claimReward(repository.unclaimed.reward)

    m Then "it was offered, and the claim is sent and granted"
    assertTrue(offered)
    assertEquals(2, events.sent)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  // ------------------------------------------------------------------------------ AND-964

  @Test
  fun `A VPN refusal says why and keeps the bonus claimable, with nothing stored`() =
    coScenario { scope ->
      m Given "an offered bonus the backend refuses because the phone reports a VPN"
      val repository = scope.repository()
      events.results += refusedFor(PaERefusalCode.VPN_NOT_ALLOWED)

      m When "the user claims it, turns the VPN off and claims it again"
      repository.claimReward(repository.unclaimed.reward)
      val afterVpn = repository.rewardState.value
      val storedAfterVpn = dataStore.data.first().asMap()
      repository.claimReward(repository.unclaimed.reward)

      m Then "the VPN was told, the offer stayed, nothing was stored, the retry was granted"
      assertTrue(afterVpn is RewardState.Unclaimed, afterVpn.toString())
      assertEquals(listOf(PaERefusalCode.VPN_NOT_ALLOWED), refusedEvents)
      assertTrue(storedAfterVpn.isEmpty(), storedAfterVpn.toString())
      assertEquals(2, events.sent)
      assertEquals(RewardState.Claimed, repository.rewardState.value)
    }

  // AND-1007: the network limit (B3) is told, and the bonus stays offered for another day.
  @Test
  fun `A network limit says why and keeps the bonus claimable, with nothing stored`() =
    coScenario { scope ->
      m Given "an offered bonus refused because too many were collected on the network"
      val repository = scope.repository()
      events.results += refusedFor(PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT)

      m When "the user claims it"
      repository.claimReward(repository.unclaimed.reward)

      m Then "the limit was told, the offer stayed and nothing was stored"
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
      assertEquals(listOf(PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT), refusedEvents)
      assertTrue(dataStore.data.first().asMap().isEmpty())
    }

  @Test
  fun `A device limit is not offered again past 24 hours, nor after a restart`() =
    coScenario { scope ->
      m Given "a bonus refused because another account on this phone already got it"
      val repository = scope.repository()
      events.results += refusedFor(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT)
      repository.claimReward(repository.unclaimed.reward)

      m When "two days later the user reaches an offer surface, and the app starts again"
      now += TimeUnit.DAYS.toMillis(2)
      repository.refresh()
      val sameRun = repository.rewardState.value
      val restarted = scope.repository().also { it.refresh() }.rewardState.value

      m Then "it is not offered either time, and only the first claim was sent"
      assertEquals(RewardState.Refused, sameRun)
      assertEquals(RewardState.Refused, restarted)
      assertEquals(1, events.sent)
    }

  @Test
  fun `A device limit is forgotten when the account changes`() = coScenario { scope ->
    m Given "a bonus refused because another account on this phone already got it"
    val repository = scope.repository()
    events.results += refusedFor(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT)
    repository.claimReward(repository.unclaimed.reward)

    m When "the user signs in with another account"
    repository.forgetRefusal()

    m Then "the bonus is offered to that account, and nothing is stored"
    assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    assertFalse(bonusRefusal.isRefused())
  }

  // ------------------------------------------------------------------------ the account changes

  @Test
  fun `Forgetting the refusal offers the bonus again`() = coScenario { scope ->
    m Given "a bonus refused by the backend"
    val repository = scope.repository()
    events.results += refusedFor(PaERefusalCode.ACCOUNT_RESTRICTED)
    repository.claimReward(repository.unclaimed.reward)

    m When "the user signs in or out"
    repository.forgetRefusal()

    m Then "the bonus is offered again at once, and the stored refusal is gone"
    assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    assertFalse(bonusRefusal.isRefused())
  }

  @Test
  fun `Forgetting the refusal offers the bonus again even when the store cannot be cleared`() =
    coScenario { scope ->
      m Given "a bonus refused by the backend, and a store that cannot be written"
      val repository = scope.repository()
      events.results += refusedFor(PaERefusalCode.ACCOUNT_RESTRICTED)
      repository.claimReward(repository.unclaimed.reward)
      dataStore.failWrites = true

      m When "the user signs in or out"
      repository.forgetRefusal()

      m Then "the bonus is offered again, and nothing crashed"
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    }

  @ParameterizedTest(name = "{0}")
  @EnumSource(
    PaERefusalCode::class,
    names = ["ACCOUNT_RESTRICTED", "VPN_NOT_ALLOWED", "SIGN_IN_BONUS_DEVICE_LIMIT"]
  )
  fun `A refusal answered after the account changed does not end the bonus`(
    code: PaERefusalCode,
  ) =
    coScenario { scope ->
      m Given "a claim in flight that the backend will refuse with ${code.name}"
      val repository = scope.repository()
      val gate = CompletableDeferred<Unit>()
      events.gate = gate
      events.results += refusedFor(code)
      repository.claimReward(repository.unclaimed.reward)

      m When "the user signs out before the answer arrives"
      repository.forgetRefusal()
      gate.complete(Unit)

      m Then "the bonus stays offered for the next account, unremembered and untold"
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
      assertFalse(bonusRefusal.isRefused())
      assertEquals(emptyList<PaERefusalCode>(), refusedEvents)
    }

  @Test
  fun `A device limit stored while the account changes is not left for the next account`() =
    coScenario { scope ->
      m Given "a claim refused with the device limit, its write held mid-way"
      val repository = scope.repository()
      val write = CompletableDeferred<Unit>()
      dataStore.nextWriteGate = write
      events.results += refusedFor(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT)
      repository.claimReward(repository.unclaimed.reward)

      m When "the user signs in with another account, then the held write lands"
      repository.forgetRefusal()
      write.complete(Unit)

      m Then "the next account is offered the bonus, with nothing stored or told"
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
      assertFalse(bonusRefusal.isRefused())
      assertEquals(emptyList<PaERefusalCode>(), refusedEvents)
    }

  // ---------------------------------------------------------------------------- one at a time

  @Test
  fun `A claim asked for while one is running sends nothing`() = coScenario { scope ->
    m Given "an offered bonus whose claim is waiting for the backend"
    val repository = scope.repository()
    val gate = CompletableDeferred<Unit>()
    events.gate = gate
    events.results += refusedFor(PaERefusalCode.VPN_NOT_ALLOWED)
    repository.claimReward(repository.unclaimed.reward)

    m When "the user taps again before the answer, then the answer arrives"
    repository.claimReward(repository.unclaimed.reward)
    gate.complete(Unit)

    m Then "one claim was sent and the reason was told once"
    assertEquals(1, events.sent)
    assertEquals(listOf(PaERefusalCode.VPN_NOT_ALLOWED), refusedEvents)
  }

  @Test
  fun `A claim after the last one answered is sent`() = coScenario { scope ->
    m Given "a claim refused for a VPN, already answered"
    val repository = scope.repository()
    events.results += refusedFor(PaERefusalCode.VPN_NOT_ALLOWED)
    repository.claimReward(repository.unclaimed.reward)

    m When "the user taps again"
    repository.claimReward(repository.unclaimed.reward)

    m Then "the second claim is sent and granted"
    assertEquals(2, events.sent)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  // ------------------------------------------------------------------------- a broken store

  @Test
  fun `A device limit that cannot be stored still ends the bonus this session`() =
    coScenario { scope ->
      m Given "an offered bonus, a store that cannot be written, and the device limit"
      val repository = scope.repository()
      dataStore.failWrites = true
      events.results += refusedFor(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT)

      m When "the user claims it"
      repository.claimReward(repository.unclaimed.reward)

      m Then "nothing crashed, the offer ended, and the reason was told"
      assertEquals(RewardState.Refused, repository.rewardState.value)
      assertEquals(listOf(PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT), refusedEvents)
    }

  @Test
  fun `A refusal that cannot be remembered still ends the bonus this session`() =
    coScenario { scope ->
      m Given "an offered bonus, a store that cannot be written, and a refusing backend"
      val repository = scope.repository()
      dataStore.failWrites = true
      events.results += refusedFor(PaERefusalCode.REGION_NOT_SUPPORTED)

      m When "the user claims it"
      repository.claimReward(repository.unclaimed.reward)

      m Then "nothing crashed, the offer ended, and the reason was told"
      assertEquals(RewardState.Refused, repository.rewardState.value)
      assertEquals(listOf(PaERefusalCode.REGION_NOT_SUPPORTED), refusedEvents)
    }

  @Test
  fun `A store that cannot be read refuses nothing`() = coScenario { scope ->
    m Given "a store that cannot be read"
    dataStore.failReads = true

    m When "the app starts and the user claims the bonus"
    val repository = scope.repository()
    repository.claimReward(repository.unclaimed.reward)

    m Then "the bonus was offered, and the claim is sent and granted"
    assertEquals(1, events.sent)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  // ------------------------------------------------------------------- everything else as before

  @Test
  fun `An already granted bonus is claimed, as before`() = coScenario { scope ->
    m Given "an offered bonus the backend already granted (409)"
    val repository = scope.repository()
    events.results += Result.failure(EventAlreadySubmittedException("Event already submitted"))

    m When "the user claims it"
    repository.claimReward(repository.unclaimed.reward)

    m Then "it is claimed, no refusal is remembered, and nothing is told"
    assertEquals(RewardState.Claimed, repository.rewardState.value)
    assertFalse(bonusRefusal.isRefused())
    assertEquals(emptyList<PaERefusalCode>(), refusedEvents)
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("retryableFailures")
  fun `A failure that is not a final refusal keeps the bonus claimable`(
    name: String,
    failure: Throwable,
  ) = coScenario { scope ->
    m Given "an offered bonus whose claim fails: $name"
    val repository = scope.repository()
    events.results += Result.failure(failure)

    m When "the user claims it, then tries again"
    repository.claimReward(repository.unclaimed.reward)
    val afterFailure = repository.rewardState.value
    repository.claimReward(repository.unclaimed.reward)

    m Then "it stayed offered, the retry was sent, and nothing was remembered or told"
    assertTrue(afterFailure is RewardState.Unclaimed, afterFailure.toString())
    assertEquals(2, events.sent)
    assertFalse(bonusRefusal.isRefused())
    assertEquals(emptyList<PaERefusalCode>(), refusedEvents)
  }

  private fun refusedFor(code: PaERefusalCode) =
    Result.failure<Unit>(PaERefusalException(PaERefusal(code)))

  companion object {
    // What DefaultEventsRepository returns for each: a network error as is, an HTTP error with a
    // string detail (or none) as an EventException, a refusal that does not block play as such.
    @JvmStatic
    fun retryableFailures() = listOf(
      arrayOf("network error", IOException("offline")),
      arrayOf("500", EventException("HTTP 500 Internal Server Error")),
      arrayOf("503 (the check itself failed)", EventException("HTTP 503 Service Unavailable")),
      arrayOf("403 without a code", EventException("Not available")),
      arrayOf(
        "a refusal that does not block play",
        PaERefusalException(PaERefusal(PaERefusalCode.TOO_MANY_ATTEMPTS)),
      ),
    )
  }
}
