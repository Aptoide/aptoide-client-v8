package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.ArtifactResponse
import cm.aptoide.pt.device_api.generated.model.ReleaseResponse
import cm.aptoide.pt.device_api.generated.model.UpdateStatus
import cm.aptoide.pt.device_api.generated.model.UpdateVerdictResponse
import cm.aptoide.pt.device_api.generated.model.UpdatesRequest
import cm.aptoide.pt.device_api.generated.model.UpdatesResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_updates.data.UpdatesRepository
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateDao
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateData
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiUpdatesRepository
import cm.aptoide.pt.feature_updates.domain.ApkData
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException

@ExperimentalCoroutinesApi
internal class SwitchedUpdatesRepositoryTest {

  private val installed = ApkData(
    signature = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD",
    packageName = "a.b",
    versionCode = 1,
  )

  @Test
  fun `The updates are checked on the new services, and v7 is not asked`() =
    coScenario { scope ->
      m Given "a config that sends nothing back to v7"
      val world = World(scope)

      m When "the updates are loaded"
      val loaded = world.repository.loadUpdates(listOf(installed))

      m Then "the update of the new services is returned"
      assertEquals(listOf("a.b" to 7), loaded.map { it.packageName to it.versionCode })
      m And "v7 was not asked"
      assertEquals(listOf(listOf("a.b")), world.service.asked)
      assertEquals(emptyList<Any>(), world.v7.asked)
    }

  // The update opens the app view by package, which only the new services' own opens right
  @ParameterizedTest(name = "with {0} sent back")
  @ValueSource(strings = ["v1_updates", "v1_appview"])
  fun `Sent back to v7, or with the app view sent back, the updates are checked on v7`(
    key: String,
  ) = coScenario { scope ->
    m Given "a config that sends that surface back to v7"
    val world = World(scope, flags = mapOf(key to false))

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed))

    m Then "the update of v7 is returned, and the new services are not asked"
    assertEquals(listOf("a.b" to 2), loaded.map { it.packageName to it.versionCode })
    assertEquals(listOf(listOf(installed)), world.v7.asked)
    assertEquals(emptyList<Any>(), world.service.asked)
  }

  @ParameterizedTest(name = "updates on the new services: {0}")
  @ValueSource(booleans = [true, false])
  fun `The list shows what the backend in use keeps, never both`(v1: Boolean) =
    coScenario { scope ->
      m Given "updates kept from both backends, by earlier starts of the app"
      val world = World(
        scope,
        flags = mapOf("v1_updates" to v1),
        keptByV7 = listOf(randomApp.copy(packageName = "kept.v7")),
      )
      world.dao.save(listOf(DeviceApiAppUpdateData("kept.v1", KEPT_BY_V1)))

      m When "the kept updates are read"
      val kept = world.repository.getUpdates().first()

      m Then "they are those of the backend in use alone"
      assertEquals(listOf(if (v1) "kept.v1" else "kept.v7"), kept.map { it.packageName })
    }

  @ParameterizedTest(name = "updates on the new services: {0}")
  @ValueSource(booleans = [true, false])
  fun `An update is removed from the backend in use, and the other is left alone`(
    v1: Boolean,
  ) = coScenario { scope ->
    m Given "an update of the same app kept from both backends"
    val world = World(
      scope,
      flags = mapOf("v1_updates" to v1),
      keptByV7 = listOf(randomApp.copy(packageName = "a.b")),
    )
    world.dao.save(listOf(DeviceApiAppUpdateData("a.b", KEPT_BY_V1)))

    m When "it is removed"
    world.repository.remove(listOf("a.b"))

    m Then "only the backend in use forgot it"
    assertEquals(if (v1) emptyList() else listOf(listOf("a.b")), world.v7.removed)
    assertEquals(if (v1) emptyList() else listOf("a.b"), world.dao.packages())
  }

  @Test
  fun `A check the new services fail does not fall back to v7`() = coScenario { scope ->
    m Given "new services that cannot be reached"
    val world = World(scope, failure = IOException("no network"))

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed))

    m Then "there are none, and v7 was not asked instead"
    assertEquals(listOf(listOf("a.b")), world.service.asked)
    assertEquals(emptyList<Any>(), loaded)
    assertEquals(emptyList<Any>(), world.v7.asked)
  }

  // The updates are built when the app starts, on its main thread, for every user
  @ParameterizedTest(name = "updates on the new services: {0}")
  @ValueSource(booleans = [true, false])
  fun `The client of the new services is built only by a build that reads them`(
    v1: Boolean,
  ) = coScenario { scope ->
    m Given "a config that says where the updates are read"
    val world = World(scope, flags = mapOf("v1_updates" to v1))
    val builtAtStart = world.v1Built

    m When "the updates are loaded and the kept ones read"
    world.repository.loadUpdates(listOf(installed))
    world.repository.getUpdates().first()

    m Then "nothing was built at the start, and afterwards only what the updates read"
    assertEquals(0, builtAtStart)
    assertEquals(if (v1) 1 else 0, world.v1Built)
  }

  // The list is built when the app starts, before anything may wait for the config
  @Test
  fun `Nothing is decided while the kept updates are not read`() = coScenario { scope ->
    m Given "a config that has not been asked anything"
    val world = World(scope)

    m When "the kept updates are asked for and not read"
    world.repository.getUpdates()

    m Then "the config was not asked"
    assertEquals(emptyList<Any>(), world.flagsRead)
  }

  @Test
  fun `Reading the kept updates decides the backend`() = coScenario { scope ->
    m Given "a config that has not been asked anything"
    val world = World(scope)

    m When "the kept updates are read"
    world.repository.getUpdates().first()

    m Then "it was asked about the updates and the app view they need"
    assertEquals(listOf("v1_updates", "v1_appview"), world.flagsRead)
  }

  private class World(
    scope: TestScope,
    flags: Map<String, Boolean> = emptyMap(),
    keptByV7: List<App> = emptyList(),
    failure: Throwable? = null,
  ) {
    val service = Service(failure)
    val dao = FakeDao()
    val v7 = V7(keptByV7)
    val flagsRead = mutableListOf<String>()
    var v1Built = 0
    private val v1 by lazy {
      v1Built++
      DeviceApiUpdatesRepository(
        api = service,
        dao = dao,
        variant = CatalogVariant.Whole,
        storeName = "a-store",
        campaignRepository = null,
        deviceProfile = { DeviceProfile(sdk = 34, abis = emptyList(), tv = false, density = 480) },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      )
    }
    val repository = SwitchedUpdatesRepository(
      v7 = v7,
      v1 = { v1 },
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean): Boolean {
            flagsRead += key
            return flags[key] ?: default
          }
        },
        forced = null,
      ),
    )
  }

  /** The new services, with version 7 of whatever is asked about. */
  private class Service(private val failure: Throwable?) : AppsApi by notFaked() {

    val asked = mutableListOf<List<String>>()

    override suspend fun checkUpdates(
      updatesRequest: UpdatesRequest,
      variant: String?,
    ): UpdatesResponse {
      asked += updatesRequest.apps.map { it.packageName }
      failure?.let { throw it }
      return UpdatesResponse(
        results = updatesRequest.apps.map {
          UpdateVerdictResponse(
            packageName = it.packageName,
            status = UpdateStatus.UPDATE_AVAILABLE,
            update = AppResponse(
              packageName = it.packageName,
              release = ReleaseResponse(
                versionCode = 7,
                artifacts = listOf(
                  ArtifactResponse(kind = ArtifactKind.APK, url = "https://dl/base.apk")
                ),
              ),
            ),
          )
        }
      )
    }
  }

  /** v7, with version 2 of whatever is asked about. */
  private class V7(kept: List<App>) : UpdatesRepository {

    val asked = mutableListOf<List<ApkData>>()
    val removed = mutableListOf<List<String>>()
    private val kept = MutableStateFlow(kept)

    override suspend fun loadUpdates(apksData: List<ApkData>): List<App> {
      asked += apksData
      return apksData.map { randomApp.copy(packageName = it.packageName, versionCode = 2) }
    }

    override fun getUpdates(): Flow<List<App>> = kept

    override suspend fun remove(packageNames: List<String>) {
      removed += packageNames
    }
  }

  private class FakeDao : DeviceApiAppUpdateDao {

    private val rows = MutableStateFlow<Map<String, DeviceApiAppUpdateData>>(emptyMap())

    suspend fun packages(): List<String> = rows.first().keys.toList()

    override fun getAll(): Flow<List<DeviceApiAppUpdateData>> = rows.map { it.values.toList() }

    override suspend fun save(data: List<DeviceApiAppUpdateData>) =
      rows.update { it + data.associateBy { row -> row.packageName } }

    override suspend fun remove(packageNames: List<String>) =
      rows.update { it - packageNames.toSet() }
  }

  private companion object {
    const val KEPT_BY_V1 = """{"package_name": "kept.v1", "release": {"version_code": 7}}"""
  }
}
