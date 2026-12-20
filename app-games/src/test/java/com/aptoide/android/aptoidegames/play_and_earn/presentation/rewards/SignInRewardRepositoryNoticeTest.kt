package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.play_and_earn.events.data.EventException
import cm.aptoide.pt.play_and_earn.events.data.EventForbiddenException
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-1009: every claim of the sign-in bonus ends in a state and, unless collected, a message.
@OptIn(ExperimentalCoroutinesApi::class)
internal class SignInRewardRepositoryNoticeTest {

  private val events = FakeEventsRepository()
  private val bonusRefusal = PaESignInBonusRefusal(
    dataStore = FlakyPreferencesDataStore(),
    nowMillis = { 1_000_000L },
  )
  private val accountStatus = CountingAccountStatus()
  private val notices = mutableListOf<SignInBonusNotice>()
  private val refused = mutableListOf<PaERefusalCode>()
  private val collected = mutableListOf<PendingPaEReward>()

  private fun TestScope.repository(): SignInRewardRepository {
    val repository = signInRewardRepository(events, bonusRefusal, accountStatus = accountStatus)
    val listening = UnconfinedTestDispatcher(testScheduler)
    backgroundScope.launch(listening) { repository.notice.collect { notices += it } }
    backgroundScope.launch(listening) { repository.refusedEvent.collect { refused += it } }
    backgroundScope.launch(listening) { repository.claimSuccessEvent.collect { collected += it } }
    return repository
  }

  private val SignInRewardRepository.offered
    get() = (rewardState.value as RewardState.Unclaimed).reward

  @Test
  fun `A collected bonus shows the dialog, and the account status is asked again`() =
    coScenario { scope ->
      m Given "an offered bonus"
      val repository = scope.repository()
      val reward = repository.offered

      m When "the backend grants it"
      repository.claimReward(reward)

      m Then "it is claimed, the dialog shows, no snack, and the status is asked once more"
      assertEquals(RewardState.Claimed, repository.rewardState.value)
      assertEquals(listOf(reward), collected)
      assertEquals(emptyList<SignInBonusNotice>(), notices)
      assertEquals(1, accountStatus.asked)
    }

  @Test
  fun `A bonus already collected says so, without the dialog`() = coScenario { scope ->
    m Given "a bonus the backend granted before (409)"
    events.results += Result.failure<Unit>(EventAlreadySubmittedException("409"))
    val repository = scope.repository()

    m When "the user claims it"
    repository.claimReward(repository.offered)

    m Then "the offer ends with the already-collected snack"
    assertEquals(RewardState.Claimed, repository.rewardState.value)
    assertEquals(listOf<SignInBonusNotice>(SignInBonusNotice.AlreadyCollected), notices)
    assertEquals(emptyList<PendingPaEReward>(), collected)
  }

  @Test
  fun `A refusal with a code is told by the refusal snack only`() = coScenario { scope ->
    m Given "a bonus the backend refuses for the region"
    events.results += Result.failure<Unit>(
      PaERefusalException(PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))
    )
    val repository = scope.repository()

    m When "the user claims it"
    repository.claimReward(repository.offered)

    m Then "the refusal is told once, and no other snack"
    assertEquals(listOf(PaERefusalCode.REGION_NOT_SUPPORTED), refused)
    assertEquals(emptyList<SignInBonusNotice>(), notices)
  }

  @Test
  fun `A 403 with no code says the bonus is not available, and keeps the offer`() =
    coScenario { scope ->
      m Given "a bonus the backend refuses with no code"
      events.results += Result.failure<Unit>(EventForbiddenException("Not available"))
      val repository = scope.repository()

      m When "the user claims it"
      repository.claimReward(repository.offered)

      m Then "the not-available snack shows, and the bonus stays offered"
      assertEquals(listOf<SignInBonusNotice>(SignInBonusNotice.NotAvailable), notices)
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    }

  @Test
  fun `A network or server error offers a retry, and keeps the offer`() = coScenario { scope ->
    m Given "a bonus whose claim fails offline, then with a server error"
    events.results += Result.failure<Unit>(IOException("offline"))
    events.results += Result.failure<Unit>(EventException("HTTP 500"))
    val repository = scope.repository()
    val reward = repository.offered

    m When "the user claims it twice"
    repeat(2) { repository.claimReward(reward) }

    m Then "each time the failed snack offers a retry of that reward, and the offer stays"
    assertEquals(List(2) { reward }, notices.map { (it as SignInBonusNotice.Failed).reward })
    assertTrue(repository.rewardState.value is RewardState.Unclaimed)
  }

  @Test
  fun `A retry after a failure collects the bonus`() = coScenario { scope ->
    m Given "a claim that failed offline"
    events.results += Result.failure<Unit>(IOException("offline"))
    val repository = scope.repository()
    repository.claimReward(repository.offered)
    val failed = notices.single() as SignInBonusNotice.Failed

    m When "the user taps Retry, back online"
    val sent = repository.retry(failed)

    m Then "the bonus is collected"
    assertTrue(sent)
    assertEquals(RewardState.Claimed, repository.rewardState.value)
    assertEquals(listOf(failed.reward), collected)
  }

  @Test
  fun `Two taps send one request, and the card knows a claim is running`() =
    coScenario { scope ->
      m Given "an offered bonus whose answer is held"
      val answer = CompletableDeferred<Unit>()
      events.gate = answer
      val repository = scope.repository()
      val reward = repository.offered

      m When "the user taps twice"
      repository.claimReward(reward)
      repository.claimReward(reward)

      m Then "one request is on its way, and the claim shows as running until it ends"
      assertEquals(1, events.sent)
      assertTrue(repository.claiming.value)
      answer.complete(Unit)
      assertFalse(repository.claiming.value)
    }

  @Test
  fun `A collected bonus is not carried to the next account`() = coScenario { scope ->
    m Given "a bonus collected by one account"
    val repository = scope.repository()
    repository.claimReward(repository.offered)

    m When "another account signs in"
    repository.accountChanged()

    m Then "the bonus is offered to it as the backend says (here, not collected)"
    assertTrue(repository.rewardState.value is RewardState.Unclaimed)
  }

  @Test
  fun `A claim answered after the account changed changes nothing`() = coScenario { scope ->
    m Given "a claim in flight for one account, whose answer is held"
    val answer = CompletableDeferred<Unit>()
    events.gate = answer
    val repository = scope.repository()
    repository.claimReward(repository.offered)

    m When "the user signs out, then the backend grants it"
    repository.accountChanged()
    answer.complete(Unit)

    m Then "the next account is still offered the bonus, with no dialog and no snack"
    assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    assertEquals(emptyList<PendingPaEReward>(), collected)
    assertEquals(emptyList<SignInBonusNotice>(), notices)
  }

  // ------------------------------------------------------------ review fixes (AND-1009)

  @Test
  fun `A Retry for the last account sends nothing`() = coScenario { scope ->
    m Given "a claim that failed offline"
    events.results += Result.failure<Unit>(IOException("offline"))
    val repository = scope.repository()
    repository.claimReward(repository.offered)
    val failed = notices.single() as SignInBonusNotice.Failed

    m When "the user signs out and taps Retry on the snack still shown"
    repository.accountChanged()
    val sent = repository.retry(failed)

    m Then "no request was sent for the next account"
    assertFalse(sent)
    assertEquals(1, events.sent)
  }

  @Test
  fun `A claim held for the last account does not block the next account`() =
    coScenario { scope ->
      m Given "a claim in flight for one account, whose answer is held"
      val answer = CompletableDeferred<Unit>()
      events.gate = answer
      val repository = scope.repository()
      repository.claimReward(repository.offered)

      m When "another account signs in"
      repository.accountChanged()

      m Then "its card shows no progress, and its own tap is sent"
      assertFalse(repository.claiming.value)
      events.gate = null
      assertTrue(repository.claimReward(repository.offered))
      assertEquals(2, events.sent)
      answer.complete(Unit)
    }

  @Test
  fun `A refusal code the refusal snack does not tell says not available`() =
    coScenario { scope ->
      m Given "a bonus the backend refuses with too many attempts"
      events.results += Result.failure<Unit>(
        PaERefusalException(PaERefusal(PaERefusalCode.TOO_MANY_ATTEMPTS))
      )
      val repository = scope.repository()

      m When "the user claims it"
      repository.claimReward(repository.offered)

      m Then "the not-available snack shows, and the offer stays"
      assertEquals(listOf<SignInBonusNotice>(SignInBonusNotice.NotAvailable), notices)
      assertEquals(emptyList<PaERefusalCode>(), refused)
      assertTrue(repository.rewardState.value is RewardState.Unclaimed)
    }

  @Test
  fun `Only a collected bonus asks the account status again`() = coScenario { scope ->
    m Given "a bonus the backend granted before (409)"
    events.results += Result.failure<Unit>(EventAlreadySubmittedException("409"))
    val repository = scope.repository()

    m When "the user claims it"
    repository.claimReward(repository.offered)

    m Then "the status was not asked"
    assertEquals(0, accountStatus.asked)
  }
}
