package cm.aptoide.pt.feature_account.domain

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall

/** Where the access token of the session comes from. */
interface BearerSource {

  /** A token good to use now, renewed first when it is about to run out. Null: no session. */
  suspend fun token(): String?

  /** A token to use instead of [rejected], which the service refused. Null: no session. */
  suspend fun renewed(rejected: String): String?
}

/**
 * Makes the calls that need a token. A route says it needs one by taking an `authorization`
 * parameter, which is what [call] fills in: a call made without it stays anonymous, so no
 * read carries a token by accident.
 *
 * With no session nothing is called, and the caller gets a [SignedOutException].
 *
 * A block may call a generated route as it is: its failures are told here as those of the
 * device API, so a refusal is seen for what it is whether or not the caller translated it.
 */
class Authorized(private val source: BearerSource) {

  /**
   * Runs [block] with the bearer of the session. When the service refuses that token, it is
   * renewed and [block] runs once more. A second refusal reaches the caller.
   */
  suspend fun <T> call(block: suspend (authorization: String) -> T): T {
    val token = source.token() ?: throw SignedOutException()
    return try {
      deviceApiCall { block(bearer(token)) }
    } catch (e: DeviceApiException.Unauthorized) {
      val renewed = source.renewed(rejected = token) ?: throw SignedOutException()
      deviceApiCall { block(bearer(renewed)) }
    }
  }

  /**
   * Runs [block] with the bearer of the session, once. For a step whose refusal may not be
   * about the token: the service answers a wrong code and a bad token alike, and trying
   * again would spend one more of the few tries a code has.
   */
  suspend fun <T> once(block: suspend (authorization: String) -> T): T {
    val token = source.token() ?: throw SignedOutException()
    return deviceApiCall { block(bearer(token)) }
  }

  private fun bearer(token: String) = "Bearer $token"
}
