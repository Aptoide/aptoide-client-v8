package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatus
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusAnswer
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusRepository
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.wallet.authorization.data.WalletAuthRepository
import cm.aptoide.pt.wallet.authorization.domain.UserWalletData
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstalls
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingRedeems
import com.aptoide.android.aptoidegames.play_and_earn.data.PaESignInBonusRefusal
import com.aptoide.android.aptoidegames.play_and_earn.data.UserAccountPreferencesRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInReason
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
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
import kotlinx.coroutines.awaitCancellation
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
  private val recordedCrashes = mutableListOf<Throwable>()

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

  // One store for both, as in the app: clearing the pending installs must leave the records.
  private val installsDataStore = InMemoryPreferencesDataStore()
  private val installFacts = PaEInstallFacts(installsDataStore, nowMillis = { 0L })
  private val pendingInstalls = PaEPendingInstalls(
    dataStore = installsDataStore,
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
  fun `Signing out keeps the install records, not the pending ones`() = coScenario { scope ->
    m Given "an install on record, whose report is still due"
    val record = installFacts.started(GAME, owner = "0xWallet", fromPaEView = true).fact
    pendingInstalls.startOrReuse(GAME, owner = "0xWallet")
    val viewModel = scope.viewModel()

    m When "the user signs out"
    viewModel.signOut()

    m Then "the account finds its install when it signs in again (AND-1032)"
    assertEquals(record, installFacts.get(GAME, "0xWallet"))
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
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

  // ---------------------------------------------- AND-1003: one result per sign-in attempt

  private val signInResults get() = recordedAnalytics.named("pae_signin_result")

  // The account picker as a test stands in for it: it never answers (the user is past it), or
  // it fails with the given error.
  private val pickerOpen: suspend (Context) -> PickedGoogleAccount = { awaitCancellation() }

  private fun pickerFailing(error: Throwable): suspend (Context) -> PickedGoogleAccount =
    { throw error }

  // AND-1009: the user picked an account; the sign-in waits for Google's consent.
  private val pickerPicked: suspend (Context) -> PickedGoogleAccount =
    { PickedGoogleAccount(displayName = "User", profilePictureUri = null) }

  private fun authorized(code: String? = "code") =
    AuthorizationResult(code, null, null, emptyList(), null, null)

  @Test
  fun `A sign-in that succeeds tells one success, with where it started`() = coScenario { scope ->
    m Given "a sign-in started from the bonus offer, past the account picker"
    authorization = Result.success(UserWalletData("0xWallet", "token", EMAIL))
    val viewModel = scope.viewModel(pickCredential = pickerOpen)
    viewModel.signIn(ContextWrapper(null), PaESignInSource.REWARD)

    m When "Google authorizes it, and the answer is handled twice"
    viewModel.handleAuthorizationResult(authorized())
    viewModel.handleAuthorizationResult(authorized())

    m Then "one success is told, from the reward source"
    assertEquals(listOf(mapOf("result" to "success", "source" to "reward")), signInResults)
  }

  @Test
  fun `Each way past the picker tells its own result`() = coScenario { scope ->
    m Given "four sign-ins, each past the account picker, that end in four ways"
    val ends = listOf<Pair<String, (GoogleSignInViewModel) -> Unit>>(
      "consent" to { it.onAuthorizationCancelled() },
      "authorization" to { it.handleAuthError() },
      "authorization" to { it.handleAuthorizationResult(authorized(code = null)) },
      "network" to {
        authorization = Result.failure(java.io.IOException("offline"))
        it.handleAuthorizationResult(authorized())
      },
    )

    m When "each ends"
    ends.forEach { (_, end) ->
      val viewModel = scope.viewModel(pickCredential = pickerOpen)
      viewModel.signIn(ContextWrapper(null), PaESignInSource.INSTALL)
      end(viewModel)
    }

    m Then "each told one result with its step; only the closed consent is a cancel"
    assertEquals(
      listOf(
        mapOf("result" to "cancelled", "reason" to "consent", "source" to "install"),
        mapOf("result" to "failed", "reason" to "authorization", "source" to "install"),
        mapOf("result" to "failed", "reason" to "authorization", "source" to "install"),
        mapOf("result" to "failed", "reason" to "network", "source" to "install"),
      ),
      signInResults,
    )
  }

  @Test
  fun `A backend that refuses the authorization tells one backend failure`() =
    coScenario { scope ->
      m Given "a sign-in from the account screen that our backend does not accept"
      authorization = Result.failure(IllegalStateException("HTTP 500"))
      val viewModel = scope.viewModel(pickCredential = pickerOpen)
      viewModel.signIn(ContextWrapper(null), PaESignInSource.ACCOUNT)

      m When "Google authorizes it"
      viewModel.handleAuthorizationResult(authorized())

      m Then "one backend failure is told, and the screen shows the error"
      assertEquals(
        listOf(mapOf("result" to "failed", "reason" to "backend", "source" to "account")),
        signInResults,
      )
      assertTrue(viewModel.uiState.value is GoogleSignInUiState.Error)
    }

  @Test
  fun `A closed account picker tells one cancel, and the screen is as before`() =
    coScenario { scope ->
      m Given "a sign-in whose account picker the user closes"
      val viewModel = scope.viewModel(
        pickCredential = pickerFailing(GetCredentialCancellationException("closed"))
      )

      m When "the user starts it"
      viewModel.signIn(ContextWrapper(null), PaESignInSource.REWARD)

      m Then "one cancel at the picker is told, and the screen is back to its start (AND-1009)"
      assertEquals(
        listOf(mapOf("result" to "cancelled", "reason" to "picker", "source" to "reward")),
        signInResults,
      )
      assertEquals(GoogleSignInUiState.Idle, viewModel.uiState.value)
    }

  @Test
  fun `A phone with no Google account tells one failure per attempt`() = coScenario { scope ->
    m Given "a phone with no Google account"
    val viewModel = scope.viewModel(pickCredential = pickerFailing(NoCredentialException("none")))

    m When "the user tries twice, and a late authorization error arrives"
    viewModel.signIn(ContextWrapper(null), PaESignInSource.ACCOUNT)
    viewModel.signIn(ContextWrapper(null), PaESignInSource.ACCOUNT)
    viewModel.handleAuthError()

    m Then "each attempt told one failure, and the late error nothing"
    assertEquals(
      List(2) { mapOf("result" to "failed", "reason" to "no_account", "source" to "account") },
      signInResults,
    )
  }

  @Test
  fun `Results with no attempt in progress are not told`() = coScenario { scope ->
    m Given "a screen where no sign-in was started"
    val viewModel = scope.viewModel()

    m When "a stray authorization error and a declined consent arrive"
    viewModel.handleAuthError()
    viewModel.onAuthorizationCancelled()

    m Then "nothing is told"
    assertEquals(emptyList<Map<String, Any?>?>(), signInResults)
  }

  // ----------------------------------- AND-1009: every way a sign-in ends leaves a clear state

  @Test
  fun `A closed account picker is not recorded as a crash`() = coScenario { scope ->
    m Given "a sign-in whose account picker the user closes"
    val viewModel = scope.viewModel(
      pickCredential = pickerFailing(GetCredentialCancellationException("closed"))
    )

    m When "the user starts it"
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m Then "the screen is back to its start and nothing is recorded"
    assertEquals(GoogleSignInUiState.Idle, viewModel.uiState.value)
    assertEquals(emptyList<Throwable>(), recordedCrashes)
  }

  @Test
  fun `A phone with no Google account says so, and is not a crash`() = coScenario { scope ->
    m Given "a phone with no Google account"
    val viewModel = scope.viewModel(pickCredential = pickerFailing(NoCredentialException("none")))

    m When "the user starts a sign-in"
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m Then "the screen shows the no-account error, nothing is recorded"
    assertEquals(GoogleSignInUiState.Error(PaESignInReason.NO_ACCOUNT), viewModel.uiState.value)
    assertEquals(emptyList<Throwable>(), recordedCrashes)
  }

  @Test
  fun `Any other picker failure, a wrong credential included, is an error`() =
    coScenario { scope ->
      m Given "a picker that fails, and one that gives a credential that is not Google's"
      val failures = listOf(
        IllegalStateException("picker broke"),
        NotAGoogleCredentialException("password"),
      )

      m When "a sign-in is started with each"
      val states = failures.map { error ->
        val viewModel = scope.viewModel(pickCredential = pickerFailing(error))
        viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)
        viewModel.uiState.value
      }

      m Then "each ends in the credential error, told once, and recorded"
      assertEquals(List(2) { GoogleSignInUiState.Error(PaESignInReason.CREDENTIAL) }, states)
      assertEquals(
        List(2) { mapOf("result" to "failed", "reason" to "credential", "source" to "hub") },
        signInResults,
      )
      assertEquals(failures, recordedCrashes)
    }

  @Test
  fun `A consent the user closes takes the screen back to its start`() = coScenario { scope ->
    m Given "a sign-in waiting for Google's consent"
    val viewModel = scope.viewModel(pickCredential = pickerPicked)
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)
    assertTrue(viewModel.uiState.value is GoogleSignInUiState.HandleAuthorization)

    m When "the user closes the consent sheet"
    viewModel.handleConsentResult(Activity.RESULT_CANCELED) { error("not read") }

    m Then "no spinner and no error, and one cancel at the consent is told"
    assertEquals(GoogleSignInUiState.Idle, viewModel.uiState.value)
    assertEquals(
      listOf(mapOf("result" to "cancelled", "reason" to "consent", "source" to "hub")),
      signInResults,
    )
  }

  @Test
  fun `A consent given goes on to our backend`() = coScenario { scope ->
    m Given "a sign-in waiting for Google's consent, and a backend that accepts it"
    authorization = Result.success(UserWalletData("0xWallet", "token", EMAIL))
    val viewModel = scope.viewModel(pickCredential = pickerPicked)
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m When "the user consents"
    viewModel.handleConsentResult(Activity.RESULT_OK) { authorized() }

    m Then "the sign-in succeeds, told once"
    assertEquals(GoogleSignInUiState.Success, viewModel.uiState.value)
    assertEquals(listOf(mapOf("result" to "success", "source" to "hub")), signInResults)
  }

  @Test
  fun `Any other consent result, or one that cannot be read, is an error`() =
    coScenario { scope ->
      m Given "a consent that answers an unknown code, and one whose result cannot be read"
      val ends = listOf<(GoogleSignInViewModel) -> Unit>(
        { it.handleConsentResult(UNKNOWN_RESULT_CODE) { error("not read") } },
        { it.handleConsentResult(Activity.RESULT_OK) { throw IllegalStateException("bad") } },
      )

      m When "each sign-in ends"
      val states = ends.map { end ->
        val viewModel = scope.viewModel(pickCredential = pickerPicked)
        viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)
        end(viewModel)
        viewModel.uiState.value
      }

      m Then "both show the authorization error, each told once"
      assertEquals(List(2) { GoogleSignInUiState.Error(PaESignInReason.AUTHORIZATION) }, states)
      assertEquals(
        List(2) { mapOf("result" to "failed", "reason" to "authorization", "source" to "hub") },
        signInResults,
      )
    }

  @Test
  fun `Our backend failing says whether the connection is the cause`() = coScenario { scope ->
    m Given "a backend that fails, and a phone that is offline"
    val failures = listOf(IllegalStateException("HTTP 500"), java.io.IOException("offline"))

    m When "Google authorizes each sign-in"
    val states = failures.map { error ->
      authorization = Result.failure(error)
      val viewModel = scope.viewModel(pickCredential = pickerOpen)
      viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)
      viewModel.handleConsentResult(Activity.RESULT_OK) { authorized() }
      viewModel.uiState.value
    }

    m Then "each shows its error"
    assertEquals(
      listOf(
        GoogleSignInUiState.Error(PaESignInReason.BACKEND),
        GoogleSignInUiState.Error(PaESignInReason.NETWORK),
      ),
      states,
    )
  }

  @Test
  fun `A second tap while the picker opens starts no second attempt`() = coScenario { scope ->
    m Given "a sign-in whose account picker is opening"
    var picks = 0
    val viewModel = scope.viewModel(pickCredential = { picks++; awaitCancellation() })
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m When "the user taps sign in again"
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m Then "the picker was opened once"
    assertEquals(1, picks)
  }

  @Test
  fun `Signing in loads the new account's bonus, not the last one's`() = coScenario { scope ->
    m Given "a bonus collected by the last account, and a new account signing in"
    val rewards = scope.signInRewardRepository(bonusEvents, signInBonusRefusal)
    rewards.claimReward((rewards.rewardState.value as RewardState.Unclaimed).reward)
    assertEquals(RewardState.Claimed, rewards.rewardState.value)
    authorization = Result.success(UserWalletData("0xother", "token", EMAIL))
    val viewModel = scope.viewModel(rewards = rewards, pickCredential = pickerPicked)
    viewModel.signIn(ContextWrapper(null), PaESignInSource.HUB)

    m When "the new account signs in"
    viewModel.handleConsentResult(Activity.RESULT_OK) { authorized() }

    m Then "the bonus is offered to it as the backend says"
    assertTrue(rewards.rewardState.value is RewardState.Unclaimed)
  }

  @Test
  fun `Signing out loads the bonus only once the wallet is cleared`() = coScenario { scope ->
    m Given "a bonus collected by the account signing out"
    val rewards = scope.signInRewardRepository(bonusEvents, signInBonusRefusal)
    rewards.claimReward((rewards.rewardState.value as RewardState.Unclaimed).reward)
    var stateWhenWalletCleared: RewardState? = null
    onClearWallet = { stateWhenWalletCleared = rewards.rewardState.value }
    val viewModel = scope.viewModel(rewards = rewards)

    m When "the user signs out"
    viewModel.signOut()

    m Then "the bonus was untouched while the wallet was cleared, then loaded again"
    assertEquals(RewardState.Claimed, stateWhenWalletCleared)
    assertTrue(rewards.rewardState.value is RewardState.Unclaimed)
  }

  @Test
  fun `Each error reason has its sentence`() {
    assertEquals(
      R.string.play_and_earn_sign_in_error_no_account,
      signInErrorMessage(PaESignInReason.NO_ACCOUNT)
    )
    listOf(PaESignInReason.BACKEND, PaESignInReason.NETWORK).forEach {
      assertEquals(R.string.play_and_earn_sign_in_error_connection, signInErrorMessage(it))
    }
    listOf(
      PaESignInReason.CREDENTIAL,
      PaESignInReason.AUTHORIZATION,
      PaESignInReason.PICKER,
      PaESignInReason.CONSENT,
    ).forEach {
      assertEquals(R.string.play_and_earn_sign_in_error_generic, signInErrorMessage(it))
    }
  }

  private fun TestScope.accountRestriction() = PaEAccountRestriction(
    accountStatus = object : PaEAccountStatusRepository {
      // Cannot tell: a refusal's word stands.
      override suspend fun getStatus() = PaEAccountStatusAnswer(PaEAccountStatus.UNKNOWN)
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
    pickCredential: suspend (Context) -> PickedGoogleAccount =
      { throw UnsupportedOperationException() },
  ) = GoogleSignInViewModel(
    credentialManager = credentialManager,
    pickCredential = pickCredential,
    userAuthRepository = walletAuthRepository,
    userAccountPreferencesRepository = UserAccountPreferencesRepository(emptyDataStore),
    exceptionHandler = object : ExceptionHandler {
      override fun recordException(exception: Throwable) {
        recordedCrashes += exception
      }
    },
    paESessionRefusals = refusals,
    pendingRedeems = pendingRedeems,
    pendingInstalls = pendingInstalls,
    signInRewardRepository = rewards,
    accountRestriction = restriction,
    integrityDays = integrityDays,
    signInResult = recordedAnalytics.analytics::sendPaESignInResult,
  )

  private companion object {
    const val GAME = "com.game"
    const val OTHER_GAME = "com.other.game"
    const val EMAIL = "user@example.com"
    const val UNKNOWN_RESULT_CODE = 2
  }
}
