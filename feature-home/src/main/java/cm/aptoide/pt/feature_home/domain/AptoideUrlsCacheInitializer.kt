package cm.aptoide.pt.feature_home.domain

import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.feature_bonus.data.BonusData
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.usecase.tagsUrls
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * The urls the cache starts from: those of the rows of v7 and, where a build has a
 * [homeSource] that serves its home whole, what the rows of that home offer more of.
 *
 * The cache asks for them when it is read while it holds none, which is how a screen finds
 * its url when Android brings it back with no home read before it.
 *
 * The urls of v7 are what most screens look for here, so a home that cannot be read then
 * adds nothing instead of failing the read: its rows are kept again the next time the home
 * is shown.
 */
class AptoideUrlsCacheInitializer(
  private val widgetsRepository: WidgetsRepository,
  private val articlesRepository: EditorialRepository,
  private val homeSource: HomeSource? = null,
) : UrlsCacheInitializer {

  override suspend fun initialise(): Map<String, String> = widgetsRepository.getStoreWidgets()
    .let { list ->
      list.find { it.type == WidgetType.APPC_BANNER }
        ?.let { BonusData.setBonusData(it.title, it.tag) }

      list.tagsUrls +
        (BundlesUseCase.WIDGETS_TAG to "") +
        (list.find { it.type == WidgetType.ACTION_ITEM }
          ?.view
          ?.let { url ->
            articlesRepository
              .getArticlesMeta(editorialWidgetUrl = url, subtype = null)
              .tagsUrls(url)
          } ?: emptyMap()) +
        mapOf(
          "ab-test-companion-app-bundle" to
            "listApps/store_name=aptoide-games/group_name=enjoying-roblox/nocache=1/aab=1"
        ) +
        homeRowsUrls()
    }

  private suspend fun homeRowsUrls(): Map<String, String> = try {
    homeSource?.bundles(refresh = false)?.actionsUrls.orEmpty()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "The home could not be read for the urls of its rows")
    emptyMap()
  }
}
