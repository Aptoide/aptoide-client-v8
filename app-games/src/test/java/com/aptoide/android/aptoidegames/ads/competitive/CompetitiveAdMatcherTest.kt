package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The vectors are shared with the live-ops server and copied verbatim: both sides must read a
// search the same way, or a rule would match in the console and not on the phone.
internal class CompetitiveAdMatcherTest {

  private val vectors: JsonObject = JsonParser.parseReader(
    checkNotNull(javaClass.getResourceAsStream("/competitive-placements/term-matching.json"))
      .reader()
  ).asJsonObject

  @Test
  fun `A search is normalised as the shared vectors say`() = scenario {
    m Given "the vectors of the contract"
    val cases = vectors.getAsJsonArray("normalise").map { it.asJsonObject }

    m When "each input is normalised"
    val results = cases.associate {
      it["input"].asString to CompetitiveAdMatcher.normalise(it["input"].asString)
    }

    m Then "it comes out as the server has it"
    assertTrue(cases.isNotEmpty())
    assertEquals(cases.associate { it["input"].asString to it["output"].asString }, results)
  }

  @Test
  fun `A term matches a search as the shared vectors say, for every kind of match`() = scenario {
    m Given "the vectors of the contract"
    val cases = vectors.getAsJsonArray("match").map { it.asJsonObject }

    m When "each search is tested against its term, by each kind"
    val wrong = cases.flatMap { case ->
      CompetitiveMatch.entries.filter { kind ->
        val term = CompetitiveTerm(case["term"].asString, kind)
        CompetitiveAdMatcher.matches(term, case["query"].asString) != case[kind.key].asBoolean
      }.map { "${case["term"]} / ${case["query"]} / ${it.key}" }
    }

    m Then "all agree with the server"
    assertTrue(cases.isNotEmpty())
    assertEquals(emptyList<String>(), wrong)
  }

  @Test
  fun `A search of fewer than three characters matches nothing`() = scenario {
    m Given "terms as short as the search"
    val terms = CompetitiveMatch.entries.map { CompetitiveTerm("ab", it) }

    m When "two characters are searched, with punctuation that does not count"
    val matched = terms.filter { CompetitiveAdMatcher.matches(it, "ab!!") }

    m Then "no kind of match takes it"
    assertEquals(emptyList<CompetitiveTerm>(), matched)
  }

  @Test
  fun `A page matches by its exact package`() = scenario {
    m Given "a rule for Block Blast"
    val rule = rule()

    m When "its page, and that of another app whose package starts the same, are tested"
    val own = CompetitiveAdMatcher.matchesPackage(rule, BLOCK_BLAST)
    val other = CompetitiveAdMatcher.matchesPackage(rule, "$BLOCK_BLAST.two")

    m Then "only Block Blast's matches"
    assertTrue(own)
    assertFalse(other)
  }
}
