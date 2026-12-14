package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.OwnReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewPutRequest
import cm.aptoide.pt.device_api.generated.model.ReviewResponse
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.domain.OwnReview
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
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

  /**
   * The review the bearer of [authorization] wrote of [packageName]. Null: they wrote none,
   * which the service tells as a 404.
   *
   * The three calls of one's own review are made as they are, with no token of their own:
   * whoever holds the session gives the bearer, and renews it when it is refused.
   */
  suspend fun ownReview(packageName: String, authorization: String): OwnReview? =
    withContext(dispatcher) {
      try {
        deviceApiCall { api.getOwnReview(packageName, authorization) }.toOwnReview(zone())
      } catch (e: DeviceApiException.NotInVariant) {
        null
      }
    }

  /**
   * Keeps [draft] as the review of the bearer, in place of the one before. Signed with
   * [authorName], or anonymous without one: what is not given is left out, not sent empty.
   *
   * The review as the service kept it, or null when its answer does not say.
   */
  suspend fun writeOwnReview(
    packageName: String,
    draft: OwnReviewDraft,
    authorName: String?,
    authorization: String,
  ): OwnReview? =
    withContext(dispatcher) {
      deviceApiCall {
        api.putOwnReview(
          packageName = packageName,
          reviewPutRequest = ReviewPutRequest(
            rating = draft.rating,
            title = draft.title.said(),
            body = draft.body.said(),
            authorName = authorName.said(),
          ),
          authorization = authorization,
        )
      }.toOwnReview(zone())
    }

  /** Removes the review of the bearer. One that is gone already, a 404, is removed. */
  suspend fun deleteOwnReview(packageName: String, authorization: String) {
    withContext(dispatcher) {
      try {
        deviceApiCall { api.deleteOwnReview(packageName, authorization) }
      } catch (e: DeviceApiException.NotInVariant) {
        // Gone, which is what was asked for
      }
    }
  }

  private companion object {
    const val PAGE_SIZE = 25
  }
}

/**
 * Null for one without stars: there is nothing of it to show, or to start an edit from.
 *
 * The texts are held to what the service takes. A review may have been written by another
 * client, and one longer than that would be drawn whole, and sent back whole by an edit.
 */
internal fun OwnReviewResponse.toOwnReview(zone: ZoneId): OwnReview? {
  val rating = rating ?: return null
  return OwnReview(
    rating = rating.coerceIn(1, 5),
    title = title.said()?.cutAt(MAX_TITLE_LENGTH),
    body = body.said().orEmpty().cutAt(OwnReviewDraft.MAX_BODY_LENGTH),
    author = authorName.said()?.cutAt(MAX_AUTHOR_LENGTH),
    date = (updatedAt ?: createdAt).toLocalV7Date(zone),
  )
}

// The longest title and name the service takes, in characters
private const val MAX_TITLE_LENGTH = 256
private const val MAX_AUTHOR_LENGTH = 64

// By characters, as the service counts them: an emoji is one, and is never cut in half
private fun String.cutAt(characters: Int): String =
  if (codePointCount(0, length) <= characters) this
  else substring(0, offsetByCodePoints(0, characters))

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
