package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import javax.inject.Inject

/** The Play & Earn campaign a game's MMP click belongs to; [name] is null when it has none. */
data class PaEMmpClickCampaign(
  val id: String,
  val name: String?,
)

/** Where the campaign of a Play & Earn game's MMP click comes from. */
interface PaEMmpClickUrlSource {
  suspend fun clickCampaign(packageName: String): PaEMmpClickCampaign?
}

/**
 * The game's serving campaign, as `/missions` returns it, when the developer's MMP tracks it:
 * that is a campaign with a click link. Asked fresh from the network: the cached missions don't
 * keep the campaign.
 */
class MissionsPaEMmpClickUrlSource @Inject constructor(
  private val missionsRepository: PaEMissionsRepository,
) : PaEMmpClickUrlSource {

  override suspend fun clickCampaign(packageName: String): PaEMmpClickCampaign? {
    val missions = missionsRepository.getCampaignMissions(packageName, forceRefresh = true)
      .getOrNull() ?: return null
    // The link itself is no longer called (AND-985): Aptoide-MMP holds the developer's link.
    // It still says the campaign is one the MMP tracks.
    if (missions.mmpClickUrl == null) return null
    return PaEMmpClickCampaign(
      id = missions.campaignId ?: return null,
      name = missions.campaignName,
    )
  }
}
