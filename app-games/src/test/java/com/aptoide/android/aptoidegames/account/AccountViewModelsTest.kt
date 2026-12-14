package com.aptoide.android.aptoidegames.account

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Optional

/** Who is signed in as the screens hold it, and the deletion of the account. */
@ExperimentalCoroutinesApi
internal class AccountViewModelsTest {

  private class Service : Account by notFaked() {
    val calls = mutableListOf<String>()
    val held = MutableStateFlow<AccountState>(AccountState.SignedIn("someone@example.com"))
    var signOutFailure: Exception? = null
    var deletionFailure: Exception? = null
    var confirmFailure: Exception? = null

    override val state: Flow<AccountState> = held

    override suspend fun signOut() {
      calls += "sign-out"
      signOutFailure?.let { throw it }
      held.value = AccountState.SignedOut
    }

    override suspend fun requestDeletion(): DeletionChallenge {
      calls += "delete"
      deletionFailure?.let { throw it }
      return DeletionChallenge("del-1")
    }

    override suspend fun confirmDeletion(challenge: DeletionChallenge, code: String) {
      calls += "confirm:${challenge.state}:$code"
      confirmFailure?.let { throw it }
      held.value = AccountState.SignedOut
    }
  }

  private class Names : DisplayNames {
    val held = MutableStateFlow<DisplayName>(DisplayName.NotAsked)
    override val name: Flow<DisplayName> = held

    var failure: Exception? = null

    // As the store does: nothing but space is no name
    override suspend fun choose(name: String?) {
      failure?.let { throw it }
      val kept = name?.trim()?.takeIf { it.isNotEmpty() }
      held.value = kept?.let { DisplayName.Named(it) } ?: DisplayName.Anonymous
    }

    override suspend fun forget() {
      held.value = DisplayName.NotAsked
    }
  }

  private class World(scope: TestScope, on: Boolean = true, signedIn: Boolean = true) {
    val service = Service().apply { if (!signedIn) held.value = AccountState.SignedOut }
    val names = Names()
    val gate: AccountGate

    init {
      Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))
      gate = AccountGate(
        account = Optional.of(service),
        names = Optional.of(names),
        surfaces = SurfaceBackend(
          object : FeatureFlags {
            override suspend fun getFlag(key: String, default: Boolean) = on
          },
          forced = null,
        ),
      )
    }
  }

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `Until the account is known to be there it reads as unavailable`() = coScenario { scope ->
    m Given "a screen that has just opened"
    val world = World(scope)
    val viewModel = AccountViewModel(world.gate)

    m When "it reads who is signed in, at once and a moment later"
    val atOnce = viewModel.uiState.value
    scope.runCurrent()
    val later = viewModel.uiState.value

    // The first frame must be the screen as it was before there was an account, not one
    // that flashes a sign-in the config may have turned off
    m Then "it is unavailable first, and then who is signed in"
    assertEquals(AccountUiState.Unavailable, atOnce)
    assertEquals(AccountUiState.SignedIn("someone@example.com"), later)
  }

  @Test
  fun `With the account off there is no state, no name, and signing out does nothing`() =
    coScenario { scope ->
      m Given "a config that turns the account off"
      val world = World(scope, on = false)
      val viewModel = AccountViewModel(world.gate)

      m When "the screen settles, a name is chosen and the person signs out"
      viewModel.chooseName("Maria")
      viewModel.signOut()
      scope.runCurrent()

      m Then "it is unavailable, without a name, and nothing was asked of the account"
      assertEquals(AccountUiState.Unavailable, viewModel.uiState.value)
      assertEquals(null, viewModel.displayName.value)
      assertEquals(DisplayName.NotAsked, world.names.held.value)
      assertEquals(emptyList<String>(), world.service.calls)
    }

  @Test
  fun `The name is followed, and a chosen one is kept`() = coScenario { scope ->
    m Given "someone signed in who was never asked for a name"
    val world = World(scope)
    val viewModel = AccountViewModel(world.gate)
    scope.runCurrent()
    val before = viewModel.displayName.value

    m When "a name is chosen, then an empty one as the dialog saves it, then one that fails"
    viewModel.chooseName("Maria")
    scope.runCurrent()
    val named = viewModel.displayName.value
    viewModel.chooseName("")
    scope.runCurrent()
    val emptied = viewModel.displayName.value
    world.names.failure = IOException("disk")
    viewModel.chooseName("Rita")
    scope.runCurrent()

    m Then "the screen is told each, and the empty one is an answer: anonymous"
    assertEquals(DisplayName.NotAsked, before)
    assertEquals(DisplayName.Named("Maria"), named)
    assertEquals(DisplayName.Anonymous, emptied)
    // Left uncaught, a full disk would bring the app down from a dialog
    m And "the one that could not be kept changes nothing, without a crash"
    assertEquals(DisplayName.Anonymous, viewModel.displayName.value)
  }

  @Test
  fun `Who is signed in does not print their address`() = coScenario {
    m Given "the state of someone signed in"
    val state = AccountUiState.SignedIn("someone@example.com")

    m When "it is printed"
    val printed = state.toString()

    m Then "the address is not in it"
    assertEquals(false, printed.contains("someone"))
  }

  @Test
  fun `Signing out ends the session, and one that fails leaves it as it was`() =
    coScenario { scope ->
      m Given "someone signed in, on a device whose store fails once"
      val world = World(scope)
      val viewModel = AccountViewModel(world.gate)
      world.service.signOutFailure = IOException("disk")

      m When "they sign out twice"
      viewModel.signOut()
      scope.runCurrent()
      val afterFailure = viewModel.uiState.value
      world.service.signOutFailure = null
      viewModel.signOut()
      scope.runCurrent()

      m Then "the first leaves them signed in, without a crash, and the second signs out"
      assertEquals(AccountUiState.SignedIn("someone@example.com"), afterFailure)
      assertEquals(AccountUiState.SignedOut, viewModel.uiState.value)
    }

  @Test
  fun `Deleting asks for a code, and the code deletes`() = coScenario { scope ->
    m Given "the screen that explains what deleting means"
    val world = World(scope)
    val viewModel = AccountDeletionViewModel(world.gate)
    val opened = viewModel.uiState.value

    m When "a code is asked for, and given"
    viewModel.requestCode()
    scope.runCurrent()
    val asked = viewModel.uiState.value
    viewModel.confirm("654321")
    scope.runCurrent()

    m Then "nothing was sent before the person asked, and the code goes with its state"
    assertEquals(AccountDeletionUiState.Explain(), opened)
    assertEquals(AccountDeletionUiState.Code(), asked)
    assertEquals(listOf("delete", "confirm:del-1:654321"), world.service.calls)
    assertEquals(AccountDeletionUiState.Done, viewModel.uiState.value)
  }

  @Test
  fun `A code that cannot be sent stays on the explanation and says why`() =
    coScenario { scope ->
      m Given "each way asking for the code fails"
      val failures = mapOf(
        AccountFailure.TooManyRequests() to AccountDeletionFailure.TOO_MANY_REQUESTS,
        AccountFailure.DeliveryFailed() to AccountDeletionFailure.DELIVERY_FAILED,
        AccountFailure.NoConnection() to AccountDeletionFailure.NO_CONNECTION,
        AccountFailure.Unexpected() to AccountDeletionFailure.UNEXPECTED,
        AccountFailure.Unavailable() to AccountDeletionFailure.UNEXPECTED,
        IllegalStateException("not the account's") to AccountDeletionFailure.UNEXPECTED,
      )
      val world = World(scope)
      val viewModel = AccountDeletionViewModel(world.gate)

      m When "a code is asked for under each"
      val states = failures.keys.map { failure ->
        world.service.deletionFailure = failure
        viewModel.requestCode()
        scope.runCurrent()
        viewModel.uiState.value
      }

      m Then "each stays on the explanation with its own failure"
      assertEquals(failures.values.map { AccountDeletionUiState.Explain(failure = it) }, states)
    }

  @Test
  fun `A wrong code keeps the account and takes another`() = coScenario { scope ->
    m Given "the code step, and a service that refuses the code"
    val world = World(scope)
    val viewModel = AccountDeletionViewModel(world.gate)
    viewModel.requestCode()
    scope.runCurrent()
    world.service.confirmFailure = AccountFailure.WrongOrExpiredCode()

    m When "a wrong code is given, and then the right one"
    viewModel.confirm("000000")
    scope.runCurrent()
    val refused = viewModel.uiState.value
    world.service.confirmFailure = null
    viewModel.confirm("654321")
    scope.runCurrent()

    m Then "the step says the code is wrong or expired, and the next code deletes"
    assertEquals(
      AccountDeletionUiState.Code(failure = AccountDeletionFailure.WRONG_OR_EXPIRED_CODE),
      refused,
    )
    assertEquals(AccountDeletionUiState.Done, viewModel.uiState.value)
  }

  @Test
  fun `Each failure of the deletion code is told, and the step takes another`() =
    coScenario { scope ->
      m Given "the code step, and each way confirming fails short of losing the session"
      val failures = mapOf(
        AccountFailure.TooManyRequests() to AccountDeletionFailure.TOO_MANY_REQUESTS,
        AccountFailure.NoConnection() to AccountDeletionFailure.NO_CONNECTION,
        IllegalStateException("not the account's") to AccountDeletionFailure.UNEXPECTED,
      )
      val world = World(scope)
      val viewModel = AccountDeletionViewModel(world.gate)
      viewModel.requestCode()
      scope.runCurrent()

      m When "the code is given under each"
      val states = failures.keys.map { failure ->
        world.service.confirmFailure = failure
        viewModel.confirm("654321")
        scope.runCurrent()
        viewModel.uiState.value
      }

      m Then "each stays on the code step with its own failure"
      assertEquals(failures.values.map { AccountDeletionUiState.Code(failure = it) }, states)
    }

  @Test
  fun `A session that ends on the way leaves the deletion, at either step`() =
    coScenario { scope ->
      m Given "someone on the explanation and someone on the code step, both signed out since"
      val asking = World(scope)
      val confirming = World(scope)
      val onExplain = AccountDeletionViewModel(asking.gate)
      val onCode = AccountDeletionViewModel(confirming.gate)
      onCode.requestCode()
      scope.runCurrent()
      asking.service.deletionFailure = AccountFailure.SignedOut()
      confirming.service.confirmFailure = AccountFailure.SignedOut()

      m When "one asks for the code and the other gives it"
      onExplain.requestCode()
      onCode.confirm("654321")
      scope.runCurrent()

      // With no session no try can work: a step that only said so would hold them there
      m Then "both screens leave, saying the session ended, and neither can be tried again"
      assertEquals(AccountDeletionUiState.SignedOut, onExplain.uiState.value)
      assertEquals(AccountDeletionUiState.SignedOut, onCode.uiState.value)
      onExplain.requestCode()
      onCode.confirm("654321")
      scope.runCurrent()
      assertEquals(listOf("delete"), asking.service.calls)
      assertEquals(listOf("delete", "confirm:del-1:654321"), confirming.service.calls)
    }

  @Test
  fun `Nobody signed in, or no account, closes the deletion without a word`() =
    coScenario { scope ->
      m Given "the deletion screen reached by someone signed out, and with the account off"
      val signedOut = AccountDeletionViewModel(World(scope, signedIn = false).gate)
      val off = World(scope, on = false)
      val unavailable = AccountDeletionViewModel(off.gate)

      m When "each opens, and a code is asked for"
      scope.runCurrent()
      signedOut.requestCode()
      unavailable.requestCode()
      scope.runCurrent()

      // Any app can send this activity a route: there is no account here to delete
      m Then "both are closed, and nothing was asked of the account"
      assertEquals(AccountDeletionUiState.Closed, signedOut.uiState.value)
      assertEquals(AccountDeletionUiState.Closed, unavailable.uiState.value)
      assertEquals(emptyList<String>(), off.service.calls)
    }

  @Test
  fun `While a deletion step is on its way a second tap sends nothing`() = coScenario { scope ->
    m Given "the explanation"
    val world = World(scope)
    val viewModel = AccountDeletionViewModel(world.gate)

    m When "the code is asked for twice at once, and then given twice at once"
    viewModel.requestCode()
    viewModel.requestCode()
    scope.runCurrent()
    viewModel.confirm("654321")
    viewModel.confirm("654321")
    scope.runCurrent()

    m Then "one of each went out"
    assertEquals(listOf("delete", "confirm:del-1:654321"), world.service.calls)
  }
}
