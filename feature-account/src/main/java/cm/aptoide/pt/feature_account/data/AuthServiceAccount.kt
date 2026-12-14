package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.device_api.auth.generated.api.UserApi
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeBody
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeType
import cm.aptoide.pt.device_api.auth.generated.model.ConfirmDeletionBody
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.union.AuthorizeResult
import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.Session
import cm.aptoide.pt.feature_account.domain.SessionTokens
import cm.aptoide.pt.feature_account.domain.SignedOutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * The pairs of tokens the auth service answers, and the renewal of one.
 *
 * @param lifetimeSeconds how long an access token is taken to last, instead of what the
 *   service says. Null in every build that ships: it is for seeing a renewal on a phone
 *   without waiting the hour a token really lasts.
 */
class AuthServiceTokens(
  private val api: UserApi,
  private val clock: () -> Long,
  private val lifetimeSeconds: Long? = null,
) : TokenRenewal {

  override suspend fun renew(refreshToken: String): SessionTokens = tokensOf(
    deviceApiCall {
      api.authorize(AuthorizeType.REFRESH, AuthorizeBody(credential = refreshToken))
    }
  )

  /** The pair in [result], or a failure when it is not a whole pair. */
  fun tokensOf(result: AuthorizeResult): SessionTokens {
    val data = (result as? AuthorizeResult.OAuth2)?.answer?.data
    val access = data?.accessToken?.takeIf { it.isNotBlank() }
    val refresh = data?.refreshToken?.takeIf { it.isNotBlank() }
    // A lifetime of nothing would have every call renew, each time at the risk of the pair
    val lasts = (lifetimeSeconds ?: data?.expiresIn?.toLong())?.takeIf { it > 0 }
    if (access == null || refresh == null || lasts == null) {
      throw DeviceApiException.Generic(
        DeviceApiException.NO_STATUS,
        "The service did not answer a whole pair of tokens",
      )
    }
    return SessionTokens(access, refresh, accessExpiresAt = clock() + lasts * 1000)
  }
}

/**
 * The account, on the auth service: one route for the steps of signing in, told apart by
 * their type, and the routes of deletion, which take the token of the session.
 *
 * @param accepted the terms the person accepts by signing in, recorded by the service with
 *   the code.
 */
class AuthServiceAccount(
  private val api: UserApi,
  private val tokens: AuthServiceTokens,
  private val sessions: SessionManager,
  private val authorized: Authorized,
  private val names: DisplayNames,
  private val accepted: List<String> = listOf("TOS", "PRIVACY"),
) : Account {

  override val state: Flow<AccountState> = sessions.session
    .map { it?.let { session -> AccountState.SignedIn(session.email) } ?: AccountState.SignedOut }
    .distinctUntilChanged()

  override suspend fun requestCode(email: String): CodeChallenge =
    step(refused = AccountFailure::Unexpected, invalid = AccountFailure::InvalidEmail) {
      val address = email.trim()
      val result = deviceApiCall {
        api.authorize(AuthorizeType.EMAIL, AuthorizeBody(credential = address))
      }
      val state = (result as? AuthorizeResult.Code)?.answer?.state?.takeIf { it.isNotBlank() }
        ?: throw AccountFailure.Unexpected()
      CodeChallenge(email = address, state = state)
    }

  override suspend fun signIn(challenge: CodeChallenge, code: String) =
    step(
      refused = AccountFailure::WrongOrExpiredCode,
      invalid = AccountFailure::WrongOrExpiredCode,
    ) {
      val result = deviceApiCall {
        api.authorize(
          type = AuthorizeType.CODE,
          authorizeBody = AuthorizeBody(credential = code.trim()),
          state = challenge.state,
          accepted = accepted,
        )
      }
      val session = Session(email = challenge.email, tokens = tokens.tokensOf(result))
      // A name still here is from a session that ended without a sign out: whoever signs in
      // now is asked for theirs
      names.forget()
      sessions.start(session)
    }

  // Both or neither: a name left behind would sign the writes of whoever comes next
  override suspend fun signOut() = withContext(NonCancellable) {
    sessions.end()
    names.forget()
  }

  override suspend fun requestDeletion(): DeletionChallenge =
    step(refused = AccountFailure::Unexpected, invalid = AccountFailure::Unexpected) {
      val state = authorized.call { api.requestDeletion(it) }.state
        ?.takeIf { it.isNotBlank() }
        ?: throw AccountFailure.Unexpected()
      DeletionChallenge(state)
    }

  override suspend fun confirmDeletion(challenge: DeletionChallenge, code: String) =
    step(
      refused = AccountFailure::WrongOrExpiredCode,
      invalid = AccountFailure::WrongOrExpiredCode,
    ) {
      // The service answers a wrong code as it does a refused token. So the token is made
      // sure of first, on a route that spends nothing and renews it when it is refused: a
      // phone whose clock runs behind would otherwise read every code as wrong
      try {
        authorized.call { api.getMe(it) }
      } catch (e: DeviceApiException.Unauthorized) {
        throw AccountFailure.SignedOut(e)
      }
      // And the code goes once: a refusal now is of the code, and each try is one of its few
      authorized.once {
        api.confirmDeletion(it, ConfirmDeletionBody(state = challenge.state, code = code.trim()))
      }
      // The account is gone whatever comes next. A device that fails to forget it must not
      // read as a deletion that failed: the next call that needs the session ends it
      try {
        signOut()
      } catch (e: IOException) {
        // Nothing to tell
      }
    }

  /**
   * Runs a step and tells its failure as an [AccountFailure]. What a refusal (401) and a
   * request that cannot be accepted (422) mean depends on the step, so each says.
   */
  private suspend fun <T> step(
    refused: (Throwable) -> AccountFailure,
    invalid: (Throwable) -> AccountFailure,
    block: suspend () -> T,
  ): T = try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (e: AccountFailure) {
    throw e
  } catch (e: SignedOutException) {
    throw AccountFailure.SignedOut(e)
  } catch (e: DeviceApiException.Unauthorized) {
    throw refused(e)
  } catch (e: DeviceApiException.Invalid) {
    throw invalid(e)
  } catch (e: DeviceApiException.RateLimited) {
    throw AccountFailure.TooManyRequests(e)
  } catch (e: DeviceApiException.Upstream) {
    throw AccountFailure.DeliveryFailed(e)
  } catch (e: IOException) {
    throw AccountFailure.NoConnection(e)
  } catch (e: Exception) {
    throw AccountFailure.Unexpected(e)
  }
}
