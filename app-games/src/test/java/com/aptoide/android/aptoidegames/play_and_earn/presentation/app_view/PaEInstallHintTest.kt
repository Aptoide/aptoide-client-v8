package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaETracking
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAppViewHint
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.math.BigDecimal

// AND-1006 (plan section 3.10): the lines under the install button of a Play & Earn game.
internal class PaEInstallHintTest {

  private val amount = PaEEarnAmount.Money(BigDecimal("3.50"))

  private fun hint(
    isInstalled: Boolean = false,
    stage: PaEInstallStage? = null,
    tracking: PaETracking? = PaETracking.APTOIDE,
    status: PaEAttributionStatus? = null,
    amount: PaEEarnAmount? = this.amount,
  ) = paeInstallHint(
    isInstalled = isInstalled,
    stage = stage,
    tracking = tracking,
    attributionStatus = status,
    amount = amount,
  )

  @Test
  fun `Not installed, the line says to install and complete the missions`() {
    val result = hint(isInstalled = false)

    assertEquals(PaEInstallHintLine.INSTALL, result.line)
    assertEquals(amount, result.amount)
    assertEquals(PaEAppViewHint.INSTALL, result.analyticsHint)
  }

  @ParameterizedTest
  @EnumSource(names = ["WAITING_ON_USER", "WAITING_ON_GAME"])
  fun `Installed and waiting for the game, the line says to open it`(stage: PaEInstallStage) {
    val result = hint(isInstalled = true, stage = stage)

    assertEquals(PaEInstallHintLine.OPEN, result.line)
    assertEquals(PaEAppViewHint.OPEN, result.analyticsHint)
  }

  @ParameterizedTest
  @EnumSource(names = ["WAITING_ON_USER", "WAITING_ON_GAME"], mode = EnumSource.Mode.EXCLUDE)
  fun `Installed in any other stage, there is no first line`(stage: PaEInstallStage) {
    val result = hint(isInstalled = true, stage = stage)

    assertNull(result.line)
    assertEquals(PaEAppViewHint.NONE, result.analyticsHint)
  }

  @Test
  fun `Installed before the stage is known (or with the stages off), there is no first line`() {
    assertNull(hint(isInstalled = true, stage = null).line)
  }

  @Test
  fun `Without an amount there is no first line, whatever the install`() {
    assertNull(hint(isInstalled = false, amount = null).line)
    assertNull(
      hint(isInstalled = true, stage = PaEInstallStage.WAITING_ON_USER, amount = null).line
    )
    assertEquals(PaEAppViewHint.NONE, hint(amount = null).analyticsHint)
  }

  @ParameterizedTest
  @EnumSource(names = ["NOT_STARTED", "NOT_ELIGIBLE", "EXPIRED"])
  fun `An MMP game not yet confirmed says it is for new installs only`(
    status: PaEAttributionStatus,
  ) {
    assertTrue(hint(tracking = PaETracking.MMP, status = status).newInstallsLine)
  }

  @Test
  fun `An MMP game whose attribution is not known yet says it too`() {
    assertTrue(hint(tracking = PaETracking.MMP, status = null).newInstallsLine)
  }

  @ParameterizedTest
  @EnumSource(names = ["ACTIVE", "COMPLETED"])
  fun `A confirmed install has no new-installs line`(status: PaEAttributionStatus) {
    assertFalse(
      hint(isInstalled = true, tracking = PaETracking.MMP, status = status).newInstallsLine
    )
  }

  @Test
  fun `An installed MMP game waiting for the user shows both lines`() {
    val result = hint(
      isInstalled = true,
      stage = PaEInstallStage.WAITING_ON_USER,
      tracking = PaETracking.MMP,
      status = PaEAttributionStatus.NOT_STARTED,
    )

    assertEquals(PaEInstallHintLine.OPEN, result.line)
    assertTrue(result.newInstallsLine)
  }

  @Test
  fun `An Aptoide-tracked game, or one whose tracking is unknown, has no new-installs line`() {
    assertFalse(hint(tracking = PaETracking.APTOIDE).newInstallsLine)
    assertFalse(hint(tracking = null).newInstallsLine)
  }

  @Test
  fun `The new-installs line does not depend on the amount`() {
    assertTrue(hint(tracking = PaETracking.MMP, amount = null).newInstallsLine)
  }
}
