package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.PromoCardResponse
import cm.aptoide.pt.device_api.generated.model.PromoKind
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.device_api.union.PromoTarget
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.deviceapi.toApp
import cm.aptoide.pt.feature_categories.data.deviceapi.toCategory
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.domain.asWebAddress
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.BundleSource
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WHOLE_HOME_TAG_PREFIX

/**
 * The sections of a home as its rows, in the order served. A section of a kind this build
 * does not know is skipped, and so is one with nothing left to show: all but a grid of
 * categories, which is a row even when it lists none. A build that reads its categories
 * elsewhere takes only the place from the section, so whether a grid with none is shown is
 * for the one that shows it.
 *
 * The service names no section, and a title is written in the language of the phone. A row
 * is named by its kind and the place the service gave it, counting every section: that is
 * what installs and events from the row are told by. No row offers more than it shows, as
 * no section says where the rest would be.
 */
internal fun List<HomeSection?>.toSectionBundles(storeName: String): List<Bundle> =
  mapIndexedNotNull { index, section -> section?.toBundle(place = index + 1, storeName) }

private fun HomeSection.toBundle(place: Int, storeName: String): Bundle? = when (this) {
  is HomeSection.AppCollection -> section.apps.toApps(storeName)?.let {
    row("app_collection", place, Type.APP_GRID, section.title, it)
  }

  is HomeSection.TopChart -> section.apps.toApps(storeName)?.let {
    row("top_chart", place, Type.CAROUSEL, section.title, it)
  }

  is HomeSection.FeaturedBanner -> section.app?.toShownApp(storeName)?.let { app ->
    val tagline = section.tagline.said()
    row(
      kind = "featured_banner",
      place = place,
      type = Type.FEATURE_GRAPHIC,
      title = tagline,
      content = BundleContent.Featured(app, tagline, section.imageUrl.asWebAddress()),
    )
  }

  is HomeSection.CategoryGrid -> row(
    kind = "category_grid",
    place = place,
    type = Type.CATEGORIES,
    title = section.title,
    content = BundleContent.Categories(
      section.categories.orEmpty().mapNotNull { it?.toCategory() }
    ),
  )

  is HomeSection.EditorialCard -> section.slug.said()?.let { slug ->
    // The card is the article: the row has no title of its own
    row(
      kind = "editorial_card",
      place = place,
      type = Type.EDITORIAL,
      title = null,
      content = BundleContent.Article(
        ArticleMeta(
          id = slug,
          title = section.title.orEmpty(),
          url = "",
          caption = "",
          summary = "",
          image = section.coverImageUrl.asWebAddress().orEmpty(),
          subtype = ArticleType.OTHER,
          date = "",
          views = 0,
          slug = slug,
        )
      ),
    )
  }

  is HomeSection.Unknown -> null
}

private fun List<AppSummaryResponse?>?.toApps(storeName: String): BundleContent.Apps? =
  orEmpty().mapNotNull { it?.toShownApp(storeName) }
    .takeIf { it.isNotEmpty() }
    ?.let(BundleContent::Apps)

/**
 * The app as a row shows it. Its pictures are loaded only from the web: an address of
 * anything else, as a file of the phone, is no picture.
 */
private fun AppSummaryResponse.toShownApp(storeName: String): App? = toApp(storeName)?.let {
  it.copy(
    icon = it.icon.asWebAddress().orEmpty(),
    featureGraphic = it.featureGraphic.asWebAddress().orEmpty(),
  )
}

/**
 * The promo cards of a home as its first rows, in the order served. A card of a kind this
 * build does not know, or that leads nowhere it knows, is skipped. Each is named by its kind
 * and its place among the cards served.
 */
internal fun List<PromoCardResponse?>.toCardBundles(storeName: String): List<Bundle> =
  mapIndexedNotNull { index, card -> card?.toBundle(place = index + 1, storeName) }

private fun PromoCardResponse.toBundle(place: Int, storeName: String): Bundle? {
  val kind = kind ?: return null
  val leadsTo = target?.toDestination(storeName) ?: return null
  val headline = headline.said().orEmpty()
  return row(
    kind = "card-${kind.value}",
    place = place,
    type = kind.toType(),
    title = headline,
    content = BundleContent.Promo(
      headline = headline,
      subtitle = subtitle.said(),
      image = imageUrl.asWebAddress(),
      leadsTo = leadsTo,
    ),
  )
}

private fun PromoTarget.toDestination(storeName: String): PromoDestination? = when (this) {
  is PromoTarget.App -> target.app?.toShownApp(storeName)?.let(PromoDestination::ToApp)
  is PromoTarget.Editorial -> target.slug.said()?.let(PromoDestination::ToArticle)
  is PromoTarget.Unknown -> null
}

private fun PromoKind.toType(): Type = when (this) {
  PromoKind.NEW_APP -> Type.NEW_APP
  PromoKind.NEW_VERSION -> Type.NEW_APP_VERSION
  PromoKind.EVENT -> Type.IN_GAME_EVENT
  PromoKind.NEWS -> Type.NEWS_ITEM
}

private fun row(
  kind: String,
  place: Int,
  type: Type,
  title: String?,
  content: BundleContent,
) = Bundle(
  title = title.said().orEmpty(),
  actions = emptyList(),
  type = type,
  tag = "$WHOLE_HOME_TAG_PREFIX$kind-$place",
  // Sections and cards are picked by people, as the rows v7 marks manual are
  bundleSource = BundleSource.MANUAL,
  content = content,
)

private fun String?.said(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
