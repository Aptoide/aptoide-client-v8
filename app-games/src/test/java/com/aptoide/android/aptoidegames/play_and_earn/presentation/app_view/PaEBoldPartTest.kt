package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1006: the amount of the game page line is bold wherever the translation puts it, and
// only the amount, even when the game's name contains the same text.
internal class PaEBoldPartTest {

  private fun bolded(text: AnnotatedString) =
    text.spanStyles
      .filter { it.item.fontWeight == FontWeight.Bold }
      .map { text.text.substring(it.start, it.end) }

  @Test
  fun `The marked amount is bold and the marks are gone`() {
    val text = boldMarked("Earn up to ${PAE_BOLD_MARK}$3.50$PAE_BOLD_MARK.")

    assertEquals("Earn up to $3.50.", text.text)
    assertEquals(listOf("$3.50"), bolded(text))
  }

  @Test
  fun `A game whose name contains the amount gets only the amount in bold`() {
    val text =
      boldMarked("Open 50 units Saga to earn up to ${PAE_BOLD_MARK}50 units$PAE_BOLD_MARK.")

    assertEquals("Open 50 units Saga to earn up to 50 units.", text.text)
    assertEquals(listOf("50 units"), bolded(text))
    assertEquals(text.text.lastIndexOf("50 units"), text.spanStyles.single().start)
  }

  @Test
  fun `The amount first in the sentence is bold too`() {
    val text = boldMarked("${PAE_BOLD_MARK}$3.50$PAE_BOLD_MARK to earn.")

    assertEquals(0, text.spanStyles.single().start)
  }

  @Test
  fun `A translation that lost the marks is shown as it is, without bold`() {
    val text = boldMarked("Earn up to 3.50")

    assertEquals("Earn up to 3.50", text.text)
    assertTrue(text.spanStyles.isEmpty())
  }
}
