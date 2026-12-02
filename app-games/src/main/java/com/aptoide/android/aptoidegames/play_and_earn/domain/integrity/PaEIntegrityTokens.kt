package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import android.content.Context
import android.os.SystemClock
import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import com.aptoide.android.aptoidegames.BuildConfig
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Play Integrity tokens (AND-961): Google's signed word that this is our app on a genuine phone,
 * which the Play & Earn backend verifies before a session of the day and before every redeem.
 */
fun interface PaEIntegrityTokens {

  /**
   * A new token bound to [requestHash], with this app's package; null when there is none. It
   * never throws and never takes much more than [PlayIntegrityTokens.TIMEOUT_MILLIS]: what the
   * token goes with is sent with or without it.
   */
  suspend fun tokenFor(requestHash: String): PaEIntegrityToken?

  companion object {
    /** Asks for nothing. */
    val None = PaEIntegrityTokens { null }
  }
}

/** Google's Standard Integrity API, behind a seam so the rules around it are tested. */
internal interface IntegrityGateway {

  /** Prepares (warms up) a token provider. Slow, and limited to about 5 per minute. */
  suspend fun prepare(cloudProjectNumber: Long): IntegrityTokenProvider
}

internal fun interface IntegrityTokenProvider {

  /**
   * A token for [requestHash]; throws [IntegrityProviderInvalidException] when this provider
   * expired, anything else on any other error.
   */
  suspend fun request(requestHash: String): String
}

/** Google's INTEGRITY_TOKEN_PROVIDER_INVALID: a new provider has to be prepared. */
internal class IntegrityProviderInvalidException(cause: Throwable? = null) :
  Exception("Play Integrity token provider invalid", cause)

/**
 * Asks Google Play for tokens with the Standard API. The provider is prepared on the first
 * request and kept for the process; one that expired is prepared again once, and the request
 * retried once. Everything stops at [TIMEOUT_MILLIS], the wait for a provider being prepared
 * by another caller included: the user's action does not wait longer. After a failure nothing is
 * asked of Google for [COOL_DOWN_MILLIS]; a token clears that.
 *
 * Nothing is asked of Google while the build has no Cloud project number (0) or the phone has
 * no Google Play services.
 */
@Singleton
class PlayIntegrityTokens internal constructor(
  private val cloudProjectNumber: Long,
  private val isPlayServicesAvailable: suspend () -> Boolean,
  private val gateway: IntegrityGateway,
  private val appPackage: String,
  private val elapsedMillis: () -> Long,
) : PaEIntegrityTokens {

  @Inject
  constructor(@ApplicationContext context: Context) : this(
    cloudProjectNumber = BuildConfig.PLAY_INTEGRITY_CLOUD_PROJECT,
    isPlayServicesAvailable = {
      withContext(Dispatchers.IO) {
        GoogleApiAvailability.getInstance()
          .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
      }
    },
    gateway = PlayIntegrityGateway(context),
    // The id the app is installed with, as Google sees it: what the backend decodes with.
    appPackage = context.packageName,
    // Not the wall clock: the user can change that one.
    elapsedMillis = SystemClock::elapsedRealtime,
  )

  private val mutex = Mutex()
  private var provider: IntegrityTokenProvider? = null

  @Volatile
  private var failedAtMillis: Long? = null

  override suspend fun tokenFor(requestHash: String): PaEIntegrityToken? {
    if (cloudProjectNumber <= 0L) return null
    if (isCoolingDown()) return null
    var failed = true
    val token = withTimeoutOrNull(TIMEOUT_MILLIS) {
      try {
        // The wait for the provider being prepared counts too: it is inside the limit.
        val token = if (isPlayServicesAvailable()) {
          PaEIntegrityToken(token = requestToken(requestHash), packageName = appPackage)
        } else {
          null
        }
        failed = false
        token
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        // Not the token, not the hash: only what went wrong.
        Timber.w(e, "Play Integrity token unavailable")
        null
      } catch (e: LinkageError) {
        // A phone whose Play classes are missing or not the ones this app was built with.
        Timber.w(e, "Play Integrity token unavailable")
        null
      }
    }
    if (failed) {
      if (token == null) Timber.w("Play Integrity token unavailable or not ready in time")
      failedAtMillis = elapsedMillis()
    } else if (token != null) {
      failedAtMillis = null
    }
    return token
  }

  private fun isCoolingDown(): Boolean =
    failedAtMillis?.let { elapsedMillis() - it in 0 until COOL_DOWN_MILLIS } == true

  private suspend fun requestToken(requestHash: String): String {
    val current = providerOrNew(stale = null)
    return try {
      current.request(requestHash)
    } catch (e: IntegrityProviderInvalidException) {
      providerOrNew(stale = current).request(requestHash)
    }
  }

  /**
   * The kept provider, unless it is [stale]: then a new one, prepared once even when several
   * requests found it expired at the same time.
   */
  private suspend fun providerOrNew(stale: IntegrityTokenProvider?): IntegrityTokenProvider =
    mutex.withLock {
      provider?.takeUnless { it === stale }
        ?: gateway.prepare(cloudProjectNumber).also { provider = it }
    }

  internal companion object {
    const val TIMEOUT_MILLIS = 10_000L

    /**
     * After a failed or timed-out prepare or request, how long Google is not called again (every
     * caller gets no token at once): Google allows about 5 prepares a minute, and a prepare that
     * timed out goes on in the background.
     */
    const val COOL_DOWN_MILLIS = 60_000L
  }
}
