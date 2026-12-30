package com.aptoide.android.aptoidegames.experiments

import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.UserProperty

/**
 * Sets the [arm] of [experiment] as a user property named by its config key, so that every event
 * can be split by it; null clears it. Only for the Play & Earn tests read from the sign-in
 * events, [paeMoneyFirst] (AND-1035) and [paeSignInInfo] (AND-1039): Firebase keeps 25 user
 * properties per project and 24 characters of a name, so not every experiment can have one.
 */
internal fun AnalyticsSender.tellArm(experiment: Experiment, arm: String?) {
  if (experiment.key !in TOLD_AS_USER_PROPERTY) return
  setUserProperties(UserProperty(experiment.configKey, arm))
}

// By key and not by experiment: the experiments are values of another file, set when that file
// is first read.
private val TOLD_AS_USER_PROPERTY = setOf("pae_money_first", "pae_sign_in_info")
