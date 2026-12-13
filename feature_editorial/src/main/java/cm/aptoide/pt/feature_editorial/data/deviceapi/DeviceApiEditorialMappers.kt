package cm.aptoide.pt.feature_editorial.data.deviceapi

import cm.aptoide.pt.device_api.editorial.generated.model.CommentResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListItemResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialResponse
import cm.aptoide.pt.device_api.editorial.generated.model.Subtype
import cm.aptoide.pt.device_api.union.ArticleBlock
import cm.aptoide.pt.feature_apps.data.deviceapi.deviceApiSummaryApp
import cm.aptoide.pt.feature_editorial.data.model.Media
import cm.aptoide.pt.feature_editorial.domain.Action
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.domain.Paragraph
import cm.aptoide.pt.feature_editorial.domain.RELATED_ARTICLE_CACHE_ID_PREFIX
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * An article of a list as its card shows it. What the service does not send is left empty:
 * it has no v7 address and no free-text badge, the card shows the kind of the article in
 * its place. Null when there is no slug, as such an article could not be opened.
 */
internal fun EditorialListItemResponse.toArticleMeta(): ArticleMeta? {
  val slug = slug?.takeIf { it.isNotBlank() } ?: return null
  return ArticleMeta(
    id = slug,
    title = title.orEmpty(),
    url = "",
    caption = "",
    summary = summary.orEmpty(),
    image = coverImageUrl.orEmpty(),
    subtype = subtype.toArticleType(),
    date = publishedAt.toV7Date(),
    views = viewCount?.toLong() ?: 0,
    slug = slug,
  )
}

/**
 * A whole article, each of its blocks a paragraph of its own so that they are shown one
 * after another as written. It goes by the slug it answers with, or by [askedSlug], the one
 * it was read by, when it answers with none.
 */
internal fun EditorialResponse.toArticle(askedSlug: String, storeName: String): Article {
  val slug = slug?.takeIf { it.isNotBlank() } ?: askedSlug
  return Article(
    id = slug,
    title = title.orEmpty(),
    caption = "",
    subtype = subtype.toArticleType(),
    image = coverImageUrl.orEmpty(),
    date = publishedAt.toV7Date(),
    views = viewCount?.toLong() ?: 0,
    relatedTag = RELATED_ARTICLE_CACHE_ID_PREFIX + slug,
    content = blocks.orEmpty().mapNotNull { it.toParagraph(storeName) },
    slug = slug,
  )
}

/** Null for a block with nothing to show, and for one of a kind this build does not know. */
private fun ArticleBlock.toParagraph(storeName: String): Paragraph? = when (this) {
  is ArticleBlock.Heading -> block.text.said()?.let { paragraph(title = it, formatted = true) }
  is ArticleBlock.Paragraph ->
    block.text.said()?.let { paragraph(message = it, formatted = true) }

  is ArticleBlock.Image -> block.url.webAddress()?.let {
    paragraph(media = Media(type = IMAGE, description = block.alt, image = it, url = null))
  }

  is ArticleBlock.Video -> block.url.webAddress()?.let {
    paragraph(media = Media(type = VIDEO, description = null, image = null, url = it))
  }

  is ArticleBlock.AppEmbed -> deviceApiSummaryApp(
    packageName = block.packageName,
    name = block.name,
    icon = block.iconUrl,
    storeName = storeName,
  )?.let { paragraph().copy(app = it) }

  is ArticleBlock.CtaAction -> block.url.webAddress()?.let { url ->
    block.label.said()?.let { paragraph(action = Action(title = it, url = url)) }
  }

  is ArticleBlock.Unknown -> null
}

private fun paragraph(
  title: String? = null,
  message: String? = null,
  action: Action? = null,
  media: Media? = null,
  formatted: Boolean = false,
) = Paragraph(
  title = title,
  message = message,
  action = action,
  media = listOfNotNull(media),
  app = null,
  formatted = formatted,
)

/** Null for a comment without an id or without a text: there is nothing of it to show. */
internal fun CommentResponse.toArticleComment(): ArticleComment? {
  val id = id.said() ?: return null
  val body = body.said() ?: return null
  return ArticleComment(
    id = id,
    author = authorName.said(),
    body = body,
    date = createdAt.toV7Date(),
    // The service marks an edit by the two dates differing
    edited = createdAt != null && updatedAt != null && createdAt != updatedAt,
  )
}

/** The kind as the service names it, or null for [ArticleType.OTHER], which it does not have. */
internal fun ArticleType.toSubtype(): Subtype? = when (this) {
  ArticleType.APP_OF_THE_WEEK -> Subtype.APP_OF_THE_WEEK
  ArticleType.GAME_OF_THE_WEEK -> Subtype.GAME_OF_THE_WEEK
  ArticleType.COLLECTION -> Subtype.COLLECTION
  ArticleType.NEWS -> Subtype.NEWS
  ArticleType.NEW_APP -> Subtype.NEW_APP
  ArticleType.OTHER -> null
}

// A kind added after this build reads as null, and is none of the kinds the app tells apart
private fun Subtype?.toArticleType(): ArticleType = when (this) {
  Subtype.APP_OF_THE_WEEK -> ArticleType.APP_OF_THE_WEEK
  Subtype.GAME_OF_THE_WEEK -> ArticleType.GAME_OF_THE_WEEK
  Subtype.COLLECTION -> ArticleType.COLLECTION
  Subtype.NEWS -> ArticleType.NEWS
  Subtype.NEW_APP -> ArticleType.NEW_APP
  null -> ArticleType.OTHER
}

private fun String?.said(): String? = this?.takeIf { it.isNotBlank() }

// The service stores web addresses only. Anything else is not for the app to open or load
private fun String?.webAddress(): String? = this?.trim()?.takeIf { WEB_ADDRESS.matches(it) }

private val WEB_ADDRESS = Regex("https?://[^\\s/]+\\S*", RegexOption.IGNORE_CASE)

private const val IMAGE = "image"
private const val VIDEO = "video_webview"

private val v7DateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

// The service sends ISO-8601 instants, the app reads dates in the v7 format. Empty for a
// date that is missing or cannot be read
private fun String?.toV7Date(): String = runCatching {
  OffsetDateTime.parse(this).withOffsetSameInstant(ZoneOffset.UTC).format(v7DateFormat)
}.getOrNull().orEmpty()
