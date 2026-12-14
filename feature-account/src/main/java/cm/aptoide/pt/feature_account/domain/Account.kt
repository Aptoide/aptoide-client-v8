package cm.aptoide.pt.feature_account.domain

import kotlinx.coroutines.flow.Flow

/**
 * The Aptoide account of whoever uses this device: signing in by a code sent to an address,
 * signing out, and deleting the account. Every failure is an [AccountFailure].
 */
interface Account {

  val state: Flow<AccountState>

  /** Has a code sent to [email]. The answer goes back with the code, to [signIn]. */
  suspend fun requestCode(email: String): CodeChallenge

  /** Exchanges the [code] that was sent for a session. */
  suspend fun signIn(challenge: CodeChallenge, code: String)

  /** Ends the session on this device. The other devices of the account stay signed in. */
  suspend fun signOut()

  /** Has a code sent to the address of the account, to confirm that it is to be deleted. */
  suspend fun requestDeletion(): DeletionChallenge

  /** Deletes the account for good, and ends the session. */
  suspend fun confirmDeletion(challenge: DeletionChallenge, code: String)
}

sealed interface AccountState {
  data object SignedOut : AccountState
  /** It prints without the address, which no log line or crash report may hold. */
  data class SignedIn(val email: String) : AccountState {
    override fun toString() = "SignedIn(redacted)"
  }
}

/**
 * A code on its way to [email]. [state] is the handle of the service for that code. It
 * prints as nothing, for the same reason.
 */
data class CodeChallenge(val email: String, val state: String) {
  override fun toString() = "CodeChallenge(redacted)"
}

/** A code on its way to the address of the account, to confirm its deletion. */
data class DeletionChallenge(val state: String)

/** Why a step of the account did not go through, as a screen can tell it. */
sealed class AccountFailure(cause: Throwable?) : Exception(cause) {
  /** The service does not take the address as one. */
  class InvalidEmail(cause: Throwable? = null) : AccountFailure(cause)

  /** Too many codes were asked for, or tried. The service does not say for how long. */
  class TooManyRequests(cause: Throwable? = null) : AccountFailure(cause)

  /** The service could not send the code. */
  class DeliveryFailed(cause: Throwable? = null) : AccountFailure(cause)

  /** The service refused the code: the two cannot be told apart, by its design. */
  class WrongOrExpiredCode(cause: Throwable? = null) : AccountFailure(cause)

  class NoConnection(cause: Throwable? = null) : AccountFailure(cause)

  /** The step needs a session and there is none, or it ended. */
  class SignedOut(cause: Throwable? = null) : AccountFailure(cause)

  /** The account is turned off on this device: nothing of it is asked of the service. */
  class Unavailable(cause: Throwable? = null) : AccountFailure(cause)

  /** Anything else, an answer that breaks the contract included. */
  class Unexpected(cause: Throwable? = null) : AccountFailure(cause)
}
