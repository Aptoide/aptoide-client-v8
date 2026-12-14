package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.network.repository.AdvertisingIdsRepository
import com.aptoide.android.aptoidegames.play_and_earn.di.PaEMmpClickRepository
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tells Aptoide-MMP that a Play & Earn game install started (AND-985), so it can redirect the
 * click to the developer's MMP, which credits the install to Aptoide and sends the postbacks
 * back with the click id. The click id is the install's own (AND-954), the one the backend's
 * install click carries too: that is how a postback finds its user.
 */
@Singleton
class PaEMmpClickSender internal constructor(
  private val urlSource: PaEMmpClickUrlSource,
  private val campaignRepository: CampaignRepository,
  private val baseUrl: String,
  private val oemId: () -> String,
  private val guestUid: () -> String?,
  private val advertisingId: () -> String?,
) {

  @Inject
  constructor(
    urlSource: PaEMmpClickUrlSource,
    @PaEMmpClickRepository campaignRepository: CampaignRepository,
    advertisingIdsRepository: AdvertisingIdsRepository,
  ) : this(
    urlSource = urlSource,
    campaignRepository = campaignRepository,
    baseUrl = BuildConfig.APTOIDE_WEB_SERVICES_MMP_HOST,
    // The same values every other Aptoide-MMP call carries.
    oemId = { AptoideMMPCampaign.oemid },
    guestUid = { AptoideMMPCampaign.guestUID },
    advertisingId = { advertisingIdsRepository.advertisingId },
  )

  /**
   * Sends the click of [packageName]'s campaign, when the developer's MMP tracks it, carrying
   * [clickId] and the [position] of the game in the list the install started on.
   */
  suspend fun sendNow(packageName: String, clickId: String, position: Int? = null) {
    val campaign = urlSource.clickCampaign(packageName) ?: return
    val url = PaEMmpClickUrlBuilder.build(
      baseUrl = baseUrl,
      params = PaEMmpClickParams(
        packageName = packageName,
        oemId = oemId(),
        guestUid = guestUid(),
        campaignId = campaign.id,
        campaignName = campaign.name,
        clickId = clickId,
        advertisingId = advertisingId(),
        position = position,
      ),
    ) ?: return
    if (BuildConfig.DEBUG) {
      // Not the URL: it carries the install's click id and the advertising id.
      Timber.tag("PaEMmp").i("Aptoide-MMP click for $packageName")
    }
    campaignRepository.knock(url)
  }
}
