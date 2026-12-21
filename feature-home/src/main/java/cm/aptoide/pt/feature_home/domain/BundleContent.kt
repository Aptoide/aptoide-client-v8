package cm.aptoide.pt.feature_home.domain

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta

/**
 * What the tag of every row of a home answered whole starts with. Such a row is named as
 * the service names its section (`home-top-royale`), or by its kind and its place where the
 * service gives no name (`home-app_collection-3`).
 */
const val WHOLE_HOME_TAG_PREFIX = "home-"

/**
 * What a row of the home shows, when the home that listed the row already said it: the new
 * services answer a home whole, each section with its apps. A row with none of this reads
 * what it shows by itself, by its tag, as every row of v7 does.
 */
sealed interface BundleContent {

  /** The apps of a row of apps, in the order to show them. */
  data class Apps(val apps: List<App>) : BundleContent

  /** One app put forward, with what is said of it and a picture when it has its own. */
  data class Featured(val app: App, val tagline: String?, val image: String?) : BundleContent

  /** The categories of a row of categories. */
  data class Categories(val categories: List<Category>) : BundleContent

  /** One article, as a card. */
  data class Article(val article: ArticleMeta) : BundleContent

  /** The articles of a row of articles, in the order to show them. */
  data class Articles(val articles: List<ArticleMeta>) : BundleContent

  /** A promo card: what it tells, its picture when it has one, and where it leads. */
  data class Promo(
    val headline: String,
    val subtitle: String?,
    val image: String?,
    val leadsTo: PromoDestination,
  ) : BundleContent
}

/** Where a promo card leads. */
sealed interface PromoDestination {
  data class ToApp(val app: App) : PromoDestination
  data class ToArticle(val slug: String) : PromoDestination
}
