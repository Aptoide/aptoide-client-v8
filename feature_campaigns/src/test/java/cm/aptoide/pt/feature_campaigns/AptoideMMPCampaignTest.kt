package cm.aptoide.pt.feature_campaigns

import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/**
 * AS Aptoide-MMP,
 * I WANT every event of the app to carry the device's advertising id,
 * FOR the MMP to match a click to its install (AND-985).
 */
@ExperimentalCoroutinesApi
internal class AptoideMMPCampaignTest {

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    AptoideMMPCampaign.init("oem-1")
    AptoideMMPCampaign.guestUID = "guest-1"
    AptoideMMPCampaign.advertisingId = "gaid-1"
  }

  @AfterEach
  fun tearDown() {
    AptoideMMPCampaign.guestUID = null
    AptoideMMPCampaign.advertisingId = null
    Dispatchers.resetMain()
  }

  @Test
  fun `Impression, click and download events carry the advertising id`() = coScenario {
    m Given "a campaign, and a device with an advertising id"
    val campaign = FakeCampaign()
    val utmInfo = UTMInfo(utmSource = "aptoide", shouldSendClickEvents = true)

    m When "each event is sent"
    campaign.toAptoideMMPCampaign().sendImpressionEvent(utmInfo)
    campaign.toAptoideMMPCampaign().sendClickEvent(utmInfo)
    campaign.toAptoideMMPCampaign().sendDownloadEvent(utmInfo)

    m Then "all three carry it, next to the guest id"
    assertEquals(listOf("impression", "click", "download"), campaign.sent.map { it.first })
    campaign.sent.forEach { (_, params) ->
      assertEquals("gaid-1", params["advertising_id"])
      assertEquals("guest-1", params["guest_uid"])
    }
  }

  @ParameterizedTest(name = "advertising id \"{0}\"")
  @ValueSource(strings = ["", " ", "00000000-0000-0000-0000-000000000000", "null"])
  fun `An event goes without an advertising id the device doesn't have`(id: String) =
    coScenario {
      m Given "a device with no advertising id, or one the user reset"
      AptoideMMPCampaign.advertisingId = id.takeUnless { it == "null" }
      val campaign = FakeCampaign()

      m When "a download event is sent"
      campaign.toAptoideMMPCampaign().sendDownloadEvent(UTMInfo(utmSource = "aptoide"))

      m Then "the parameter is left out, not sent empty"
      assertFalse(campaign.sent.single().second.containsKey("advertising_id"))
    }

  private class FakeCampaign : Campaign {
    val sent = mutableListOf<Pair<String, Map<String, String>>>()
    override val adListId: String? = null
    override val campaignId: String? = null
    override var deepLinkUtms: Map<String, String> = emptyMap()

    override suspend fun sendImpressionEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "impression" to toAppend
    }

    override suspend fun sendClickEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "click" to toAppend
    }

    override suspend fun sendDownloadEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "download" to toAppend
    }

    override fun extractParameter(parameter: String, type: String): String? = null
  }
}
