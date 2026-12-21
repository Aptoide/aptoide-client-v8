package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale

// AND-1006, decision P11: "earn up to" is the campaign total, the same amount as the Play button.
internal class PaERemainingAmountTest {

  @Test
  fun `The campaign total is shown in money when there is a rate`() {
    assertEquals(
      PaEEarnAmount.Money(BigDecimal("3.50")),
      paeEarnUpToAmount(totalUnits = 350, money = BigDecimal("3.50")),
    )
  }

  @Test
  fun `Without a rate the campaign total is shown in units`() {
    assertEquals(PaEEarnAmount.Units(350), paeEarnUpToAmount(totalUnits = 350, money = null))
  }

  @Test
  fun `A rate that gives no money falls back to units`() {
    assertEquals(
      PaEEarnAmount.Units(350),
      paeEarnUpToAmount(totalUnits = 350, money = BigDecimal.ZERO),
    )
  }

  @Test
  fun `A total of zero or unknown gives no line`() {
    assertNull(paeEarnUpToAmount(totalUnits = 0, money = null))
    assertNull(paeEarnUpToAmount(totalUnits = null, money = null))
    assertNull(paeEarnUpToAmount(totalUnits = -5, money = null))
  }

  @Test
  fun `Money is written as the Play button writes it, two decimals rounded half up`() {
    assertEquals("$3.50", formatPaEMoney(BigDecimal("3.5"), Locale.US))
    assertEquals("$0.13", formatPaEMoney(BigDecimal("0.125"), Locale.US))
    assertEquals("$1.00", formatPaEMoney(BigDecimal("0.999"), Locale.US))
  }

  @Test
  fun `Money follows the phone's decimal separator, as the Play button's %_2f does`() {
    assertEquals("$3,50", formatPaEMoney(BigDecimal("3.5"), Locale.GERMANY))
  }

  @Test
  fun `Money that rounds to zero cents is shown in units, never as $0_00`() {
    assertEquals(
      PaEEarnAmount.Units(5),
      paeEarnUpToAmount(totalUnits = 5, money = BigDecimal("0.004")),
    )
    assertNull(paeMoneyShown(BigDecimal("0.004")))
    assertEquals(BigDecimal("0.005"), paeMoneyShown(BigDecimal("0.005")))
    assertNull(paeMoneyShown(null))
  }

  @Test
  fun `A very large total keeps its value`() {
    assertEquals(
      PaEEarnAmount.Units(Int.MAX_VALUE),
      paeEarnUpToAmount(totalUnits = Int.MAX_VALUE, money = null),
    )
    assertEquals("$21474836.47", formatPaEMoney(BigDecimal("21474836.47"), Locale.US))
  }
}
