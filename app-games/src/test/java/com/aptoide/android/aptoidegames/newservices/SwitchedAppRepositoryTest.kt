package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.api.UnamesApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.UnameResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiUnamesDataSource
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

// The details of an app in the direct builds. While the app view reads the new services, an
// app named by package or by its link name is read from them and from nothing else; an app
// named by a v7 id is read from v7, the only one that knows ids. Sent back to v7, every read
// is v7's, exactly as asked.
@ExperimentalCoroutinesApi
internal class SwitchedAppRepositoryTest {

  @Test
  fun `An app named by package is read from the new services`() = coScenario { scope ->
    m Given "the app view reading the new services"
    val world = World(scope)

    m When "an app is read by its package"
    val app = world.repository.getAppMeta("package_name=com.supercell.clashroyale")

    m Then "the new services are asked for it and v7 is not"
    assertEquals(listOf("com.supercell.clashroyale"), world.catalog.details)
    assertTrue(world.v7.calls.isEmpty())
    assertEquals(AppOrigin.DEVICE_API, app.origin)
  }

  @Test
  fun `The store a source names is v7's business, the catalog decides on the new services`() =
    coScenario { scope ->
      m Given "a source as the app view builds it, with the store of the brand"
      val world = World(scope)

      m When "the app is read"
      world.repository.getAppMeta("package_name=com.supercell.clashroyale/store_name=apps")

      m Then "the new services are asked for the package alone"
      assertEquals(listOf("com.supercell.clashroyale"), world.catalog.details)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `An app named as the site links to it is resolved, then read, by the new services`() =
    coScenario { scope ->
      m Given "a name the new services know"
      val world = World(scope, names = mapOf("clash-royale" to "com.supercell.clashroyale"))

      m When "an app is read by that name"
      world.repository.getAppMeta("package_uname=clash-royale")

      m Then "the name is resolved and the package it stands for is read"
      assertEquals(listOf("clash-royale"), world.names.asked)
      assertEquals(listOf("com.supercell.clashroyale"), world.catalog.details)
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A name nobody has is an app the catalog does not hold`() = coScenario { scope ->
    m Given "a name the new services do not know"
    val world = World(scope)

    m When "an app is read by that name"
    val failure = runCatching { world.repository.getAppMeta("package_uname=no-such-name") }
      .exceptionOrNull()

    m Then "it fails as not in the catalog, with nothing read and v7 not asked"
    assertInstanceOf(DeviceApiException.NotInVariant::class.java, failure)
    assertTrue(world.catalog.details.isEmpty())
    assertTrue(world.v7.calls.isEmpty())
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = ["app_id=123456", "app_id=123456/store_name=apps", "", "something-else"])
  fun `What names no package is read from v7, as it was asked`(source: String) =
    coScenario { scope ->
      m Given "a source only v7 can make sense of"
      val world = World(scope)

      m When "the app is read"
      val app = world.repository.getAppMeta(source)

      m Then "v7 is asked with the source untouched and the new services are not"
      assertEquals(listOf("meta:$source"), world.v7.calls)
      assertTrue(world.catalog.details.isEmpty())
      assertSame(world.v7.app, app)
    }

  @Test
  fun `An app asked for by its package alone is read from the new services`() =
    coScenario { scope ->
      m Given "the app view reading the new services"
      val world = World(scope)

      m When "an app is asked for by package, as the background jobs do"
      val app = world.repository.getApp("com.supercell.clashroyale")

      m Then "the new services answer and v7 is not asked"
      assertEquals(listOf("com.supercell.clashroyale"), world.catalog.details)
      assertTrue(world.v7.calls.isEmpty())
      assertEquals(AppOrigin.DEVICE_API, app.origin)
    }

  @ParameterizedTest(name = "{0} is {1}")
  @CsvSource(
    "410, Removed",
    "451, CountryUnavailable",
    "404, NotInVariant",
    "502, Upstream",
    "500, Generic",
  )
  fun `What the new services refuse is not looked for in v7`(status: Int, type: String) =
    coScenario { scope ->
      m Given "new services that refuse the app"
      val world = World(scope, catalogFailure = httpError(status))

      m When "the app is read"
      val failure = runCatching {
        world.repository.getAppMeta("package_name=com.supercell.clashroyale")
      }.exceptionOrNull()

      m Then "the refusal reaches the caller with its meaning"
      assertEquals(type, failure!!::class.simpleName)
      assertEquals(status, (failure as DeviceApiException).statusCode)
      m And "v7 is not asked for a second opinion"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `No connection is told apart and v7 is not tried`() = coScenario { scope ->
    m Given "new services that cannot be reached"
    val world = World(scope, catalogFailure = IOException("offline"))

    m When "the app is read"
    val failure = runCatching {
      world.repository.getAppMeta("package_name=com.supercell.clashroyale")
    }.exceptionOrNull()

    m Then "the failure is the connection's own"
    assertInstanceOf(IOException::class.java, failure)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `A read that is cancelled stays cancelled`() = coScenario { scope ->
    m Given "a read of the new services that is cancelled"
    val world = World(scope, catalogFailure = CancellationException("left the screen"))

    m When "the app is read"
    val failure = runCatching {
      world.repository.getAppMeta("package_name=com.supercell.clashroyale")
    }.exceptionOrNull()

    m Then "the cancellation is passed on and v7 is not asked"
    assertInstanceOf(CancellationException::class.java, failure)
    assertTrue(world.v7.calls.isEmpty())
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(
    strings = [
      "package_name=com.supercell.clashroyale",
      "package_name=com.supercell.clashroyale/store_name=apps",
      "package_uname=clash-royale",
      "app_id=123456",
    ]
  )
  fun `Sent back to v7, every app is read from v7 as it was asked`(source: String) =
    coScenario { scope ->
      m Given "a config that sends the app view back to v7"
      val world = World(scope, readsV1 = false)

      m When "the app is read"
      val app = world.repository.getAppMeta(source)

      m Then "v7 is asked with the source untouched"
      assertEquals(listOf("meta:$source"), world.v7.calls)
      assertSame(world.v7.app, app)
      m And "the new services are asked nothing"
      assertTrue(world.catalog.details.isEmpty())
      assertTrue(world.names.asked.isEmpty())
    }

  @Test
  fun `Sent back to v7, an app asked for by its package alone is v7's`() = coScenario { scope ->
    m Given "a config that sends the app view back to v7"
    val world = World(scope, readsV1 = false)

    m When "an app is asked for by package"
    world.repository.getApp("com.supercell.clashroyale")

    m Then "v7 answers"
    assertEquals(listOf("app:com.supercell.clashroyale"), world.v7.calls)
    assertTrue(world.catalog.details.isEmpty())
  }

  @Test
  fun `The app view is asked about, not another surface`() = coScenario { scope ->
    m Given "a config that sends only search back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "an app is read by its package"
    world.repository.getAppMeta("package_name=com.supercell.clashroyale")

    m Then "the app view still reads the new services"
    assertEquals(listOf("com.supercell.clashroyale"), world.catalog.details)
    assertTrue(world.v7.calls.isEmpty())
  }

  private fun httpError(code: Int) = HttpException(
    Response.error<Any>(code, "{}".toResponseBody("application/problem+json".toMediaType()))
  )

  /** A direct build with its catalog, its link names, its v7 and its config. */
  private class World(
    scope: TestScope,
    readsV1: Boolean = true,
    flags: Map<String, Boolean> = mapOf("v1_appview" to readsV1),
    names: Map<String, String> = emptyMap(),
    catalogFailure: Throwable? = null,
  ) {
    val catalog = Catalog(catalogFailure)
    val names = Names(names)
    val v7 = V7()
    val repository = SwitchedAppRepository(
      v7 = v7,
      apps = DeviceApiAppsDataSource(
        api = catalog,
        variant = CatalogVariant.AptoideGames,
        storeName = "a-store",
        campaignRepository = null,
        deviceProfile = {
          DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
        },
        locale = { null },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      ),
      unames = DeviceApiUnamesDataSource(
        api = this.names,
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      ),
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean) = flags[key] ?: default
        }
      ),
    )
  }

  private class Catalog(private val failure: Throwable?) : AppsApi by notFaked() {
    val details = mutableListOf<String>()

    override suspend fun getApp(
      packageName: String,
      sdk: Int?,
      abi: String?,
      tv: Boolean?,
      density: Int?,
      locale: String?,
      variant: String?,
      country: String?,
    ): AppResponse {
      details += packageName
      failure?.let { throw it }
      return AppResponse(packageName = packageName, name = packageName)
    }
  }

  private class Names(private val known: Map<String, String>) : UnamesApi {
    val asked = mutableListOf<String>()

    override suspend fun getUname(uname: String): UnameResponse {
      asked += uname
      val packageName = known[uname] ?: throw HttpException(
        Response.error<Any>(404, "{}".toResponseBody("application/problem+json".toMediaType()))
      )
      return UnameResponse(packageName = packageName, uname = uname)
    }
  }

  private class V7 : AppRepository {
    val app: App = randomApp.copy(packageName = "v7.app")
    val calls = mutableListOf<String>()

    override suspend fun getApp(packageName: String): App {
      calls += "app:$packageName"
      return app
    }

    override suspend fun getAppMeta(source: String): App {
      calls += "meta:$source"
      return app
    }
  }
}
