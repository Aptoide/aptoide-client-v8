package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.emptyFile
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// Which result of a search is the one the user was looking for, the dominant match that the
// match_first arm of the search_top test puts first. The cases are the table of the ticket
internal class SearchTopTest {

  private fun named(vararg names: String) = names.map { SearchCandidate(it, 1_000L) }

  @Test
  fun `A result named as the search is the match, wherever the server put it`() = scenario {
    m Given "a search for free fire max whose exact result comes seventh"
    val results = named(
      "Garena Free Fire",
      "Free Fire Tools",
      "FF Max Skins",
      "Fire Max Guide",
      "Free Fire Booyah",
      "Max Fire",
      "Free Fire MAX",
      "Free Fire Lite",
    )

    m When "the dominant match is looked for"
    val match = dominantMatchIndex("free fire max", results)

    m Then "it is the seventh result"
    assertEquals(6, match)
  }

  @Test
  fun `A first result named as the search is the match`() = scenario {
    m Given "a search for roblox whose first result is Roblox"
    val results = named("Roblox", "Roblox Studio", "Robloxian Life")

    m When "the dominant match is looked for"
    val match = dominantMatchIndex("roblox", results)

    m Then "it is the first result"
    assertEquals(0, match)
  }

  @Test
  fun `A name that goes on past the search is a match only when a subtitle follows`() =
    scenario {
      m Given "the first result PUBG MOBILE: Arena, as big as the second"
      val results = named("PUBG MOBILE: Arena", "PUBG New State")

      m When "it is searched as pubg and as pubg mobile"
      val pubg = dominantMatchIndex("pubg", results)
      val pubgMobile = dominantMatchIndex("pubg mobile", results)

      m Then "pubg finds no match, since mobile is no subtitle, and pubg mobile finds it"
      assertNull(pubg)
      assertEquals(0, pubgMobile)
    }

  @Test
  fun `A subtitle may follow a colon, or a dash set apart by spaces`() = scenario {
    m Given "first results that carry a subtitle in each way it is written"
    val names = listOf(
      "Asphalt: Legends",
      "Asphalt:Legends",
      "Asphalt - Legends",
      "Asphalt – Legends",
      "Asphalt — Legends",
    )

    m When "each is searched as asphalt"
    val matches = names.map { dominantMatchIndex("asphalt", named(it, "Other")) }

    m Then "each is the match"
    assertEquals(names.map { 0 }, matches)
  }

  @Test
  fun `A hyphen inside a name is part of the name, not a subtitle`() = scenario {
    m Given "searches that are the first half of a hyphenated name"
    val searches = listOf(
      "spider" to "Spider-Man",
      "mini" to "Mini-Games",
      "tic" to "Tic-Tac-Toe",
      "asphalt" to "Asphalt-Legends",
      "asphalt" to "Asphalt -Legends",
    )

    m When "each is searched"
    val matches = searches.map { (search, name) ->
      dominantMatchIndex(search, named(name, "Other"))
    }

    m Then "none is the match: who searches spider did not ask for Spider-Man by name"
    assertEquals(searches.map { null }, matches)
  }

  @Test
  fun `Only the accents of Latin letters are dropped, the marks of other scripts are letters`() =
    scenario {
      m Given "names that differ by a mark that changes the word in their script"
      val pairs = listOf(
        "ガンダム" to "カンダム",
        "कुल" to "कल",
        "йога" to "иога",
      )

      m When "both sides are normalised, and one is searched with the other as first result"
      val same = pairs.map { (name, search) ->
        normalisedAppName(name) == normalisedAppName(search)
      }
      val matches = pairs.map { (name, search) ->
        dominantMatchIndex(search, named(name, "Other"))
      }

      m Then "they stay different names, and none is a match for the other"
      assertEquals(pairs.map { false }, same)
      assertEquals(pairs.map { null }, matches)
      m And "a name is still found by its own spelling, however its marks are stored"
      assertEquals(0, dominantMatchIndex("ガンダム", named("ガンダム", "Other")))
      assertEquals(0, dominantMatchIndex("pokemon go", named("Pokémon GO", "Other")))
    }

  @Test
  fun `A click says where the result is on screen and where the server had put it`() =
    scenario {
      m Given "eight results whose seventh is the match, shown with the match on top"
      val results = listOf("a", "b", "c", "d", "e", "f", "free fire max", "h")
      val top = results.searchTop("Free Fire MAX", firstPage = 8) { SearchCandidate(it, null) }

      m When "the match, a result that was above it and one that was below it are clicked"
      val match = top.placeOfDominant()
      val firstBelow = top.placeOfRest(0)
      val lastAbove = top.placeOfRest(5)
      val after = top.placeOfRest(6)

      m Then "the match is first on screen and seventh for the server"
      assertEquals(6, top.dominantIndex)
      assertEquals(SearchResultPlace(position = 0, serverPosition = 6, dominantMatch = true), match)
      m And "those the server had above it are one lower on screen"
      assertEquals(SearchResultPlace(1, 0, true), firstBelow)
      assertEquals(SearchResultPlace(6, 5, true), lastAbove)
      m And "those the server had below it are where they were"
      assertEquals(SearchResultPlace(7, 7, true), after)
    }

  @Test
  fun `With no match a click is where the server put the result`() = scenario {
    m Given "three results with no match"
    val top = listOf("a", "b", "c").searchTop("roblox", firstPage = 3) {
      SearchCandidate(it, null)
    }

    m When "the third is clicked"
    val place = top.placeOfRest(2)

    m Then "it is third on screen and for the server, and says there was no match"
    assertNull(top.dominantIndex)
    assertEquals(SearchResultPlace(2, 2, false), place)
  }

  @Test
  fun `In today's list a click keeps its place and still says whether there was a match`() =
    scenario {
      m Given "results with a match in the seventh place and results with none"
      val withMatch = listOf("a", "b", "c", "d", "e", "f", "roblox", "h")
        .searchTop("roblox", firstPage = 8) { SearchCandidate(it, null) }
      val without = listOf("a", "b").searchTop("roblox", firstPage = 2) {
        SearchCandidate(it, null)
      }

      m When "results of today's list, which moves nothing, are clicked"
      val match = withMatch.placeInServerOrder(6)
      val first = withMatch.placeInServerOrder(0)
      val other = without.placeInServerOrder(1)

      m Then "each is where the server put it, and says whether the search had a match"
      assertEquals(SearchResultPlace(6, 6, true), match)
      assertEquals(SearchResultPlace(0, 0, true), first)
      assertEquals(SearchResultPlace(1, 1, false), other)
    }

  @Test
  fun `A name that only begins with the search, or ends on a bare colon, is no match`() =
    scenario {
      m Given "first results that begin with the search without a subtitle"
      val names = listOf("Robloxian Life", "Roblox:", "Roblox - ", "Roblox Studio")

      m When "each is searched as roblox"
      val matches = names.map { dominantMatchIndex("roblox", named(it, "Other")) }

      m Then "none is the match"
      assertEquals(names.map { null }, matches)
    }

  @Test
  fun `A first result with ten times the downloads of the second is the match`() = scenario {
    m Given "a search for clash whose first result has ten times the second's downloads"
    val results = listOf(
      SearchCandidate("Clash of Clans", 500_000_000L),
      SearchCandidate("Clash Royale", 50_000_000L),
      SearchCandidate("Clash Mini", 1_000_000L),
    )

    m When "the dominant match is looked for, and again when it has a bit less"
    val tenTimes = dominantMatchIndex("clash", results)
    val lessThanTen = dominantMatchIndex(
      "clash",
      results.mapIndexed { i, it -> if (i == 0) it.copy(downloads = 499_999_999L) else it }
    )

    m Then "ten times is a match, a bit less is not"
    assertEquals(0, tenTimes)
    assertNull(lessThanTen)
  }

  @Test
  fun `Downloads that are unknown or zero never make a match`() = scenario {
    m Given "first and second results where one count is missing or zero"
    val pairs = listOf(
      null to 10L,
      1_000L to null,
      1_000L to 0L,
      0L to 0L,
    )

    m When "the dominant match is looked for in each"
    val matches = pairs.map { (first, second) ->
      dominantMatchIndex(
        "clash",
        listOf(SearchCandidate("Clash of Clans", first), SearchCandidate("Clash Royale", second))
      )
    }

    m Then "none is a match"
    assertEquals(pairs.map { null }, matches)
  }

  @Test
  fun `Of two results named as the search, the first the server sent is the match`() =
    scenario {
      m Given "two results named Roblox, third and fifth, and the first two equally big"
      val results = named("Roblox Studio", "Roblox Guide", "Roblox", "Other", "ROBLOX")

      m When "the dominant match is looked for"
      val match = dominantMatchIndex("roblox", results)

      m Then "it is the third: the downloads rule does not hold on a tie"
      assertEquals(2, match)
    }

  @Test
  fun `The rules are checked in order, the exact name first`() = scenario {
    m Given "a first result ten times bigger with a subtitle, and the exact name fourth"
    val results = listOf(
      SearchCandidate("Clash: Heroes", 1_000_000L),
      SearchCandidate("Clash Royale", 100L),
      SearchCandidate("Other", 100L),
      SearchCandidate("Clash", 100L),
    )

    m When "the dominant match is looked for"
    val match = dominantMatchIndex("clash", results)

    m Then "the exact name wins"
    assertEquals(3, match)
  }

  @Test
  fun `A single result is the match only by its name`() = scenario {
    m Given "a single result named as the search, and a single one that is not"
    val named = listOf(SearchCandidate("Roblox", 1_000L))
    val other = listOf(SearchCandidate("Clash Royale", 1_000_000L))

    m When "the dominant match is looked for in each"
    val byName = dominantMatchIndex("roblox", named)
    val byDownloads = dominantMatchIndex("clash", other)

    m Then "the named one is, the other has no second to be bigger than"
    assertEquals(0, byName)
    assertNull(byDownloads)
  }

  @Test
  fun `No search text or no results is no match`() = scenario {
    m Given "results, and a search that is empty or blank, and a search with no results"
    val results = named("Roblox", "Other")

    m When "the dominant match is looked for in each"
    val empty = dominantMatchIndex("", results)
    val blank = dominantMatchIndex("   ", results)
    val none = dominantMatchIndex("roblox", emptyList())

    m Then "there is none"
    assertNull(empty)
    assertNull(blank)
    assertNull(none)
  }

  @Test
  fun `Names compare without case, outer and doubled spaces, accents and trade marks`() =
    scenario {
      m Given "names and searches written differently"
      val pairs = listOf(
        "  Free   Fire  MAX " to "free fire max",
        "Pokémon GO" to "pokemon go",
        "Minecraft™" to "minecraft",
        "Asphalt 9®" to "asphalt 9",
        "EA SPORTS FC™ Mobile" to "ea sports fc mobile",
      )

      m When "both sides are normalised"
      val normalised = pairs.map { (name, search) ->
        normalisedAppName(name) to normalisedAppName(search)
      }

      m Then "they read the same, and other punctuation is kept"
      normalised.forEach { (name, search) -> assertEquals(search, name) }
      assertEquals("free fire: max", normalisedAppName("Free Fire: MAX"))
    }

  @Test
  fun `The match moves first and the rest keep their order`() = scenario {
    m Given "eight results whose seventh is the match"
    val results = listOf("a", "b", "c", "d", "e", "f", "free fire max", "h")

    m When "the top of the results is laid out"
    val top = results.searchTop("Free Fire MAX", firstPage = 8) { SearchCandidate(it, null) }

    m Then "the match is on top and not repeated below"
    assertEquals("free fire max", top.dominant)
    assertEquals(listOf("a", "b", "c", "d", "e", "f", "h"), top.rest)
  }

  @Test
  fun `With no match the results stay as the server sent them`() = scenario {
    m Given "results with no match"
    val results = listOf("a", "b", "c")

    m When "the top of the results is laid out"
    val top = results.searchTop("roblox", firstPage = 3) { SearchCandidate(it, null) }

    m Then "there is no match and nothing moves"
    assertNull(top.dominant)
    assertEquals(results, top.rest)
  }

  @Test
  fun `Only the first page decides, so a later page does not move the list`() = scenario {
    m Given "a first page of two results and a second page with the exact name"
    val results = listOf("a", "b", "roblox", "d")

    m When "the top is laid out with the first page as two results"
    val top = results.searchTop("roblox", firstPage = 2) { SearchCandidate(it, null) }

    m Then "there is no match and the later result stays where it is"
    assertNull(top.dominant)
    assertEquals(results, top.rest)
  }

  @Test
  fun `A result's downloads count only when the result knows them`() = scenario {
    m Given "a v7 result, a new backend result with downloads, and one without"
    val v7 = emptyApp.copy(name = "Roblox", pDownloads = 300)
    val known = emptyApp.copy(name = "Roblox", pDownloads = 300, origin = AppOrigin.DEVICE_API)
    val unknown = emptyApp.copy(name = "Roblox", pDownloads = 0, origin = AppOrigin.DEVICE_API)

    m When "each is read as a candidate"
    val candidates = listOf(v7, known, unknown).map { it.asSearchCandidate() }

    m Then "the downloads are there only when the result has them"
    assertEquals(
      listOf(
        SearchCandidate("Roblox", 300L),
        SearchCandidate("Roblox", 300L),
        SearchCandidate("Roblox", null),
      ),
      candidates
    )
  }

  @Test
  fun `The card states only what the result carries`() = scenario {
    m Given "a full v7 result, and a new backend result with no rating, downloads or size"
    val full = emptyApp.copy(
      pRating = Rating(avgRating = 4.5, totalVotes = 10, votes = emptyList()),
      pDownloads = 1_000_000,
      file = emptyFile.copy(size = 2_000_000L),
      isAppCoins = true,
    )
    val bare = emptyApp.copy(origin = AppOrigin.DEVICE_API)

    m When "the facts of each card are read"
    val fullFacts = full.matchCardFacts(showsArt = true)
    val bareFacts = bare.matchCardFacts(showsArt = true)

    m Then "the full one states each, the bare one none: never a zero"
    assertEquals(MatchCardFacts(4.5, 1_000_000, 2_000_000L, true, null, null), fullFacts)
    assertEquals(MatchCardFacts(null, null, null, false, null, null), bareFacts)
  }

  @Test
  fun `A v7 result with no rating or size yet shows neither as zero`() = scenario {
    m Given "a v7 result with a zero rating and a zero size"
    val app = emptyApp.copy(pDownloads = 10)

    m When "the facts of its card are read"
    val facts = app.matchCardFacts(showsArt = true)

    m Then "the rating and the size are left out"
    assertEquals(MatchCardFacts(null, 10, null, false, null, null), facts)
  }

  @Test
  fun `The card names the developer only when the result has one`() = scenario {
    m Given "a result with a developer, one whose developer is spaces, and one with none"
    val named = emptyApp.copy(developerName = " Moonton ")
    val spaces = emptyApp.copy(developerName = "  ")
    val none = emptyApp.copy(developerName = null)

    m When "the facts of each card are read"
    val developers = listOf(named, spaces, none)
      .map { it.matchCardFacts(showsArt = true).developer }

    m Then "only the first names one, without the spaces around it"
    assertEquals(listOf("Moonton", null, null), developers)
  }

  @Test
  fun `The card shows art only when the result has some`() = scenario {
    m Given "results with art, with none, and a v7 result whose missing art reads null"
    val art = "https://pool.img.aptoide.com/store/art_fgraphic.jpg"
    val results = listOf(art, " $art ", "", " ", "null")
      .map { emptyApp.copy(featureGraphic = it) }

    m When "the facts of each card are read where the card shows art"
    val arts = results.map { it.matchCardFacts(showsArt = true).art }

    m Then "only those with an address have art to show, without the spaces around it"
    assertEquals(listOf(art, art, null, null, null), arts)
  }

  @Test
  fun `The card shows no art where the brand's card has none`() = scenario {
    m Given "a result with art"
    val app = emptyApp.copy(featureGraphic = "https://pool.img.aptoide.com/store/art_fgraphic.jpg")

    m When "the facts of its card are read where the card shows no art"
    val facts = app.matchCardFacts(showsArt = false)

    m Then "there is no art to show"
    assertEquals(null, facts.art)
  }
}
