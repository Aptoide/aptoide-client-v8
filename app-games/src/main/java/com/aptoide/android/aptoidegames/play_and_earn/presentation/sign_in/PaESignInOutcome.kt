package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInReason
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import java.io.IOException

/** How a Google sign-in that did not succeed ended, for `pae_signin_result` (AND-1003). */
data class PaESignInOutcome(val result: PaESignInResult, val reason: PaESignInReason)

/** The account picker (Credential Manager) did not give a credential. */
internal fun credentialFailure(error: Throwable): PaESignInOutcome = when (error) {
  is GetCredentialCancellationException -> cancelled(PaESignInReason.PICKER)
  is NoCredentialException -> failed(PaESignInReason.NO_ACCOUNT)
  else -> failed(PaESignInReason.CREDENTIAL)
}

/** Our backend did not accept the Google authorization; null when it gave no reason. */
internal fun backendFailure(error: Throwable?): PaESignInOutcome =
  failed(if (error is IOException) PaESignInReason.NETWORK else PaESignInReason.BACKEND)

internal fun cancelled(reason: PaESignInReason) =
  PaESignInOutcome(PaESignInResult.CANCELLED, reason)

internal fun failed(reason: PaESignInReason) = PaESignInOutcome(PaESignInResult.FAILED, reason)

/**
 * The sign-in attempts of one screen (AND-1003): an attempt tells at most one result, with where
 * it started. A result with no attempt in progress (a late callback, one already told) tells
 * nothing. A new attempt replaces one that never ended (its screen was left with no callback):
 * the abandoned one tells nothing, so abandons are under-counted, never counted twice.
 */
internal class PaESignInAttempts(
  private val tell: (PaESignInResult, PaESignInReason?, PaESignInSource) -> Unit,
) {
  private var source: PaESignInSource? = null

  fun start(source: PaESignInSource) {
    this.source = source
  }

  /** @param outcome null for a success. */
  fun end(outcome: PaESignInOutcome?) {
    val source = source ?: return
    this.source = null
    tell(outcome?.result ?: PaESignInResult.SUCCESS, outcome?.reason, source)
  }
}
