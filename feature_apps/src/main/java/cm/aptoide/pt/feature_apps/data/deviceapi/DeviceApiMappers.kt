package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.aptoide_network.data.network.model.Screenshot
import cm.aptoide.pt.device_api.generated.model.AppCategoryResponse
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.ArtifactResponse
import cm.aptoide.pt.device_api.generated.model.RatingResponse
import cm.aptoide.pt.device_api.generated.model.ScanVerdict
import cm.aptoide.pt.device_api.generated.model.ScreenshotResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlsResponse
import cm.aptoide.pt.feature_apps.data.Aab
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.Obb
import cm.aptoide.pt.feature_apps.data.Split
import cm.aptoide.pt.feature_apps.domain.AppCatalogCategory
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.domain.Store
import cm.aptoide.pt.feature_apps.domain.Votes
import cm.aptoide.pt.feature_campaigns.CampaignImpl
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_campaigns.CampaignTuple
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A device API summary as an [App], for cards and lists. It holds what identifies and shows
 * the app and nothing to install it with - its details are fetched when it is opened.
 *
 * A summary describes the release the app's page serves when no device is asked for: its
 * version, its install size, who publishes it and how its scan went. The details resolve a
 * release for the device, so they may say otherwise.
 *
 * What the device API does not send is left empty rather than made up: no v7 id, so the app
 * is addressed by its package; no store flags. Null when there is no package name, as nothing
 * could be done with such an app.
 *
 * Size and version name are those of the newest published build; the details may report
 * another build, the one resolved for the device. Where the service does not have them
 * (search results and some listings today) they stay unknown: no size and no version name.
 *
 * [storeName] is the store this build reads, which is what install analytics report.
 * [campaignRepository] makes the attribution calls the service asks for the app, as it does
 * for an app of v7; null on a build that makes none: see [toCampaign].
 */
fun AppSummaryResponse.toApp(storeName: String, campaignRepository: CampaignRepository?): App? {
  val downloads = downloads.toDownloads()
  return deviceApiSummaryApp(
    packageName = packageName,
    name = name,
    icon = iconUrl,
    storeName = storeName,
    rating = rating.toRating(),
    downloads = downloads,
    featureGraphic = featureGraphicUrl,
    isAppCoins = aptoideBilling == true,
    updateDate = updatedAt?.toV7Date(),
    versionName = versionName,
    size = sizeBytes,
    publisher = publisherName,
    trustRank = trust?.scanVerdict.toTrustRank(),
    summary = summary,
    firstReleasedAt = firstReleasedAt,
    category = category?.toCatalogCategory(),
    campaigns = trackingUrls.toCampaign(campaignRepository),
  )
}

/**
 * An app the new services name without describing it for a device, as a summary does and as
 * an article does of the apps it writes about: enough to show the app in a row and to open
 * it by its package, nothing to install it with. Null when [packageName] is not one.
 *
 * [campaigns] are the attribution calls made for the app, null for one the service does not
 * track or that comes with no calls, as the apps an article names do.
 */
fun deviceApiSummaryApp(
  packageName: String?,
  name: String?,
  icon: String?,
  storeName: String,
  rating: Rating = null.toRating(),
  downloads: Int = 0,
  featureGraphic: String? = null,
  isAppCoins: Boolean = false,
  updateDate: String? = null,
  versionName: String? = null,
  size: Long? = null,
  publisher: String? = null,
  trustRank: String? = null,
  summary: String? = null,
  firstReleasedAt: String? = null,
  category: AppCatalogCategory? = null,
  campaigns: CampaignImpl?,
): App? {
  val appPackage = packageName?.takeIf { it.matches(A_PACKAGE) } ?: return null
  return App(
    appId = 0L,
    name = name.orEmpty(),
    packageName = appPackage,
    md5 = "",
    icon = icon.orEmpty(),
    malware = trustRank,
    rating = rating,
    pRating = rating,
    downloads = downloads,
    pDownloads = downloads,
    versionName = versionName.said().orEmpty(),
    versionCode = 0,
    featureGraphic = featureGraphic.orEmpty(),
    isAppCoins = isAppCoins,
    screenshots = emptyList(),
    description = null,
    news = null,
    videos = emptyList(),
    store = Store(
      storeName = storeName,
      icon = "",
      apps = null,
      subscribers = null,
      downloads = null
    ),
    releaseDate = null,
    modifiedDate = updateDate.orEmpty(),
    updateDate = updateDate,
    website = null,
    email = null,
    privacyPolicy = null,
    permissions = null,
    // The size of everything the release installs, for what reads App.appSize, and no
    // file: none is listed here. None, or one that is zero or less, reads as unknown
    file = File(md5 = "", size = size?.takeIf { it > 0 } ?: 0L, path = "", path_alt = ""),
    aab = null,
    obb = null,
    bdsFlags = null,
    developerName = publisher.said(),
    campaigns = campaigns,
    signature = null,
    origin = AppOrigin.DEVICE_API,
    category = category,
    summary = summary.said(),
    firstReleasedAt = firstReleasedAt?.takeIf { it.isADay() },
  )
}

/**
 * A device API detail as an [App], with everything the app view shows and, when the release
 * has an apk artifact, what the Aptoide installer needs. Under the Play catalog the release
 * is empty, and so are version, size and file.
 *
 * As with a summary, what the device API does not send is left empty, there is no app
 * without a package name, and [campaignRepository] makes the attribution calls of the app.
 */
fun AppResponse.toApp(storeName: String, campaignRepository: CampaignRepository?): App? {
  val packageName = packageName?.takeIf { it.matches(A_PACKAGE) } ?: return null
  // The detail dates its latest release and nothing else, so it stands for every date the app
  // shows, release and update alike
  val releaseDate = release?.releasedAt?.toV7Date()
  val downloads = downloads.toDownloads()
  val rating = rating.toRating()
  val artifacts = release?.artifacts.orEmpty()
  val apk = artifacts.firstOrNull { it.kind == ArtifactKind.APK }
  return App(
    appId = 0L,
    name = name.orEmpty(),
    packageName = packageName,
    md5 = apk?.md5.orEmpty(),
    icon = iconUrl.orEmpty(),
    malware = trust?.scanVerdict.toTrustRank(),
    rating = rating,
    pRating = rating,
    downloads = downloads,
    pDownloads = downloads,
    versionName = release?.versionName.orEmpty(),
    versionCode = release?.versionCode ?: 0,
    featureGraphic = featureGraphicUrl.orEmpty(),
    isAppCoins = aptoideBilling == true,
    screenshots = screenshots.orEmpty().mapNotNull { it.toScreenshot() },
    description = description,
    news = whatsNew,
    videos = videos.orEmpty().mapNotNull { it.url?.takeIf { url -> url.isNotBlank() } },
    store = Store(
      storeName = storeName,
      icon = "",
      apps = null,
      subscribers = null,
      downloads = null
    ),
    releaseDate = releaseDate,
    modifiedDate = releaseDate.orEmpty(),
    releaseUpdateDate = releaseDate,
    updateDate = releaseDate,
    website = developerWebsite,
    email = developerEmail,
    privacyPolicy = privacyPolicyUrl,
    // An empty list reads as unknown, which the app view hides
    permissions = release?.permissions?.takeIf { it.isNotEmpty() },
    file = apk.toFile(),
    aab = artifacts.toAab(),
    obb = artifacts.toObb(),
    bdsFlags = null,
    developerName = publisherName.said(),
    campaigns = trackingUrls.toCampaign(campaignRepository),
    signature = null,
    origin = AppOrigin.DEVICE_API,
    minSdk = release?.minSdk,
    category = category?.toCatalogCategory(),
    summary = summary.said(),
  )
}

/**
 * The attribution calls the service asks for an app (`tracking_urls`) as the campaign an app
 * of v7 carries, made through [repository]: every place that reports an impression, a click
 * or a download of an app reports it for this one too, by the same names, with the same
 * replacements and appends, and only for the receivers it knows (`aptoide-mmp`).
 *
 * None when the app is not tracked, when nothing in what was sent can be called, and on a
 * build that makes no such calls ([repository] null). An app with nothing to call is told
 * apart from no app at all by nothing that reports, so it is the untracked app it is.
 *
 * The urls are kept as sent, their placeholders (`{{OEMID}}`) filled where they are reported.
 * Gson applies none of the contract's defaults, so a list or a field may be missing whatever
 * the model says. An entry is kept only with a name and an https address the HTTP client can
 * call: anything else would make the call throw where it is fired, and a call in clear text
 * is refused by the platform anyway.
 */
internal fun TrackingUrlsResponse?.toCampaign(repository: CampaignRepository?): CampaignImpl? {
  if (this == null || repository == null) return null
  val impressions = impression.toCampaignTuples()
  val clicks = click.toCampaignTuples()
  val downloads = download.toCampaignTuples()
  if (impressions.isEmpty() && clicks.isEmpty() && downloads.isEmpty()) return null
  return CampaignImpl(
    impressions = impressions,
    clicks = clicks,
    downloads = downloads,
    repository = repository,
  )
}

// Read from the wire, a list may hold nothing in one of its places
private fun List<TrackingUrlResponse>?.toCampaignTuples(): List<CampaignTuple> =
  orEmpty().filterIsInstance<TrackingUrlResponse>().mapNotNull { entry ->
    val name = entry.name.said() ?: return@mapNotNull null
    val url = entry.url?.trim()?.takeIf { it.toHttpUrlOrNull()?.isHttps == true }
      ?: return@mapNotNull null
    CampaignTuple(name = name, url = url)
  }

/**
 * The category an app is listed under, named by its slug as categories are browsed by it.
 * Null when the slug is not a plain identifier, as nothing could be browsed by it; a blank
 * title gives way to the slug, and the parent stays unknown when the service does not say or
 * says what is no plain identifier either.
 */
internal fun AppCategoryResponse.toCatalogCategory(): AppCatalogCategory? {
  val slug = slug?.takeIf { it.matches(A_SLUG) } ?: return null
  return AppCatalogCategory(
    name = slug,
    title = title?.takeIf { it.isNotBlank() } ?: slug,
    parent = parent?.takeIf { it.matches(A_SLUG) },
  )
}

// As the categories list is read: slugs become part of urls and tags
private val A_SLUG = Regex("[a-z0-9_-]+")

/**
 * The scan verdict as the rank v7 gives an app (`TRUSTED`, `UNKNOWN`, ...), which is what
 * the app keeps and what install events report. Null without a verdict this build knows.
 */
private fun ScanVerdict?.toTrustRank(): String? = this?.value?.uppercase(Locale.ROOT)

private fun String?.said(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

// A calendar day as the device API writes one, `2012-05-24`, and nothing else
private fun String.isADay(): Boolean = runCatching { LocalDate.parse(this) }.isSuccess

// The app view lays a screenshot out by its shape, which a missing or zero dimension cannot
// give; the Play catalog sends none, so those get a landscape shape
private const val DEFAULT_SCREENSHOT_WIDTH = 1920
private const val DEFAULT_SCREENSHOT_HEIGHT = 1080

private fun ScreenshotResponse.toScreenshot(): Screenshot? {
  val url = url?.takeIf { it.isNotBlank() } ?: return null
  val width = width ?: 0
  val height = height ?: 0
  return if (width > 0 && height > 0) {
    Screenshot(url = url, height = height, width = width)
  } else {
    Screenshot(url = url, height = DEFAULT_SCREENSHOT_HEIGHT, width = DEFAULT_SCREENSHOT_WIDTH)
  }
}

private fun ArtifactResponse?.toFile(): File = File(
  md5 = this?.md5.orEmpty(),
  size = this?.sizeBytes ?: 0,
  path = this?.url.orEmpty(),
  path_alt = "",
)

private fun List<ArtifactResponse>.toAab(): Aab? {
  val splits = filter { it.kind == ArtifactKind.SPLIT }
  if (splits.isEmpty()) return null
  return Aab(
    requiredSplitTypes = emptyList(),
    baseSplits = splits.map { Split(type = it.filename ?: ArtifactKind.SPLIT.value, file = it.toFile()) },
  )
}

private fun List<ArtifactResponse>.toObb(): Obb? {
  val main = firstOrNull { it.kind == ArtifactKind.OBB_MAIN } ?: return null
  val patch = firstOrNull { it.kind == ArtifactKind.OBB_PATCH }
  return Obb(main = main.toExpansionFile(), patch = patch?.toExpansionFile())
}

// A game looks for its expansion files under the names they were published with, so those
// are kept; an apk is named by its checksum. The name becomes a path on the device's storage,
// so one that is more than a file name is dropped, and the file is left with no name of its
// own - which an expansion file cannot be installed without
private fun ArtifactResponse.toExpansionFile(): File =
  toFile().copy(_fileName = filename?.takeIf { it.matches(FILE_NAME) })

// Letters, digits, dots, dashes and underscores, no dot to start with and the extension the
// installer would otherwise add: no folder, no way up, and no name other than the one given
private val FILE_NAME = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]*\\.obb")

// The package names folders on the device, among them the one its expansion files go in:
// segments of letters, digits and underscores with dots between, and nothing else
private val A_PACKAGE = Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")

internal fun RatingResponse?.toRating(): Rating = Rating(
  avgRating = this?.average ?: 0.0,
  totalVotes = this?.count ?: 0,
  votes = this?.distribution?.mapNotNull { bucket ->
    bucket.stars?.let { Votes(value = it, count = bucket.count.clampToInt()) }
  },
)

// The app model counts downloads in an Int, the device API in totals that do not fit one
internal fun Long?.toDownloads(): Int = clampToInt()

private fun Long?.clampToInt(): Int = (this ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

private val v7DateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

// The device API sends ISO-8601 instants, the app reads dates in the v7 format
internal fun String.toV7Date(): String? = runCatching {
  OffsetDateTime.parse(this).withOffsetSameInstant(ZoneOffset.UTC).format(v7DateFormat)
}.getOrNull()
