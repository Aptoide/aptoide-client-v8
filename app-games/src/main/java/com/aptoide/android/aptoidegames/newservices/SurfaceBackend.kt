package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A part of the app that reads either the new services or v7, and the [key] of the remote
 * config flag that can send it back to v7. A key is set in the config service, so renaming
 * one here orphans its value.
 */
internal enum class Surface(val key: String) {
  SEARCH("v1_search"),
  LISTINGS("v1_listings"),
  CATEGORIES("v1_categories"),
  APP_VIEW("v1_appview"),
  UPDATES("v1_updates"),
  HOME("v1_home"),
  EDITORIAL("v1_editorial"),
}

/**
 * Where each [Surface] reads from. A surface reads the new services unless the remote config
 * says otherwise: its flag exists to send it back to v7, for everyone or for the countries,
 * versions and share of users the config service picks.
 *
 * A surface is decided the first time it is asked about and stays so until the app restarts,
 * so that no screen ends up showing two catalogs. On a first launch the answer waits for the
 * config to be fetched, as every flag does.
 */
@Singleton
internal class SurfaceBackend @Inject constructor(
  private val featureFlags: FeatureFlags,
) {

  private val mutex = Mutex()
  private val decided = mutableMapOf<Surface, Boolean>()

  /** Whether [surface] reads the new services. False sends it to v7. */
  suspend fun readsV1(surface: Surface): Boolean = mutex.withLock {
    decided.getOrPut(surface) { featureFlags.getFlag(surface.key, default = true) }
  }
}
