package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

// A direct build reports the apps of the new services to the attribution service as it
// reports those of v7: through the same calls, made the same way.
internal class DeviceApiCampaignsTest {

  @Test
  fun `A direct build makes the attribution calls of the new services as those of v7`() =
    scenario {
      m Given "what makes the attribution calls of the apps of v7"
      val v7Calls = object : CampaignRepository {
        override suspend fun knock(url: String) = Unit
      }

      m When "the data sources of the new services are given theirs"
      val given = deviceApiCampaigns(v7Calls)

      m Then "they are given the same"
      assertSame(v7Calls, given)
    }
}
