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
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.toCategory
import cm.aptoide.pt.feature_editorial.data.deviceapi.articleCard
import cm.aptoide.pt.feature_editorial.domain.asWebAddress
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.BundleSource
import cm.aptoide.pt.feature_home.domain.HomeRowLayouts
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WHOLE_HOME_TAG_PREFIX
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import java.time.ZoneId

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
 *
 * A row of apps is drawn with the layout the curator sent with its section. One sent none,
 * or one this build does not know, is drawn as the kind of its section draws it, a
 * collection as a grid and a chart as a carousel, unless [layouts] draws a row of its name
 * another way: the way the build's home of v7 draws the row of that name.
 *
 * A row of articles holds the articles the service sent with it, and offers the rest when
 * the service says the list of articles has more: the rest is that list, which the app
 * reads as it does anywhere else.
 *
 * A section that is the place of a row the app draws itself is that row, holding nothing:
 * the screen fills it, as it does on a home of v7. A row this build does not draw there is
 * skipped, and so is a row the home has placed before.
 */
internal fun List<HomeSection?>.toSectionBundles(
  storeName: String,
  layouts: HomeRowLayouts = HomeRowLayouts.BY_KIND,
  // What makes the attribution calls of the apps: see DeviceApiHomeDataSource
  campaignRepository: CampaignRepository?,
  // Where the dates of the articles are told: see DeviceApiHomeDataSource
  zone: ZoneId = ZoneId.systemDefault(),
): List<Bundle> {
  val names = RowNames()
  val placed = mutableSetOf<Type>()
  val apps = ShownApps(storeName, campaignRepository)
  return mapIndexedNotNull { index, section ->
    section?.toBundle(place = index + 1, apps, names, placed, layouts, zone)
  }
}

private fun HomeSection.toBundle(
  place: Int,
  apps: ShownApps,
  names: RowNames,
  placed: MutableSet<Type>,
  layouts: HomeRowLayouts,
  zone: ZoneId,
): Bundle? = when (this) {
  is HomeSection.AppCollection -> section.apps.toApps(apps)?.let {
    val name = names.of(section.sectionSlug, "app_collection", place)
    row(
      name = name,
      type = layouts.layoutOf(
        name = name,
        kindDefault = Type.APP_GRID,
        sent = HomeRowLayouts.sent(section.layout),
      ),
      title = section.title,
      content = it,
      restUrl = section.collectionSlug?.let(DeviceApiList::Collection)
        .takeIf { section.hasMore == true }
        ?.let(DeviceApiListUrl::build),
    )
  }

  is HomeSection.TopChart -> section.apps.toApps(apps)?.let {
    val name = names.of(section.sectionSlug, "top_chart", place)
    row(
      name = name,
      type = layouts.layoutOf(
        name = name,
        kindDefault = Type.CAROUSEL,
        sent = HomeRowLayouts.sent(section.layout),
      ),
      title = section.title,
      content = it,
      restUrl = section.listing?.toList().takeIf { section.hasMore == true }
        ?.let(DeviceApiListUrl::build),
    )
  }

  is HomeSection.FeaturedBanner -> section.app?.let(apps::of)?.let { app ->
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

  // The card is the article: the row has no title of its own. A service that says only the
  // picture and the title of the article leaves the rest of the card empty
  is HomeSection.EditorialCard -> articleCard(
    slug = section.slug,
    title = section.title,
    summary = section.summary,
    coverImageUrl = section.coverImageUrl,
    kind = section.subtype?.value,
    publishedAt = section.publishedAt,
    viewCount = section.viewCount?.toLong(),
    zone = zone,
  )?.let { article ->
    row(
      name = names.of(section.sectionSlug, "editorial_card", place),
      type = Type.EDITORIAL,
      title = null,
      content = BundleContent.Article(article),
    )
  }

  // The head of the list of articles, in its order. An article that could not be opened is
  // left out, and so is a null the list was read with; a row left with none is no row
  is HomeSection.EditorialList -> section.items.orEmpty().filterNotNull().mapNotNull { item ->
    articleCard(
      slug = item.slug,
      title = item.title,
      summary = item.summary,
      coverImageUrl = item.coverImageUrl,
      kind = item.subtype?.value,
      publishedAt = item.publishedAt,
      viewCount = item.viewCount?.toLong(),
      zone = zone,
    )
  }.takeIf { it.isNotEmpty() }?.let { articles ->
    row(
      name = names.of(section.sectionSlug, "editorial_list", place),
      type = Type.EDITORIAL,
      title = section.title,
      content = BundleContent.Articles(articles),
      restUrl = NO_ADDRESS.takeIf { section.hasMore == true },
    )
  }

  is HomeSection.ClientSlot -> when (section.slot) {
    MY_GAMES_SLOT -> Type.MY_GAMES.takeIf(placed::add)?.let { type ->
      row(
        name = names.of(section.sectionSlug, MY_GAMES_SLOT, place),
        type = type,
        title = MY_GAMES_TITLE,
        content = null,
      )
    }

    // Named by the app and not by the service: see [AD_ROW_NAME]
    SPONSORED_ROW_SLOT -> Type.RTB_PROMO.takeIf(placed::add)?.let { type ->
      row(
        name = AD_ROW_NAME,
        type = type,
        title = null,
        content = null,
        source = BundleSource.AUTOMATIC,
      )
    }

    else -> null
  }

  is HomeSection.Unknown -> null
}

private fun List<AppSummaryResponse?>?.toApps(apps: ShownApps): BundleContent.Apps? =
  orEmpty().mapNotNull { it?.let(apps::of) }
    .takeIf { it.isNotEmpty() }
    ?.let(BundleContent::Apps)

/**
 * The apps as a home shows them, of the store this build reads and with the attribution calls
 * the service asks for each, made through [campaignRepository] (null on a build that makes
 * none).
 */
private class ShownApps(
  private val storeName: String,
  private val campaignRepository: CampaignRepository?,
) {
  /**
   * The app as a row shows it. Its pictures are loaded only from the web: an address of
   * anything else, as a file of the phone, is no picture.
   */
  fun of(summary: AppSummaryResponse): App? = summary.toApp(storeName, campaignRepository)?.let {
    it.copy(
      icon = it.icon.asWebAddress().orEmpty(),
      featureGraphic = it.featureGraphic.asWebAddress().orEmpty(),
    )
  }
}

/**
 * The promo cards of a home as its first rows, in the order served. A card of a kind this
 * build does not know, or that leads nowhere it knows, is skipped. Each is named by its kind
 * and its place among the cards served.
 */
internal fun List<PromoCardResponse?>.toCardBundles(
  storeName: String,
  // As for the rows of a home
  campaignRepository: CampaignRepository?,
): List<Bundle> {
  val apps = ShownApps(storeName, campaignRepository)
  return mapIndexedNotNull { index, card -> card?.toBundle(place = index + 1, apps) }
}

private fun PromoCardResponse.toBundle(place: Int, apps: ShownApps): Bundle? {
  val kind = kind ?: return null
  val leadsTo = target?.toDestination(apps) ?: return null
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

private fun PromoTarget.toDestination(apps: ShownApps): PromoDestination? = when (this) {
  is PromoTarget.App -> target.app?.let(apps::of)?.let(PromoDestination::ToApp)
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
  // say where an install came from; and the promo cards are named "card-", by kind and place.
  // A kind is one word: a name of more words after "card-" is no card's (card-and-board-games)
  private fun String.isARowName() = length <= MAX_NAME &&
    matches(NAME) &&
    AD_ROW_MARK !in this &&
    !endsWith(MORE_SUFFIX) &&
    !matches(CARD_NAME)

  private companion object {
    const val MAX_NAME = 64
    val NAME = Regex("[a-z0-9]+(-[a-z0-9]+)*")
    val CARD_NAME = Regex("$CARD_PREFIX[a-z0-9]+(-[0-9]+)?")
  }
}

/**
 * A row named [name], holding [content]: nothing, when the app fills the row itself.
 * [restUrl] is where the rest is when the row offers to show all of it: the url a list of
 * apps is kept as, the way a row of v7 says it, or [NO_ADDRESS] for the list of articles.
 * The offer is not made without one, nor by a row with no title.
 */
private fun row(
  name: String,
  type: Type,
  title: String?,
  content: BundleContent?,
  restUrl: String? = null,
  source: BundleSource = BundleSource.MANUAL,
) = Bundle(
  title = title.said().orEmpty(),
  actions = listOfNotNull(
    restUrl?.takeIf { title.said() != null }?.let { url ->
      WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "$WHOLE_HOME_TAG_PREFIX$name$MORE_SUFFIX",
        url = url,
      )
    }
  ),
  type = type,
  tag = "$WHOLE_HOME_TAG_PREFIX$name",
  // Sections and cards are picked by people, as the rows v7 marks manual are; a row the app
  // fills itself is marked as v7 marks it
  bundleSource = source,
  content = content,
)

private fun String?.said(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

// What the tag of an offer to see all of a row ends with, which is how a row is found to
// make one
private const val MORE_SUFFIX = "-more"

// Where the rest of a row of articles is: the app's own list of articles, which its screen
// reads by no address. Kept out of the addresses the lists of apps are read by
private const val NO_ADDRESS = ""

// What the name of every promo card starts with
private const val CARD_PREFIX = "card-"

// The rows the app draws itself, as the service asks for them
private const val MY_GAMES_SLOT = "my_games"
private const val SPONSORED_ROW_SLOT = "sponsored_row"

// What v7 titles the row of the person's games. The screen translates it by this very text
// (`translatedTitles` of the home screen), so it is not to be reworded here alone
private const val MY_GAMES_TITLE = "My Games"

// The letters the app tells a row of ads by, wherever they are in its name: a tap on an app
// of such a row is treated as a tap on an ad
private const val AD_ROW_MARK = "rtb"

// What the row of ads is named, as v7 names it. The name is not left to whoever names the
// place: no section can be given a name with the mark, and the place cannot lose it
private const val AD_ROW_NAME = "$AD_ROW_MARK-promo"
