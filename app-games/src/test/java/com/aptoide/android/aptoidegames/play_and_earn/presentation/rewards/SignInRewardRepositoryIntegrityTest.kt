package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-969: the sign-in bonus claim carries no Play Integrity token, by product decision, to save
// the shared daily quota of tokens. The repository has no token source to ask.
internal class SignInRewardRepositoryIntegrityTest {

  private val events = FakeEventsRepository()
  private val bonusRefusal = PaESignInBonusRefusal(
    dataStore = FlakyPreferencesDataStore(),
    nowMillis = { 1_000_000L },
  )

  private val SignInRewardRepository.unclaimed
    get() = rewardState.value as RewardState.Unclaimed

  @Test
  fun `The claim goes without a token and succeeds`() = coScenario { scope ->
    m Given "an offered bonus for a signed-in account"
    val repository = scope.signInRewardRepository(events, bonusRefusal)

    m When "the user claims it"
    repository.claimReward(repository.unclaimed.reward)

    m Then "the claim carried no token and the bonus is claimed"
    assertEquals(listOf<PaEIntegrityToken?>(null), events.integrities)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }

  @Test
  fun `A claim tried again after a failure goes without a token too`() = coScenario { scope ->
    m Given "a claim that failed on the network"
    val repository = scope.signInRewardRepository(events, bonusRefusal)
    events.results += Result.failure(IOException("offline"))
    repository.claimReward(repository.unclaimed.reward)

    m When "the user claims again"
    repository.claimReward(repository.unclaimed.reward)

    m Then "neither claim carried a token, and the bonus is claimed"
    assertEquals(listOf<PaEIntegrityToken?>(null, null), events.integrities)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
  }
}
