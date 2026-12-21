package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import cm.aptoide.pt.campaigns.domain.PaEMissions
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1013 (C9): where the Rewards tab draws missions and has none to draw, it says so.
internal class PaEMissionsEmptyTest {

  private fun mission(type: PaEMissionType) = PaEMission(
    title = "Mission",
    description = null,
    icon = null,
    type = type,
    arguments = JsonObject(),
    units = 100,
    progress = null,
  )

  private fun missions(
    checkpoints: List<PaEMission> = emptyList(),
    missions: List<PaEMission> = emptyList(),
  ) = PaEMissions(checkpoints = checkpoints, missions = missions)

  @Test
  fun `No checkpoints and no missions is nothing to show`() {
    assertTrue(missions().hasNothingToShow(isUsageTrackingEnabled = true))
  }

  @Test
  fun `Checkpoints alone are something to show`() {
    val answer = missions(checkpoints = listOf(mission(PaEMissionType.CHECKPOINT)))

    assertFalse(answer.hasNothingToShow(isUsageTrackingEnabled = false))
  }

  @Test
  fun `Only time-based missions, with usage tracking off, is nothing to show`() {
    val answer = missions(missions = listOf(mission(PaEMissionType.PLAY_TIME)))

    assertTrue(answer.hasNothingToShow(isUsageTrackingEnabled = false))
  }

  @Test
  fun `A mission that is not time-based, with usage tracking off, is something to show`() {
    val answer = missions(
      missions = listOf(mission(PaEMissionType.PLAY_TIME), mission(PaEMissionType.EVENT))
    )

    assertFalse(answer.hasNothingToShow(isUsageTrackingEnabled = false))
  }

  @Test
  fun `Time-based missions with usage tracking on are something to show`() {
    val answer = missions(missions = listOf(mission(PaEMissionType.PLAY_TIME)))

    assertFalse(answer.hasNothingToShow(isUsageTrackingEnabled = true))
  }
}
