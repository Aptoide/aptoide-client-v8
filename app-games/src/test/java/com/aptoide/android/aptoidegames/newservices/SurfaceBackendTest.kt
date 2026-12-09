package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_flags.data.FeatureFlagsLocalRepository
import cm.aptoide.pt.feature_flags.data.FeatureFlagsRepository
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_flags.domain.FeatureFlagsImpl
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Optional

@ExperimentalCoroutinesApi
internal class SurfaceBackendTest {

  /** Flags as the config service last gave them, recording each read. */
  private class Flags(private val values: MutableMap<String, Boolean> = mutableMapOf()) :
    FeatureFlags {
    val reads = mutableListOf<String>()

    operator fun set(key: String, value: Boolean) {
      values[key] = value
    }

    override suspend fun getFlag(key: String, default: Boolean): Boolean {
      reads += key
      return values[key] ?: default
    }
  }

  @Test
  fun `A surface the config says nothing about reads the new services`() = coScenario {
    m Given "a config with no word on any surface"
    val backend = SurfaceBackend(Flags())

    m When "each surface is asked where it reads from"
    val answers = Surface.entries.map { backend.readsV1(it) }

    m Then "every one reads the new services"
    assertEquals(Surface.entries.map { true }, answers)
  }

  @Test
  fun `A surface the config sends back reads v7, and only that one`() = coScenario {
    m Given "a config that sends search back to v7"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_search" to false)))

    m When "search and the app view are asked where they read from"
    val search = backend.readsV1(Surface.SEARCH)
    val appView = backend.readsV1(Surface.APP_VIEW)

    m Then "search reads v7 and the app view the new services"
    assertFalse(search)
    assertTrue(appView)
  }

  @Test
  fun `A surface the config keeps on the new services reads them`() = coScenario {
    m Given "a config that says the home reads the new services"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_home" to true)))

    m When "the home is asked where it reads from"
    val home = backend.readsV1(Surface.HOME)

    m Then "it reads the new services"
    assertTrue(home)
  }

  @Test
  fun `Each surface answers to its own key`() = coScenario {
    m Given "the surfaces that can be sent back"

    m When "their keys are listed"
    val keys = Surface.entries.associate { it.name to it.key }

    // The keys are the ones set in the config service: renaming one here orphans its value
    m Then "they are the ones the config service is given"
    assertEquals(
      mapOf(
        "SEARCH" to "v1_search",
        "LISTINGS" to "v1_listings",
        "CATEGORIES" to "v1_categories",
        "APP_VIEW" to "v1_appview",
        "UPDATES" to "v1_updates",
        "HOME" to "v1_home",
        "EDITORIAL" to "v1_editorial",
      ),
      keys,
    )
  }

  @Test
  fun `A surface is decided once and stays so until the app restarts`() = coScenario {
    m Given "a search that was asked while the config kept it on the new services"
    val flags = Flags(mutableMapOf("v1_search" to true))
    val backend = SurfaceBackend(flags)
    val before = backend.readsV1(Surface.SEARCH)

    m When "the config changes its mind and search is asked again"
    flags["v1_search"] = false
    val after = backend.readsV1(Surface.SEARCH)

    // A screen half on one backend and half on the other would mix two catalogs
    m Then "the answer is the first one, and the config was read once"
    assertTrue(before)
    assertTrue(after)
    assertEquals(listOf("v1_search"), flags.reads)
  }

  @Test
  fun `A new start of the app takes the config as it is then`() = coScenario {
    m Given "a config that sent search back to v7 after the app had decided"
    val flags = Flags(mutableMapOf("v1_search" to true))
    SurfaceBackend(flags).readsV1(Surface.SEARCH)
    flags["v1_search"] = false

    m When "the app starts again and search is asked"
    val search = SurfaceBackend(flags).readsV1(Surface.SEARCH)

    m Then "search reads v7"
    assertFalse(search)
  }

  @Test
  fun `Two readers asking at once get one decision`() = coScenario { scope ->
    m Given "flags that are still being read when a second reader asks"
    val gate = CompletableDeferred<Unit>()
    var reads = 0
    val flags = object : FeatureFlags {
      override suspend fun getFlag(key: String, default: Boolean): Boolean {
        val answer = ++reads == 1
        gate.await()
        return answer
      }
    }
    val backend = SurfaceBackend(flags)

    m When "two readers ask about listings before the flags answer"
    val first = scope.async { backend.readsV1(Surface.LISTINGS) }
    val second = scope.async { backend.readsV1(Surface.LISTINGS) }
    scope.runCurrent()
    gate.complete(Unit)

    m Then "both get the same answer, from a single read"
    assertEquals(listOf(true, true), listOf(first.await(), second.await()))
    assertEquals(1, reads)
  }

  @Test
  fun `A reader that goes away before the config answers decides nothing`() = coScenario { scope ->
    m Given "flags that have not answered when the reader asking about search goes away"
    val answer = CompletableDeferred<Boolean>()
    var reads = 0
    val flags = object : FeatureFlags {
      override suspend fun getFlag(key: String, default: Boolean): Boolean {
        reads++
        return answer.await()
      }
    }
    val backend = SurfaceBackend(flags)
    val reader = scope.launch { backend.readsV1(Surface.SEARCH) }
    scope.runCurrent()
    reader.cancelAndJoin()

    m When "the config sends search back to v7 and another reader asks"
    answer.complete(false)
    val search = backend.readsV1(Surface.SEARCH)

    m Then "the flags were read again and their answer stands"
    assertFalse(search)
    assertEquals(2, reads)
  }

  @Test
  fun `On a first launch whose config cannot be fetched, surfaces read the new services`() =
    coScenario {
      m Given "the real flags on a first launch, with no saved config and no connection"
      val flags = FeatureFlagsImpl(
        settingsRepository = object : FeatureFlagsRepository {
          override suspend fun getFeatureFlags(): JSONObject = throw IOException("offline")
        },
        settingsLocalRepository = object : FeatureFlagsLocalRepository {
          override suspend fun getFeatureFlags() = JSONObject()
          override suspend fun saveFeatureFlags(featureFlags: JSONObject) = Unit
        },
        defaults = Optional.empty(),
      )
      flags.initialize()

      m When "search is asked where it reads from"
      val search = SurfaceBackend(flags).readsV1(Surface.SEARCH)

      m Then "it reads the new services"
      assertTrue(search)
    }

  @Test
  fun `On a first launch a surface waits for the config instead of guessing`() =
    coScenario { scope ->
      m Given "the real flags on a first launch, whose fetch is still on its way"
      val fetched = CompletableDeferred<JSONObject>()
      val flags = FeatureFlagsImpl(
        settingsRepository = object : FeatureFlagsRepository {
          override suspend fun getFeatureFlags(): JSONObject = fetched.await()
        },
        settingsLocalRepository = object : FeatureFlagsLocalRepository {
          override suspend fun getFeatureFlags() = JSONObject()
          override suspend fun saveFeatureFlags(featureFlags: JSONObject) = Unit
        },
        defaults = Optional.empty(),
      )
      val initializing = scope.async { flags.initialize() }
      val backend = SurfaceBackend(flags)

      m When "search is asked before the config lands, and the config sends it back to v7"
      val search = scope.async { backend.readsV1(Surface.SEARCH) }
      scope.runCurrent()
      val answeredEarly = search.isCompleted
      fetched.complete(JSONObject().put("v1_search", false))
      initializing.await()

      m Then "there was no answer until the config landed, and then it is v7"
      assertFalse(answeredEarly)
      assertFalse(search.await())
    }
}
