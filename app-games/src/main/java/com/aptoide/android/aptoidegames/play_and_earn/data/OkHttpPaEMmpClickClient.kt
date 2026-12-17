package com.aptoide.android.aptoidegames.play_and_earn.data

import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickClient
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume

/**
 * The MMP click as a plain GET, the request it always was (the campaigns client's `knock`), that
 * now keeps the answer (AND-1000): a click that never reached the MMP is an install the MMP will
 * never confirm.
 */
class OkHttpPaEMmpClickClient(private val client: OkHttpClient) : PaEMmpClickClient {

  override suspend fun call(url: String): PaEMmpClickOutcome = withContext(Dispatchers.IO) {
    val request = try {
      Request.Builder().url(url).build()
    } catch (e: IllegalArgumentException) {
      return@withContext PaEMmpClickOutcome.BAD_LINK
    }
    suspendCancellableCoroutine { continuation ->
      client.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          if (continuation.isActive) continuation.resume(PaEMmpClickOutcome.NETWORK_ERROR)
        }

        override fun onResponse(call: Call, response: Response) {
          val outcome = when {
            response.code in 200..399 -> PaEMmpClickOutcome.OK
            // The link itself answered with a redirect: the error is of where it led.
            response.priorResponse != null -> PaEMmpClickOutcome.REDIRECT_ERROR
            else -> PaEMmpClickOutcome.HTTP_ERROR
          }
          response.close()
          if (continuation.isActive) continuation.resume(outcome)
        }
      })
    }
  }
}
