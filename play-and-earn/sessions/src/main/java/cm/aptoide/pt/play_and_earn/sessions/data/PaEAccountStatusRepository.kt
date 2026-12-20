package cm.aptoide.pt.play_and_earn.sessions.data

import java.time.Instant

/** The backend's answer about the signed-in account's standing (AND-951). */
enum class PaEAccountStatus {
  RESTRICTED,
  NOT_RESTRICTED,

  /** The call failed or its answer could not be read: nothing is known either way. */
  UNKNOWN,
}

/**
 * What `GET /api/v1/account/status` says about the signed-in account.
 * @param firstRedeemAt when its first redeem is allowed (AND-1011, B4); null when the backend did
 * not say (no reward yet, the rule off, an older backend) or the call failed.
 */
data class PaEAccountStatusAnswer(
  val restriction: PaEAccountStatus,
  val firstRedeemAt: Instant? = null,
)

/**
 * Whether the backend has restricted the signed-in account for fraud (AND-951). A convenience
 * for showing the restricted screen up front, not a control: the backend still refuses every
 * call of a restricted account on its own.
 */
interface PaEAccountStatusRepository {

  /**
   * The backend's answer; its restriction is [PaEAccountStatus.UNKNOWN] when it could not tell.
   * Failures are not reported.
   */
  suspend fun getAccountStatus(): PaEAccountStatusAnswer
}
