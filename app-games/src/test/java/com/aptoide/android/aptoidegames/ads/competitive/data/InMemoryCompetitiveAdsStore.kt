package com.aptoide.android.aptoidegames.ads.competitive.data

import java.io.IOException

/** What the phone keeps, without a phone. */
internal class InMemoryCompetitiveAdsStore : CompetitiveAdsStore {
  private var state = CompetitiveAdsState()

  /** A disk that fails, both ways. */
  var isBroken = false

  override suspend fun read(): CompetitiveAdsState {
    if (isBroken) throw IOException("broken")
    return state
  }

  override suspend fun update(change: (CompetitiveAdsState) -> CompetitiveAdsState) {
    if (isBroken) throw IOException("broken")
    state = change(state)
  }
}
