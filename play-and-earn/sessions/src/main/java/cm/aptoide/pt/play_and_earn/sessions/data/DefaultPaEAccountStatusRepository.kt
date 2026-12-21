package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.aptoide_network.play_and_earn.paERestrictionInfoOf

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.format.DateTimeParseException

internal class DefaultPaEAccountStatusRepository(
  private val api: AccountStatusApi,
  private val dispatcher: CoroutineDispatcher,
) : PaEAccountStatusRepository {

  override suspend fun getStatus(): PaEAccountStatusAnswer = withContext(dispatcher) {
    try {
      val body = api.getAccountStatus()
      val firstRedeemAt = body.firstRedeemAt?.toInstantOrNull()
      when (body.restricted) {
        true -> PaEAccountStatusAnswer(
          status = PaEAccountStatus.RESTRICTED,
          restriction = paERestrictionInfoOf(body.reason, body.endsAt, body.permanent),
          firstRedeemAt = firstRedeemAt,
        )

        false -> PaEAccountStatusAnswer(
          status = PaEAccountStatus.NOT_RESTRICTED,
          firstRedeemAt = firstRedeemAt,
        )

        null -> PaEAccountStatusAnswer(PaEAccountStatus.UNKNOWN)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Throwable) {
      // Network, 5xx, an expired sign-in or a body that is not the expected one: nothing is
      // known, and the screens keep whatever they knew. Not a crash.
      Timber.w(e, "Couldn't read the Play & Earn account status")
      PaEAccountStatusAnswer(PaEAccountStatus.UNKNOWN)
    }
  }
}

// A time that cannot be read is no time: the card then follows the units alone, and the backend
// still refuses an early redeem.
private fun String.toInstantOrNull(): Instant? = try {
  Instant.parse(this)
} catch (e: DateTimeParseException) {
  Timber.w(e, "Couldn't read the first-redeem time")
  null
}
