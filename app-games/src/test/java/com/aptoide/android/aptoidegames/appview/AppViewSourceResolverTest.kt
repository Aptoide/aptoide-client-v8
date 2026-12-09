package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.newservices.Surface
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// A card of a v7 list opens the app view with the v7 id of its app, which the new services
// do not know. While the app view reads them, the package the card also knows is what the
// app is opened by; everywhere else the source is left as it came.
@ExperimentalCoroutinesApi
internal class AppViewSourceResolverTest {

  @Test
  fun `An app opened by id is opened by its package while the app view reads v1`() =
    coScenario {
      m Given "a build that opens by package, with the app view on the new services"
      val resolver = resolver(readsV1 = true)

      m When "an app is opened by its v7 id, its package known"
      val source = resolver.resolve(source = "app_id=42", packageName = "com.example.game")

      m Then "the package is what it is opened by"
      assertEquals("package_name=com.example.game", source)
    }

  @Test
  fun `An app opened by id stays so while the app view reads v7`() = coScenario {
    m Given "a build that opens by package, with the app view sent back to v7"
    val resolver = resolver(readsV1 = false)

    m When "an app is opened by its v7 id, its package known"
    val source = resolver.resolve(source = "app_id=42", packageName = "com.example.game")

    // The id names one app of one store, which a package alone does not on v7
    m Then "the id is what it is opened by"
    assertEquals("app_id=42", source)
  }

  @ParameterizedTest(name = "[{0}]")
  @ValueSource(strings = ["", " "])
  fun `An app whose package is not known is opened as it came`(packageName: String) =
    coScenario {
      m Given "a build that opens by package, with the app view on the new services"
      val resolver = resolver(readsV1 = true)

      m When "an app is opened by its v7 id alone, as an old link does"
      val blank = resolver.resolve(source = "app_id=42", packageName = packageName)
      val missing = resolver.resolve(source = "app_id=42", packageName = null)

      m Then "the id is what it is opened by: v7 is the only one that knows it"
      assertEquals("app_id=42", blank)
      assertEquals("app_id=42", missing)
    }

  @ParameterizedTest(name = "{0}")
  @ValueSource(
    strings = [
      "package_name=com.other.game",
      "package_name=com.other.game/store_name=apps",
      "package_uname=other-game",
    ]
  )
  fun `An app not opened by id is opened as it came`(asked: String) = coScenario {
    m Given "a build that opens by package, with the app view on the new services"
    val resolver = resolver(readsV1 = true)

    m When "an app is opened by something that is not a v7 id"
    val source = resolver.resolve(source = asked, packageName = "com.example.game")

    m Then "the source is untouched"
    assertEquals(asked, source)
  }

  @Test
  fun `A build that does not open by package never asks the switch`() = coScenario {
    m Given "the Play build, whose app view has its own rules"
    val asked = mutableListOf<String>()
    val resolver = AppViewSourceResolver(
      surfaces = SurfaceBackend(
        featureFlags = object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean): Boolean {
            asked += key
            return true
          }
        },
        forced = null,
      ),
      opensByPackage = false,
    )

    m When "an app is opened by its v7 id, its package known"
    val source = resolver.resolve(source = "app_id=42", packageName = "com.example.game")

    m Then "the id is what it is opened by, and no flag was read"
    assertEquals("app_id=42", source)
    assertTrue(asked.isEmpty())
  }

  // The hint ends up in the path of a request: only what a package can be called is taken
  @ParameterizedTest(name = "[{0}]")
  @ValueSource(strings = ["com.example/../other", "com.example game", "com.example?x=1", "a=b"])
  fun `A package that could not be one is not opened by`(packageName: String) = coScenario {
    m Given "a build that opens by package, with the app view on the new services"
    val resolver = resolver(readsV1 = true)

    m When "an app is opened by its v7 id, with something that is no package name beside it"
    val source = resolver.resolve(source = "app_id=42", packageName = packageName)

    m Then "the id is what it is opened by"
    assertEquals("app_id=42", source)
  }

  // The screen draws with what is settled and waits only for what is not: once the switch
  // was read, an app opens without a moment of loading in between

  @Test
  fun `Before the switch was read, an app opened by id is not settled`() = coScenario {
    m Given "a build that opens by package, whose config nobody has asked yet"
    val resolver = resolver(readsV1 = true)

    m When "the screen asks what is settled for an app opened by id, its package known"
    val settled = resolver.settled(source = "app_id=42", packageName = "com.example.game")

    m Then "nothing is: the config decides"
    assertNull(settled)
  }

  @Test
  fun `Once the switch was read, an app opened by id is settled at once`() = coScenario {
    m Given "two builds that open by package, one reading v1 and one v7, both asked once"
    val onV1 = resolver(readsV1 = true)
    val onV7 = resolver(readsV1 = false)
    onV1.resolve(source = "app_id=1", packageName = "com.first.game")
    onV7.resolve(source = "app_id=1", packageName = "com.first.game")

    m When "the screen asks what is settled for the next app"
    val byPackage = onV1.settled(source = "app_id=42", packageName = "com.example.game")
    val byId = onV7.settled(source = "app_id=42", packageName = "com.example.game")

    m Then "each is, with no wait: the package on v1, the id on v7"
    assertEquals("package_name=com.example.game", byPackage)
    assertEquals("app_id=42", byId)
  }

  @Test
  fun `An app not opened by id is settled whatever the switch`() = coScenario {
    m Given "a build that opens by package, whose config nobody has asked yet"
    val resolver = resolver(readsV1 = true)

    m When "the screen asks what is settled for an app opened by package"
    val settled = resolver.settled(source = "package_name=com.example.game", packageName = null)

    m Then "it is the source it came with"
    assertEquals("package_name=com.example.game", settled)
  }

  private fun resolver(readsV1: Boolean) = AppViewSourceResolver(
    surfaces = SurfaceBackend(
      featureFlags = object : FeatureFlags {
        override suspend fun getFlag(key: String, default: Boolean) =
          if (key == Surface.APP_VIEW.key) readsV1 else default
      },
      forced = null,
    ),
    opensByPackage = true,
  )
}
