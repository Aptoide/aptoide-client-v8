package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// The route a search is opened by, whatever was typed or tapped
internal class SearchRouteTest {

  @Test
  fun `A term is carried whole, whatever characters it has`() = scenario {
    m Given "terms with characters a route gives a meaning to"
    val terms = listOf("tom & jerry", "c++", "100%", "what?", "#1 game", "a/b", "{query}", "café")

    m When "the route of each search is built"
    val routes = terms.map { buildSearchRoute(it) }

    m Then "each term is its one argument, percent-encoded"
    assertEquals(
      listOf(
        "search?query=tom%20%26%20jerry",
        "search?query=c%2B%2B",
        "search?query=100%25",
        "search?query=what%3F",
        "search?query=%231%20game",
        "search?query=a%2Fb",
        "search?query=%7Bquery%7D",
        "search?query=caf%C3%A9",
      ),
      routes,
    )
  }

  @Test
  fun `A plain term travels as it always did`() = scenario {
    m Given "a term of letters and digits"

    m When "its route is built"
    val route = buildSearchRoute("roblox2")

    m Then "it is the term itself"
    assertEquals("search?query=roblox2", route)
  }

  @Test
  fun `The search screen with nothing searched has no term`() = scenario {
    m Given "no term"

    m When "the route is built"
    val route = buildSearchRoute()

    m Then "it names none, as the navigation reads it"
    assertEquals("search?query=null", route)
  }
}
