package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * A Play Integrity token for a request of the signed-in account (AND-961), whose hash
 * [requestHash] makes from the account's wallet. Null when signed out, when Google gives none,
 * or when the account changed while Google was asked: the token is bound to the wallet it was
 * asked for, and the backend would refuse it for another. Never throws.
 */
internal suspend fun PaEIntegrityTokens.tokenForAccount(
  walletAddress: suspend () -> String?,
  requestHash: (walletAddress: String) -> String,
): PaEIntegrityToken? = neverThrowing {
  val wallet = walletAddress()?.takeUnless { it.isBlank() } ?: return@neverThrowing null
  tokenBoundTo(wallet, requestHash(wallet), walletAddress)
}

/**
 * Google's token for [requestHash], made from [wallet]; null when the signed-in account
 * ([walletAddress], read again once Google answered) is no longer [wallet]. Never throws.
 */
internal suspend fun PaEIntegrityTokens.tokenBoundTo(
  wallet: String,
  requestHash: String,
  walletAddress: suspend () -> String?,
): PaEIntegrityToken? = neverThrowing {
  val token = tokenFor(requestHash) ?: return@neverThrowing null
  if (walletAddress().equals(wallet, ignoreCase = true)) {
    token
  } else {
    Timber.w("Play Integrity token dropped: the account changed meanwhile")
    null
  }
}

private suspend fun <T> neverThrowing(block: suspend () -> T?): T? = try {
  block()
} catch (e: CancellationException) {
  throw e
} catch (e: Exception) {
  Timber.w(e, "Play Integrity token unavailable")
  null
} catch (e: LinkageError) {
  Timber.w(e, "Play Integrity token unavailable")
  null
}
