package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.aptoide_network.play_and_earn.paERestrictionInfoOf

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber

internal class DefaultPaEAccountStatusRepository(
  private val api: AccountStatusApi,
  private val dispatcher: CoroutineDispatcher,
) : PaEAccountStatusRepository {

  override suspend fun getStatus(): PaEAccountStatusAnswer = withContext(dispatcher) {
    try {
      val body = api.getAccountStatus()
      when (body.restricted) {
        true -> PaEAccountStatusAnswer(
          status = PaEAccountStatus.RESTRICTED,
          restriction = paERestrictionInfoOf(body.reason, body.endsAt, body.permanent),
        )

        false -> PaEAccountStatusAnswer(PaEAccountStatus.NOT_RESTRICTED)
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
