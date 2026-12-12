package cm.aptoide.pt.feature_updates.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.DeviceRequest
import cm.aptoide.pt.device_api.generated.model.InstalledAppRequest
import cm.aptoide.pt.device_api.generated.model.UpdateStatus
import cm.aptoide.pt.device_api.generated.model.UpdateVerdictResponse
import cm.aptoide.pt.device_api.generated.model.UpdatesRequest
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.deviceapi.toApp
import cm.aptoide.pt.feature_updates.data.UpdatesRepository
import cm.aptoide.pt.feature_updates.domain.ApkData
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The updates as the new services answer them for the catalog of this build ([variant]).
 *
 * The service answers for each installed app it is asked about: an update, which comes with
 * the whole app and the files this device installs, or none. Both are taken as told: an
 * update is kept for the list as the payload it came in, and one the service no longer has
 * is forgotten. An answer that says neither - a status this build does not know, an update
 * with no app - changes nothing, and so does a chunk that fails.
 */
class DeviceApiUpdatesRepository(
  private val api: AppsApi,
  private val dao: DeviceApiAppUpdateDao,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val deviceProfile: () -> DeviceProfile,
  private val dispatcher: CoroutineDispatcher,
) : UpdatesRepository {

  private val gson = Gson()

  override suspend fun loadUpdates(apksData: List<ApkData>): List<App> =
    withContext(dispatcher) {
      val device = deviceProfile().toDeviceRequest()
      val answers = coroutineScope {
        apksData.mapNotNull { it.toInstalledApp() }
          .chunked(CHUNK_SIZE)
          .map { chunk -> async { check(chunk, device) } }
          .awaitAll()
      }
      val updates = answers.flatMap { it.updates }
      answers.flatMap { it.withdrawn }.chunked(CHUNK_SIZE).forEach { dao.remove(it) }
      dao.save(
        updates.map { (app, payload) ->
          DeviceApiAppUpdateData(packageName = app.packageName, data = gson.toJson(payload))
        }
      )
      updates.map { (app, _) -> app }
    }

  override fun getUpdates(): Flow<List<App>> = dao.getAll()
    .map { rows -> rows.mapNotNull { it.toApp() } }
    .flowOn(dispatcher)

  override suspend fun remove(packageNames: List<String>) = withContext(dispatcher) {
    packageNames.chunked(CHUNK_SIZE).forEach { dao.remove(it) }
  }

  private suspend fun check(chunk: List<InstalledAppRequest>, device: DeviceRequest): Answers {
    val verdicts = try {
      api.checkUpdates(
        updatesRequest = UpdatesRequest(apps = chunk, device = device),
        variant = variant.slug,
      ).results.orEmpty()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      emptyList() // A failing chunk costs only its own answers, and forgets nothing
    }
    // Only what was asked about is answered: an answer names an app this device installs
    val asked = chunk.mapTo(HashSet()) { it.packageName }
    val told = verdicts.filter { it.packageName in asked }
    return Answers(
      updates = told.mapNotNull { it.toUpdate() },
      withdrawn = told.filter { it.status == UpdateStatus.NO_UPDATE }.mapNotNull { it.packageName },
    )
  }

  private fun UpdateVerdictResponse.toUpdate(): Pair<App, AppResponse>? {
    if (status != UpdateStatus.UPDATE_AVAILABLE) return null
    val payload = update ?: return null
    val app = payload.toApp(storeName)?.takeIf { it.packageName == packageName } ?: return null
    return app to payload
  }

  // A row this build can no longer read is skipped: the next check writes it anew
  private fun DeviceApiAppUpdateData.toApp(): App? =
    runCatching { gson.fromJson(data, AppResponse::class.java) }.getOrNull()?.toApp(storeName)

  private class Answers(
    val updates: List<Pair<App, AppResponse>>,
    val withdrawn: List<String>,
  )

  private companion object {
    // The most apps the service takes in one request
    const val CHUNK_SIZE = 100
  }
}

// The service refuses a whole request for one app it cannot read, so an app is asked about
// only as the contract takes it: a package, a version it has room for, and the signer as the
// forty hex characters of its SHA-1, which this client otherwise writes with colons between
private fun ApkData.toInstalledApp(): InstalledAppRequest? {
  val signer = signature.replace(":", "").lowercase()
  if (packageName.isEmpty() || !signer.matches(A_SIGNER)) return null
  if (versionCode !in 0..Int.MAX_VALUE) return null
  return InstalledAppRequest(
    packageName = packageName,
    versionCode = versionCode.toInt(),
    signerSha1 = signer,
  )
}

private val A_SIGNER = Regex("[0-9a-f]{40}")

private fun DeviceProfile.toDeviceRequest() = DeviceRequest(
  sdk = sdk,
  abis = abis,
  tv = tv,
  density = density,
)
