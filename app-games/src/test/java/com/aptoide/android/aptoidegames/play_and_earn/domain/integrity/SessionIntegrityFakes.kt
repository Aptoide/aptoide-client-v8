package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import kotlinx.coroutines.CompletableDeferred

internal const val FAKE_APP_PACKAGE = "cm.aptoide.pt.dev"

/**
 * Google, faked behind [PaEIntegrityTokens]: a new token per request (`token-1`, `token-2`…),
 * none while [answers] is false, and it throws while [failure] is set. [beforeAnswer] runs while
 * Google "thinks" (e.g. the account changes meanwhile).
 */
internal class FakeIntegrityTokens : PaEIntegrityTokens {
  val asked = mutableListOf<String>()
  var answers = true
  var failure: Exception? = null
  var beforeAnswer: suspend () -> Unit = {}

  override suspend fun tokenFor(requestHash: String): PaEIntegrityToken? {
    asked += requestHash
    beforeAnswer()
    failure?.let { throw it }
    return if (answers) PaEIntegrityToken("token-${asked.size}", FAKE_APP_PACKAGE) else null
  }
}

/** The real token source in front of a Google that never answers: none after 10 seconds. */
internal fun hangingIntegrityTokens(elapsedMillis: () -> Long) = PlayIntegrityTokens(
  cloudProjectNumber = 1L,
  isPlayServicesAvailable = { true },
  gateway = object : IntegrityGateway {
    override suspend fun prepare(cloudProjectNumber: Long) =
      IntegrityTokenProvider { CompletableDeferred<String>().await() }
  },
  appPackage = FAKE_APP_PACKAGE,
  elapsedMillis = elapsedMillis,
)

/** Session starts that never carry a Play Integrity token: signed out, nothing asked. */
internal fun noSessionIntegrity() = PaESessionIntegrity(
  walletAddress = { null },
  tokens = PaEIntegrityTokens.None,
  days = PaEIntegrityDays(dataStore = InMemoryPreferencesDataStore(), nowMillis = { 0L }),
  elapsedMillis = { 0L },
)
