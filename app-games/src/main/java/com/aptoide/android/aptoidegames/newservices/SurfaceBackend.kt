package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import com.aptoide.android.aptoidegames.BuildConfig
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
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
 *
 * A local build can be told which surfaces read the new services ([forced], from
 * `-Pv1Surfaces`), to check either side on a device whatever the config says. Such a build
 * does not ask the config: the surfaces it names read the new services and the others v7.
 * CI and the releases are told nothing.
 */
@Singleton
internal class SurfaceBackend(
  private val featureFlags: FeatureFlags,
  private val forced: Set<Surface>?,
) {

  @Inject
  constructor(featureFlags: FeatureFlags) :
    this(featureFlags, forcedSurfaces(BuildConfig.V1_SURFACES))

  private val mutex = Mutex()
  private val decided = ConcurrentHashMap<Surface, Boolean>()

  /**
   * What is already decided for [surface], or null while nobody has asked: for a caller that
   * cannot wait, and only needs to when there is no answer yet.
   */
  fun decided(surface: Surface): Boolean? = forced?.let { surface in it } ?: decided[surface]

  /** Whether [surface] reads the new services. False sends it to v7. */
  suspend fun readsV1(surface: Surface): Boolean {
    forced?.let { return surface in it }
    return mutex.withLock {
      decided[surface]
        ?: featureFlags.getFlag(surface.key, default = true).also { decided[surface] = it }
    }
  }
}

/**
 * The surfaces a build was told to read from the new services: null when it was told
 * nothing, none of them for [NO_SURFACE], else the ones named, each by its key without the
 * prefix all keys share (`appview,search`). A name that is no surface fails, so that a typo
 * does not quietly read v7.
 */
internal fun forcedSurfaces(told: String): Set<Surface>? {
  val names = told.split(',').map { it.trim() }.filter { it.isNotEmpty() }
  if (names.isEmpty()) return null
  if (names == listOf(NO_SURFACE)) return emptySet()
  val known = Surface.entries.associateBy { it.key.removePrefix(KEY_PREFIX) }
  return names.map {
    requireNotNull(known[it]) { "No surface is called '$it': there are ${known.keys}" }
  }.toSet()
}

private const val NO_SURFACE = "none"
private const val KEY_PREFIX = "v1_"
