package cm.aptoide.pt.feature_editorial.domain

import cm.aptoide.pt.extensions.getRandomString
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_editorial.data.model.Media
import cm.aptoide.pt.feature_editorial.domain.ArticleType.OTHER
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import kotlin.random.nextInt

const val EDITORIAL_DEFAULT_TAG = "editorial"
const val EDITORIAL_MORE_TAG = "editorial-more"
const val ARTICLE_CACHE_ID_PREFIX = "editorial-"
const val RELATED_ARTICLE_CACHE_ID_PREFIX = "related-editorial-"

data class Article(
  val id: String,
  val title: String,
  val caption: String,
  val subtype: ArticleType,
  val image: String,
  val date: String,
  val views: Long,
  val relatedTag: String,
  val content: List<Paragraph>,
  /**
   * What the article is addressed by in the new services, which is also its [id] then. Null
   * for an article of v7, which goes by the id of its card.
   */
  val slug: String? = null,
)

data class Paragraph(
  val title: String?,
  val message: String?,
  val action: Action?,
  val media: List<Media>,
  val app: App?,
  /**
   * Whether [title] and [message] mark bold, italic and links the way markdown does, as the
   * texts of the new services do. Those of v7 are plain and shown as they are.
   */
  val formatted: Boolean = false,
)

data class ArticleMeta(
  val id: String,
  val title: String,
  val url: String,
  val caption: String,
  val summary: String,
  val image: String,
  val subtype: ArticleType,
  val date: String,
  val views: Long,
  /** As [Article.slug]: what to open the article by, when the new services listed it. */
  val slug: String? = null,
)

enum class ArticleType {
  APP_OF_THE_WEEK,
  COLLECTION,
  GAME_OF_THE_WEEK,
  NEW_APP,
  NEWS,
  OTHER
}

data class Action(val title: String, val url: String)

@Suppress("unused")
val randomArticle
  get() = Article(
    id = "${Random.nextInt(1..1000)}",
    title = getRandomString(range = 2..6, capitalize = true),
    caption = getRandomString(range = 1..3, capitalize = true),
    subtype = ArticleType.values().getOrElse(Random.nextInt(5)) { OTHER },
    image = "random",
    date = LocalDateTime.now()
      .minusDays(Random.nextLong(30))
      .format(DateTimeFormatter.ofPattern("uuuu-MM-dd hh:mm:ss")).toString(),
    views = Random.nextLong(50000L),
    relatedTag = "",
    content = List(Random.nextInt(1..4)) {
      Paragraph(
        title = getRandomString(range = 1..2, capitalize = true),
        message = getRandomString(range = 15..150),
        action = null,
        media = List(Random.nextInt(1..2)) {
          Media(
            type = "image",
            description = getRandomString(range = 0..15),
            image = "random",
            url = null
          )
        },
        app = if (Random.nextBoolean()) {
          randomApp
        } else {
          null
        }
      )
    }
  )

@Suppress("unused")
val randomArticleMeta
  get() = ArticleMeta(
    id = "${Random.nextInt(1..1000)}",
    title = getRandomString(range = 2..6, capitalize = true),
    url = "www.${getRandomString(range = 1..3, separator = ".")}.com",
    caption = getRandomString(range = 1..3, capitalize = true),
    summary = getRandomString(range = 10..200),
    image = "random",
    subtype = ArticleType.values().getOrElse(Random.nextInt(5)) { OTHER },
    date = LocalDateTime.now()
      .minusDays(Random.nextLong(30))
      .format(DateTimeFormatter.ofPattern("uuuu-MM-dd hh:mm:ss")).toString(),
    views = Random.nextLong(50000L)
  )
