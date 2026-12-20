package com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up

import app.cash.turbine.test
import cm.aptoide.pt.appcoins.domain.FiatValue
import cm.aptoide.pt.appcoins.domain.WalletInfo
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import cm.aptoide.pt.wallet.wallet_info.data.WalletInfoRepository
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.math.BigDecimal

// AND-1011 (plan section 3.4): the hub's balance loads and fails on its own, and can be retried.
@OptIn(ExperimentalCoroutinesApi::class)
internal class WalletUnitsViewModelBalanceTest {

  private class FakeWalletInfo : WalletInfoRepository {
    var failure: Throwable? = null
    var units = 310L

    override suspend fun getWalletInfo(wallet: String): WalletInfo {
      failure?.let { throw it }
      return WalletInfo(
        wallet = wallet,
        walletBalance = FiatValue(BigDecimal.ZERO, "USD"),
        unitsBalance = units,
        blocked = false,
        verified = true,
      )
    }
  }

  private val walletInfo = FakeWalletInfo()
  private val wallet = WalletCoreDataSource(InMemoryPreferencesDataStore())

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  private fun viewModel() = WalletUnitsViewModel(walletInfo, wallet, WalletUnitsRefresher())

  @Test
  fun `A guest has no balance to load`() = coScenario {
    m Given "nobody signed in"

    m When "the balance is read"
    val vm = viewModel()

    m Then "it is a guest's"
    vm.balance.test { assertEquals(PaEBalance.Guest, expectMostRecentItem()) }
  }

  @Test
  fun `A signed-in balance loads`() = coScenario {
    m Given "a signed-in wallet with 310 units"
    wallet.setCurrentWalletAddress("0xwallet")

    m When "the balance is read"
    val vm = viewModel()

    m Then "it is 310 units, and the chip's value agrees"
    vm.balance.test { assertEquals(PaEBalance.Loaded(310L), expectMostRecentItem()) }
    vm.uiState.test { assertEquals(310L, expectMostRecentItem()) }
  }

  @Test
  fun `A failed balance can be asked again`() = coScenario {
    m Given "a signed-in wallet whose balance fails to load"
    wallet.setCurrentWalletAddress("0xwallet")
    walletInfo.failure = IOException("offline")
    val vm = viewModel()

    vm.balance.test {
      assertEquals(PaEBalance.Failed, expectMostRecentItem())

      m When "the network is back and the user taps Retry"
      walletInfo.failure = null
      vm.retry()

      m Then "the balance loads"
      assertEquals(PaEBalance.Loaded(310L), expectMostRecentItem())
    }
  }

  @Test
  fun `Signing in loads the new account's balance`() = coScenario {
    m Given "a guest"
    val vm = viewModel()

    vm.balance.test {
      assertEquals(PaEBalance.Guest, expectMostRecentItem())

      m When "the user signs in"
      wallet.setCurrentWalletAddress("0xwallet")

      m Then "the balance loads for that account"
      assertEquals(PaEBalance.Loaded(310L), expectMostRecentItem())
    }
  }
}
