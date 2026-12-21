package cm.aptoide.pt.feature_home.domain

import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.feature_bonus.data.BonusData
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import java.util.Optional
import javax.inject.Inject

class BundlesUseCase @Inject constructor(
  private val widgetsRepository: WidgetsRepository,
  private val urlsCache: UrlsCache,
  @BackendOverride private val homeSource: Optional<HomeSource>,
) {

  /**
   * The rows of the home, or of the part of it [context] names. A build with a
   * [source][HomeSource] of whole homes is answered by it when it serves the home, and by
   * the rows of v7 otherwise. [refresh] is true when the person asked for the home anew.
   *
   * What a row offers more of is kept in the urls cache under the tag of the offer, where
   * the screen that shows it looks for it.
   */
  suspend fun getHomeBundles(context: String? = null, refresh: Boolean = false): List<Bundle> {
    // A part of a home is something only v7 has
    if (context == null) {
      homeSource.orElse(null)?.bundles(refresh)?.let { rows ->
        urlsCache.add(rows.actionsUrls)
        return rows
      }
    }
    return widgetsRepository.getStoreWidgets(
      context = context,
      bypassCache = urlsCache.isInvalid(WIDGETS_TAG)
    )
      .also { urlsCache.putAll(it.tagsUrls) }
      .also {
        it.find { bundle ->
          bundle.type == WidgetType.APPC_BANNER
        }?.let { bonusBundle ->
          BonusData.setBonusData(bonusBundle.title, bonusBundle.tag)
        }
      }
      .also {
        urlsCache.putAll(mapOf("ab-test-companion-app-bundle" to "listApps/store_name=aptoide-games/group_name=enjoying-roblox/nocache=1/aab=1"))
        urlsCache.putAll(mapOf(WIDGETS_TAG to ""))
      }
      .map {
        Bundle(
          title = it.title,
          bundleIcon = it.icon,
          background = it.background,
          actions = it.action ?: emptyList(),
          type = it.getType(),
          tag = it.tag,
          view = it.view,
          bundleSource = it.getBundleSource(),
          url = it.url
        )
      }
  }

  private fun Widget.getBundleSource(): BundleSource = when (type) {
    WidgetType.MY_GAMES,
    WidgetType.GAMES_MATCH,
    WidgetType.ACTION_ITEM,
    WidgetType.NEW_APP,
    WidgetType.NEWS_ITEM,
    WidgetType.APP_COMING_SOON,
    WidgetType.IN_GAME_EVENT,
    WidgetType.NEW_APP_VERSION
      -> BundleSource.MANUAL

    WidgetType.HTML_GAMES,
    WidgetType.RTB_PROMO
      -> BundleSource.AUTOMATIC

    WidgetType.APPS_GROUP,
    WidgetType.ESKILLS,
    WidgetType.STORE_GROUPS,
      -> if (view?.contains("group_id") == false) {
      BundleSource.AUTOMATIC
    } else {
      BundleSource.MANUAL
    }

    else -> BundleSource.MANUAL
  }

  private fun Widget.getType(): Type = when (type) {
    WidgetType.APPS_GROUP -> if (tag == "appcoins-iab-featured") {
      Type.FEATURED_APPC
    } else {
      when (layout) {
        WidgetLayout.GRID -> Type.APP_GRID
        WidgetLayout.PUBLISHER_TAKEOVER -> Type.PUBLISHER_TAKEOVER
        WidgetLayout.CAROUSEL -> Type.CAROUSEL
        WidgetLayout.BRICK,
        WidgetLayout.GRAPHIC,
        WidgetLayout.CAROUSEL_LARGE -> Type.CAROUSEL_LARGE

        WidgetLayout.PROMO_GRAPHIC -> Type.NEW_APP
        WidgetLayout.LIST -> Type.APP_GRID
        WidgetLayout.CURATION_1,
        WidgetLayout.UNDEFINED,
          -> Type.FEATURE_GRAPHIC
      }
    }

    WidgetType.APPC_BANNER -> Type.APPC_BANNER
    WidgetType.ESKILLS -> Type.ESKILLS
    WidgetType.MY_GAMES -> Type.MY_GAMES
    WidgetType.RTB_PROMO -> Type.RTB_PROMO
    WidgetType.GAMES_MATCH -> Type.GAMES_MATCH
    WidgetType.ACTION_ITEM,
    WidgetType.EDITORIAL -> Type.EDITORIAL

    WidgetType.STORE_GROUPS -> Type.CATEGORIES
    WidgetType.HTML_GAMES -> Type.HTML_GAMES

    WidgetType.NEW_APP -> Type.NEW_APP
    WidgetType.NEWS_ITEM -> Type.NEWS_ITEM
    WidgetType.APP_COMING_SOON -> Type.APP_COMING_SOON
    WidgetType.IN_GAME_EVENT -> Type.IN_GAME_EVENT
    WidgetType.NEW_APP_VERSION -> Type.NEW_APP_VERSION

    else -> Type.UNKNOWN_BUNDLE
  }

  companion object {
    const val WIDGETS_TAG = "widgets"
  }
}

/** What these rows offer more of: the url of each offer, by its tag. */
val List<Bundle>.actionsUrls: Map<String, String>
  get() = flatMap { it.actions.tagsUrls }.toMap()

val List<Widget>.tagsUrls: Map<String, String>
  get() = map { widget ->
    (widget.action?.tagsUrls ?: emptyList()) +
      widget.view?.let { widget.tag to it }
  }.flatten()
    .filterNotNull()
    .toMap()

// An offer with no address has none to keep: the screen it opens reads what it shows itself
val List<WidgetAction>.tagsUrls: List<Pair<String, String>>
  get() = filter { it.url.isNotBlank() }.map {
    if (it.tag.endsWith("-more")) {
      it.tag to it.url + "/limit=50"
    } else {
      it.tag to it.url
    }
  }
