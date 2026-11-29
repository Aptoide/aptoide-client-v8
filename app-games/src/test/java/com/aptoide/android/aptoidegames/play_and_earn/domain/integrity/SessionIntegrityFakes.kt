package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays

/** Session starts that never carry a Play Integrity token: signed out, nothing asked. */
internal fun noSessionIntegrity() = PaESessionIntegrity(
  walletAddress = { null },
  tokens = PaEIntegrityTokens.None,
  days = PaEIntegrityDays(dataStore = InMemoryPreferencesDataStore(), nowMillis = { 0L }),
  elapsedMillis = { 0L },
)
