package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.lifecycle.SavedStateHandle
import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.exchange.data.ExchangeRepository
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeUnitsUseCase
import cm.aptoide.pt.play_and_earn.exchange.domain.RedeemType
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingRedeems
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.FakeIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaEIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.hangingIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.redeemRequestHash
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.silentPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

// AND-952: one request id per redeem, kept (by PaEPendingRedeems) until the backend's answer is
// final, so a retry after a lost answer never redeems twice.
@OptIn(ExperimentalCoroutinesApi::class)
internal class ExchangeByEmailViewModelTest {

  private data class Call(val email: String, val redeemType: RedeemType, val requestId: String)

  private class FakeExchangeRepository : ExchangeRepository {
    val calls = mutableListOf<Call>()
    val integrities = mutableListOf<PaEIntegrityToken?>()
    val results = ArrayDeque<Result<Unit>>()
    var pending: CompletableDeferred<Result<Unit>>? = null

    override suspend fun exchangeUnits(
      email: String,
      redeemType: RedeemType,
      requestId: String,
      integrity: PaEIntegrityToken?,
    ): Result<Unit> {
      calls += Call(email, redeemType, requestId)
      integrities += integrity
      return pending?.await() ?: results.removeFirstOrNull() ?: Result.success(Unit)
    }

    override suspend fun getExchangeRate() =
      Result.failure<ExchangeRate>(UnsupportedOperationException())
  }

  private class RecordingExceptionHandler : ExceptionHandler {
    val recorded = mutableListOf<Throwable>()
    override fun recordException(exception: Throwable) {
      recorded += exception
    }
  }

  private val repository = FakeExchangeRepository()
  private var vpn = PaEVpnCheckResult.OFF
  private val clicks = mutableListOf<PaEBlockedAction>()
  private val retryResults = mutableListOf<PaEBlockedRetryResult>()
  private val results = mutableListOf<Triple<Boolean, PaERewardType, String>>()
  private val exceptionHandler = RecordingExceptionHandler()
  private var idCount = 0
  private val pendingRedeems = PaEPendingRedeems(
    dataStore = InMemoryPreferencesDataStore(),
    nowMillis = { 0L },
    newRequestId = { "id-${++idCount}" },
  )

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `Retry after a network error reuses the request id`() = coScenario {
    m Given "a redeem whose answer was lost on the network, on the screen as Hilt builds it"
    val viewModel = ExchangeByEmailViewModel(
      exchangeUnitsUseCase = ExchangeUnitsUseCase(repository),
      exceptionHandler = exceptionHandler,
      walletUnitsRefresher = WalletUnitsRefresher(),
      pendingRedeems = pendingRedeems,
      savedStateHandle = SavedStateHandle(),
      deviceReport = PaEDeviceReport.None,
      walletCoreDataSource = WalletCoreDataSource(InMemoryPreferencesDataStore()),
      integrityTokens = PaEIntegrityTokens.None,
      analytics = silentPaEAnalytics(),
      vpnCheck = { PaEVpnCheckResult.OFF },
    )
    repository.results += Result.failure(IOException("offline"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user retries"
    viewModel.retry()

    m Then "the same request is sent with the same id"
    assertEquals(listOf("id-1", "id-1"), repository.calls.map { it.requestId })
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `Submitting the same redeem again after a failure reuses the request id`() = coScenario {
    m Given "a redeem that failed on the network"
    val viewModel = viewModel()
    repository.results += Result.failure(IOException("offline"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user submits the same email and reward again"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the id is the same"
    assertEquals(listOf("id-1", "id-1"), repository.calls.map { it.requestId })
  }

  @Test
  fun `A redeem after a success gets a new request id`() = coScenario {
    m Given "a redeem that succeeded"
    val viewModel = viewModel()
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)
    viewModel.resetState()

    m When "the user redeems again"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the second redeem has its own id"
    assertEquals(listOf("id-1", "id-2"), repository.calls.map { it.requestId })
  }

  @Test
  fun `Changing the email gets a new request id`() = coScenario {
    m Given "a redeem that failed on the network"
    val viewModel = viewModel()
    repository.results += Result.failure(IOException("offline"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user submits another email"
    viewModel.exchange("other@example.com", PaERewardType.ROBUX)

    m Then "the id is new: the old one belongs to the old email"
    assertEquals(listOf("id-1", "id-2"), repository.calls.map { it.requestId })
  }

  @Test
  fun `Changing the reward gets a new request id`() = coScenario {
    m Given "a redeem that failed on the network"
    val viewModel = viewModel()
    repository.results += Result.failure(IOException("offline"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user redeems another reward with the same email"
    viewModel.exchange(EMAIL, PaERewardType.DIAMONDS)

    m Then "the id is new"
    assertEquals(listOf("id-1", "id-2"), repository.calls.map { it.requestId })
    assertEquals(RedeemType.FREE_FIRE_DIAMOND, repository.calls.last().redeemType)
  }

  @Test
  fun `A request mismatch gets a new request id`() = coScenario {
    m Given "the backend saying the id was used with other data"
    val viewModel = viewModel()
    repository.results += Result.failure(httpError(409, "REDEEM_REQUEST_MISMATCH"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user retries"
    viewModel.retry()

    m Then "the retry, and only it, is sent with a new id"
    assertEquals(listOf("id-1", "id-2"), repository.calls.map { it.requestId })
  }

  @Test
  fun `A redeem limit gets a new request id`() = coScenario {
    m Given "the backend refusing the redeem until tomorrow"
    val viewModel = viewModel()
    repository.results += Result.failure(httpError(429, "REDEEM_LIMIT"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user redeems again later"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the refused redeem's id is not reused"
    assertEquals(listOf("id-1", "id-2"), repository.calls.map { it.requestId })
  }

  @Test
  fun `Too many attempts and a restricted account get a new request id`() = coScenario {
    m Given "the backend refusing for too many attempts, then for a restricted account"
    val viewModel = viewModel()
    repository.results += Result.failure(httpError(429, "TOO_MANY_ATTEMPTS"))
    repository.results += Result.failure(httpError(403, "ACCOUNT_RESTRICTED"))

    m When "the user redeems three times"
    repeat(3) { viewModel.exchange(EMAIL, PaERewardType.ROBUX) }

    m Then "each redeem after a refusal has a new id"
    assertEquals(listOf("id-1", "id-2", "id-3"), repository.calls.map { it.requestId })
  }

  // AND-1026: region, phone, update and the other limits are final; after an update, say, the
  // next redeem is a new one rather than the replay of a refused one.
  @Test
  fun `The final refusals get a new request id`() = coScenario {
    m Given "the backend refusing for region, phone, update and the other limits"
    val viewModel = viewModel()
    val refusals = listOf(
      httpError(403, "REGION_NOT_SUPPORTED"),
      httpError(403, "DEVICE_NOT_SUPPORTED"),
      httpError(426, "UPDATE_REQUIRED"),
      httpError(429, "INSTALL_LIMIT"),
      httpError(403, "SIGN_IN_BONUS_DEVICE_LIMIT"),
      httpError(403, "SIGN_IN_BONUS_NETWORK_LIMIT"),
    )
    refusals.forEach { repository.results += Result.failure(it) }

    m When "the user redeems after each refusal"
    repeat(refusals.size + 1) { viewModel.exchange(EMAIL, PaERewardType.ROBUX) }

    m Then "each redeem after a refusal has a new id"
    assertEquals((1..refusals.size + 1).map { "id-$it" }, repository.calls.map { it.requestId })
  }

  // AND-964: refused before anything was deducted; the backend marks that redeem FAILED. Its id
  // is done with, like a limit's, so the retry after the VPN is off is a new redeem.
  @Test
  fun `A VPN refusal shows its error, and the retry gets a new request id and goes through`() =
    coScenario {
      m Given "the backend refusing the redeem because the phone reports a VPN"
      val viewModel = viewModel()
      repository.results += Result.failure(httpError(403, "VPN_NOT_ALLOWED"))
      viewModel.exchange(EMAIL, PaERewardType.ROBUX)
      val refused = viewModel.uiState.value

      m When "the user turns the VPN off and taps Retry"
      viewModel.retry()

      m Then "the VPN error showed, then the same redeem went through with a new id"
      assertEquals(ExchangeEmailUiState.Error(ExchangeErrorKind.Vpn), refused)
      assertEquals(
        listOf(
          Call(EMAIL, RedeemType.ROBLOX_ROBUX, "id-1"),
          Call(EMAIL, RedeemType.ROBLOX_ROBUX, "id-2"),
        ),
        repository.calls
      )
      assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
    }

  // AND-1007 (T8): Try again on a VPN error checks the phone first. A redeem sent with the
  // VPN still on would be refused again and count toward the ten attempts an hour.
  @Test
  fun `Try again with the VPN still on sends no redeem`() = coScenario {
    m Given "a redeem refused for a VPN, and the phone still reporting one"
    vpn = PaEVpnCheckResult.STILL_ON
    val viewModel = viewModel()
    repository.results += Result.failure(httpError(403, "VPN_NOT_ALLOWED"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user taps Try again"
    viewModel.tryAgainVpn()

    m Then "nothing more is sent, the VPN error stays with its note"
    assertEquals(1, repository.calls.size)
    assertEquals(ExchangeEmailUiState.Error(ExchangeErrorKind.Vpn), viewModel.uiState.value)
    assertEquals(PaEVpnCheckResult.STILL_ON, viewModel.tryAgainState.value.lastResult)
    assertEquals(listOf(PaEBlockedRetryResult.STILL_BLOCKED), retryResults)
  }

  @Test
  fun `Try again with the VPN off sends the redeem again`() = coScenario {
    m Given "a redeem refused for a VPN, and the VPN now off"
    val viewModel = viewModel()
    repository.results += Result.failure(httpError(403, "VPN_NOT_ALLOWED"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user taps Try again"
    viewModel.tryAgainVpn()

    m Then "the redeem goes through, with one click and one cleared result"
    assertEquals(2, repository.calls.size)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
    assertEquals(listOf(PaEBlockedAction.TRY_AGAIN), clicks)
    assertEquals(listOf(PaEBlockedRetryResult.CLEARED), retryResults)
  }

  @Test
  fun `An unknown outcome, a redeem in progress or under review keep the request id`() =
    coScenario {
      m Given "the backend not knowing the outcome, then busy, then reviewing the redeem"
      val viewModel = viewModel()
      repository.results += Result.failure(httpError(504, "REDEEM_OUTCOME_UNKNOWN"))
      repository.results += Result.failure(httpError(409, "REDEEM_IN_PROGRESS"))
      repository.results += Result.failure(httpError(409, "REDEEM_UNDER_REVIEW"))

      m When "the user redeems the same reward four times"
      repeat(4) { viewModel.exchange(EMAIL, PaERewardType.ROBUX) }

      m Then "every request carries the first id"
      assertEquals(List(4) { "id-1" }, repository.calls.map { it.requestId })
    }

  @Test
  fun `A redeem whose answer was lost keeps its id after leaving the screen`() = coScenario {
    m Given "a redeem the server took but whose answer was lost"
    repository.results += Result.failure(IOException("timeout"))
    viewModel(SavedStateHandle()).exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user goes back, opens Redeem again and submits the same email"
    viewModel(SavedStateHandle()).exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the redeem is replayed with its first id, not redeemed twice"
    assertEquals(listOf("id-1", "id-1"), repository.calls.map { it.requestId })
  }

  @Test
  fun `The redeem to retry survives a recreated view model`() = coScenario {
    m Given "a redeem that failed on the network"
    val savedStateHandle = SavedStateHandle()
    repository.results += Result.failure(IOException("offline"))
    viewModel(savedStateHandle).exchange(EMAIL, PaERewardType.ROBUX)

    m When "the process dies and the screen comes back with its saved state to retry"
    viewModel(savedStateHandle).retry()

    m Then "the same redeem is sent again with the same id"
    assertEquals(List(2) { Call(EMAIL, RedeemType.ROBLOX_ROBUX, "id-1") }, repository.calls)
  }

  @Test
  fun `Retry with nothing to retry goes back to the form`() = coScenario {
    m Given "a screen that never sent a redeem"
    val viewModel = viewModel()

    m When "retry is called"
    viewModel.retry()

    m Then "nothing is sent and the form shows"
    assertEquals(emptyList<Call>(), repository.calls)
    assertEquals(ExchangeEmailUiState.Idle, viewModel.uiState.value)
  }

  @Test
  fun `Retry with an unknown saved reward goes back to the form`() = coScenario {
    m Given "saved state naming a reward this version does not know"
    val savedStateHandle = SavedStateHandle(
      mapOf("exchange_email" to EMAIL, "exchange_reward_type" to "GOLD")
    )
    val viewModel = viewModel(savedStateHandle)

    m When "retry is called"
    viewModel.retry()

    m Then "nothing is sent and the form shows"
    assertEquals(emptyList<Call>(), repository.calls)
    assertEquals(ExchangeEmailUiState.Idle, viewModel.uiState.value)
  }

  @Test
  fun `A second tap while loading sends one request`() = coScenario {
    m Given "a redeem waiting for its answer"
    val viewModel = viewModel()
    val answer = CompletableDeferred<Result<Unit>>()
    repository.pending = answer
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user taps again and retries before the answer"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)
    viewModel.retry()
    answer.complete(Result.success(Unit))

    m Then "only one request went out and the redeem succeeded"
    assertEquals(1, repository.calls.size)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `A redeem that went through shows success even if the balance refresh fails`() =
    coScenario {
      m Given "the units balance refresh failing"
      val failure = IllegalStateException("refresh failed")
      val viewModel = ExchangeByEmailViewModel(
        exchangeUnitsUseCase = ExchangeUnitsUseCase(repository),
        exceptionHandler = exceptionHandler,
        refreshWalletUnits = { throw failure },
        pendingRedeems = pendingRedeems,
        savedStateHandle = SavedStateHandle(),
        deviceReport = PaEDeviceReport.None,
        walletAddress = { WALLET },
        integrityTokens = PaEIntegrityTokens.None,
        vpnCheck = { PaEVpnCheckResult.OFF },
        exchangeResult = { _, _, _ -> },
      )

      m When "the redeem succeeds"
      viewModel.exchange(EMAIL, PaERewardType.ROBUX)

      m Then "the screen says so, the failure is reported and the id is done with"
      assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
      assertEquals(listOf<Throwable>(failure), exceptionHandler.recorded)
      assertEquals("id-2", pendingRedeems.idFor(EMAIL, PaERewardType.ROBUX))
    }

  @Test
  fun `Each refusal shows its own error`() = coScenario {
    m Given "the backend refusing a redeem with each of its codes"
    val expected = mapOf(
      httpError(429, "REDEEM_LIMIT") to ExchangeErrorKind.Limit,
      httpError(429, "TOO_MANY_ATTEMPTS") to ExchangeErrorKind.TooManyAttempts,
      httpError(504, "REDEEM_OUTCOME_UNKNOWN") to ExchangeErrorKind.BeingChecked,
      httpError(409, "REDEEM_UNDER_REVIEW") to ExchangeErrorKind.BeingChecked,
      httpError(403, "ACCOUNT_RESTRICTED") to ExchangeErrorKind.Restricted,
      httpError(403, "VPN_NOT_ALLOWED") to ExchangeErrorKind.Vpn,
      // AND-1026: final answers Retry cannot change.
      httpError(403, "REGION_NOT_SUPPORTED") to ExchangeErrorKind.Refused,
      httpError(403, "DEVICE_NOT_SUPPORTED") to ExchangeErrorKind.Refused,
      httpError(426, "UPDATE_REQUIRED") to ExchangeErrorKind.Refused,
      httpError(429, "INSTALL_LIMIT") to ExchangeErrorKind.Refused,
      httpError(403, "SIGN_IN_BONUS_DEVICE_LIMIT") to ExchangeErrorKind.Refused,
      httpError(403, "SIGN_IN_BONUS_NETWORK_LIMIT") to ExchangeErrorKind.Refused,
      // Retry can help these.
      httpError(409, "REDEEM_IN_PROGRESS") to ExchangeErrorKind.Generic,
      httpError(409, "REDEEM_REQUEST_MISMATCH") to ExchangeErrorKind.Generic,
      httpError(500, "REDEEM_LIMIT") to ExchangeErrorKind.Generic,
      IOException("offline") to ExchangeErrorKind.Generic,
    )

    m When "the user redeems once for each"
    val shown = expected.keys.map { failure ->
      repository.results += Result.failure(failure)
      viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }.uiState.value
    }

    m Then "each one shows the error of its kind, and only Generic and VPN offer Retry"
    assertEquals(
      expected.values.toList(),
      shown.map { (it as ExchangeEmailUiState.Error).kind },
    )
    assertEquals(
      setOf(ExchangeErrorKind.Generic, ExchangeErrorKind.Vpn),
      ExchangeErrorKind.entries.filter { it.canRetry }.toSet(),
    )
  }

  @Test
  fun `An error carries the refusal's code, and none when there was no refusal`() =
    coScenario {
      m Given "a redeem refused for the region, one being checked, and one offline"
      val failures = listOf(
        httpError(403, "REGION_NOT_SUPPORTED"),
        httpError(409, "REDEEM_UNDER_REVIEW"),
        IOException("offline"),
      )

      m When "the user redeems once for each"
      val codes = failures.map { failure ->
        repository.results += Result.failure(failure)
        (viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }.uiState.value
          as ExchangeEmailUiState.Error).code
      }

      m Then "the screen knows which refusal to explain (AND-1026)"
      assertEquals(
        listOf(PaERefusalCode.REGION_NOT_SUPPORTED, PaERefusalCode.REDEEM_UNDER_REVIEW, null),
        codes
      )
    }

  @Test
  fun `The limits carry when they end and the other errors do not`() = coScenario {
    m Given "refusals that all say when to try again"
    val retryAt = "2026-12-01T14:30:00Z"
    val failures = listOf(
      httpError(429, "REDEEM_LIMIT", retryAt),
      httpError(429, "TOO_MANY_ATTEMPTS", retryAt),
      httpError(409, "REDEEM_UNDER_REVIEW", retryAt),
      httpError(403, "ACCOUNT_RESTRICTED", retryAt),
      httpError(409, "REDEEM_IN_PROGRESS", retryAt),
    )

    m When "the user redeems once for each"
    val shown = failures.map { failure ->
      repository.results += Result.failure(failure)
      viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }.uiState.value
    }

    m Then "only the redeem limit and too many attempts keep the time"
    val end = Instant.parse(retryAt)
    assertEquals(
      listOf(
        ExchangeEmailUiState.Error(ExchangeErrorKind.Limit, end),
        ExchangeEmailUiState.Error(ExchangeErrorKind.TooManyAttempts, end),
        ExchangeEmailUiState.Error(
          ExchangeErrorKind.BeingChecked,
          null,
          PaERefusalCode.REDEEM_UNDER_REVIEW,
        ),
        ExchangeEmailUiState.Error(ExchangeErrorKind.Restricted, null),
        ExchangeEmailUiState.Error(ExchangeErrorKind.Generic, null),
      ),
      shown
    )
  }

  // AND-982
  @Test
  fun `The first-redeem wait shows its own error, with when it ends`() = coScenario {
    m Given "a redeem refused because the 24h wait after the first reward is not over"
    val retryAt = "2026-12-15T14:05:00Z"
    repository.results +=
      Result.failure(httpError(429, "REDEEM_LIMIT", retryAt, reason = "FIRST_REDEEM_WAIT"))

    m When "the user redeems"
    val viewModel = viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }

    m Then "it is the first-redeem wait, not the redeem limit"
    assertEquals(
      ExchangeEmailUiState.Error(ExchangeErrorKind.FirstRedeemWait, Instant.parse(retryAt)),
      viewModel.uiState.value
    )
  }

  @Test
  fun `A first-redeem wait without an end is still that wait, and leaving it shows the form`() =
    coScenario {
      m Given "a first-redeem wait the backend gave no end for"
      repository.results +=
        Result.failure(httpError(429, "REDEEM_LIMIT", reason = "FIRST_REDEEM_WAIT"))
      val viewModel = viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }
      val refused = viewModel.uiState.value

      m When "the wait is over"
      viewModel.resetState()

      m Then "it was the wait with no end, and the form is back"
      assertEquals(ExchangeEmailUiState.Error(ExchangeErrorKind.FirstRedeemWait, null), refused)
      assertEquals(ExchangeEmailUiState.Idle, viewModel.uiState.value)
    }

  @Test
  fun `A redeem limit with another reason or none is still the redeem limit`() = coScenario {
    m Given "redeem limits with no reason, and with one this app does not know"
    val retryAt = "2026-12-15T14:05:00Z"
    val failures = listOf(
      httpError(429, "REDEEM_LIMIT", retryAt),
      httpError(429, "REDEEM_LIMIT", retryAt, reason = "SOMETHING_NEW"),
    )

    m When "the user redeems once for each"
    val shown = failures.map { failure ->
      repository.results += Result.failure(failure)
      viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }.uiState.value
    }

    m Then "both show the redeem limit as before"
    val limit = ExchangeEmailUiState.Error(ExchangeErrorKind.Limit, Instant.parse(retryAt))
    assertEquals(listOf(limit, limit), shown)
  }

  @Test
  fun `The first-redeem wait is only a redeem limit's reason`() = coScenario {
    m Given "too many attempts carrying the first-redeem wait reason"
    repository.results += Result.failure(
      httpError(429, "TOO_MANY_ATTEMPTS", "2026-12-15T14:05:00Z", reason = "FIRST_REDEEM_WAIT")
    )

    m When "the user redeems"
    val viewModel = viewModel().apply { exchange(EMAIL, PaERewardType.ROBUX) }

    m Then "it is still too many attempts"
    assertEquals(
      ExchangeErrorKind.TooManyAttempts,
      (viewModel.uiState.value as ExchangeEmailUiState.Error).kind
    )
  }

  @Test
  fun `A first-redeem wait gets a new request id`() = coScenario {
    m Given "a redeem refused by the first-redeem wait, then one that goes through"
    repository.results += Result.failure(
      httpError(429, "REDEEM_LIMIT", "2026-12-15T14:05:00Z", reason = "FIRST_REDEEM_WAIT")
    )
    val viewModel = viewModel()

    m When "the user redeems twice"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the second is a new redeem"
    assertEquals(2, repository.calls.map { it.requestId }.distinct().size)
  }

  @Test
  fun `Only the generic and the VPN errors can be retried`() = coScenario {
    m Given "every kind of redeem error"
    val kinds = ExchangeErrorKind.entries

    m When "the screen asks which of them offer Retry"
    val retryable = kinds.filter { it.canRetry }

    m Then "only those do: the VPN goes once turned off, retrying the others cannot help"
    assertEquals(listOf(ExchangeErrorKind.Generic, ExchangeErrorKind.Vpn), retryable)
  }

  @Test
  fun `Refusals are not reported and real failures are`() = coScenario {
    m Given "the backend refusing a redeem, then for a VPN, then the network failing"
    val viewModel = viewModel()
    val failure = IOException("offline")
    repository.results += Result.failure(httpError(504, "REDEEM_OUTCOME_UNKNOWN"))
    repository.results += Result.failure(httpError(403, "VPN_NOT_ALLOWED"))
    repository.results += Result.failure(failure)

    m When "the user redeems three times"
    repeat(3) { viewModel.exchange(EMAIL, PaERewardType.ROBUX) }

    m Then "only the network failure goes to Crashlytics"
    assertEquals(listOf<Throwable>(failure), exceptionHandler.recorded)
  }

  @Test
  fun `The device report goes with the redeem`() = coScenario {
    m Given "a user about to redeem"
    var reports = 0
    val viewModel = viewModel(deviceReport = { reports++ })

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the report was asked for once, and the redeem went through"
    assertEquals(1, reports)
    assertEquals(1, repository.calls.size)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `A redeem does not wait for a device report that hangs`() = coScenario {
    m Given "a device report that never comes back"
    val viewModel = viewModel(deviceReport = { CompletableDeferred<Unit>().await() })

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the redeem went through all the same"
    assertEquals(1, repository.calls.size)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `A redeem goes on when the device report throws`() = coScenario {
    m Given "a device report that breaks its promise never to throw"
    val viewModel = viewModel(deviceReport = { throw IllegalStateException("boom") })

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the redeem went through all the same"
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  // ------------------------------------------------------------------- integrity (AND-961)


  private val tokens = FakeIntegrityTokens()
  private var wallet: String? = WALLET

  @Test
  fun `Every redeem carries a token for its own request id`() = coScenario {
    m Given "a signed-in user"
    val viewModel = viewModel(integrityTokens = tokens)

    m When "the user redeems twice"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)
    viewModel.resetState()
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "each redeem asked Google with its own redeem hash and carried that token"
    assertEquals(
      listOf(redeemRequestHash(WALLET, "id-1"), redeemRequestHash(WALLET, "id-2")),
      tokens.asked
    )
    assertEquals(
      listOf(PaEIntegrityToken("token-1", APP), PaEIntegrityToken("token-2", APP)),
      repository.integrities
    )
  }

  @Test
  fun `A retry asks Google for a new token for the same request id`() = coScenario {
    m Given "a redeem whose answer was lost on the network"
    val viewModel = viewModel(integrityTokens = tokens)
    repository.results += Result.failure(IOException("offline"))
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m When "the user retries"
    viewModel.retry()

    m Then "the retry carries a new token, never the first one again, bound to the same id"
    assertEquals(List(2) { redeemRequestHash(WALLET, "id-1") }, tokens.asked)
    assertNotEquals(repository.integrities[0], repository.integrities[1])
    assertEquals(
      listOf(PaEIntegrityToken("token-1", APP), PaEIntegrityToken("token-2", APP)),
      repository.integrities
    )
  }

  @Test
  fun `Without a token the redeem goes out without one and succeeds`() = coScenario {
    m Given "Google giving no token"
    tokens.answers = false
    val viewModel = viewModel(integrityTokens = tokens)

    m When "the user redeems"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "the redeem went through without a token"
    assertEquals(listOf<PaEIntegrityToken?>(null), repository.integrities)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `Signed out the redeem asks Google nothing`() = coScenario {
    m Given "no wallet signed in"
    wallet = null
    val viewModel = viewModel(integrityTokens = tokens)

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "Google was not asked and the redeem went without a token"
    assertEquals(emptyList<String>(), tokens.asked)
    assertEquals(listOf<PaEIntegrityToken?>(null), repository.integrities)
  }

  @Test
  fun `A token for an account that signed out meanwhile is not sent`() = coScenario {
    m Given "Google answering while the user switches to another account"
    tokens.beforeAnswer = { wallet = "0x2222222222222222222222222222222222222222" }
    val viewModel = viewModel(integrityTokens = tokens)

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "it went without the token, which belongs to the first account"
    assertEquals(listOf<PaEIntegrityToken?>(null), repository.integrities)
  }

  @Test
  fun `A token source that throws does not stop the redeem`() = coScenario {
    m Given "a token source that breaks its promise never to throw"
    tokens.failure = IllegalStateException("boom")
    val viewModel = viewModel(integrityTokens = tokens)

    m When "the redeem is sent"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "it went without a token and succeeded"
    assertEquals(listOf<PaEIntegrityToken?>(null), repository.integrities)
    assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
  }

  @Test
  fun `A token request that hangs delays the redeem by 10 seconds at most`() =
    coScenario { scope ->
      m Given "Google never answering"
      val viewModel = viewModel(
        integrityTokens = hangingIntegrityTokens { scope.currentTime }
      )

      m When "the user redeems, and 10 seconds pass"
      viewModel.exchange(EMAIL, PaERewardType.ROBUX)
      scope.advanceTimeBy(9_999)
      val justBefore = repository.calls.size to viewModel.uiState.value
      scope.advanceTimeBy(1)
      scope.runCurrent()

      m Then "nothing was sent before 10 seconds; at 10 the redeem went, without a token"
      assertEquals(0 to ExchangeEmailUiState.Loading, justBefore)
      assertEquals(listOf<PaEIntegrityToken?>(null), repository.integrities)
      assertEquals(ExchangeEmailUiState.Success, viewModel.uiState.value)
    }

  // ------------------------------------------------- AND-1003: the result, from the view model

  @Test
  fun `Every redeem that ends tells its result once, with its code`() = coScenario {
    m Given "a backend that answers a success, a refusal, an HTTP error, then a network error"
    repository.results += Result.success(Unit)
    repository.results += Result.failure(httpError(429, "REDEEM_LIMIT"))
    repository.results += Result.failure(httpError(500, "REDEEM_LIMIT"))
    repository.results += Result.failure(IOException("offline"))

    m When "the user redeems four times"
    repeat(4) {
      viewModel().exchange(EMAIL, PaERewardType.ROBUX)
    }

    m Then "each redeem tells one result, with the code of how it ended"
    assertEquals(
      listOf(
        Triple(true, PaERewardType.ROBUX, "none"),
        Triple(false, PaERewardType.ROBUX, "redeem_limit"),
        Triple(false, PaERewardType.ROBUX, "http"),
        Triple(false, PaERewardType.ROBUX, "network"),
      ),
      results,
    )
  }

  @Test
  fun `A redeem whose id cannot be kept tells a failure of another kind`() = coScenario {
    m Given "preferences that cannot be written"
    val brokenRedeems = PaEPendingRedeems(
      dataStore = InMemoryPreferencesDataStore(),
      nowMillis = { 0L },
      newRequestId = { throw IOException("disk full") },
    )
    val viewModel = ExchangeByEmailViewModel(
      exchangeUnitsUseCase = ExchangeUnitsUseCase(repository),
      exceptionHandler = exceptionHandler,
      refreshWalletUnits = {},
      pendingRedeems = brokenRedeems,
      savedStateHandle = SavedStateHandle(),
      deviceReport = PaEDeviceReport.None,
      walletAddress = { wallet },
      integrityTokens = PaEIntegrityTokens.None,
      vpnCheck = { PaEVpnCheckResult.OFF },
      exchangeResult = ::recordResult,
    )

    m When "the user redeems"
    viewModel.exchange(EMAIL, PaERewardType.ROBUX)

    m Then "nothing was sent, and one failure is told as other"
    assertEquals(0, repository.calls.size)
    assertEquals(listOf(Triple(false, PaERewardType.ROBUX, "other")), results)
  }

  private fun recordResult(success: Boolean, rewardType: PaERewardType, code: String) {
    results += Triple(success, rewardType, code)
  }

  private fun viewModel(
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    deviceReport: PaEDeviceReport = PaEDeviceReport.None,
    integrityTokens: PaEIntegrityTokens = PaEIntegrityTokens.None,
  ) =
    ExchangeByEmailViewModel(
      exchangeUnitsUseCase = ExchangeUnitsUseCase(repository),
      exceptionHandler = exceptionHandler,
      refreshWalletUnits = {},
      pendingRedeems = pendingRedeems,
      savedStateHandle = savedStateHandle,
      deviceReport = deviceReport,
      walletAddress = { wallet },
      integrityTokens = integrityTokens,
      exchangeResult = ::recordResult,
      vpnCheck = { vpn },
      blockedClicked = { _, _, action -> clicks += action },
      blockedRetryEnded = { _, _, result -> retryResults += result },
    )

  private fun httpError(
    status: Int,
    code: String,
    retryAt: String? = null,
    reason: String? = null,
  ): HttpException {
    val fields = listOfNotNull(
      """"code":"$code"""",
      retryAt?.let { """"retry_at":"$it"""" },
      reason?.let { """"reason":"$it"""" },
    )
    return HttpException(
      Response.error<Any>(
        status,
        """{"detail":{${fields.joinToString(",")}}}"""
          .toResponseBody("application/json".toMediaType())
      )
    )
  }

  private companion object {
    const val EMAIL = "user@example.com"
    const val WALLET = "0xAbCdEf0123456789abcdef0123456789ABCDEF01"
    const val APP = "cm.aptoide.pt.dev"
  }
}
