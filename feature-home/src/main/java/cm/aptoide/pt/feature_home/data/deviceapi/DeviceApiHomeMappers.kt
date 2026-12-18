package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ChartListingResponse
import cm.aptoide.pt.device_api.generated.model.PromoCardResponse
import cm.aptoide.pt.device_api.generated.model.PromoKind
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.device_api.union.PromoTarget
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiList
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiListUrl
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
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType

/**
 * The sections of a home as its rows, in the order served. A section of a kind this build
 * does not know is skipped, and so is one with nothing left to show: all but a grid of
 * categories, which is a row even when it lists none. A build that reads its categories
 * elsewhere takes only the place from the section, so whether a grid with none is shown is
 * for the one that shows it.
 *
 * A row is named as the service names its section, which is what installs and events from
 * the row are told by: a name a curator gave, or the id of the section, that stays when the
 * home is reordered or a title rewritten. A section the service does not name, or names in
 * a way that is not its own, is named by its kind and the place the service gave it,
 * counting every section; so is the second of two sections with one name.
 *
 * A row of apps the service says has more than it shows offers the rest, when the section
 * says where it is: the collection the row is the head of, or the listing a chart is. The
 * rest is shown on a screen titled as the row, so a row with no title offers none.
 */
internal fun List<HomeSection?>.toSectionBundles(storeName: String): List<Bundle> {
  val names = RowNames()
  return mapIndexedNotNull { index, section ->
    section?.toBundle(place = index + 1, storeName, names)
  }
}

private fun HomeSection.toBundle(
  place: Int,
  storeName: String,
  names: RowNames,
): Bundle? = when (this) {
  is HomeSection.AppCollection -> section.apps.toApps(storeName)?.let {
    row(
      name = names.of(section.sectionSlug, "app_collection", place),
      type = Type.APP_GRID,
      title = section.title,
      content = it,
      rest = section.collectionSlug?.let(DeviceApiList::Collection)
        .takeIf { section.hasMore == true },
    )
  }

  is HomeSection.TopChart -> section.apps.toApps(storeName)?.let {
    row(
      name = names.of(section.sectionSlug, "top_chart", place),
      type = Type.CAROUSEL,
      title = section.title,
      content = it,
      rest = section.listing?.toList().takeIf { section.hasMore == true },
    )
  }

  is HomeSection.FeaturedBanner -> section.app?.toShownApp(storeName)?.let { app ->
    val tagline = section.tagline.said()
    row(
      name = names.of(section.sectionSlug, "featured_banner", place),
      type = Type.FEATURE_GRAPHIC,
      title = tagline,
      content = BundleContent.Featured(app, tagline, section.imageUrl.asWebAddress()),
    )
  }

  is HomeSection.CategoryGrid -> row(
    name = names.of(section.sectionSlug, "category_grid", place),
    type = Type.CATEGORIES,
    title = section.title,
    content = BundleContent.Categories(
      section.categories.orEmpty().mapNotNull { it?.toCategory() }
    ),
  )

  is HomeSection.EditorialCard -> section.slug.said()?.let { slug ->
    // The card is the article: the row has no title of its own
    row(
      name = names.of(section.sectionSlug, "editorial_card", place),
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
    name = "$CARD_PREFIX${kind.value}-$place",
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

/** The listing a chart is the head of, when the section says how it is sorted. */
private fun ChartListingResponse.toList(): DeviceApiList? =
  sort?.let { DeviceApiList.Listing(sort = it.value, category = category.said()) }

/**
 * The names of the rows of one home. A name is the section's when it is one the service
 * gives - lowercase letters and digits in groups joined by hyphens, sixty-four characters
 * at most - and no row before has it.
 */
private class RowNames {
  private val given = mutableSetOf<String>()

  fun of(slug: String?, kind: String, place: Int): String =
    slug?.takeIf { it.isARowName() && given.add(it) } ?: "$kind-$place"

  // A section must not be taken for something else because of how a curator named it. The
  // app tells a row of ads by the letters "rtb" in its name, and opens no app view from one;
  // it tells the offer to see all of a row by the end of its name, and takes that end off to
  // say where an install came from; and the promo cards are named "card-", by kind and place
  private fun String.isARowName() = length <= MAX_NAME &&
    matches(NAME) &&
    AD_ROW_MARK !in this &&
    !endsWith(MORE_SUFFIX) &&
    !startsWith(CARD_PREFIX)

  private companion object {
    const val MAX_NAME = 64
    const val AD_ROW_MARK = "rtb"
    val NAME = Regex("[a-z0-9]+(-[a-z0-9]+)*")
  }
}

/**
 * A row named [name]. [rest] is the list the row is the head of when it offers to show all
 * of it: the offer is made the way a row of v7 makes it, with the url the list is kept as,
 * and is not made for a list that has no url, nor by a row with no title.
 */
private fun row(
  name: String,
  type: Type,
  title: String?,
  content: BundleContent,
  rest: DeviceApiList? = null,
) = Bundle(
  title = title.said().orEmpty(),
  actions = listOfNotNull(
    rest?.takeIf { title.said() != null }?.let(DeviceApiListUrl::build)?.let { url ->
      WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "$WHOLE_HOME_TAG_PREFIX$name$MORE_SUFFIX",
        url = url,
      )
    }
  ),
  type = type,
  tag = "$WHOLE_HOME_TAG_PREFIX$name",
  // Sections and cards are picked by people, as the rows v7 marks manual are
  bundleSource = BundleSource.MANUAL,
  content = content,
)

private fun String?.said(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

// What the tag of an offer to see all of a row ends with, which is how a row is found to
// make one
private const val MORE_SUFFIX = "-more"

// What the name of every promo card starts with
private const val CARD_PREFIX = "card-"
