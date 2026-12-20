package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.credentials.CredentialManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatus
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusRepository
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.authorization.data.WalletAuthRepository
import cm.aptoide.pt.wallet.authorization.domain.UserWalletData
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstalls
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingRedeems
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import com.aptoide.android.aptoidegames.play_and_earn.data.UserAccountPreferencesRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.RecordingPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.FakeEventsRepository
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.RewardState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInRewardRepository
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.signInRewardRepository
import com.google.android.gms.auth.api.identity.AuthorizationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.lang.reflect.Proxy

// AND-950: refusals belong to the account; signing out forgets them. So does the pending
// redeem (AND-952) and a refused sign-in bonus (AND-953).
@OptIn(ExperimentalCoroutinesApi::class)
internal class GoogleSignInViewModelRefusalsTest {

  private val emptyDataStore = object : DataStore<Preferences> {
    override val data: Flow<Preferences> = flowOf(emptyPreferences())
    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = transform(emptyPreferences())
  }

  // Every call (clearCredentialState included) completes at once with Unit.
  private val credentialManager = Proxy.newProxyInstance(
    CredentialManager::class.java.classLoader,
    arrayOf(CredentialManager::class.java)
  ) { _, _, _ -> Unit } as CredentialManager

  private val recordedAnalytics = RecordingPaEAnalytics()

  private var authorization = Result.failure<UserWalletData>(UnsupportedOperationException())
  private var onClearWallet: () -> Unit = {}

  private val walletAuthRepository = object : WalletAuthRepository {
    override suspend fun authorizeGoogleUser(token: String) = authorization

    override suspend fun refreshUserWallet(refreshToken: String) =
      Result.failure<UserWalletData>(UnsupportedOperationException())

    override suspend fun clearAuthorizationData() = onClearWallet()
  }

  private val refusals = PaESessionRefusals()
  private val pendingRedeems = PaEPendingRedeems(
    dataStore = InMemoryPreferencesDataStore(),
    nowMillis = { 0L },
    newRequestId = { "id-${++idCount}" },
  )
  private var idCount = 0
  private val installFacts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { 0L })
  private val pendingInstalls = PaEPendingInstalls(
    dataStore = InMemoryPreferencesDataStore(),
    nowMillis = { 0L },
    newClickId = { "click-1" },
  )
  private val signInBonusRefusal = PaESignInBonusRefusal(
    dataStore = InMemoryPreferencesDataStore(),
    nowMillis = { 0L },
  )
  private val bonusEvents = FakeEventsRepository()
  private val integrityDays = PaEIntegrityDays(InMemoryPreferencesDataStore(), nowMillis = { 0L })
  private val restrictedRefusals = MutableSharedFlow<PaERefusal>(extraBufferCapacity = 1)

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `Signing out forgets the refusals`() = coScenario { scope ->
    m Given "a restricted account and a game refused for the region"
    refusals.record(GAME, PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED))
    refusals.record(OTHER_GAME, PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "no Rewards tab shows a refusal and nothing blocks the next account"
    assertNull(refusals.observe(GAME).first())
    assertNull(refusals.observe(OTHER_GAME).first())
    assertNull(refusals.blockingRefusalOf(GAME))
  }

  @Test
  fun `Signing out forgets the pending redeem`() = coScenario { scope ->
    m Given "a redeem whose answer is not final yet"
    pendingRedeems.idFor(EMAIL, PaERewardType.ROBUX)
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "the same redeem by the next account is a new one (AND-952)"
    assertEquals("id-2", pendingRedeems.idFor(EMAIL, PaERewardType.ROBUX))
  }

  @Test
  fun `Signing out forgets what the analytics kept of the installs`() = coScenario { scope ->
    m Given "an install the analytics keep, with the account's wallet address"
    installFacts.started(GAME, owner = "0xWallet", fromPaEView = true)
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "nothing of it is kept (AND-1000)"
    assertEquals(null, installFacts.get(GAME, "0xWallet"))
  }

  @Test
  fun `Signing out forgets the pending installs`() = coScenario { scope ->
    m Given "an install whose report is still due"
    pendingInstalls.startOrReuse(GAME, owner = "0xWallet")
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "its click is not reported for the next account (AND-954)"
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `Signing in forgets the pending installs`() = coScenario { scope ->
    m Given "an install whose report is still due, and another account about to sign in"
    pendingInstalls.startOrReuse(GAME, owner = "0xWallet")
    authorization = Result.success(UserWalletData("0xother", "token", EMAIL))
    val viewModel = scope.viewModel()

    m When "the other account signs in"
    viewModel.handleAuthorizationResult(
      AuthorizationResult("code", null, null, emptyList(), null, null)
    )

    m Then "the last account's click is not reported for the new one (AND-954)"
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `Signing out forgets the day's integrity token`() = coScenario { scope ->
    m Given "an account whose session carried an accepted token today"
    integrityDays.record("0xWallet", integrityDays.today())
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "the day is forgotten (AND-961)"
    assertFalse(integrityDays.hasToken("0xWallet", integrityDays.today()))
  }

  @Test
  fun `Signing in forgets the day's integrity token`() = coScenario { scope ->
    m Given "a day's token recorded, and another account about to sign in"
    integrityDays.record("0xWallet", integrityDays.today())
    authorization = Result.success(UserWalletData("0xother", "token", EMAIL))
    val viewModel = scope.viewModel()

    m When "the other account signs in"
    viewModel.handleAuthorizationResult(
      AuthorizationResult("code", null, null, emptyList(), null, null)
    )

    m Then "the day is forgotten (AND-961)"
    assertFalse(integrityDays.hasToken("0xWallet", integrityDays.today()))
  }

  @Test
  fun `Signing out forgets the refused sign-in bonus`() = coScenario { scope ->
    m Given "a sign-in bonus the backend refused for this account"
    val rewards = scope.signInRewardRepository(bonusEvents, signInBonusRefusal)
    bonusEvents.results += Result.failure(
      PaERefusalException(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
    )
    rewards.claimReward((rewards.rewardState.value as RewardState.Unclaimed).reward)
    val viewModel = scope.viewModel(rewards)

    m When "the user signs out"
    viewModel.signOut()

    m Then "the bonus is offered to the next account (AND-953)"
    assertFalse(signInBonusRefusal.isRefused())
    assertTrue(rewards.rewardState.value is RewardState.Unclaimed)
  }

  @Test
  fun `Signing out forgets the account restriction`() = coScenario { scope ->
    m Given "an account restricted for fraud"
    val restriction = scope.accountRestriction()
    restrictedRefusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
    val viewModel = scope.viewModel(restriction = restriction)

    m When "the user signs out"
    viewModel.signOut()

    m Then "nothing is known about the next account (AND-951)"
    assertEquals(PaEAccountRestrictionState.UNKNOWN, restriction.state.value)
  }

  @Test
  fun `Signing out forgets the restriction only once the wallet is cleared`() =
    coScenario { scope ->
      m Given "an account restricted for fraud"
      val restriction = scope.accountRestriction()
      restrictedRefusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
      var stateWhileClearing: PaEAccountRestrictionState? = null
      onClearWallet = { stateWhileClearing = restriction.state.value }
      val viewModel = scope.viewModel(restriction = restriction)

      m When "the user signs out"
      viewModel.signOut()

      m Then "the restriction still held while the wallet was cleared, and is gone after"
      assertEquals(PaEAccountRestrictionState.RESTRICTED, stateWhileClearing)
      assertEquals(PaEAccountRestrictionState.UNKNOWN, restriction.state.value)
    }

  @Test
  fun `Signing in forgets the account restriction`() = coScenario { scope ->
    m Given "an account restricted for fraud, and another account about to sign in"
    val restriction = scope.accountRestriction()
    restrictedRefusals.emit(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))
    authorization = Result.success(UserWalletData("0xother", "token", EMAIL))
    val viewModel = scope.viewModel(restriction = restriction)

    m When "the other account signs in"
    viewModel.handleAuthorizationResult(
      AuthorizationResult("code", null, null, emptyList(), null, null)
    )

    m Then "nothing is known about the new account (AND-951)"
    assertEquals(PaEAccountRestrictionState.UNKNOWN, restriction.state.value)
  }

  // ------------------------------- AND-1003: the attempts' rule is PaESignInAttemptsTest's

  private val signInResults get() = recordedAnalytics.named("pae_signin_result")

  @Test
  fun `Results with no attempt in progress are not told`() = coScenario { scope ->
    m Given "a screen where no sign-in was started"
    val viewModel = scope.viewModel()

    m When "a stray authorization error and a declined consent arrive"
    viewModel.handleAuthError()
    viewModel.handleAuthDeclined()

    m Then "nothing is told"
    assertEquals(emptyList<Map<String, Any?>?>(), signInResults)
  }

  private fun TestScope.accountRestriction() = PaEAccountRestriction(
    accountStatus = object : PaEAccountStatusRepository {
      // Cannot tell: a refusal's word stands.
      override suspend fun getStatus() = PaEAccountStatus.UNKNOWN
    },
    isSignedIn = { true },
    refusals = restrictedRefusals,
    nowMillis = { 0L },
    scope = CoroutineScope(
      backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)
    ),
  )

  private fun TestScope.viewModel(
    rewards: SignInRewardRepository = signInRewardRepository(bonusEvents, signInBonusRefusal),
    restriction: PaEAccountRestriction = accountRestriction(),
  ) = GoogleSignInViewModel(
    credentialManager = credentialManager,
    userAuthRepository = walletAuthRepository,
    userAccountPreferencesRepository = UserAccountPreferencesRepository(emptyDataStore),
    exceptionHandler = object : ExceptionHandler {
      override fun recordException(exception: Throwable) = Unit
    },
    paESessionRefusals = refusals,
    pendingRedeems = pendingRedeems,
    pendingInstalls = pendingInstalls,
    installFacts = installFacts,
    signInRewardRepository = rewards,
    accountRestriction = restriction,
    integrityDays = integrityDays,
    paeAnalytics = recordedAnalytics.analytics,
  )

  private companion object {
    const val GAME = "com.game"
    const val OTHER_GAME = "com.other.game"
    const val EMAIL = "user@example.com"
  }
}
