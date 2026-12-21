package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1006: `pae_appview_shown` is told once per visit, with the lines the page really shows.
internal class PaEAppViewShownTest {

  @Test
  fun `Nothing is told while the missions load`() {
    assertFalse(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.LOADING, isInstalled = false, stagesEnabled = true,
        stageKnown = false,
      )
    )
  }

  @Test
  fun `A game not installed is told as soon as the missions answer`() {
    assertTrue(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.LOADED, isInstalled = false, stagesEnabled = true,
        stageKnown = false,
      )
    )
  }

  @Test
  fun `An installed game waits for its stage, so the open line is not told as none`() {
    assertFalse(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.LOADED, isInstalled = true, stagesEnabled = true,
        stageKnown = false,
      )
    )
    assertTrue(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.LOADED, isInstalled = true, stagesEnabled = true,
        stageKnown = true,
      )
    )
  }

  @Test
  fun `With the stages off, an installed game has no stage to wait for`() {
    assertTrue(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.LOADED, isInstalled = true, stagesEnabled = false,
        stageKnown = false,
      )
    )
  }

  @Test
  fun `Missions that failed still tell the visit, since no stage will ever come`() {
    assertTrue(
      paeAppViewShownReady(
        missions = PaEMissionsLoad.FAILED, isInstalled = true, stagesEnabled = true,
        stageKnown = false,
      )
    )
  }

  @Test
  fun `Told once, a reload after it was told does not tell it again`() {
    val once = PaEAppViewShownOnce()
    var told = 0

    once.tellWhen(ready = true) { told++ }
    once.tellWhen(ready = false) { told++ }
    once.tellWhen(ready = true) { told++ }

    assertTrue(told == 1)
  }

  @Test
  fun `Not told before it is ready`() {
    val once = PaEAppViewShownOnce()
    var told = 0

    once.tellWhen(ready = false) { told++ }

    assertTrue(told == 0)
    assertFalse(once.told)
  }
}
