package com.aptoide.android.aptoidegames.experiments

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.feature_flags.di.FeatureFlagsDataStore
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The arm each experiment first gave this install, kept so that the user stays in it for as
 * long as the test runs.
 */
internal interface ExperimentPins {
  suspend fun get(experiment: Experiment): String?
  suspend fun set(experiment: Experiment, arm: String)
  suspend fun clear(experiment: Experiment)
}

/** Kept next to the config snapshot and the bucket id the arms are derived from. */
@Singleton
internal class StoredExperimentPins @Inject constructor(
  @FeatureFlagsDataStore private val dataStore: DataStore<Preferences>,
) : ExperimentPins {

  override suspend fun get(experiment: Experiment): String? =
    dataStore.data.first()[experiment.pin]

  override suspend fun set(experiment: Experiment, arm: String) {
    dataStore.edit { it[experiment.pin] = arm }
  }

  override suspend fun clear(experiment: Experiment) {
    dataStore.edit { it.remove(experiment.pin) }
  }

  private val Experiment.pin get() = stringPreferencesKey(PIN_PREFIX + key)

  private companion object {
    const val PIN_PREFIX = "experimentArm_"
  }
}
