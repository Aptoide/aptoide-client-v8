package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_flags.data.FeatureFlagsLocalRepository
import cm.aptoide.pt.feature_flags.data.FeatureFlagsRepository
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_flags.domain.FeatureFlagsDefaults
import cm.aptoide.pt.feature_flags.domain.FeatureFlagsImpl
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.feature_flags.parseFeatureFlagsDefaults
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.kxml2.io.KXmlParser
import java.io.File
import java.io.IOException
import java.io.StringReader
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

  // What the switch does by itself. The app ships every key off (remote_config_defaults.xml), so
  // its flags always have a word on each surface: see the tests over the shipped defaults below.
  @Test
  fun `A surface the flags say nothing about reads the new services`() = coScenario {
    m Given "flags with no word on any surface, not even a shipped default"
    val backend = SurfaceBackend(Flags())
    val migrated = Surface.entries - NEW_FEATURES

    m When "each surface that moved from v7 is asked where it reads from"
    val answers = migrated.map { backend.readsV1(it) }

    m Then "every one reads the new services"
    assertEquals(migrated.map { true }, answers)
  }

  @Test
  fun `A feature the config says nothing about stays off`() = coScenario {
    m Given "a config with no word on the account or the reviews, and an app view left on"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_appview" to true)))

    m When "the account and the reviews are asked about"
    val answers = NEW_FEATURES.map { backend.readsV1(it) }

    // They are new: there is no v7 to fall back to, and a template without the key, or a
    // first launch without a config, must not show a feature nobody turned on
    m Then "neither is on"
    assertEquals(listOf(false, false), answers)
  }

  @Test
  fun `Only the account and the reviews stay off until the config says so`() = scenario {
    m Given "every surface"

    m When "the ones that are off while the config says nothing are listed"
    val off = Surface.entries.filterNot { it.whenUntold }

    // A surface that moved from v7 must keep reading the new services when its key is
    // missing: adding one here by mistake would send it back to v7 without a word
    m Then "they are the two new features"
    assertEquals(NEW_FEATURES, off)
  }

  @Test
  fun `A feature the config turns on is on`() = coScenario {
    m Given "a config that turns the account and the reviews on, over an app view left on"
    val backend = SurfaceBackend(
      Flags(mutableMapOf("v1_account" to true, "v1_reviews" to true))
    )

    m When "both are asked about"
    val answers = NEW_FEATURES.map { backend.readsV1(it) }

    m Then "both are on"
    assertEquals(listOf(true, true), answers)
  }

  @Test
  fun `The reviews are off while the app view reads v7`() = coScenario {
    m Given "a config that turns the reviews on and sends the app view back to v7"
    val backend = SurfaceBackend(
      Flags(mutableMapOf("v1_reviews" to true, "v1_appview" to false))
    )

    m When "the reviews are asked about"
    val reviews = backend.readsV1(Surface.REVIEWS)

    // A review is of an app the new services know by its package: under a v7 app view the
    // same package may be another app
    m Then "they are off"
    assertFalse(reviews)
  }

  @Test
  fun `The account waits on no other surface`() = coScenario {
    m Given "a config that turns the account on and sends every surface back to v7"
    val flags = Flags(
      (Surface.entries - Surface.ACCOUNT).associate { it.key to false }.toMutableMap()
    )
    flags["v1_account"] = true
    val backend = SurfaceBackend(flags)

    m When "the account is asked about"
    val account = backend.readsV1(Surface.ACCOUNT)

    m Then "it is on, and its key alone was read"
    assertTrue(account)
    assertEquals(listOf("v1_account"), flags.reads)
  }

  @Test
  fun `On a first launch whose config cannot be fetched, a feature stays off`() =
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

      m When "the account is asked about"
      val account = SurfaceBackend(flags).readsV1(Surface.ACCOUNT)

      m Then "it is off"
      assertFalse(account)
    }

  @Test
  fun `A build can be told that the account and the reviews are on`() = scenario {
    m Given "a build told of the app view, the account and the reviews by their names"
    val backend = SurfaceBackend(
      object : FeatureFlags {},
      forced = forcedSurfaces("appview,account,reviews"),
    )

    m When "it is asked what is decided"
    val decided = listOf(Surface.ACCOUNT, Surface.REVIEWS, Surface.SEARCH).map(backend::decided)

    m Then "both features are on, and what it did not name is not"
    assertEquals(listOf(true, true, false), decided)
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
        "ACCOUNT" to "v1_account",
        "REVIEWS" to "v1_reviews",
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
    // Once for search and once for the app view, which search cannot do without
    m Then "the answer is the first one, and the config was read once"
    assertTrue(before)
    assertTrue(after)
    assertEquals(listOf("v1_search", "v1_appview"), flags.reads)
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

    // The app view waits on no other surface, so one decision is one read
    m When "two readers ask about the app view before the flags answer"
    val first = scope.async { backend.readsV1(Surface.APP_VIEW) }
    val second = scope.async { backend.readsV1(Surface.APP_VIEW) }
    scope.runCurrent()
    gate.complete(Unit)

    m Then "both get the same answer, from a single read"
    assertEquals(listOf(true, true), listOf(first.await(), second.await()))
    assertEquals(1, reads)
  }

  @Test
  fun `Two readers asking at once about a surface that waits on another read each key once`() =
    coScenario { scope ->
      m Given "flags that are still being read when a second reader asks"
      val gate = CompletableDeferred<Unit>()
      val reads = mutableListOf<String>()
      val flags = object : FeatureFlags {
        override suspend fun getFlag(key: String, default: Boolean): Boolean {
          reads += key
          gate.await()
          return true
        }
      }
      val backend = SurfaceBackend(flags)

      m When "two readers ask about the listings, which wait on the app view"
      val first = scope.async { backend.readsV1(Surface.LISTINGS) }
      val second = scope.async { backend.readsV1(Surface.LISTINGS) }
      scope.runCurrent()
      gate.complete(Unit)

      m Then "both get the same answer"
      assertEquals(listOf(true, true), listOf(first.await(), second.await()))
      m And "the listings and the app view were each read once"
      assertEquals(listOf("v1_listings", "v1_appview"), reads)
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
  fun `With no shipped defaults, a first launch that cannot fetch reads the new services`() =
    coScenario {
      m Given "the real flags with no shipped defaults, no saved config and no connection"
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
  fun `On a first launch whose config cannot be fetched, the app as shipped reads v7`() =
    coScenario {
      m Given "the flags with the defaults the app ships, no saved config and no connection"
      val flags = shippedFlags(
        fetch = { throw IOException("offline") },
        saved = JSONObject(),
      )
      flags.initialize()

      m When "every surface is asked where it reads from"
      val backend = SurfaceBackend(flags)
      val answers = Surface.entries.associateWith { backend.readsV1(it) }

      // Before APT-370 such a session read the new services while every production key was off
      m Then "none reads the new services"
      assertEquals(Surface.entries.associateWith { false }, answers)
    }

  @Test
  fun `A config saved before the surfaces had keys leaves the app as shipped on v7`() =
    coScenario { scope ->
      m Given "an update over a config saved without any surface key, the fetch on its way"
      val fetched = CompletableDeferred<JSONObject>()
      val flags = shippedFlags(
        fetch = { fetched.await() },
        saved = JSONObject().put("show_play_and_earn", true),
      )
      val initializing = scope.launch { flags.initialize() }
      scope.runCurrent()

      m When "every surface is asked where it reads from"
      val backend = SurfaceBackend(flags)
      val answers = Surface.entries.associateWith { backend.readsV1(it) }
      initializing.cancelAndJoin()

      m Then "none reads the new services"
      assertEquals(Surface.entries.associateWith { false }, answers)
    }

  @Test
  fun `The config turns a surface on over the defaults the app ships`() = coScenario {
    m Given "the app as shipped and a config that names the app view and search, and no other"
    val flags = shippedFlags(
      // the device API sends its values as strings
      fetch = { JSONObject().put("v1_appview", true).put("v1_search", "true") },
      saved = JSONObject(),
    )
    flags.initialize()

    m When "the app view, search and the home are asked where they read from"
    val backend = SurfaceBackend(flags)
    val answers = listOf(Surface.APP_VIEW, Surface.SEARCH, Surface.HOME).map { backend.readsV1(it) }

    m Then "the two the config named read the new services and the home, left out, reads v7"
    assertEquals(listOf(true, true, false), answers)
  }

  @Test
  fun `A saved config with surfaces on outlives a fetch that fails`() = coScenario {
    m Given "the app as shipped, a saved config with the app view and search on, no connection"
    val flags = shippedFlags(
      fetch = { throw IOException("offline") },
      saved = JSONObject().put("v1_appview", "true").put("v1_search", "true"),
    )
    flags.initialize()

    m When "the app view, search and the home are asked where they read from"
    val backend = SurfaceBackend(flags)
    val answers = listOf(Surface.APP_VIEW, Surface.SEARCH, Surface.HOME).map { backend.readsV1(it) }

    m Then "the saved config stands over the shipped defaults"
    assertEquals(listOf(true, true, false), answers)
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

  @Test
  fun `A build told which surfaces read the new services does not ask the config`() =
    coScenario {
      m Given "a build made to read the app view from the new services, whatever the config"
      val flags = Flags(mutableMapOf("v1_appview" to false, "v1_search" to true))
      val backend = SurfaceBackend(flags, forced = setOf(Surface.APP_VIEW))

      m When "the app view and search are asked where they read from"
      val appView = backend.readsV1(Surface.APP_VIEW)
      val search = backend.readsV1(Surface.SEARCH)

      // The build names every surface on the new services: the others are v7's
      m Then "the app view reads the new services and search reads v7"
      assertTrue(appView)
      assertFalse(search)
      m And "the config was not read"
      assertTrue(flags.reads.isEmpty())
    }

  @Test
  fun `A build told that no surface reads the new services reads v7 everywhere`() =
    coScenario {
      m Given "a build made to read v7, and a config with no word on any surface"
      val flags = Flags()
      val backend = SurfaceBackend(flags, forced = emptySet())

      m When "each surface is asked where it reads from"
      val answers = Surface.entries.map { backend.readsV1(it) }

      m Then "every one reads v7, and the config was not read"
      assertEquals(Surface.entries.map { false }, answers)
      assertTrue(flags.reads.isEmpty())
    }

  @Test
  fun `A build told nothing leaves every surface to the config`() = scenario {
    m Given "a build made as CI and the releases make it"

    m When "what it was told is read"
    val forced = forcedSurfaces("")

    m Then "nothing is forced"
    assertNull(forced)
  }

  @Test
  fun `What a build is told names surfaces as their keys do, without the prefix`() = scenario {
    m Given "what a developer passes to a local build"

    m When "it is read"
    val some = forcedSurfaces("appview, search")
    val none = forcedSurfaces("none")

    m Then "the surfaces named are the ones forced, and none means not one"
    assertEquals(setOf(Surface.APP_VIEW, Surface.SEARCH), some)
    assertEquals(emptySet<Surface>(), none)
  }

  @Test
  fun `A surface that does not exist is a mistake, not a silent v7`() = scenario {
    m Given "a build told about a surface nobody knows"

    m When "what it was told is read"
    val failure = runCatching { forcedSurfaces("appview,serach") }.exceptionOrNull()

    m Then "it fails naming the surface and the ones that exist"
    assertInstanceOf(IllegalArgumentException::class.java, failure)
    assertTrue("serach" in failure!!.message!!)
    assertTrue("appview" in failure.message!!)
  }

  // A result of the new services' search names its app by package alone, which only their
  // app view opens right: search reads them when the app view does, and v7 otherwise

  @Test
  fun `Search reads v7 while the app view does, whatever its own switch says`() = coScenario {
    m Given "a config that keeps search on the new services and sends the app view back to v7"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_search" to true, "v1_appview" to false)))

    m When "search is asked where it reads from"
    val search = backend.readsV1(Surface.SEARCH)

    m Then "it reads v7"
    assertFalse(search)
  }

  @Test
  fun `Search reads the new services when the app view reads them too`() = coScenario {
    m Given "a config that keeps both search and the app view on the new services"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_search" to true, "v1_appview" to true)))

    m When "search is asked where it reads from"
    val search = backend.readsV1(Surface.SEARCH)

    m Then "it reads the new services"
    assertTrue(search)
  }

  @Test
  fun `Search sent back to v7 does not ask about the app view`() = coScenario {
    m Given "a config that sends search back to v7"
    val flags = Flags(mutableMapOf("v1_search" to false))
    val backend = SurfaceBackend(flags)

    m When "search is asked where it reads from"
    val search = backend.readsV1(Surface.SEARCH)

    m Then "it reads v7, and the app view is left for whoever asks about it"
    assertFalse(search)
    assertEquals(listOf("v1_search"), flags.reads)
    assertNull(backend.decided(Surface.APP_VIEW))
  }

  @Test
  fun `The app view search was decided with stays the app view's answer`() = coScenario {
    m Given "a search decided while the config kept the app view on the new services"
    val flags = Flags(mutableMapOf("v1_search" to true, "v1_appview" to true))
    val backend = SurfaceBackend(flags)
    backend.readsV1(Surface.SEARCH)

    m When "the config sends the app view back to v7 and the app view is asked"
    flags["v1_appview"] = false
    val appView = backend.readsV1(Surface.APP_VIEW)

    // Search already shows results only the new services' app view can open
    m Then "the app view reads the new services, as search was told, from a single read"
    assertTrue(appView)
    assertEquals(listOf("v1_search", "v1_appview"), flags.reads)
  }

  @Test
  fun `Search follows an app view that was already decided`() = coScenario {
    m Given "an app view decided as v7, and a config that has since turned everything on"
    val flags = Flags(mutableMapOf("v1_appview" to false))
    val backend = SurfaceBackend(flags)
    backend.readsV1(Surface.APP_VIEW)
    flags["v1_appview"] = true

    m When "search is asked where it reads from"
    val search = backend.readsV1(Surface.SEARCH)

    m Then "it reads v7, as the app view of this run does"
    assertFalse(search)
  }

  @Test
  fun `A build told that search alone reads the new services reads v7 for it`() = coScenario {
    m Given "a build told about search and not about the app view"
    val backend = SurfaceBackend(Flags(), forced = setOf(Surface.SEARCH))

    m When "search is asked where it reads from, waiting or not"
    val search = backend.readsV1(Surface.SEARCH)
    val decided = backend.decided(Surface.SEARCH)

    m Then "it reads v7 either way"
    assertFalse(search)
    assertEquals(false, decided)
  }

  @Test
  fun `A build told that search and the app view read the new services reads them`() =
    coScenario {
      m Given "a build told about both"
      val backend = SurfaceBackend(Flags(), forced = setOf(Surface.SEARCH, Surface.APP_VIEW))

      m When "search is asked where it reads from, waiting or not"
      val search = backend.readsV1(Surface.SEARCH)
      val decided = backend.decided(Surface.SEARCH)

      m Then "it reads the new services either way"
      assertTrue(search)
      assertEquals(true, decided)
    }

  @Test
  fun `Every list of the new services waits on the app view, and nothing else waits`() =
    scenario {
      m Given "the surfaces that can be sent back"

      m When "what each one needs is listed"
      val needs = Surface.entries.filter { it.needs != null }.associate { it to it.needs }

      // Each list that moves to the new services needs the app view too: it is added here
      // with the list, not ahead of it. The updates are such a list: each opens its app
      m Then "search, the charts, the categories, the updates and the articles need it"
      m And "the home needs the articles, and through them the app view"
      m And "the reviews need it too: they are of the apps it shows"
      assertEquals(
        mapOf(
          Surface.SEARCH to Surface.APP_VIEW,
          Surface.LISTINGS to Surface.APP_VIEW,
          Surface.CATEGORIES to Surface.APP_VIEW,
          Surface.UPDATES to Surface.APP_VIEW,
          Surface.EDITORIAL to Surface.APP_VIEW,
          Surface.HOME to Surface.EDITORIAL,
          Surface.REVIEWS to Surface.APP_VIEW,
        ),
        needs,
      )
    }

  @Test
  fun `The home reads v7 while the articles or the app view do`() = coScenario {
    // A home of the new services opens its articles by slug and its apps by package
    m Given "a config that sends the articles back, and one that sends the app view back"
    val withoutArticles = SurfaceBackend(Flags(mutableMapOf("v1_editorial" to false)))
    val withoutAppView = SurfaceBackend(Flags(mutableMapOf("v1_appview" to false)))

    m When "each is asked where the home reads from"
    val answers = listOf(
      withoutArticles.readsV1(Surface.HOME),
      withoutAppView.readsV1(Surface.HOME),
    )

    m Then "it reads v7 in both"
    assertEquals(listOf(false, false), answers)
  }

  @Test
  fun `The articles read the new services under a home sent back to v7`() = coScenario {
    m Given "a config that sends the home back to v7"
    val backend = SurfaceBackend(Flags(mutableMapOf("v1_home" to false)))

    m When "the home and the articles are asked where they read from"
    val home = backend.readsV1(Surface.HOME)
    val articles = backend.readsV1(Surface.EDITORIAL)

    m Then "the home reads v7 and the articles the new services"
    assertFalse(home)
    assertTrue(articles)
  }

  @Test
  fun `A build told that the home reads the new services needs the articles named too`() =
    scenario {
      m Given "a build told the home and the app view, and one told all three"
      val two = SurfaceBackend(Flags(), forced = forcedSurfaces("home,appview"))
      val three = SurfaceBackend(Flags(), forced = forcedSurfaces("home,editorial,appview"))

      m When "each is asked what is decided for the home"
      m Then "only the one told all three reads the new services"
      assertEquals(false, two.decided(Surface.HOME))
      assertEquals(true, three.decided(Surface.HOME))
    }

  @ParameterizedTest(name = "{0} reads v7 while the app view does")
  @EnumSource(value = Surface::class, names = ["LISTINGS", "CATEGORIES", "UPDATES"])
  fun `A list reads v7 while the app view does, whatever its own switch says`(
    list: Surface,
  ) = coScenario {
    m Given "a config that keeps the list on the new services and sends the app view back"
    val backend = SurfaceBackend(Flags(mutableMapOf(list.key to true, "v1_appview" to false)))

    m When "the list is asked where it reads from"
    val reads = backend.readsV1(list)

    m Then "it reads v7"
    assertFalse(reads)
  }

  @ParameterizedTest(name = "{0} is decided on its own")
  @EnumSource(value = Surface::class, names = ["LISTINGS", "CATEGORIES"])
  fun `The charts and the categories are sent back one without the other`(
    list: Surface,
  ) = coScenario {
    m Given "a config that sends that list back to v7 and keeps everything else"
    val backend = SurfaceBackend(Flags(mutableMapOf(list.key to false)))

    m When "both lists are asked where they read from"
    val reads = listOf(Surface.LISTINGS, Surface.CATEGORIES).associateWith {
      backend.readsV1(it)
    }

    m Then "only the one sent back reads v7"
    assertEquals(
      mapOf(
        Surface.LISTINGS to (list != Surface.LISTINGS),
        Surface.CATEGORIES to (list != Surface.CATEGORIES),
      ),
      reads,
    )
  }

  @Test
  fun `A build told that the lists read the new services needs the app view named too`() =
    scenario {
      m Given "what a build can be told"

      m When "it is told the lists alone, and the lists with the app view"
      val alone = SurfaceBackend(
        object : FeatureFlags {},
        forced = forcedSurfaces("listings,categories,updates"),
      )
      val withAppView = SurfaceBackend(
        object : FeatureFlags {},
        forced = forcedSurfaces("appview,listings,categories,updates"),
      )

      m Then "alone they read v7, and with the app view they read the new services"
      assertEquals(false, alone.decided(Surface.LISTINGS))
      assertEquals(false, alone.decided(Surface.CATEGORIES))
      assertEquals(true, withAppView.decided(Surface.LISTINGS))
      assertEquals(true, withAppView.decided(Surface.CATEGORIES))
      assertEquals(false, alone.decided(Surface.UPDATES))
      assertEquals(true, withAppView.decided(Surface.UPDATES))
    }

  // A screen that only needs the answer when there already is one must not wait for it

  @Test
  fun `A surface nobody has asked about is not decided yet`() = scenario {
    m Given "a backend whose config has not been read"
    val backend = SurfaceBackend(object : FeatureFlags {}, forced = null)

    m When "it is asked what is decided for the app view"
    val decided = backend.decided(Surface.APP_VIEW)

    m Then "nothing is"
    assertNull(decided)
  }

  @Test
  fun `A surface that was read stays decided, without the config`() = coScenario {
    m Given "a backend that read the app view's switch as v7"
    val backend = SurfaceBackend(
      object : FeatureFlags {
        override suspend fun getFlag(key: String, default: Boolean) = false
      },
      forced = null,
    )
    backend.readsV1(Surface.APP_VIEW)

    m When "it is asked what is decided, for that surface and for another"
    val appView = backend.decided(Surface.APP_VIEW)
    val search = backend.decided(Surface.SEARCH)

    m Then "the app view is decided as v7, and search is still open"
    assertEquals(false, appView)
    assertNull(search)
  }

  @Test
  fun `A build told which surfaces read the new services has every one decided`() = scenario {
    m Given "a build told that only the app view reads the new services"
    val backend = SurfaceBackend(object : FeatureFlags {}, forced = setOf(Surface.APP_VIEW))

    m When "it is asked what is decided"
    val appView = backend.decided(Surface.APP_VIEW)
    val search = backend.decided(Surface.SEARCH)

    m Then "both are, as it was told"
    assertEquals(true, appView)
    assertEquals(false, search)
  }

  /** The real flags over the defaults file the app ships. */
  private fun shippedFlags(
    fetch: suspend () -> JSONObject,
    saved: JSONObject,
  ) = FeatureFlagsImpl(
    settingsRepository = object : FeatureFlagsRepository {
      override suspend fun getFeatureFlags(): JSONObject = fetch()
    },
    settingsLocalRepository = object : FeatureFlagsLocalRepository {
      override suspend fun getFeatureFlags() = saved
      override suspend fun saveFeatureFlags(featureFlags: JSONObject) = Unit
    },
    defaults = Optional.of(FeatureFlagsDefaults { shippedDefaults() }),
  )

  private fun shippedDefaults(): JSONObject {
    val xml = File(System.getProperty("user.dir"), "src/main/res/xml/remote_config_defaults.xml")
    return parseFeatureFlagsDefaults(KXmlParser().apply { setInput(StringReader(xml.readText())) })
  }

  private companion object {
    /** What did not exist under v7: off until the config turns it on. */
    val NEW_FEATURES = listOf(Surface.ACCOUNT, Surface.REVIEWS)
  }
}
