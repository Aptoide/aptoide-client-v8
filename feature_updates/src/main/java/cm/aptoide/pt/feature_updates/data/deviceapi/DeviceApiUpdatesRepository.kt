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
import cm.aptoide.pt.feature_campaigns.CampaignRepository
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
import timber.log.Timber

/**
 * The updates as the new services answer them for the catalog of this build ([variant]).
 *
 * The service answers for each installed app it is asked about: an update, which comes with
 * the whole app and the files this device installs, or none. Both are taken as told: an
 * update is kept for the list as the payload it came in, and one the service no longer has
 * is forgotten. An answer that says neither - a status this build does not know, an update
 * with no app, one that cannot be read - changes nothing, and so does a chunk that fails.
 *
 * An update carries the attribution calls the service asks for its app, made through
 * [campaignRepository] (null on a build that makes none), also when it is read back from
 * the list: the payload kept is the one that came with them.
 */
class DeviceApiUpdatesRepository(
  private val api: AppsApi,
  private val dao: DeviceApiAppUpdateDao,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val campaignRepository: CampaignRepository?,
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
      dao.replace(
        forgotten = answers.flatMap { it.withdrawn },
        kept = updates.map { it.row },
      )
      updates.map { it.app }
    }

  override fun getUpdates(): Flow<List<App>> = dao.getAll()
    .map { rows -> rows.mapNotNull { it.toApp() } }
    .flowOn(dispatcher)

  override suspend fun remove(packageNames: List<String>) = withContext(dispatcher) {
    dao.replace(forgotten = packageNames, kept = emptyList())
  }

  // A chunk that fails, or whose answer is not one the contract allows, costs only its own
  // answers and forgets nothing
  private suspend fun check(chunk: List<InstalledAppRequest>, device: DeviceRequest): Answers =
    try {
      val verdicts = api.checkUpdates(
        updatesRequest = UpdatesRequest(apps = chunk, device = device),
        variant = variant.slug,
      ).results.orEmpty()
      // Only what was asked about is answered, and each app once: its last word
      val asked = chunk.mapTo(HashSet()) { it.packageName }
      val told = verdicts.filter { it.packageName in asked }.associateBy { it.packageName }.values
      Answers(
        updates = told.mapNotNull { it.toUpdate() },
        withdrawn = told.filter { it.status == UpdateStatus.NO_UPDATE }
          .mapNotNull { it.packageName },
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e, "The updates of %d apps could not be checked", chunk.size)
      Answers(updates = emptyList(), withdrawn = emptyList())
    }

  // An update that cannot be read, or kept, costs only itself
  private fun UpdateVerdictResponse.toUpdate(): Update? {
    if (status != UpdateStatus.UPDATE_AVAILABLE) return null
    val payload = update ?: return null
    return runCatching {
      val app = payload.toApp(storeName, campaignRepository)
        ?.takeIf { it.packageName == packageName }
      val data = gson.toJson(payload)
      // A row past what the database hands back in one piece would break every later read
      app?.takeIf { data.length <= MAX_ROW_LENGTH }
        ?.let { Update(app = it, row = DeviceApiAppUpdateData(it.packageName, data)) }
    }
      .onFailure { Timber.w(it, "The update of %s could not be read", packageName) }
      .getOrNull()
  }

  // A row this build can no longer read is skipped: the next check writes it anew
  private fun DeviceApiAppUpdateData.toApp(): App? =
    runCatching {
      gson.fromJson(data, AppResponse::class.java)?.toApp(storeName, campaignRepository)
    }.getOrNull()

  private class Update(val app: App, val row: DeviceApiAppUpdateData)

  private class Answers(val updates: List<Update>, val withdrawn: List<String>)

  private companion object {
    // The most apps the service takes in one request
    const val CHUNK_SIZE = 100

    // In characters. An app of the service takes a few thousand
    const val MAX_ROW_LENGTH = 500_000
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
