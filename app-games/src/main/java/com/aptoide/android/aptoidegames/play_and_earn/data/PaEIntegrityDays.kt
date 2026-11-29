package com.aptoide.android.aptoidegames.play_and_earn.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aptoide.android.aptoidegames.play_and_earn.di.PaEPreferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import timber.log.Timber
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The account and calendar day (UTC) whose session start already carried a Play Integrity token
 * the backend accepted (AND-961): the backend keeps that verdict for 24 hours, so the account's
 * other sessions that day go without one.
 *
 * Kept in the Play & Earn preferences, one entry: a SHA-256 of the wallet and the day (the
 * wallet itself is not stored). Another account, or another day, does not match it. Cleared on
 * sign-in and sign-out. A store that cannot be read or written costs one more token at most: it
 * never fails what it is asked for.
 */
@Singleton
class PaEIntegrityDays internal constructor(
  private val dataStore: DataStore<Preferences>,
  private val nowMillis: () -> Long,
) {

  @Inject
  constructor(
    @PaEPreferencesDataStore dataStore: DataStore<Preferences>,
  ) : this(dataStore = dataStore, nowMillis = { System.currentTimeMillis() })

  /** Today, as days since 1970-01-01 in UTC. */
  fun today(): Long = Math.floorDiv(nowMillis(), DAY_MILLIS)

  /** Whether [walletAddress]'s session on [day] already carried an accepted token. */
  suspend fun hasToken(walletAddress: String, day: Long): Boolean = softly(false) {
    dataStore.data.first()[SESSION_DAY] == keyOf(walletAddress, day)
  }

  /** [walletAddress]'s session on [day] carried a token and was accepted. */
  suspend fun record(walletAddress: String, day: Long) = softly(Unit) {
    dataStore.edit { it[SESSION_DAY] = keyOf(walletAddress, day) }
    Unit
  }

  /** The account changed: the next one asks for its own token. */
  suspend fun clear() = softly(Unit) {
    dataStore.edit { it.remove(SESSION_DAY) }
    Unit
  }

  private suspend fun <T> softly(fallback: T, block: suspend () -> T): T = try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "Play & Earn integrity day store failed")
    fallback
  }

  private companion object {
    val DAY_MILLIS = TimeUnit.DAYS.toMillis(1)

    val SESSION_DAY = stringPreferencesKey("integrity_session_day")

    fun keyOf(walletAddress: String, day: Long): String =
      MessageDigest.getInstance("SHA-256")
        .digest("${walletAddress.lowercase(Locale.ROOT)}|$day".toByteArray())
        .joinToString("") { "%02x".format(it) }
  }
}
