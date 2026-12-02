package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.sessions.data.model.RiskSignalsRequestJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

internal class DefaultPaERiskSignalsRepository(
  private val api: RiskSignalsApi,
  private val dispatcher: CoroutineDispatcher,
  private val exceptionHandler: ExceptionHandler,
) : PaERiskSignalsRepository {

  override suspend fun send(checks: Map<String, String>, appSignature: String?): Result<Unit> =
    withContext(dispatcher) {
      try {
        api.send(RiskSignalsRequestJson(checks = checks, appSignature = appSignature))
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: IOException) {
        // Offline or timed out: expected, and the report goes again later. Not reported.
        Result.failure(e)
      } catch (e: Throwable) {
        // A report the backend calls malformed, or an answer that is not the expected one, is
        // ours to fix. Any other HTTP answer (the backend down, a gateway or a sign-in that
        // refuses) is as expected as being offline.
        if (e !is HttpException || e.code() == HTTP_UNPROCESSABLE) {
          exceptionHandler.recordException(e)
        }
        Result.failure(e)
      }
    }
}

private const val HTTP_UNPROCESSABLE = 422
