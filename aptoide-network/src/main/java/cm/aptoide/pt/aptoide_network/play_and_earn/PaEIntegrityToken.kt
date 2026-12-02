package cm.aptoide.pt.aptoide_network.play_and_earn

/**
 * A Play Integrity token (AND-961) and the application id of the app that asked Google for it,
 * which the backend needs to have the token decoded: they always go together in a request body
 * (`integrity_token` and `integrity_package`), or neither does.
 *
 * A token is used once: a retry of the same request asks Google for a new one.
 */
data class PaEIntegrityToken(val token: String, val packageName: String) {

  // The token never goes to a log.
  override fun toString(): String = "PaEIntegrityToken(token=<redacted>, packageName=$packageName)"
}
