package com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up

import app.cash.turbine.test
import cm.aptoide.pt.appcoins.domain.FiatValue
import cm.aptoide.pt.appcoins.domain.WalletInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import cm.aptoide.pt.wallet.wallet_info.data.WalletInfoRepository
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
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

  private var vpn = PaEVpnCheckResult.OFF
  private val clicks = mutableListOf<Triple<PaEBlockedSurface, String?, PaEBlockedAction>>()

  private fun viewModel() = WalletUnitsViewModel(
    walletInfoRepository = walletInfo,
    walletCoreDataSource = wallet,
    walletUnitsRefresher = WalletUnitsRefresher(),
    vpnCheck = { vpn },
    blockedClicked = { surface, code, action -> clicks += Triple(surface, code, action) },
    blockedRetryEnded = { _, _, _ -> },
  )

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

  @Test
  fun `A balance refused with a Play and Earn code says which`() = coScenario {
    m Given "a signed-in wallet whose balance is refused for the user's country"
    wallet.setCurrentWalletAddress("0xwallet")
    walletInfo.failure = httpError(403, "REGION_NOT_SUPPORTED")

    m When "the balance is read"
    val vm = viewModel()

    m Then "it is refused for the region, not just failed (AND-1026)"
    vm.balance.test {
      assertEquals(
        PaEBalance.Refused(PaERefusalCode.REGION_NOT_SUPPORTED),
        expectMostRecentItem()
      )
    }
  }

  @Test
  fun `A plain 403 while the phone reports a VPN is a VPN refusal`() = coScenario {
    m Given "a wallet service that answers a VPN with a plain 403, and a VPN on"
    wallet.setCurrentWalletAddress("0xwallet")
    walletInfo.failure = forbidden()
    vpn = PaEVpnCheckResult.STILL_ON

    m When "the balance is read"
    val vm = viewModel()

    m Then "it is refused for the VPN, as on the redeem screen"
    vm.balance.test {
      assertEquals(PaEBalance.Refused(PaERefusalCode.VPN_NOT_ALLOWED), expectMostRecentItem())
    }
  }

  @Test
  fun `A plain 403 without a VPN is a failure`() = coScenario {
    m Given "a plain 403 and no VPN on"
    wallet.setCurrentWalletAddress("0xwallet")
    walletInfo.failure = forbidden()

    m When "the balance is read"
    val vm = viewModel()

    m Then "it is Balance not available, with Try again"
    vm.balance.test { assertEquals(PaEBalance.Failed, expectMostRecentItem()) }
  }

  @Test
  fun `Try again on the VPN card loads the balance once the VPN is off`() = coScenario {
    m Given "a balance refused for a VPN"
    wallet.setCurrentWalletAddress("0xwallet")
    walletInfo.failure = forbidden()
    vpn = PaEVpnCheckResult.STILL_ON
    val vm = viewModel()

    vm.balance.test {
      assertEquals(PaEBalance.Refused(PaERefusalCode.VPN_NOT_ALLOWED), expectMostRecentItem())

      m When "the user turns the VPN off and taps Try again"
      vpn = PaEVpnCheckResult.OFF
      walletInfo.failure = null
      vm.tryAgainVpn()

      m Then "the balance loads, and the tap is told on the hub balance surface"
      assertEquals(PaEBalance.Loaded(310L), expectMostRecentItem())
      assertEquals(
        listOf(
          Triple(
            PaEBlockedSurface.HUB_BALANCE,
            PaERefusalCode.VPN_NOT_ALLOWED.name,
            PaEBlockedAction.TRY_AGAIN,
          )
        ),
        clicks
      )
    }
  }

  private fun forbidden() = HttpException(
    Response.error<Any>(403, "Forbidden".toResponseBody("text/plain".toMediaType()))
  )

  private fun httpError(status: Int, code: String) = HttpException(
    Response.error<Any>(
      status,
      """{"detail":{"code":"$code"}}""".toResponseBody("application/json".toMediaType())
    )
  )
}
