package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.ReviewResponse
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.domain.Review
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Reads the reviews of apps from the device API, within the catalog [variant] and with those
 * in the language of [locale] first (null for no preference). Failures of the service reach
 * the caller as a [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as
 * they are.
 */
class DeviceApiReviewsDataSource(
  private val api: AppsApi,
  private val variant: CatalogVariant,
  private val locale: () -> String?,
  private val zone: () -> ZoneId,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * What was written about [packageName], newest first. The service orders the list by the
   * language it is asked in, so the language goes with every page, and it is the one the
   * list was started in: a page asked without it, or in another the phone has changed to
   * meanwhile, would be a page of another list.
   */
  fun reviews(packageName: String): Pager<Review> {
    val language = locale()
    return Pager { cursor ->
      val page = withContext(dispatcher) {
        deviceApiCall {
          api.listReviews(
            packageName = packageName,
            cursor = cursor,
            limit = PAGE_SIZE,
            variant = variant.slug,
            locale = language,
          )
        }
      }
      Page(
        items = page.items.orEmpty().mapNotNull { it.toReview(zone()) },
        nextCursor = page.nextCursor,
      )
    }
  }

  private companion object {
    const val PAGE_SIZE = 25
  }
}

/**
 * Null for a review without an id, without stars that can be drawn, or with nothing written:
 * there is nothing of it to show.
 */
internal fun ReviewResponse.toReview(zone: ZoneId): Review? {
  val id = id.said() ?: return null
  val rating = rating?.takeIf { it in 1..5 } ?: return null
  val title = title.said()
  val body = body.said()
  if (title == null && body == null) return null
  return Review(
    id = id,
    author = authorName.said(),
    rating = rating,
    title = title,
    body = body.orEmpty(),
    date = createdAt.toLocalV7Date(zone),
  )
}

private fun String?.said(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private val v7DateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

// The service sends ISO-8601 instants. The screen reads a date without a zone as a time of
// day on the phone, so that is how it is written. Empty for one that cannot be read
private fun String?.toLocalV7Date(zone: ZoneId): String =
  runCatching { OffsetDateTime.parse(this).toInstant().atZone(zone).format(v7DateFormat) }
    .getOrNull()
    .orEmpty()
