package com.aptoide.android.aptoidegames.experiments

import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.UserProperty

/**
 * Sets the [arm] of [experiment] as a user property named by its config key, so that every event
 * can be split by it; null clears it. Only for [paeMoneyFirst] (AND-1035): Firebase keeps 25 user
 * properties per project and 24 characters of a name, so not every experiment can have one.
 */
internal fun AnalyticsSender.tellArm(experiment: Experiment, arm: String?) {
  if (experiment != paeMoneyFirst) return
  setUserProperties(UserProperty(experiment.configKey, arm))
}
