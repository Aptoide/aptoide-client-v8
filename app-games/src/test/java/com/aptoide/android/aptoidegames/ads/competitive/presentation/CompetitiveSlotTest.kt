package com.aptoide.android.aptoidegames.ads.competitive.presentation

import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAd
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import com.aptoide.android.aptoidegames.ads.competitive.rule
import java.io.File
import java.util.Locale
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveSlotTest {

  private val ad = CompetitiveAd(rule(), CompetitiveTrigger.Search("block blast"), randomApp)

  @Test
  fun `A place shows the card or today's ad, never both and never one then the other`() =
    scenario {
      m Given "the two arms, and a card that is looked for, found and not found"
      val cards = listOf(CompetitiveCard.Looking, CompetitiveCard.Found(ad), CompetitiveCard.None)

      m When "what each draws is asked"
      val control = cards.map { competitiveSlotContent(arm = "ad", card = it) }
      val card = cards.map { competitiveSlotContent(arm = "card", card = it) }

      m Then "the control is always today's ad, and the card's arm waits before it falls back"
      assertEquals(List(3) { CompetitiveSlotContent.Ordinary }, control)
      assertEquals(
        listOf(
          CompetitiveSlotContent.Nothing,
          CompetitiveSlotContent.Card(ad),
          CompetitiveSlotContent.Ordinary,
        ),
        card,
      )
    }

  @Test
  fun `A screen with no rule keeps no place, so that its ad comes in as it always did`() =
    scenario {
      m Given "the states of a place"
      val places = CompetitivePlace.entries

      m When "the screen asks which it keeps"
      val held = places.filter { it.isHeld }

      m Then "it keeps one while it does not know, and in the test"
      assertEquals(listOf(CompetitivePlace.DECIDING, CompetitivePlace.IN_TEST), held)
    }

  @Test
  fun `The card is seen when half of it is on screen`() = scenario {
    m Given "a card of 100 pixels"
    val height = 100

    m When "less than half, half and all of it is on screen"
    val seen = listOf(0f, 49f, 50f, 100f).map { isHalfVisible(it, height) }

    m Then "half is enough, and a card not laid out yet is not seen"
    assertEquals(listOf(false, false, true, true), seen)
    assertFalse(isHalfVisible(0f, 0))
  }

  @Test
  fun `The tagline is in the phone's language, or the nearest there is`() = scenario {
    m Given "a rule in Brazilian, in Portuguese and in English"
    val all = mapOf("pt-BR" to "br", "pt" to "pt", "en" to "en")

    m When "phones of several languages read it"
    val read = listOf("pt-BR", "pt-PT", "pt", "de-DE").map {
      taglineFor(all, Locale.forLanguageTag(it))
    }

    m Then "each gets its own, or the language's, or English"
    assertEquals(listOf("br", "pt", "pt", "en"), read)
    assertNull(taglineFor(emptyMap(), Locale.ENGLISH))
    assertNull(taglineFor(mapOf("en" to " "), Locale.ENGLISH))
  }

  @Test
  fun `The sentence marks the competitor wherever the translation puts it`() = scenario {
    m Given "sentences with the name first, in the middle, last, and lost by a translator"
    val name = "Block Blast"

    m When "each is written"
    val marked = listOf("%1\$s players", "Like %1\$s? Try", "Like %1\$s", "Try this").map {
      val headline = competitiveHeadline(it, name)
      val coloured = headline.spanStyles.map { headline.text.substring(it.start, it.end) }
      headline.text to coloured
    }

    m Then "the name, and only it, has its own colour"
    assertEquals(
      listOf(
        "Block Blast players" to listOf(name),
        "Like Block Blast? Try" to listOf(name),
        "Like Block Blast" to listOf(name),
        "Try this" to emptyList(),
      ),
      marked,
    )
  }

  // There are no Compose tests in the store: that each screen asks for today's ad only through
  // the slot that chooses is read in its source, as AdExclusionGuardTest does
  @Test
  fun `Both screens draw today's ad only inside the slot that chooses`() = scenario {
    m Given "the sources of the results and of the app's page"
    val root = File(
      System.getProperty("user.dir"), "src/main/java/com/aptoide/android/aptoidegames"
    )
    val search = listOf("SearchScreen.kt", "SearchTopViews.kt")
      .map { File(root, "search/presentation/$it").readText() }
    val page = File(root, "appview/AppViewScreen.kt").readText()

    m When "the places that draw the banner and the top native ad are looked for"
    val banners = search.sumOf { it.split(" SponsoredSearchResult(").size - 1 }
    val item = search.first().functionAfter("fun LazyListScope.sponsoredItem(")
    val layouts = listOf("fun SearchResultsView(", "fun MatchFirstSearchResultsView(")
      .mapNotNull { name -> search.find { name in it }?.functionAfter(name) }
    val slot = page.substringAfter("CompetitiveAdSlot(").substringBefore("\n    )\n", "")

    m Then "the banner is only in the item both layouts share, inside its slot"
    assertEquals(2, banners, "its declaration and one call")
    assertTrue(" SponsoredSearchResult(" in item.substringAfter("CompetitiveAdSlot("))
    assertEquals(
      listOf(true, true), layouts.map { "sponsoredItem(sponsoredApp, competitive" in it },
    )

    m And "the top native ad is only in the page's slot"
    assertEquals(1, page.split("viewModel = topNativeAd").size - 1)
    assertTrue("viewModel = topNativeAd" in slot)
  }

  /** What follows [name] in its function: empty, and not the rest of the file, if it moved. */
  private fun String.functionAfter(name: String): String =
    substringAfter(name, "").substringBefore("\n}\n", "")
}
