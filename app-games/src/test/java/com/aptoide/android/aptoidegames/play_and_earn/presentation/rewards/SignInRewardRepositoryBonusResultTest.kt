package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import com.aptoide.android.aptoidegames.play_and_earn.domain.rewards.PaEBonusEvents
import kotlinx.coroutines.CompletableDeferred
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-1003: every sign-in bonus request that is sent ends in exactly one result for the
// analytics, whichever of the three offer surfaces sent it.
internal class SignInRewardRepositoryBonusResultTest {

  private val events = FakeEventsRepository()
  private val bonusRefusal = PaESignInBonusRefusal(
    dataStore = FlakyPreferencesDataStore(),
    nowMillis = { 1_000_000L },
  )
  private val ended = mutableListOf<Throwable?>()

  @Test
  fun `A collected bonus ends once, without an error`() = coScenario { scope ->
    m Given "an offered bonus"
    val repository = scope.signInRewardRepository(events, bonusRefusal, bonusEvents = ended::add)
    val reward = (repository.rewardState.value as RewardState.Unclaimed).reward

    m When "the user claims it"
    repository.claimReward(reward)

    m Then "one result is told, with no error"
    assertEquals(listOf<Throwable?>(null), ended)
  }

  @Test
  fun `Each failed request ends once, with its error`() = coScenario { scope ->
    m Given "a bonus the backend answers with a 409, a refusal and a network error, in turn"
    val already = EventAlreadySubmittedException("409")
    val vpn = PaERefusalException(PaERefusal(PaERefusalCode.VPN_NOT_ALLOWED))
    val offline = IOException("offline")
    events.results += Result.failure<Unit>(vpn)
    events.results += Result.failure<Unit>(offline)
    events.results += Result.failure<Unit>(already)
    val repository = scope.signInRewardRepository(events, bonusRefusal, bonusEvents = ended::add)
    val reward = (repository.rewardState.value as RewardState.Unclaimed).reward

    m When "the user claims it three times"
    repeat(3) { repository.claimReward(reward) }

    m Then "three results are told, each with its own error"
    assertEquals(3, ended.size)
    assertSame(vpn, ended[0])
    assertSame(offline, ended[1])
    assertSame(already, ended[2])
  }

  @Test
  fun `A second tap while the claim is answered tells nothing more`() = coScenario { scope ->
    m Given "an offered bonus whose claim is waiting for its answer"
    val answer = CompletableDeferred<Unit>()
    events.gate = answer
    val repository = scope.signInRewardRepository(events, bonusRefusal, bonusEvents = ended::add)
    val reward = (repository.rewardState.value as RewardState.Unclaimed).reward
    repository.claimReward(reward)

    m When "the user taps again, then the answer arrives"
    repository.claimReward(reward)
    answer.complete(Unit)

    m Then "one request was sent and one result is told"
    assertEquals(1, events.sent)
    assertEquals(listOf<Throwable?>(null), ended)
  }

  // AND-1024: no request, so no request's result; the claim stopped on the phone is told apart.
  @Test
  fun `A refusal remembered on the phone sends no request and is told as refused on the phone`() =
    coScenario { scope ->
      m Given "a bonus refused earlier, still remembered"
      bonusRefusal.record()
      var refusedOnPhone = 0
      val bonusEvents = object : PaEBonusEvents {
        override fun bonusEnded(error: Throwable?) {
          ended += error
        }

        override fun bonusRefusedOnPhone() {
          refusedOnPhone++
        }
      }
      val repository = scope.signInRewardRepository(events, bonusRefusal, bonusEvents = bonusEvents)

      m When "a surface claims it anyway"
      repository.claimReward(PendingPaEReward(PaERewardType.ROBUX, "$1.00", 100))

      m Then "nothing was sent, no request ended, and one refusal on the phone is told"
      assertEquals(0, events.sent)
      assertEquals(emptyList<Throwable?>(), ended)
      assertEquals(1, refusedOnPhone)
    }
}
