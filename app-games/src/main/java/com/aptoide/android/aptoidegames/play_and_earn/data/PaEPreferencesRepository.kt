package com.aptoide.android.aptoidegames.play_and_earn.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.play_and_earn.exchange.domain.UNITS_EXCHANGE_THRESHOLD
import com.aptoide.android.aptoidegames.play_and_earn.di.PaEPreferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PaEPreferencesRepository @Inject constructor(
  @PaEPreferencesDataStore private val dataStore: DataStore<Preferences>,
) {

  companion object {
    private val HAS_SHOWN_HEADER_BUNDLE = booleanPreferencesKey("has_shown_header_bundle")
    private val HEARTBEAT_INTERVAL_SECONDS = intPreferencesKey("heartbeat_interval_seconds")
    private val REDEEM_UNITS_AMOUNT = longPreferencesKey("redeem_units_amount")
    private val REDEEM_REWARD_USD = stringPreferencesKey("redeem_reward_usd")
    private val PAE_SERVICE_ENABLED = booleanPreferencesKey("pae_service_enabled")
    const val MIN_HEARTBEAT_INTERVAL_SECONDS = 15
  }

  suspend fun hasShownHeaderBundle(): Boolean {
    return dataStore.data.map { preferences ->
      preferences[HAS_SHOWN_HEADER_BUNDLE]
    }.first() ?: false
  }

  suspend fun setHeaderBundleShown() {
    dataStore.edit { preferences ->
      preferences[HAS_SHOWN_HEADER_BUNDLE] = true
    }
  }

  suspend fun getHeartbeatIntervalSeconds(): Int {
    val storedInterval = dataStore.data.map { preferences ->
      preferences[HEARTBEAT_INTERVAL_SECONDS]
    }.first() ?: MIN_HEARTBEAT_INTERVAL_SECONDS
    return storedInterval.coerceAtLeast(MIN_HEARTBEAT_INTERVAL_SECONDS)
  }

  suspend fun setHeartbeatIntervalSeconds(intervalSeconds: Int) {
    dataStore.edit { preferences ->
      preferences[HEARTBEAT_INTERVAL_SECONDS] =
        intervalSeconds.coerceAtLeast(MIN_HEARTBEAT_INTERVAL_SECONDS)
    }
  }

  // Units needed to redeem, served by /api/client/config. Falls back to UNITS_EXCHANGE_THRESHOLD
  // when the backend hasn't provided a value (missing field or failed/skipped config fetch).
  fun observeRedeemUnitsAmount(): Flow<Long> =
    dataStore.data.map { preferences ->
      preferences[REDEEM_UNITS_AMOUNT] ?: UNITS_EXCHANGE_THRESHOLD
    }

  suspend fun setRedeemUnitsAmount(amount: Long) {
    dataStore.edit { preferences ->
      preferences[REDEEM_UNITS_AMOUNT] = amount
    }
  }

  /**
   * What one redeem is worth, from /api/client/config's `redeem_reward_usd` (AND-1011); null when
   * the backend did not send a usable one, so the app uses its constant.
   */
  fun observeRedeemRewardUsd(): Flow<BigDecimal?> =
    dataStore.data.map { preferences ->
      preferences[REDEEM_REWARD_USD]?.toBigDecimalOrNull()?.takeIf { it.signum() > 0 }
    }

  /** Stores [amount]; null or not above zero forgets it, so a stale amount is never shown. */
  suspend fun setRedeemRewardUsd(amount: BigDecimal?) {
    dataStore.edit { preferences ->
      if (amount != null && amount.signum() > 0) {
        preferences[REDEEM_REWARD_USD] = amount.toPlainString()
      } else {
        preferences.remove(REDEEM_REWARD_USD)
      }
    }
  }

  fun isPaEServiceEnabled(): Flow<Boolean> =
    dataStore.data.map { preferences ->
      preferences[PAE_SERVICE_ENABLED] ?: true
    }

  suspend fun setPaEServiceEnabled(enabled: Boolean) {
    dataStore.edit { preferences ->
      preferences[PAE_SERVICE_ENABLED] = enabled
    }
  }
}
