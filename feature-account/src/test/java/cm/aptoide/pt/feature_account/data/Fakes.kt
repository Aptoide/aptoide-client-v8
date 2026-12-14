package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.feature_account.domain.Session
import cm.aptoide.pt.feature_account.domain.SessionTokens
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal const val MINUTE = 60_000L
internal const val HOUR = 60 * MINUTE

internal fun tokens(n: Int, expiresAt: Long = HOUR) =
  SessionTokens(access = "access-$n", refresh = "refresh-$n", accessExpiresAt = expiresAt)

internal fun session(n: Int = 1, expiresAt: Long = HOUR) =
  Session(email = "someone@example.com", tokens = tokens(n, expiresAt))

/** A store in memory, which records every write and clear it gets. */
internal class FakeSessionStore(initial: Session? = null) : SessionStore {
  private val held = MutableStateFlow(initial)
  val log = mutableListOf<String>()

  override val session: Flow<Session?> = held

  val current: Session? get() = held.value

  override suspend fun write(session: Session) {
    log += "write:${session.tokens.access}"
    held.value = session
  }

  override suspend fun clear() {
    log += "clear"
    held.value = null
  }
}

/**
 * The service that renews a pair: it records the refresh tokens it was given and answers
 * what [answer] says. With a [gate], an answer waits for it, so a test can act meanwhile.
 */
internal class FakeRenewal(
  var answer: suspend (refresh: String) -> SessionTokens,
) : TokenRenewal {
  val asked = mutableListOf<String>()
  var gate: CompletableDeferred<Unit>? = null
  val entered = CompletableDeferred<Unit>()

  override suspend fun renew(refreshToken: String): SessionTokens {
    asked += refreshToken
    entered.complete(Unit)
    gate?.await()
    return answer(refreshToken)
  }
}
