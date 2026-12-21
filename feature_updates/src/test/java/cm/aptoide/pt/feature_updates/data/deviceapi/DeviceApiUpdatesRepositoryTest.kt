package cm.aptoide.pt.feature_updates.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.ArtifactResponse
import cm.aptoide.pt.device_api.generated.model.DeviceRequest
import cm.aptoide.pt.device_api.generated.model.InstalledAppRequest
import cm.aptoide.pt.device_api.generated.model.RatingResponse
import cm.aptoide.pt.device_api.generated.model.ReleaseResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlsResponse
import cm.aptoide.pt.device_api.generated.model.UpdateStatus
import cm.aptoide.pt.device_api.generated.model.UpdateVerdictResponse
import cm.aptoide.pt.device_api.generated.model.UpdatesRequest
import cm.aptoide.pt.device_api.generated.model.UpdatesResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_updates.domain.ApkData
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

@ExperimentalCoroutinesApi
internal class DeviceApiUpdatesRepositoryTest {

  @Test
  fun `An update the service has is returned with its files and kept`() = coScenario { scope ->
    m Given "a service with an update for the installed app, in an apk, a split and two obbs"
    val world = World(scope) { listOf(wholeUpdate("a.b")) }

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed("a.b")))

    m Then "the update is returned as an app of the new services that can be installed"
    val app = loaded.single()
    assertEquals("a.b" to 2, app.packageName to app.versionCode)
    assertEquals(AppOrigin.DEVICE_API, app.origin)
    assertEquals("a-store", app.store.storeName)
    assertEquals("https://dl/a.b/base.apk", app.file.path)
    assertEquals(listOf("https://dl/a.b/arm64.apk"), app.aab?.baseSplits?.map { it.file.path })
    assertEquals(
      "main.2.a.b.obb" to "patch.2.a.b.obb",
      app.obb?.main?.fileName to app.obb?.patch?.fileName,
    )
    m And "with what the list sorts and shows it by"
    assertEquals("2026-08-18 13:33:50", app.modifiedDate)
    assertEquals(4.5, app.rating.avgRating)
    assertEquals(24, app.minSdk)
    m And "it is kept for the list, the same in every field"
    assertEquals(loaded, world.repository.getUpdates().first())
  }

  @Test
  fun `The service is told the installed apps, the device and the catalog`() =
    coScenario { scope ->
      m Given "a build that reads the catalog of Aptoide Games on a known device"
      val world = World(scope, variant = CatalogVariant.AptoideGames)

      m When "the updates of an installed app are loaded"
      world.repository.loadUpdates(
        listOf(
          ApkData(
            signature = "5E:61:C5:66:08:CA:35:12:64:D0:D6:C3:C1:20:06:30:13:BC:93:E8",
            packageName = "a.b",
            versionCode = 25,
          )
        )
      )

      m Then "the app goes with its signer as forty hex characters, and the device with it"
      assertEquals(
        listOf(
          UpdatesRequest(
            apps = listOf(
              InstalledAppRequest(
                packageName = "a.b",
                versionCode = 25,
                signerSha1 = "5e61c56608ca351264d0d6c3c120063013bc93e8",
              )
            ),
            device = DeviceRequest(
              sdk = 34,
              abis = listOf("arm64-v8a", "armeabi-v7a"),
              tv = false,
              density = 480,
            ),
          )
        ),
        world.service.requests,
      )
      m And "the catalog is named"
      assertEquals(listOf<String?>("aptoide-games"), world.service.variants)
    }

  @Test
  fun `A build that reads the whole catalog names none`() = coScenario { scope ->
    m Given "a build that reads the whole catalog"
    val world = World(scope, variant = CatalogVariant.Whole)

    m When "the updates are loaded"
    world.repository.loadUpdates(listOf(installed("a.b")))

    m Then "no catalog is named"
    assertEquals(listOf<String?>(null), world.service.variants)
  }

  @Test
  fun `Installed apps are asked about a hundred at a time`() = coScenario { scope ->
    m Given "250 installed apps"
    val world = World(scope)
    val apps = (1..250).map { installed("a.b$it") }

    m When "the updates are loaded"
    world.repository.loadUpdates(apps)

    m Then "the service is asked three times, for 100, 100 and 50 of them"
    assertEquals(listOf(100, 100, 50), world.service.requests.map { it.apps.size })
  }

  @Test
  fun `An app the service cannot be asked about is left out`() = coScenario { scope ->
    m Given "apps with no readable signer or a version the service has no room for"
    val world = World(scope)

    m When "their updates are loaded with one that can be asked about"
    world.repository.loadUpdates(
      listOf(
        installed("no.signer").copy(signature = ""),
        installed("short.signer").copy(signature = "AB:CD"),
        installed("no.hex").copy(signature = SIGNER.replace('A', 'G')),
        installed("huge.version").copy(versionCode = Int.MAX_VALUE + 1L),
        installed("negative.version").copy(versionCode = -1),
        installed("a.b"),
      )
    )

    m Then "only that one is asked about"
    assertEquals(listOf(listOf("a.b")), world.service.asked)
  }

  @Test
  fun `Nothing to ask about asks nothing`() = coScenario { scope ->
    m Given "no installed app the service can be asked about"
    val world = World(scope)

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed("a.b").copy(signature = "")))

    m Then "there are none, and the service was not asked"
    assertEquals(emptyList<Any>(), loaded)
    assertEquals(emptyList<Any>(), world.service.requests)
  }

  @Test
  fun `An update the service no longer has is forgotten`() = coScenario { scope ->
    m Given "two kept updates, one of which the service then answers no update for"
    var answers = listOf(update("a.b", 2), update("c.d", 3))
    val world = World(scope) { answers }
    world.repository.loadUpdates(listOf(installed("a.b"), installed("c.d")))
    answers = listOf(noUpdate("a.b"), update("c.d", 3))

    m When "the updates are loaded again"
    val loaded = world.repository.loadUpdates(listOf(installed("a.b"), installed("c.d")))

    m Then "only the other is returned and kept"
    assertEquals(listOf("c.d"), loaded.map { it.packageName })
    assertEquals(listOf("c.d"), world.kept())
  }

  @Test
  fun `An answer that says neither way changes nothing`() = coScenario { scope ->
    m Given "three kept updates"
    var answers = listOf(update("a.b", 2), update("c.d", 3), update("e.f", 4))
    val world = World(scope) { answers }
    val apps = listOf(installed("a.b"), installed("c.d"), installed("e.f"))
    world.repository.loadUpdates(apps)

    m And "a service that answers a status this build does not know, an update with no app"
    m And "and an update whose app has no package"
    answers = listOf(
      UpdateVerdictResponse(packageName = "a.b", status = null, update = null),
      UpdateVerdictResponse(
        packageName = "c.d",
        status = UpdateStatus.UPDATE_AVAILABLE,
        update = null,
      ),
      UpdateVerdictResponse(
        packageName = "e.f",
        status = UpdateStatus.UPDATE_AVAILABLE,
        update = AppResponse(packageName = null, name = "Nameless"),
      ),
    )

    m When "the updates are loaded again"
    val loaded = world.repository.loadUpdates(apps)

    m Then "none is returned, and the three kept ones stay as they were"
    assertEquals(emptyList<Any>(), loaded)
    assertEquals(listOf("a.b" to 2, "c.d" to 3, "e.f" to 4), world.keptVersions())
  }

  @Test
  fun `An answer about an app that was not asked about is ignored`() = coScenario { scope ->
    m Given "a kept update"
    var answers = listOf(update("a.b", 2))
    val world = World(scope) { answers }
    world.repository.loadUpdates(listOf(installed("a.b")))

    m And "a service that answers for other apps than the one asked about"
    answers = listOf(
      update("x.y", 9),
      UpdateVerdictResponse(
        packageName = "c.d",
        status = UpdateStatus.UPDATE_AVAILABLE,
        update = update("x.z", 9).update,
      ),
      noUpdate("a.b"),
    )

    m When "the updates of another installed app are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed("c.d")))

    m Then "nothing is returned, kept or forgotten for them"
    assertEquals(emptyList<Any>(), loaded)
    assertEquals(listOf("a.b"), world.kept())
  }

  @Test
  fun `The last word about an app is the one taken`() = coScenario { scope ->
    m Given "a kept update of one app"
    var answers = listOf(update("a.b", 2))
    val world = World(scope) { answers }
    val apps = listOf(installed("a.b"), installed("c.d"))
    world.repository.loadUpdates(apps)

    m And "a service that then answers twice for each app"
    answers = listOf(update("a.b", 3), noUpdate("a.b"), update("c.d", 4), update("c.d", 5))

    m When "the updates are loaded again"
    val loaded = world.repository.loadUpdates(apps)

    m Then "each app is returned and kept as it was last told"
    assertEquals(listOf("c.d" to 5), loaded.map { it.packageName to it.versionCode })
    assertEquals(listOf("c.d" to 5), world.keptVersions())
  }

  @Test
  fun `An answer that cannot be read costs only itself`() = coScenario { scope ->
    m Given "a service whose answer for one app holds what no app of the contract does"
    val world = World(scope) { listOf(unreadable("a.b"), update("c.d", 3)) }

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed("a.b"), installed("c.d")))

    m Then "the other update is returned and kept"
    assertEquals(listOf("c.d"), loaded.map { it.packageName })
    assertEquals(listOf("c.d"), world.kept())
  }

  // A row past what the database hands back in one piece would break every later read
  @Test
  fun `An update too large to keep is left out`() = coScenario { scope ->
    m Given "a service whose update for one app is larger than a row can be read back"
    val huge = update("a.b", 2).let {
      it.copy(update = it.update?.copy(description = "x".repeat(600_000)))
    }
    val world = World(scope) { listOf(huge, update("c.d", 3)) }

    m When "the updates are loaded"
    val loaded = world.repository.loadUpdates(listOf(installed("a.b"), installed("c.d")))

    m Then "the other update is returned and kept, and the list can still be read"
    assertEquals(listOf("c.d"), loaded.map { it.packageName })
    assertEquals(listOf("c.d"), world.kept())
  }

  @Test
  fun `Updates the service no longer has are forgotten a hundred at a time`() =
    coScenario { scope ->
      m Given "250 kept updates, which the service then has none of"
      var withdrawn = false
      val world = World(scope) { request ->
        request.apps.map { if (withdrawn) noUpdate(it.packageName) else update(it.packageName, 2) }
      }
      val apps = (1..250).map { installed("a.b$it") }
      world.repository.loadUpdates(apps)
      withdrawn = true

      m When "the updates are loaded again"
      world.repository.loadUpdates(apps)

      m Then "none is kept, and no more than a hundred were forgotten in one statement"
      assertEquals(emptyList<Any>(), world.kept())
      assertEquals(250, world.dao.removed.sum())
      assertTrue(world.dao.removed.all { it <= 100 })
    }

  @Test
  fun `A failing chunk costs only its own answers`() = coScenario { scope ->
    m Given "150 installed apps, with kept updates for the first and the last"
    val apps = (1..150).map { installed("a.b$it") }
    var failing = false
    val world = World(scope) { request ->
      if (failing && request.apps.size == 100) throw IOException("no network")
      request.apps
        .filter { it.packageName in setOf("a.b1", "a.b150") }
        .map { update(it.packageName, 2) }
    }
    world.repository.loadUpdates(apps)

    m When "the updates are loaded again and the first hundred cannot be asked about"
    failing = true
    val loaded = world.repository.loadUpdates(apps)

    m Then "the update of the other chunk is returned"
    assertEquals(listOf("a.b150"), loaded.map { it.packageName })
    m And "the one that could not be asked about is still kept"
    assertEquals(listOf("a.b1", "a.b150"), world.kept())
  }

  @Test
  fun `A check that is cancelled does not pass for a failed one`() = coScenario { scope ->
    m Given "a check that is cancelled while the service is asked"
    val world = World(scope) { throw CancellationException("gone") }

    m When "the updates are loaded"
    m Then "the cancellation is told, not swallowed as a chunk that failed"
    assertThrows<CancellationException> {
      world.repository.loadUpdates(listOf(installed("a.b")))
    }
  }

  @Test
  fun `Kept updates are read back by a later start of the app`() = coScenario { scope ->
    m Given "an update kept by an earlier start, next to rows that can no longer be read"
    val earlier = World(scope) { listOf(update("a.b", 2)) }
    earlier.repository.loadUpdates(listOf(installed("a.b")))
    earlier.dao.save(
      listOf(
        DeviceApiAppUpdateData(packageName = "broken", data = "{"),
        DeviceApiAppUpdateData(packageName = "un.readable", data = UNREADABLE),
      )
    )

    m When "a later start reads what is kept"
    val later = World(scope, dao = earlier.dao)
    val kept = later.repository.getUpdates().first()

    m Then "the update is there with its files, the service was not asked, the rows are skipped"
    assertEquals(listOf("a.b" to 2), kept.map { it.packageName to it.versionCode })
    assertEquals("https://dl/a.b/base.apk", kept.single().file.path)
    assertTrue(later.service.requests.isEmpty())
  }

  @Test
  fun `An update carries the attribution calls of its app, also when read back`() =
    coScenario { scope ->
      m Given "an update of an app the service tracks, and what makes the calls"
      val calls = RecordedCalls()
      val tracked = update("a.b", 2).let {
        it.copy(
          update = it.update?.copy(
            trackingUrls = TrackingUrlsResponse(
              download = listOf(
                TrackingUrlResponse(name = "aptoide-mmp", url = "https://mmp.test/d?vercode=2")
              ),
            ),
          ),
        )
      }
      val earlier = World(scope, campaignRepository = calls) { listOf(tracked) }

      m When "the update is loaded, then read back by a later start, and each reports a download"
      val loaded = earlier.repository.loadUpdates(listOf(installed("a.b"))).single()
      val later = World(scope, dao = earlier.dao, campaignRepository = calls)
      val kept = later.repository.getUpdates().first().single()
      listOf(loaded, kept).forEach { it.campaigns?.sendDownloadEvent(type = "aptoide-mmp") }

      m Then "both made the call the service sent, as the automatic updates and the list do"
      assertEquals(List(2) { "https://mmp.test/d?vercode=2" }, calls.made)
    }

  @Test
  fun `An update kept before the service sent attribution calls is read with none`() =
    coScenario { scope ->
      m Given "an update kept by an earlier version of the app, its payload without tracking urls"
      val dao = FakeDao()
      dao.save(
        listOf(
          DeviceApiAppUpdateData(
            packageName = "a.b",
            data = """{"package_name":"a.b","name":"a.b","release":{"version_code":2}}""",
          )
        )
      )

      m When "this version reads what is kept, with what makes the calls"
      val kept = World(scope, dao = dao, campaignRepository = RecordedCalls())
        .repository.getUpdates().first()

      m Then "the update is there, with no campaign"
      assertEquals(listOf("a.b" to 2), kept.map { it.packageName to it.versionCode })
      assertEquals(listOf(null), kept.map { it.campaigns })
    }

  @Test
  fun `Removing an update forgets it by package`() = coScenario { scope ->
    m Given "two kept updates"
    val world = World(scope) { listOf(update("a.b", 2), update("c.d", 3)) }
    world.repository.loadUpdates(listOf(installed("a.b"), installed("c.d")))

    m When "one is removed"
    world.repository.remove(listOf("a.b"))

    m Then "only the other is kept"
    assertEquals(listOf("c.d"), world.kept())
  }

  private class World(
    scope: TestScope,
    variant: CatalogVariant = CatalogVariant.Whole,
    val dao: FakeDao = FakeDao(),
    campaignRepository: CampaignRepository? = null,
    answer: (UpdatesRequest) -> List<UpdateVerdictResponse> = { emptyList() },
  ) {
    val service = Service(answer)
    val repository = DeviceApiUpdatesRepository(
      api = service,
      dao = dao,
      variant = variant,
      storeName = "a-store",
      campaignRepository = campaignRepository,
      deviceProfile = {
        DeviceProfile(
          sdk = 34,
          abis = listOf("arm64-v8a", "armeabi-v7a"),
          tv = false,
          density = 480,
        )
      },
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )

    suspend fun kept(): List<String> = keptVersions().map { it.first }

    suspend fun keptVersions(): List<Pair<String, Int>> = repository.getUpdates().first()
      .map { it.packageName to it.versionCode }
      .sortedBy { it.first }
  }

  private class Service(
    private val answer: (UpdatesRequest) -> List<UpdateVerdictResponse>,
  ) : AppsApi by notFaked() {

    val requests = mutableListOf<UpdatesRequest>()
    val variants = mutableListOf<String?>()
    val asked get() = requests.map { request -> request.apps.map { it.packageName } }

    override suspend fun checkUpdates(
      updatesRequest: UpdatesRequest,
      variant: String?,
    ): UpdatesResponse {
      requests += updatesRequest
      variants += variant
      return UpdatesResponse(results = answer(updatesRequest))
    }
  }

  /** What makes the attribution calls, recording them instead. */
  private class RecordedCalls : CampaignRepository {
    val made = mutableListOf<String>()

    override suspend fun knock(url: String) {
      made += url
    }
  }

  /** An in-memory stand-in for the Room table. */
  private class FakeDao : DeviceApiAppUpdateDao {

    private val rows = MutableStateFlow<Map<String, DeviceApiAppUpdateData>>(emptyMap())

    override fun getAll(): Flow<List<DeviceApiAppUpdateData>> = rows.map { it.values.toList() }

    override suspend fun save(data: List<DeviceApiAppUpdateData>) =
      rows.update { it + data.associateBy { row -> row.packageName } }

    /** How many packages each statement was asked to forget. */
    val removed = mutableListOf<Int>()

    override suspend fun remove(packageNames: List<String>) {
      removed += packageNames.size
      rows.update { it - packageNames.toSet() }
    }
  }

  private companion object {
    const val SIGNER = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD"

    fun installed(packageName: String) =
      ApkData(signature = SIGNER, packageName = packageName, versionCode = 1)

    // A list with nothing in one of its places, which the contract does not allow and the
    // parser lets through
    const val UNREADABLE = """{"package_name": "un.readable", "screenshots": [null]}"""

    fun unreadable(packageName: String) = UpdateVerdictResponse(
      packageName = packageName,
      status = UpdateStatus.UPDATE_AVAILABLE,
      update = Gson().fromJson(
        UNREADABLE.replace("un.readable", packageName),
        AppResponse::class.java,
      ),
    )

    /** An update with everything the list, the app view and the installer read from it. */
    fun wholeUpdate(packageName: String) = update(packageName, 2, splits = listOf("arm64")).let {
      val app = checkNotNull(it.update)
      val release = checkNotNull(app.release)
      it.copy(
        update = app.copy(
          description = "A description",
          whatsNew = "What is new",
          iconUrl = "https://img/icon.png",
          downloads = 1_000_000L,
          rating = RatingResponse(average = 4.5, count = 10),
          aptoideBilling = true,
          release = release.copy(
            minSdk = 24,
            sizeBytes = 110,
            releasedAt = "2026-08-18T13:33:50Z",
            permissions = listOf("android.permission.INTERNET"),
            artifacts = release.artifacts.orEmpty() + listOf(
              ArtifactResponse(
                kind = ArtifactKind.OBB_MAIN,
                url = "https://dl/$packageName/main.obb",
                md5 = "00112233445566778899aabbccddeeff",
                sizeBytes = 1000,
                filename = "main.2.$packageName.obb",
              ),
              ArtifactResponse(
                kind = ArtifactKind.OBB_PATCH,
                url = "https://dl/$packageName/patch.obb",
                md5 = "ffeeddccbbaa99887766554433221100",
                sizeBytes = 100,
                filename = "patch.2.$packageName.obb",
              ),
            ),
          ),
        ),
      )
    }

    fun noUpdate(packageName: String) = UpdateVerdictResponse(
      packageName = packageName,
      status = UpdateStatus.NO_UPDATE,
      update = null,
    )

    fun update(
      packageName: String,
      versionCode: Int,
      splits: List<String> = emptyList(),
    ) = UpdateVerdictResponse(
      packageName = packageName,
      status = UpdateStatus.UPDATE_AVAILABLE,
      update = AppResponse(
        packageName = packageName,
        name = packageName,
        release = ReleaseResponse(
          versionName = "$versionCode.0",
          versionCode = versionCode,
          artifacts = listOf(
            ArtifactResponse(
              kind = ArtifactKind.APK,
              url = "https://dl/$packageName/base.apk",
              md5 = "0123456789abcdef0123456789abcdef",
              sizeBytes = 100,
            )
          ) + splits.map {
            ArtifactResponse(
              kind = ArtifactKind.SPLIT,
              url = "https://dl/$packageName/$it.apk",
              md5 = "fedcba9876543210fedcba9876543210",
              sizeBytes = 10,
              filename = it,
            )
          },
        ),
      ),
    )
  }
}
