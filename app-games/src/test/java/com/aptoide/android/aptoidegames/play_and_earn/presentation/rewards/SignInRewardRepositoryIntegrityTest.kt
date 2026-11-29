package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.FakeIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaEIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.bonusRequestHash
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.hangingIntegrityTokens
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-961: every sign-in bonus claim carries a new Play Integrity token when Google gives one in
// time; the claim never waits more than 10 seconds for it and goes without one otherwise.
@OptIn(ExperimentalCoroutinesApi::class)
internal class SignInRewardRepositoryIntegrityTest {


  private val events = FakeEventsRepository()
  private val tokens = FakeIntegrityTokens()
  private val bonusRefusal = PaESignInBonusRefusal(
    dataStore = FlakyPreferencesDataStore(),
    nowMillis = { 1_000_000L },
  )

  private val SignInRewardRepository.unclaimed
    get() = rewardState.value as RewardState.Unclaimed

  @Test
  fun `The claim carries a token for the bonus hash`() = coScenario { scope ->
    m Given "an offered bonus for a signed-in account"
    val repository = scope.signInRewardRepository(events, bonusRefusal, integrityTokens = tokens)

    m When "the user claims it"
    repository.claimReward(repository.unclaimed.reward)

    m Then "Google was asked with the bonus hash, and the claim carried the token"
    assertEquals(listOf(bonusRequestHash(WALLET)), tokens.asked)
    assertEquals(listOf<PaEIntegrityToken?>(PaEIntegrityToken("token-1", APP)), events.integrities)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  @Test
  fun `Without a token the claim goes out without one and succeeds`() = coScenario { scope ->
    m Given "Google giving no token"
    tokens.answers = false
    val repository = scope.signInRewardRepository(events, bonusRefusal, integrityTokens = tokens)

    m When "the user claims the bonus"
    repository.claimReward(repository.unclaimed.reward)

    m Then "the claim went without a token and the bonus is claimed"
    assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  @Test
  fun `A claim tried again after a failure carries a new token`() = coScenario { scope ->
    m Given "a claim that failed on the network"
    val repository = scope.signInRewardRepository(events, bonusRefusal, integrityTokens = tokens)
    events.results += Result.failure(IOException("offline"))
    repository.claimReward(repository.unclaimed.reward)

    m When "the user claims again"
    repository.claimReward(repository.unclaimed.reward)

    m Then "Google was asked again for the same hash, and the second token is not the first"
    assertEquals(List(2) { bonusRequestHash(WALLET) }, tokens.asked)
    assertEquals(2, events.integrities.size)
    assertNotEquals(events.integrities[0], events.integrities[1])
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  @Test
  fun `A token request that hangs delays the claim by 10 seconds at most`() =
    coScenario { scope ->
      m Given "Google never answering, and a device report that takes 3 seconds"
      val repository = scope.signInRewardRepository(
        events = events,
        bonusRefusal = bonusRefusal,
        deviceReport = { delay(3_000) },
        integrityTokens = hangingIntegrityTokens { scope.currentTime },
      )

      m When "the user claims the bonus, and 10 seconds pass"
      repository.claimReward(repository.unclaimed.reward)
      scope.advanceTimeBy(9_999)
      val sentJustBefore = events.sent
      scope.advanceTimeBy(1)
      scope.runCurrent()

      m Then "nothing was sent before 10 seconds; at 10 the claim went, without a token"
      assertEquals(0, sentJustBefore)
      assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
      assertEquals(RewardState.Claimed, repository.rewardState.value)
    }

  @Test
  fun `A token for an account that signed out meanwhile is not sent`() = coScenario { scope ->
    m Given "Google answering while the user switches to another account"
    var wallet = WALLET
    tokens.beforeAnswer = { wallet = "0x2222222222222222222222222222222222222222" }
    val repository = scope.signInRewardRepository(
      events = events,
      bonusRefusal = bonusRefusal,
      integrityTokens = tokens,
      walletAddress = { wallet },
    )

    m When "the user claims the bonus"
    repository.claimReward(repository.unclaimed.reward)

    m Then "the claim went without the token, which belongs to the first account"
    assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
  }

  @Test
  fun `A token source that throws does not stop the claim`() = coScenario { scope ->
    m Given "a token source that breaks its promise never to throw"
    tokens.failure = IllegalStateException("boom")
    val repository = scope.signInRewardRepository(events, bonusRefusal, integrityTokens = tokens)

    m When "the user claims the bonus"
    repository.claimReward(repository.unclaimed.reward)

    m Then "the claim went without a token and the bonus is claimed"
    assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  @Test
  fun `Signed out nothing is asked of Google`() = coScenario { scope ->
    m Given "no wallet signed in"
    val repository = scope.signInRewardRepository(
      events = events,
      bonusRefusal = bonusRefusal,
      integrityTokens = tokens,
      walletAddress = { null },
    )

    m When "a claim is made"
    repository.claimReward(repository.unclaimed.reward)

    m Then "Google was not asked and the claim carried no token"
    assertEquals(emptyList<String>(), tokens.asked)
    assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
  }

  private companion object {
    const val WALLET = "0xAbCdEf0123456789abcdef0123456789ABCDEF01"
    const val APP = "cm.aptoide.pt.dev"
  }
}
