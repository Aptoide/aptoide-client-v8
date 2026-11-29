package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import android.os.SystemClock
import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * When a session start carries a Play Integrity token (AND-961): the account's first session of
 * the day (UTC), until one that carried a token is accepted, as the backend keeps that verdict
 * for 24 hours. The sessions after it that day go without one.
 *
 * Google is asked at most once per [RETRY_AFTER_MILLIS] per account, whatever came of it: no
 * token, or a token whose start failed or was refused. The tracking loop starts sessions again
 * and again (a refused one every minute), and Google's daily quota is for all users together;
 * the starts in between go without a token. A token is never sent twice: a later start asks
 * Google for a new one.
 */
@Singleton
class PaESessionIntegrity internal constructor(
  private val walletAddress: suspend () -> String?,
  private val tokens: PaEIntegrityTokens,
  private val days: PaEIntegrityDays,
  private val elapsedMillis: () -> Long,
) {

  @Inject
  constructor(
    walletCoreDataSource: WalletCoreDataSource,
    tokens: PaEIntegrityTokens,
    days: PaEIntegrityDays,
  ) : this(
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    tokens = tokens,
    days = days,
    // Not the wall clock: the user can change that one.
    elapsedMillis = SystemClock::elapsedRealtime,
  )

  /** When Google was last asked for each account (wallet in lower case). */
  private val lastRequestMillis = ConcurrentHashMap<String, Long>()

  /**
   * The token for [packageName]'s session start, or null when it needs none or none could be
   * had. Never throws; waits for Google [PlayIntegrityTokens.TIMEOUT_MILLIS] at most.
   */
  suspend fun tokenForSession(packageName: String): SessionToken? = try {
    findToken(packageName)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "Play & Earn session integrity failed")
    null
  } catch (e: LinkageError) {
    Timber.w(e, "Play & Earn session integrity failed")
    null
  }

  /** The session start that carried [token] was accepted: the day is done for its account. */
  suspend fun onSessionStarted(token: SessionToken) {
    try {
      days.record(token.walletAddress, token.day)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // Not remembered: the next session asks for a token again, nothing worse.
      Timber.w(e, "Play & Earn session integrity failed")
    }
  }

  private suspend fun findToken(packageName: String): SessionToken? {
    // Signed out, there is no account for the backend to judge.
    val wallet = walletAddress()?.takeUnless { it.isBlank() } ?: return null
    val day = days.today()
    if (days.hasToken(wallet, day)) return null
    val account = wallet.lowercase(Locale.ROOT)
    val now = elapsedMillis()
    val askedAt = lastRequestMillis[account]
    if (askedAt != null && now - askedAt in 0 until RETRY_AFTER_MILLIS) return null

    lastRequestMillis[account] = now
    val token = tokens.tokenBoundTo(wallet, sessionRequestHash(wallet, packageName), walletAddress)
    return token?.let { SessionToken(it, wallet, day) }
  }

  /** A token for one session start, and the account and day it counts for. */
  class SessionToken internal constructor(
    val integrity: PaEIntegrityToken,
    internal val walletAddress: String,
    internal val day: Long,
  )

  internal companion object {
    val RETRY_AFTER_MILLIS = TimeUnit.MINUTES.toMillis(5)
  }
}
