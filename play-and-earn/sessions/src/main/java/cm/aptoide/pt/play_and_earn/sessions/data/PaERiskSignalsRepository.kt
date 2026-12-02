package cm.aptoide.pt.play_and_earn.sessions.data

/**
 * Sends the phone's device report to the Play & Earn backend (AND-960): what each device check
 * found, so the backend decides instead of the phone.
 *
 * The answer never says what the backend made of it: a phone it does not accept is refused
 * later, at a session start or at the sign-in bonus, with `DEVICE_NOT_SUPPORTED`.
 */
interface PaERiskSignalsRepository {

  /**
   * @param checks every check that ran, by name, as `fired`, `clear` or `failed`. A check
   * switched off is left out.
   * @param appSignature the SHA-256 of the certificate this app is signed with, 64 hex
   * characters, when it can be read.
   */
  suspend fun send(checks: Map<String, String>, appSignature: String?): Result<Unit>
}
