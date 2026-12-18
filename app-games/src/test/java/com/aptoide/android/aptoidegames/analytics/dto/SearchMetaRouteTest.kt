package com.aptoide.android.aptoidegames.analytics.dto

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// A search as it travels in a route, from the screen that made it to the one it opens.
internal class SearchMetaRouteTest {

  // What the navigation does to an argument before a screen reads it: one decoding.
  private fun String.asTheNavigationHandsIt(): String =
    URLDecoder.decode(this, Charsets.UTF_8.name())

  private fun SearchMeta.travelled(): SearchMeta =
    SearchMeta.fromString(toString().asTheNavigationHandsIt())!!

  @Test
  fun `A search arrives as it was typed, whatever characters it has`() = scenario {
    m Given "searches with spaces, accents, another script, emoji and what a route reads"
    val searches = listOf(
      SearchMeta("bus sim", "bus simulator", "suggested"),
      SearchMeta("juegos sin conexión", "العاب 100%", "manual"),
      SearchMeta("tom & jerry", "c++ #1 a/b?", "manual"),
      SearchMeta("🎮 bus", "🎮 bus simulator 🚌", "manual"),
      SearchMeta("", "", "manual"),
    )

    m When "each travels in a route"
    val arrived = searches.map { it.travelled() }

    m Then "each is the search that left"
    assertEquals(
      searches.map { listOf(it.insertedKeyword, it.searchKeyword, it.searchType) },
      arrived.map { listOf(it.insertedKeyword, it.searchKeyword, it.searchType) },
    )
  }

  @Test
  fun `A tilde typed in a search is not taken for the one that parts it`() = scenario {
    m Given "a search whose words hold a tilde"
    val typed = SearchMeta(insertedKeyword = "a~b", searchKeyword = "a~b~c", searchType = "manual")

    m When "it travels in a route"
    val arrived = typed.travelled()

    m Then "its three parts are the ones it had"
    assertEquals("a~b", arrived.insertedKeyword)
    assertEquals("a~b~c", arrived.searchKeyword)
    assertEquals("manual", arrived.searchType)
  }

  @Test
  fun `A search cannot end its own argument in a route`() = scenario {
    m Given "a search with the characters that part a route's arguments"
    val typed = SearchMeta("x&prevScreen=Home", "what?#1", "manual")

    m When "it is written for a route"
    val written = typed.toString()

    m Then "none of them is left as it is"
    assertFalse(written.any { it in "&?#=~ " }, written)
  }

  @Test
  fun `A search travels on through several screens unchanged`() = scenario {
    m Given "a search of two words"
    val typed = SearchMeta("bus sim", "bus simulator", "suggested")

    m When "it travels from screen to screen three times"
    val arrived = typed.travelled().travelled().travelled()

    m Then "it is still the search that left"
    assertEquals("bus simulator", arrived.searchKeyword)
    assertEquals("bus sim", arrived.insertedKeyword)
  }

  @Test
  fun `A part that was not written for a route is kept as it came`() = scenario {
    m Given "what a route of an earlier version held: plain parts, one with a lone percent sign"
    val earlier = "100% sale~bus simulator~manual"

    m When "it is read"
    val read = SearchMeta.fromString(earlier)!!

    m Then "each part is what was there"
    assertEquals("100% sale", read.insertedKeyword)
    assertEquals("bus simulator", read.searchKeyword)
    assertEquals("manual", read.searchType)
  }

  @Test
  fun `What does not have the three parts of a search is read as none`() = scenario {
    m Given "arguments with too few parts and with too many"
    val notSearches = listOf("", "x", "a~b", "a~b~c~d")

    m When "each is read"
    val read = notSearches.map { SearchMeta.fromString(it) }

    m Then "none is a search, and none fails"
    read.forEach { assertNull(it) }
  }
}
