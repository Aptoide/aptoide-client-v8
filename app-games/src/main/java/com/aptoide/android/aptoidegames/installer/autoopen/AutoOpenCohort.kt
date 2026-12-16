package com.aptoide.android.aptoidegames.installer.autoopen

/**
 * The auto-open experiment cohort a download is reported in, appended to its UTM medium.
 * No flag, no tag: only a user the config answered is in a cohort. A user with no answer (key
 * absent, config not loaded yet, unreadable value) gets null, so control is not inflated with
 * users who were never in the test.
 */
fun autoOpenCohort(answer: Boolean?): String? = when (answer) {
  true -> "open-on"
  false -> "open-off"
  null -> null
}
