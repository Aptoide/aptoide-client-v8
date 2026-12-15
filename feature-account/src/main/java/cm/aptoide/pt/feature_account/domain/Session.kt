package cm.aptoide.pt.feature_account.domain

/**
 * The pair of tokens of a session. The access token goes with each call that needs one and
 * lasts about an hour, until [accessExpiresAt] (epoch milliseconds, by the clock of the
 * device). The refresh token buys a new pair, once: the service replaces it on every use and
 * ends the whole session when an old one comes back.
 *
 * It prints as nothing: a log line or a crash report must never hold a token.
 */
data class SessionTokens(
  val access: String,
  val refresh: String,
  val accessExpiresAt: Long,
) {
  override fun toString() = "SessionTokens(redacted)"
}

/** Who is signed in on this device, and the tokens that say so. */
data class Session(
  val email: String,
  val tokens: SessionTokens,
) {
  override fun toString() = "Session(redacted)"
}

/** There is no session, or it ended: the service no longer takes its refresh token. */
class SignedOutException : Exception("Not signed in")
