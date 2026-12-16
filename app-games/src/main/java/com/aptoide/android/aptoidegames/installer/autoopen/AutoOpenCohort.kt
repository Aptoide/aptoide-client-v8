package com.aptoide.android.aptoidegames.installer.autoopen

/**
 * The auto-open experiment cohort a download is reported in, appended to its UTM medium.
 * No answer, no tag: only a user the config answered is in a cohort. A user with no answer (key
 * absent, config not loaded yet, unreadable value) gets null, so control is not inflated with
 * users who were never in the test.
 */
fun autoOpenCohort(answer: Boolean?): String? = when (answer) {
  true -> "open-on"
  false -> "open-off"
  null -> null
}

/**
 * The UTM medium of a download with its cohort: [medium] followed by the cohort, for an app in
 * the test ([eligible]) and a user the config answered. Null for anyone else, whose medium is
 * left as it is, and for a download that has no medium to follow.
 */
internal fun autoOpenUtmMedium(medium: String?, answer: Boolean?, eligible: Boolean): String? {
  val cohort = autoOpenCohort(answer)?.takeIf { eligible } ?: return null
  return medium?.takeIf { it.isNotEmpty() }?.let { "$it-$cohort" }
}
