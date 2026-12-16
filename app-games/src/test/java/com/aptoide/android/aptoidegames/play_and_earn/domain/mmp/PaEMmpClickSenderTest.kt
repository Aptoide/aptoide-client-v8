package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.coScenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class PaEMmpClickSenderTest {

  private class FakeCampaignRepository : CampaignRepository {
    val knocked = mutableListOf<String>()
    override suspend fun knock(url: String) {
      knocked += url
    }
  }

  private class FakeUrlSource(private val campaign: PaEMmpClickCampaign?) : PaEMmpClickUrlSource {
    override suspend fun clickCampaign(packageName: String) = campaign
  }

  private val campaign = PaEMmpClickCampaign(id = "23", name = "Autumn launch")

  private fun sender(
    repository: CampaignRepository,
    campaign: PaEMmpClickCampaign? = this.campaign,
    baseUrl: String = "https://aptoide-mmp.aptoide.com/api/v1/",
    guestUid: String? = "guest-1",
  ) = PaEMmpClickSender(
    urlSource = FakeUrlSource(campaign),
    campaignRepository = repository,
    baseUrl = baseUrl,
    oemId = { "oem-1" },
    guestUid = { guestUid },
    advertisingId = { "gaid-1" },
  )

  @Test
  fun `Calls Aptoide-MMP's download once, with the install's click id`() = coScenario {
    m Given "a game whose campaign has an MMP click link"
    val repository = FakeCampaignRepository()

    m When "the click is sent from the third card of the list"
    sender(repository).sendNow("com.game", clickId = "click-1", position = 2)

    m Then "Aptoide-MMP's download is called once, with the click id, campaign and position"
    assertEquals(
      listOf(
        "https://aptoide-mmp.aptoide.com/api/v1/download" +
          "?package_name=com.game&oemid=oem-1&guest_uid=guest-1" +
          "&utm_source=aptoide&utm_medium=play-earn&utm_content=home-rewards" +
          "&utm_campaign=Autumn%20launch&utm_term=2" +
          "&aclid=click-1&pae_campaign_id=23&advertising_id=gaid-1"
      ),
      repository.knocked
    )
  }

  @Test
  fun `A click with no position known leaves it out`() = coScenario {
    m Given "a game whose campaign has an MMP click link"
    val repository = FakeCampaignRepository()

    m When "the click is sent with no position"
    sender(repository, guestUid = null).sendNow("com.game", clickId = "click-1")

    m Then "the call has no utm_term, and no guest either"
    assertEquals(
      listOf(
        "https://aptoide-mmp.aptoide.com/api/v1/download" +
          "?package_name=com.game&oemid=oem-1" +
          "&utm_source=aptoide&utm_medium=play-earn&utm_content=home-rewards" +
          "&utm_campaign=Autumn%20launch" +
          "&aclid=click-1&pae_campaign_id=23&advertising_id=gaid-1"
      ),
      repository.knocked
    )
  }

  @Test
  fun `A campaign with no name sends no utm_campaign`() = coScenario {
    m Given "a game whose campaign has no name"
    val repository = FakeCampaignRepository()

    m When "the click is sent"
    sender(repository, campaign = PaEMmpClickCampaign(id = "23", name = null), guestUid = null)
      .sendNow("com.game", clickId = "click-1")

    m Then "the campaign is named by its id alone"
    assertEquals(
      listOf(
        "https://aptoide-mmp.aptoide.com/api/v1/download" +
          "?package_name=com.game&oemid=oem-1" +
          "&utm_source=aptoide&utm_medium=play-earn&utm_content=home-rewards" +
          "&aclid=click-1&pae_campaign_id=23&advertising_id=gaid-1"
      ),
      repository.knocked
    )
  }

  @Test
  fun `Sends nothing without a click campaign`() = coScenario {
    m Given "a game with no MMP click link"
    val repository = FakeCampaignRepository()

    m When "the click is sent"
    sender(repository, campaign = null).sendNow("com.game", clickId = "click-1")

    m Then "nothing is called"
    assertTrue(repository.knocked.isEmpty())
  }

  @Test
  fun `Sends nothing over plain http`() = coScenario {
    m Given "a base URL that is not https"
    val repository = FakeCampaignRepository()

    m When "the click is sent"
    sender(repository, baseUrl = "http://aptoide-mmp.aptoide.com/api/v1/")
      .sendNow("com.game", clickId = "click-1")

    m Then "nothing is called"
    assertTrue(repository.knocked.isEmpty())
  }
}
