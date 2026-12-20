package cm.aptoide.pt.feature_home.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.CardsApi
import cm.aptoide.pt.device_api.generated.api.HomeApi
import cm.aptoide.pt.device_api.generated.model.PromoCardResponse
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.HomeRowLayouts
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Reads the home of the catalog [variant] from the device API, written in the language of
 * [locale] (null for the default of the service): its promo cards and then its sections, in
 * the order the service lists each, every row [holding][Bundle.content] what it shows.
 *
 * A failure to read the sections reaches the caller, as a
 * [cm.aptoide.pt.device_api.error.DeviceApiException] when it is the service's and as it is
 * when it is the connection's. The cards are an addition to the home: when they cannot be
 * read the home is its sections alone.
 *
 * [storeName] is the store this build reads, which the apps of a row report when installed.
 * [campaignRepository] makes the attribution calls the service asks for each app shown; a
 * build that makes none passes null.
 * [layouts] draws the rows the build's home of v7 draws its own way as that home does.
 * The date of an article is told as the time of day in [zone], the phone's, which is how the
 * list of articles tells it.
 */
class DeviceApiHomeDataSource(
  private val home: HomeApi,
  private val cards: CardsApi,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val campaignRepository: CampaignRepository?,
  private val locale: () -> String?,
  private val dispatcher: CoroutineDispatcher,
  private val layouts: HomeRowLayouts = HomeRowLayouts.BY_KIND,
  private val zone: () -> ZoneId = ZoneId::systemDefault,
) {

  /**
   * The rows of the home. [refresh] tells the service the person asked for the home anew,
   * and is for that alone: it answers past what it keeps ready.
   */
  suspend fun home(refresh: Boolean): List<Bundle> = withContext(dispatcher) {
    val asked = if (refresh) REFRESH else null
    val language = locale()
    coroutineScope {
      val promos = async { promos(language, asked) }
      val sections = deviceApiCall {
        home.getHome(variant = variant.slug, locale = language, refresh = asked)
      }.sections.orEmpty()
      promos.await().toCardBundles(storeName, campaignRepository) +
        sections.toSectionBundles(storeName, layouts, campaignRepository, zone())
    }
  }

  private suspend fun promos(language: String?, refresh: Int?): List<PromoCardResponse?> =
    try {
      deviceApiCall {
        cards.getCards(locale = language, variant = variant.slug, refresh = refresh)
      }.cards.orEmpty()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e)
      emptyList()
    }

  private companion object {
    const val REFRESH = 1
  }
}
