package cm.aptoide.pt.play_and_earn.events.data

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.aptoide_network.play_and_earn.reportUnlessPaERefusal
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.events.data.model.EventErrorJson
import cm.aptoide.pt.play_and_earn.events.data.model.SubmitEventRequestJson
import cm.aptoide.pt.play_and_earn.events.domain.EventType
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import java.net.HttpURLConnection
import javax.inject.Inject

internal class DefaultEventsRepository @Inject constructor(
  private val eventsApi: EventsApi,
  private val dispatcher: CoroutineDispatcher,
  private val exceptionHandler: ExceptionHandler,
) : EventsRepository {

  private val gson = Gson()

  override suspend fun submitEvent(
    eventType: EventType,
    integrity: PaEIntegrityToken?,
  ): Result<Unit> = withContext(dispatcher) {
    try {
      // AND-961: the sign-in bonus is the only event a token goes with.
      val carried = integrity?.takeIf { eventType == EventType.FIRST_SIGN_IN }
      eventsApi.submitEvent(
        SubmitEventRequestJson(
          eventType = eventType,
          integrityToken = carried?.token,
          integrityPackage = carried?.packageName,
        )
      )
      Result.success(Unit)
    } catch (e: HttpException) {
      if (e.code() == HttpURLConnection.HTTP_CONFLICT) {
        // Expected: the event was granted before. Not a failure worth reporting.
        Result.failure(EventAlreadySubmittedException(e.parseErrorDetail() ?: e.message()))
      } else {
        Result.failure(e.toFailure())
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: IOException) {
      // Offline or timed out: expected, and the user may retry. Not reported.
      e.printStackTrace()
      Result.failure(e)
    } catch (e: Throwable) {
      e.printStackTrace()
      exceptionHandler.recordException(e)
      Result.failure(e)
    }
  }

  /**
   * A refusal (AND-953) is expected: it is only logged and comes back as a
   * [PaERefusalException]. So is a 403 with a plain string detail (a per-network limit), which
   * comes back as an [EventForbiddenException], as does any other 403. Any other HTTP failure is
   * reported to Crashlytics. The refusal check peeks the body, so it runs before the detail is
   * read.
   */
  private fun HttpException.toFailure(): Throwable {
    var detail: String? = null
    val refusal = reportUnlessPaERefusal(this) { error ->
      detail = parseErrorDetail()
      val expected = code() == HttpURLConnection.HTTP_FORBIDDEN && detail != null
      if (!expected) exceptionHandler.recordException(error)
    }
    refusal?.let { return PaERefusalException(it, this) }
    // AND-1009: a 403 that is not a known refusal is told apart from a server error.
    if (code() == HttpURLConnection.HTTP_FORBIDDEN) {
      return EventForbiddenException(detail ?: message())
    }
    return EventException(detail ?: message())
  }

  // The error response body has the shape { "detail": "..." }. A 422 (unknown event type) has
  // no detail, so callers fall back to the HttpException message.
  private fun HttpException.parseErrorDetail(): String? = runCatching {
    response()?.errorBody()?.string()
      ?.let { gson.fromJson(it, EventErrorJson::class.java) }
      ?.detail
  }.getOrNull()
}

open class EventException(message: String) : Throwable(message)

// The event was already submitted for this user (HTTP 409).
class EventAlreadySubmittedException(message: String) : EventException(message)

/**
 * The backend refused the event with a 403 that is not a known refusal (AND-1009): no code, or
 * one this app does not know (a per-network limit before it had a code). Told apart from a
 * server error, which a retry may fix.
 */
class EventForbiddenException(message: String) : EventException(message)
