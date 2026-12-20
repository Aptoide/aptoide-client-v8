package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// The Play build has never made the attribution calls of the catalog it reads from the new
// services. That the service now sends them changes nothing there until it is decided to.
internal class DeviceApiCampaignsTest {

  @Test
  fun `The Play build makes no attribution calls for the apps of the new services`() =
    scenario {
      m Given "what makes the attribution calls of the apps of v7"
      val v7Calls = object : CampaignRepository {
        override suspend fun knock(url: String) = Unit
      }

      m When "the data sources of the new services are given theirs"
      val given = deviceApiCampaigns(v7Calls)

      m Then "they are given none, so their apps carry no campaign"
      assertNull(given)
    }
}
