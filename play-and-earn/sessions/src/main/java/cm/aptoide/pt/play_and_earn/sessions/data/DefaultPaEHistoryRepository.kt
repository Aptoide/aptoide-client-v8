package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.play_and_earn.sessions.data.model.EarnedJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.HistoryJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.RedeemedJson
import cm.aptoide.pt.play_and_earn.sessions.domain.PAE_HISTORY_LIMIT
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import timber.log.Timber
import java.time.Instant
import java.time.format.DateTimeParseException

internal class DefaultPaEHistoryRepository(
  private val api: PaEHistoryApi,
  private val dispatcher: CoroutineDispatcher,
) : PaEHistoryRepository {

  override suspend fun getHistory(): PaEHistoryAnswer = withContext(dispatcher) {
    try {
      PaEHistoryAnswer.Loaded(api.getHistory(PAE_HISTORY_LIMIT).toDomain())
    } catch (e: CancellationException) {
      throw e
    } catch (e: HttpException) {
      Timber.w(e, "Couldn't read the Play & Earn history")
      if (e.code().isNotAvailable()) PaEHistoryAnswer.NotAvailable else PaEHistoryAnswer.Failed
    } catch (e: Throwable) {
      Timber.w(e, "Couldn't read the Play & Earn history")
      PaEHistoryAnswer.Failed
    }
  }
}

/**
 * The route is gone (404, the backend rolled back), broken (5xx) or stopped at the edge (403: not
 * yet registered in Cloudflare API Shield; the backend itself never answers 403 here). A 401 is
 * a sign-in problem and the rest a request problem: those are failures.
 */
private fun Int.isNotAvailable(): Boolean = this == 403 || this == 404 || this >= 500

private fun HistoryJson.toDomain() = PaEHistory(
  earned = earned.orEmpty().mapNotNull { it.toDomain() },
  redeemed = redeemed.orEmpty().mapNotNull { it.toDomain() },
  earnedHasMore = earnedHasMore == true,
  redeemedHasMore = redeemedHasMore == true,
)

// A row without units says nothing a user could check: left out.
private fun EarnedJson.toDomain(): PaEEarned? = units?.let {
  PaEEarned(
    title = title,
    appName = appName,
    packageName = packageName,
    units = it,
    at = at?.toInstantOrNull(),
    kind = if (kind == "sign_in_bonus") PaEEarnedKind.SIGN_IN_BONUS else PaEEarnedKind.MISSION,
  )
}

private fun RedeemedJson.toDomain(): PaERedeemed? = units?.let {
  PaERedeemed(
    reward = reward.orEmpty(),
    units = it,
    at = at?.toInstantOrNull(),
    status = status.toRedeemStatus(),
    unitsReturned = unitsReturned == true,
  )
}

// A state this app does not know is still a redeem that took units: "Being checked" is the one
// label that is true of any of them (plan section 3.11).
private fun String?.toRedeemStatus(): PaERedeemStatus = when (this) {
  "requested" -> PaERedeemStatus.REQUESTED
  "sent" -> PaERedeemStatus.SENT
  "being_checked" -> PaERedeemStatus.BEING_CHECKED
  "not_approved" -> PaERedeemStatus.NOT_APPROVED
  else -> PaERedeemStatus.BEING_CHECKED
}

// A time that cannot be read is no time: the row is shown without a date.
private fun String.toInstantOrNull(): Instant? = try {
  Instant.parse(this)
} catch (e: DateTimeParseException) {
  Timber.w(e, "Couldn't read a history time")
  null
}
