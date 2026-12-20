package cm.aptoide.pt.aptoide_network.play_and_earn

import java.time.Instant

/**
 * Why the backend put the account on hold (AND-1008, backend B1): one of five public words the
 * backend maps its rules to. Never a rule name, threshold or window. Sent only while the
 * backend's `RISK_EXPOSE_RESTRICTION_REASON` is on.
 */
enum class PaERestrictionReason {
  MULTIPLE_ACCOUNTS,
  MULTIPLE_DEVICES,
  COUNTRY_CHANGES,
  ANONYMOUS_NETWORK,
  MANUAL;

  companion object {
    /** The backend's word (`country_changes`); anything else, or nothing, is no reason. */
    fun fromApi(value: String?): PaERestrictionReason? {
      val word = value?.trim()?.takeUnless { it.isEmpty() } ?: return null
      return entries.firstOrNull { it.name.equals(word, ignoreCase = true) }
    }
  }
}

/**
 * What the backend says of the restriction in force (AND-1008): that of the ban that ends last,
 * a permanent one first.
 *
 * @param reason null when the backend's word is not one this app knows: the generic sentence.
 * @param endsAt null when permanent or not known.
 */
data class PaERestrictionInfo(
  val reason: PaERestrictionReason?,
  val endsAt: Instant?,
  val permanent: Boolean,
)

/**
 * Reads the three optional fields of the account status or of an `ACCOUNT_RESTRICTED` refusal.
 * Null when none was sent (the backend's switch is off, or the backend is older): nothing is
 * known beyond the restriction itself. A permanent restriction has no end, whatever was sent.
 */
fun paERestrictionInfoOf(
  reason: String?,
  endsAt: String?,
  permanent: Boolean?,
): PaERestrictionInfo? {
  if (reason == null && endsAt == null && permanent == null) return null
  val isPermanent = permanent == true
  return PaERestrictionInfo(
    reason = PaERestrictionReason.fromApi(reason),
    endsAt = if (isPermanent) null else endsAt?.toInstantOrNull(),
    permanent = isPermanent,
  )
}
