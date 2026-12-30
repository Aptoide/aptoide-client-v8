package com.aptoide.android.aptoidegames.ads.competitive.presentation

import cm.aptoide.pt.test.gherkin.scenario
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The headlines of the card in every language of the store. They are read from the string
 * files: a translation that loses the place of the competitor's name still compiles, and the
 * card would then show the sentence with no name in it.
 */
internal class CompetitiveHeadlineTranslationsTest {

  private val res = File(System.getProperty("user.dir"), "src/main/res")

  private val headlines = setOf(
    "competitive_ad_headline_switch",
    "competitive_ad_headline_like",
    "competitive_ad_headline_alternative",
  )

  private val headline = Regex("<string name=\"(competitive_ad_headline_\\w+)\">(.*?)</string>")

  /** The headlines of each folder that holds strings, the default one included, by its name. */
  private fun sentencesByLanguage(): Map<String, Map<String, String>> =
    res.listFiles { folder -> folder.name.startsWith("values") }.orEmpty()
      .map { File(it, "strings.xml") }
      .filter { it.isFile }
      .associate { strings ->
        strings.parentFile.name to headline.findAll(strings.readText())
          .associate { it.groupValues[1] to it.groupValues[2] }
      }

  @Test
  fun `Every language of the store has the three headlines`() = scenario {
    m Given "the strings of every language"
    val languages = sentencesByLanguage()

    m When "the headlines each one lacks are listed"
    val lacking = languages.mapValues { (_, sentences) -> headlines - sentences.keys }
      .filterValues { it.isNotEmpty() }

    m Then "no language lacks any"
    assertTrue(languages.size > 1, "the strings were not found: the folders have moved")
    assertEquals(emptyMap<String, Set<String>>(), lacking)
  }

  @Test
  fun `Every headline has the place of the competitor's name once, and no other`() = scenario {
    m Given "the headlines of every language"
    val sentences = sentencesByLanguage().flatMap { (language, sentences) ->
      sentences.map { (name, sentence) -> "$language/$name" to sentence }
    }

    m When "the places each sentence has are counted"
    val wrong = sentences.filterNot { (_, sentence) ->
      sentence.split("%1\$s").size == 2 && sentence.count { it == '%' } == 1
    }

    m Then "each has the name once and nothing else to fill"
    assertTrue(sentences.isNotEmpty(), "no headline was found: the strings have moved")
    assertEquals(emptyList<Pair<String, String>>(), wrong)
  }
}
