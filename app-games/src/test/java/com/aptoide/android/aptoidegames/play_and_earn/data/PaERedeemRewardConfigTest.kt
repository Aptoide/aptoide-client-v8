package com.aptoide.android.aptoidegames.play_and_earn.data

import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

// AND-1011 (B5, P6): the reward amount comes from the client config, the constant otherwise.
internal class PaERedeemRewardConfigTest {

  @Test
  fun `The client config's reward amount is read when sent, and absent otherwise`() = scenario {
    m Given "a config with redeem_reward_usd 7.5, one with 5, and an older one without it"
    val bodies = listOf(
      """{"heartbeat_interval_seconds": 30, "redeem_reward_usd": 7.5}""",
      """{"heartbeat_interval_seconds": 30, "redeem_reward_usd": 5}""",
      """{"heartbeat_interval_seconds": 30, "redeem_units_amount": 500}""",
    )

    m When "they are read"
    val amounts = bodies.map {
      Gson().fromJson(it, ClientConfigResponse::class.java).redeemRewardUsd
    }

    m Then "they are 7.5, 5 and none"
    assertEquals(listOf(BigDecimal("7.5"), BigDecimal("5"), null), amounts)
  }

  @Test
  fun `A stored reward amount is forgotten when the backend stops sending it`() = coScenario {
    m Given "a stored reward amount of 7.50"
    val repository = PaEPreferencesRepository(InMemoryPreferencesDataStore())
    repository.setRedeemRewardUsd(BigDecimal("7.50"))
    assertEquals(BigDecimal("7.50"), repository.observeRedeemRewardUsd().first())

    m When "a later config has none, then zero, then a negative one"
    val after = listOf(null, BigDecimal.ZERO, BigDecimal("-1")).map {
      repository.setRedeemRewardUsd(BigDecimal("7.50"))
      repository.setRedeemRewardUsd(it)
      repository.observeRedeemRewardUsd().first()
    }

    m Then "each time nothing is stored: the app falls back to its constant"
    after.forEach { assertNull(it) }
  }
}
