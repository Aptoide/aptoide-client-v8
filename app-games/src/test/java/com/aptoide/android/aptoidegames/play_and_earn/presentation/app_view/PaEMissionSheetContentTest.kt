package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import com.google.gson.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// AND-1006: a mission row opens its full title, reward and description in a sheet.
internal class PaEMissionSheetContentTest {

  private fun mission(title: String = "Reach level 10", description: String?) = PaEMission(
    title = title,
    description = description,
    icon = null,
    type = PaEMissionType.EVENT,
    arguments = JsonObject(),
    units = 100,
    progress = null,
  )

  @Test
  fun `A mission without a description shows its title and reward only`() {
    val content = missionSheetContent(mission(description = null))

    assertEquals("Reach level 10", content.title)
    assertEquals(100, content.units)
    assertNull(content.description)
  }

  @Test
  fun `A blank description is no description`() {
    assertNull(missionSheetContent(mission(description = "  \n ")).description)
  }

  @Test
  fun `A 600-character description is kept whole, never cut`() {
    val long = "Clear levels 1 to 10 in Classic mode. ".repeat(16).take(600)

    val content = missionSheetContent(mission(description = long))

    assertEquals(600, content.description?.length)
    assertEquals(long, content.description)
  }

  @Test
  fun `A long title is kept whole`() {
    val title = "A very long mission title that would never fit on one line of the sheet ".repeat(3)

    assertEquals(title, missionSheetContent(mission(title = title, description = null)).title)
  }
}
