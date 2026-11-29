package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import android.content.Context
import com.google.android.play.core.integrity.IntegrityManagerFactory
import com.google.android.play.core.integrity.StandardIntegrityException
import com.google.android.play.core.integrity.StandardIntegrityManager.PrepareIntegrityTokenRequest
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityTokenRequest
import com.google.android.play.core.integrity.model.StandardIntegrityErrorCode
import kotlinx.coroutines.tasks.await

/**
 * Google's Standard Integrity API as it is, untested: the rules are in [PlayIntegrityTokens], and
 * which error code means an expired provider is [isProviderInvalid]. Google's tasks run off the
 * main thread; awaiting them does not block.
 */
internal class PlayIntegrityGateway(private val context: Context) : IntegrityGateway {

  private val manager by lazy { IntegrityManagerFactory.createStandard(context) }

  override suspend fun prepare(cloudProjectNumber: Long): IntegrityTokenProvider {
    val provider = manager.prepareIntegrityToken(
      PrepareIntegrityTokenRequest.builder()
        .setCloudProjectNumber(cloudProjectNumber)
        .build()
    ).await()
    return IntegrityTokenProvider { requestHash ->
      try {
        provider.request(
          StandardIntegrityTokenRequest.builder()
            .setRequestHash(requestHash)
            .build()
        ).await().token()
      } catch (e: StandardIntegrityException) {
        if (isProviderInvalid(e.errorCode)) throw IntegrityProviderInvalidException(e)
        throw e
      }
    }
  }
}

/** Whether Google's [errorCode] means the provider expired and a new one must be prepared. */
internal fun isProviderInvalid(errorCode: Int): Boolean =
  errorCode == StandardIntegrityErrorCode.INTEGRITY_TOKEN_PROVIDER_INVALID
