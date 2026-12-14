package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.BearerSource
import cm.aptoide.pt.feature_account.domain.Session
import cm.aptoide.pt.feature_account.domain.SessionTokens
import cm.aptoide.pt.feature_account.domain.SignedOutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Buys a new pair of tokens with a refresh token. The service takes each one once. */
fun interface TokenRenewal {
  suspend fun renew(refreshToken: String): SessionTokens
}

/**
 * Holds the session and keeps its tokens good.
 *
 * A refresh token is good once: the service answers a second use of it by ending the whole
 * session. So everything that changes the session goes through one lock, a renewal checks
 * under it that nobody renewed first, and it runs in [scope], the one of the application: a
 * caller that goes away must not stop it between the answer of the service and the write,
 * or the device would be left with a pair that is already spent.
 *
 * What is left to chance is an answer that never arrives after the service has replaced the
 * pair. The next renewal then ends the session, and the person signs in again.
 *
 * @param margin how long before its time a token is renewed, so that a call does not leave
 *   with a token that runs out on the way.
 */
class SessionManager(
  private val store: SessionStore,
  private val renewal: TokenRenewal,
  private val clock: () -> Long,
  private val scope: CoroutineScope,
  private val margin: Long = MARGIN,
) : BearerSource {

  private val mutex = Mutex()

  val session: Flow<Session?> = store.session

  override suspend fun token(): String? {
    val tokens = store.session.first()?.tokens ?: return null
    if (clock() < tokens.accessExpiresAt - margin) return tokens.access
    return try {
      renewed(rejected = tokens.access)
    } catch (e: CancellationException) {
      throw e
    } catch (e: SignedOutException) {
      throw e
    } catch (e: Exception) {
      // Renewing ahead of time is a courtesy: while the token is good, it is still the answer
      if (clock() < tokens.accessExpiresAt) tokens.access else throw e
    }
  }

  override suspend fun renewed(rejected: String): String? = scope.async {
    mutex.withLock {
      val current = store.session.first() ?: return@withLock null
      // Someone renewed while this caller waited: theirs is the token to use
      if (current.tokens.access != rejected) return@withLock current.tokens.access
      val fresh = try {
        renewal.renew(current.tokens.refresh)
      } catch (e: DeviceApiException.Unauthorized) {
        withContext(NonCancellable) { store.clear() }
        throw SignedOutException()
      }
      withContext(NonCancellable) { store.write(current.copy(tokens = fresh)) }
      fresh.access
    }
  }.await()

  /** Signed in: [session] is the one from now on. */
  suspend fun start(session: Session) = mutex.withLock { store.write(session) }

  /** Signed out, or the account is gone. Waits for a renewal under way, then clears. */
  suspend fun end() = mutex.withLock { store.clear() }

  private companion object {
    const val MARGIN = 60_000L
  }
}
