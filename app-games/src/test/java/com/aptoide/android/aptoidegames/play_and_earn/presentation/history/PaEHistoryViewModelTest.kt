package com.aptoide.android.aptoidegames.play_and_earn.presentation.history

import app.cash.turbine.Event
import app.cash.turbine.test
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryAnswer
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryRepository
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHistoryResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

// AND-1012 (plan section 3.11): History follows the signed-in wallet. One account's rows never
// show under another, even when an answer comes back late; signing out leaves the screen empty.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEHistoryViewModelTest {

  /** Each call waits for the test to answer it, so the order of answers is the test's. */
  private class DelayedHistory : PaEHistoryRepository {
    val pending = mutableListOf<CompletableDeferred<PaEHistoryAnswer>>()
    var onCall: suspend () -> Unit = {}

    override suspend fun getHistory(): PaEHistoryAnswer {
      val answer = CompletableDeferred<PaEHistoryAnswer>()
      pending += answer
      onCall()
      return answer.await()
    }

    fun answer(index: Int, with: PaEHistoryAnswer) = pending[index].complete(with)
  }

  private val repository = DelayedHistory()
  private val wallet = WalletCoreDataSource(InMemoryPreferencesDataStore())

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  private fun viewModel() = PaEHistoryViewModel(repository, wallet)

  @Test
  fun `A signed-in account sees its history once it loads`() = coScenario {
    m Given "a signed-in wallet"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      assertEquals(PaEHistoryUiState.Loading, expectMostRecentItem())

      m When "the backend answers"
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))

      m Then "the rows are shown"
      assertEquals(PaEHistoryUiState.Loaded(HISTORY_A), expectMostRecentItem())
    }
  }

  @Test
  fun `An account with nothing yet sees the empty state`() = coScenario {
    m Given "a signed-in wallet with no rewards and no redeems"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      m When "the backend answers two empty lists"
      repository.answer(
        0,
        PaEHistoryAnswer.Loaded(PaEHistory(emptyList(), emptyList(), false, false))
      )

      m Then "the screen is empty"
      assertEquals(PaEHistoryUiState.Empty, expectMostRecentItem())
    }
  }

  @Test
  fun `A route not there says History is not available, and Retry asks again`() = coScenario {
    m Given "a signed-in wallet and no history route"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.NotAvailable)
      assertEquals(PaEHistoryUiState.NotAvailable, expectMostRecentItem())

      m When "the user taps Retry and the route answers"
      vm.retry()
      assertEquals(PaEHistoryUiState.Loading, expectMostRecentItem())
      repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_A))

      m Then "the rows are shown"
      assertEquals(PaEHistoryUiState.Loaded(HISTORY_A), expectMostRecentItem())
    }
  }

  @Test
  fun `A failure shows the error, and Retry leaves it`() = coScenario {
    m Given "a signed-in wallet with no connection"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.Failed)
      assertEquals(PaEHistoryUiState.Failed, expectMostRecentItem())

      m When "the user taps Retry"
      vm.retry()

      m Then "it loads again, and shows the rows once they come"
      assertEquals(PaEHistoryUiState.Loading, expectMostRecentItem())
      repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_A))
      assertEquals(PaEHistoryUiState.Loaded(HISTORY_A), expectMostRecentItem())
    }
  }

  @Test
  fun `A wallet change while a request is in flight shows nothing of the first wallet`() =
    coScenario {
      m Given "wallet A's history is being asked"
      wallet.setCurrentWalletAddress(WALLET_A)
      val vm = viewModel()

      vm.uiState.test {
        assertEquals(PaEHistoryUiState.Loading, expectMostRecentItem())

        m When "the user switches to wallet B before A's answer arrives"
        wallet.setCurrentWalletAddress(WALLET_B)

        m And "A's answer arrives late, then B's"
        repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
        repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_B))

        m Then "the screen stayed loading, then showed B's rows and nothing else"
        val states = cancelAndConsumeRemainingEvents().mapNotNull { (it as? Event.Item)?.value }
        assertEquals(listOf(PaEHistoryUiState.Loaded(HISTORY_B)), states)
      }
    }

  @Test
  fun `An answer for a wallet no longer signed in is dropped`() = coScenario {
    m Given "wallet A's history is being asked"
    val wallets = MutableStateFlow<String?>(WALLET_A)
    var signedIn: String? = WALLET_A
    val vm = PaEHistoryViewModel(repository, wallets, currentWallet = { signedIn })

    vm.uiState.test {
      assertEquals(PaEHistoryUiState.Loading, expectMostRecentItem())

      m When "B signs in, and A's answer arrives before the change reaches the screen"
      signedIn = WALLET_B
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))

      m Then "A's rows are not shown"
      expectNoEvents()

      m And "B's own request follows the change"
      wallets.value = WALLET_B
      repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_B))
      assertEquals(PaEHistoryUiState.Loaded(HISTORY_B), expectMostRecentItem())
    }
  }

  @Test
  fun `Signing out clears the list`() = coScenario {
    m Given "wallet A's history on screen"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
      assertEquals(PaEHistoryUiState.Loaded(HISTORY_A), expectMostRecentItem())

      m When "the user signs out"
      wallet.clearWalletData()

      m Then "nothing of A is left: the screen is signed out"
      assertEquals(PaEHistoryUiState.SignedOut, expectMostRecentItem())
    }
  }

  @Test
  fun `A guest is signed out and asks nothing`() = coScenario {
    m Given "nobody signed in"

    m When "History is opened"
    val vm = viewModel()

    vm.uiState.test {
      m Then "the screen is signed out, and the backend was not asked"
      assertEquals(PaEHistoryUiState.SignedOut, expectMostRecentItem())
      assertEquals(0, repository.pending.size)
    }
  }

  // AND-1034: one list, with a filter that lives in the ViewModel only.

  @Test
  fun `Choosing a filter changes the rows without asking again`() = coScenario {
    m Given "a history on screen, under All"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
      val all = expectMostRecentItem() as PaEHistoryUiState.Loaded
      assertEquals(PaEHistoryFilter.ALL, all.filter)
      assertEquals(HISTORY_A.redeemed + HISTORY_A.earned, all.visible.rows)

      m When "the user picks Redeemed"
      vm.selectFilter(PaEHistoryFilter.REDEEMED)

      m Then "only the redeems show, and the backend was asked once"
      val redeemed = expectMostRecentItem() as PaEHistoryUiState.Loaded
      assertEquals(PaEHistoryFilter.REDEEMED, redeemed.filter)
      assertEquals(HISTORY_A.redeemed, redeemed.visible.rows)
      assertEquals(1, repository.pending.size)
    }
  }

  @Test
  fun `The filter is kept after a Retry`() = coScenario {
    m Given "a history under Earned"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
      vm.selectFilter(PaEHistoryFilter.EARNED)

      m When "it is asked again"
      vm.retry()
      repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_A))

      m Then "it is still under Earned"
      assertEquals(
        PaEHistoryUiState.Loaded(HISTORY_A, PaEHistoryFilter.EARNED),
        expectMostRecentItem()
      )
    }
  }

  @Test
  fun `The filter is kept when the history reloads after the app was in the background`() =
    coScenario { scope ->
      m Given "a history under Earned"
      Dispatchers.setMain(UnconfinedTestDispatcher(scope.testScheduler))
      wallet.setCurrentWalletAddress(WALLET_A)
      val vm = viewModel()
      vm.uiState.test {
        repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
        vm.selectFilter(PaEHistoryFilter.EARNED)
        cancelAndIgnoreRemainingEvents()
      }

      m When "nobody looks at it for long enough to stop, and the screen is back"
      scope.advanceTimeBy(5_001)
      vm.uiState.test {
        repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_A))

        m Then "it was asked again, and is still under Earned"
        assertEquals(
          PaEHistoryUiState.Loaded(HISTORY_A, PaEHistoryFilter.EARNED),
          expectMostRecentItem()
        )
      }
    }

  @Test
  fun `A wallet change puts the filter back to All`() = coScenario {
    m Given "wallet A's history under Redeemed"
    wallet.setCurrentWalletAddress(WALLET_A)
    val vm = viewModel()

    vm.uiState.test {
      repository.answer(0, PaEHistoryAnswer.Loaded(HISTORY_A))
      vm.selectFilter(PaEHistoryFilter.REDEEMED)
      assertEquals(
        PaEHistoryUiState.Loaded(HISTORY_A, PaEHistoryFilter.REDEEMED),
        expectMostRecentItem()
      )

      m When "wallet B signs in"
      wallet.setCurrentWalletAddress(WALLET_B)
      repository.answer(1, PaEHistoryAnswer.Loaded(HISTORY_B))

      m Then "B's history is under All, and A's rows were not redrawn on the way"
      val states = cancelAndConsumeRemainingEvents().mapNotNull { (it as? Event.Item)?.value }
      assertEquals(
        listOf(
          PaEHistoryUiState.Loading,
          PaEHistoryUiState.Loaded(HISTORY_B, PaEHistoryFilter.ALL)
        ),
        states
      )
    }
  }

  @Test
  fun `The shown event tells the result and the row counts once the request ended`() =
    coScenario {
      m Given "each state of the screen"
      m When "its shown event is made"
      m Then "loading and signed out tell nothing; the others tell their result"
      assertNull(PaEHistoryUiState.Loading.shownParams())
      assertNull(PaEHistoryUiState.SignedOut.shownParams())
      assertEquals(
        PaEHistoryShown(PaEHistoryResult.OK, earned = 2, redeemed = 1),
        PaEHistoryUiState.Loaded(HISTORY_A).shownParams()
      )
      assertEquals(
        PaEHistoryShown(PaEHistoryResult.EMPTY, earned = 0, redeemed = 0),
        PaEHistoryUiState.Empty.shownParams()
      )
      assertEquals(
        PaEHistoryShown(PaEHistoryResult.ERROR, earned = null, redeemed = null),
        PaEHistoryUiState.NotAvailable.shownParams()
      )
      assertEquals(
        PaEHistoryShown(PaEHistoryResult.ERROR, earned = null, redeemed = null),
        PaEHistoryUiState.Failed.shownParams()
      )
    }

  private companion object {
    const val WALLET_A = "0xaaaa"
    const val WALLET_B = "0xbbbb"

    val HISTORY_A = PaEHistory(
      earned = listOf(
        PaEEarned("Reach level 10", "Blockamo", "com.b", 100, null, PaEEarnedKind.MISSION),
        PaEEarned(null, null, null, 50, null, PaEEarnedKind.SIGN_IN_BONUS),
      ),
      redeemed = listOf(
        PaERedeemed("ROBLOX_ROBUX", 500, null, PaERedeemStatus.SENT, unitsReturned = false),
      ),
      earnedHasMore = false,
      redeemedHasMore = false,
    )

    val HISTORY_B = PaEHistory(
      earned = listOf(
        PaEEarned("Play 20 minutes", "Pixel Blast", "com.p", 40, null, PaEEarnedKind.MISSION),
      ),
      redeemed = emptyList(),
      earnedHasMore = false,
      redeemedHasMore = false,
    )
  }
}
