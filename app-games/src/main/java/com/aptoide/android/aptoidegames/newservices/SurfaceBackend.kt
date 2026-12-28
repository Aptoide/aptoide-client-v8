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
 *
 * The last two are not parts that moved: they are features only the new services have, with
 * no v7 behind them. Their key turns them on, and [whenUntold] keeps them off without it.
 *
 * @property whenUntold what a surface does while the config says nothing of its key: a part
 *   that moved reads the new services, a new feature stays off.
 */
internal enum class Surface(val key: String, val whenUntold: Boolean = true) {
  SEARCH("v1_search"),
  LISTINGS("v1_listings"),
  CATEGORIES("v1_categories"),
  APP_VIEW("v1_appview"),
  UPDATES("v1_updates"),
  HOME("v1_home"),
  EDITORIAL("v1_editorial"),

  /** Signing in to the Aptoide account, and what it takes to write as someone. */
  ACCOUNT("v1_account", whenUntold = false),

  /** The reviews of an app: reading them, and writing one when [ACCOUNT] is on too. */
  REVIEWS("v1_reviews", whenUntold = false);

  /**
   * The surface this one cannot read the new services without. A list of theirs names each
   * app by package alone, which only their app view opens right: v7 looks a package up in
   * the store of the brand, and finds another app there or none. The updates are such a
   * list. So does an article of theirs name the apps it writes about. And a home of theirs
   * names its articles by slug, which only their articles are opened by: it needs them, and
   * through them the app view. The reviews are of an app as the new services know it, so
   * they need their app view as well.
   */
  val needs: Surface?
    get() = when (this) {
      SEARCH, LISTINGS, CATEGORIES, UPDATES -> APP_VIEW
      EDITORIAL -> APP_VIEW
      HOME -> EDITORIAL
      REVIEWS -> APP_VIEW
      APP_VIEW, ACCOUNT -> null
    }
}

/**
 * Where each [Surface] reads from. A surface that moved from v7 reads the new services
 * unless the remote config says otherwise: its flag exists to send it back to v7, for
 * everyone or for the countries, versions and share of users the config service picks. A
 * new feature is the other way round: it is off unless the config turns it on, and "reads
 * the new services" then means that it is there at all.
 *
 * While the new services roll out, the defaults the app ships (`remote_config_defaults.xml`)
 * hold every key off. The config is then never silent about a surface: a session that has no
 * config, on a first launch offline or over one saved before the keys existed, reads v7, and
 * only the users the config names read the new services. A config that leaves a key out leaves
 * that surface off too, so a rollout names every surface it needs (see [Surface.needs]).
 *
 * A surface is decided the first time it is asked about and stays so until the app restarts,
 * so that no screen ends up showing two catalogs. On a first launch the answer waits for the
 * config to be fetched, as every flag does.
 *
 * A surface that [needs][Surface.needs] another reads the new services only when both are
 * told to, and deciding it decides the other one with it.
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
  fun decided(surface: Surface): Boolean? = forced?.tells(surface) ?: decided[surface]

  /** Whether [surface] reads the new services. False sends it to v7. */
  suspend fun readsV1(surface: Surface): Boolean {
    forced?.let { return it.tells(surface) }
    return mutex.withLock { decide(surface) }
  }

  // Under the lock. Its own switch first: a surface sent back to v7 asks about nothing else
  private suspend fun decide(surface: Surface): Boolean =
    decided[surface] ?: run {
      val told = featureFlags.getFlag(surface.key, default = surface.whenUntold)
      (told && surface.needs?.let { decide(it) } != false).also { decided[surface] = it }
    }

  private fun Set<Surface>.tells(surface: Surface): Boolean =
    surface in this && surface.needs?.let { tells(it) } != false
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
