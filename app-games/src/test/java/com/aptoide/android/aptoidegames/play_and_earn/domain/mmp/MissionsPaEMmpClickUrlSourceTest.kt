package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaEMmpPlatform
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class MissionsPaEMmpClickUrlSourceTest {

  private class FakeMissionsRepository(private val result: Result<PaEMissions>) :
    PaEMissionsRepository {
    val requests = mutableListOf<Pair<String, Boolean>>()

    override suspend fun getCampaignMissions(packageName: String, forceRefresh: Boolean) =
      result.also { requests += packageName to forceRefresh }

    override suspend fun getEventMissions(): Result<List<PaEMission>> = Result.success(emptyList())
    override fun observeCampaignMissions(packageName: String): Flow<Result<PaEMissions>> =
      emptyFlow()

    override suspend fun getCachedMissions(packageName: String): PaEMissions? = null
    override suspend fun markMissionAsCompleted(packageName: String, missionTitle: String) = Unit
  }

  private fun missions(
    campaignId: String?,
    url: String?,
    campaignName: String? = "Autumn launch",
  ) = PaEMissions(
    checkpoints = emptyList(),
    missions = emptyList(),
    campaignId = campaignId,
    campaignName = campaignName,
    mmpClickUrl = url,
    mmp = PaEMmpPlatform.APPSFLYER,
  )

  private val url = "https://app.appsflyer.com/com.game?pid=aptoide_int"

  @Test
  fun `Uses the campaign the missions carry`() = coScenario {
    m Given "missions for the game with a click link"
    val repository = FakeMissionsRepository(Result.success(missions("7", url)))

    m When "the click campaign is asked"
    val campaign = MissionsPaEMmpClickUrlSource(repository).clickCampaign("com.game")

    m Then "it is the id and name of the missions' campaign, fetched fresh from the network"
    assertEquals(PaEMmpClickCampaign(id = "7", name = "Autumn launch"), campaign)
    assertEquals(listOf("com.game" to true), repository.requests)
  }

  @Test
  fun `A campaign without a name is still a click campaign`() = coScenario {
    m Given "missions of a campaign with a click link and no name"
    val repository =
      FakeMissionsRepository(Result.success(missions("7", url, campaignName = null)))

    m When "the click campaign is asked"
    val campaign = MissionsPaEMmpClickUrlSource(repository).clickCampaign("com.game")

    m Then "it has the id and no name"
    assertEquals(PaEMmpClickCampaign(id = "7", name = null), campaign)
  }

  @Test
  fun `No click campaign when the campaign has no click link`() = coScenario {
    m Given "missions without a click link"
    val repository = FakeMissionsRepository(Result.success(missions("7", null)))

    m When "the click campaign is asked"
    val campaign = MissionsPaEMmpClickUrlSource(repository).clickCampaign("com.game")

    m Then "there is none"
    assertNull(campaign)
  }

  @Test
  fun `No click campaign without a campaign id`() = coScenario {
    m Given "missions with a link but no campaign"
    val repository = FakeMissionsRepository(Result.success(missions(null, url)))

    m When "the click campaign is asked"
    val campaign = MissionsPaEMmpClickUrlSource(repository).clickCampaign("com.game")

    m Then "there is none"
    assertNull(campaign)
  }

  @Test
  fun `No click campaign when the missions can't be loaded`() = coScenario {
    m Given "the missions request fails"
    val repository = FakeMissionsRepository(Result.failure(RuntimeException("offline")))

    m When "the click campaign is asked"
    val campaign = MissionsPaEMmpClickUrlSource(repository).clickCampaign("com.game")

    m Then "there is none"
    assertNull(campaign)
  }
}
