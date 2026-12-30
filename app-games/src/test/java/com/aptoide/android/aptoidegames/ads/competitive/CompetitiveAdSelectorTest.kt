package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.AdGeoProvider
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.CAPPED
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.GEO
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.INSTALLED
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.NOT_NOW
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.NO_RULES
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.NO_TRIGGER
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.OWN_PAGE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.SHARE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.STORE_BUILD
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.SURFACE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.UNAVAILABLE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSkipReason.UNKNOWN_HEADLINE
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class CompetitiveAdSelectorTest {

  private val search = CompetitiveTrigger.Search("Block Blast!")
  private val page = CompetitiveTrigger.Page(BLOCK_BLAST)

  private val conditions = CompetitiveConditions(
    available = true,
    maxShare = 100,
    country = "PT",
    storeBuild = 711,
    now = NOON,
    installationId = "installation",
    isInstalled = { false },
    impressions = { emptyList() },
  )

  private fun select(
    rule: CompetitiveRule,
    trigger: CompetitiveTrigger = search,
    conditions: CompetitiveConditions = this.conditions,
  ) = CompetitiveAdSelector.select(ruleset(rule), trigger, conditions)

  private fun isInTest(
    ruleset: CompetitiveRuleset,
    trigger: CompetitiveTrigger,
    conditions: CompetitiveConditions,
  ) = CompetitiveAdSelector.selectForTest(ruleset, trigger, conditions) is CompetitiveDecision.Show

  private fun none(reason: CompetitiveSkipReason) = CompetitiveDecision.None(reason)

  @Test
  fun `A search and a page of the competitor each bring the rule up`() = scenario {
    m Given "the rule of the contract, with nothing against it"
    val rule = rule()

    m When "the competitor is searched for, and its page opened"

    m Then "both surfaces take it"
    assertEquals(CompetitiveDecision.Show(rule), select(rule, search))
    assertEquals(CompetitiveDecision.Show(rule), select(rule, page))
  }

  @Test
  fun `Nothing is matched in a build without the feature`() = scenario {
    m Given "a rule that would show"

    m When "the build does not have the feature"

    m Then "a Google Play build, or one with no host, shows nothing and tests nobody"
    val without = conditions.copy(available = false)
    assertEquals(none(UNAVAILABLE), select(rule(), conditions = without))
    assertFalse(isInTest(ruleset(rule()), search, without))
  }

  @Test
  fun `A screen is in the test when a rule applies to it, for both arms alike`() = scenario {
    m Given "the rule of the contract"
    val rules = ruleset(rule())

    m When "searches are asked whether they are in the test"

    m Then "the competitor's search is in, another search and a phone with the game are not"
    assertTrue(isInTest(rules, search, conditions))
    assertFalse(
      isInTest(rules, CompetitiveTrigger.Search("candy"), conditions)
    )
    assertFalse(
      isInTest(rules, search, conditions.copy(isInstalled = { true }))
    )
  }

  @Test
  fun `A game that reached its cap leaves the screen in the test`() = scenario {
    m Given "a phone that has seen the card as often as it may, as only the card's arm can"
    val capped = conditions.copy(impressions = { List(3) { NOON - 1 } })

    m When "the card and the test are each asked"
    val card = CompetitiveAdSelector.select(ruleset(rule()), search, capped)
    val inTest = isInTest(ruleset(rule()), search, capped)

    m Then "there is no card, and the user is still counted: the control has no cap to reach"
    assertEquals(none(CAPPED), card)
    assertTrue(inTest)
  }

  @Test
  fun `With no document or no rules there is nothing to show`() = scenario {
    m Given "a phone with no document, and one with an empty one"

    m When "a rule is looked for"

    m Then "both say so"
    assertEquals(none(NO_RULES), CompetitiveAdSelector.select(null, search, conditions))
    assertEquals(none(NO_RULES), CompetitiveAdSelector.select(ruleset(), search, conditions))
  }

  @Test
  fun `A rule shows only on its surfaces and with a headline this build has`() = scenario {
    m Given "a rule for the page alone and one with a headline of a later version"
    val pageOnly = rule(surfaces = setOf(CompetitiveSurface.APP_VIEW))
    val later = rule(headline = null)

    m When "the competitor is searched for"

    m Then "neither shows on the search"
    assertEquals(none(SURFACE), select(pageOnly))
    assertEquals(none(UNKNOWN_HEADLINE), select(later))
    assertEquals(CompetitiveDecision.Show(pageOnly), select(pageOnly, page))
  }

  @Test
  fun `A rule waits for its store build`() = scenario {
    m Given "a rule for the next build and one for this one"

    m When "a store of build 711 asks"

    m Then "the build it asks for is enough, the one before is not"
    assertEquals(none(STORE_BUILD), select(rule(minStoreBuild = 712)))
    assertTrue(select(rule(minStoreBuild = 711)) is CompetitiveDecision.Show)
  }

  @Test
  fun `A rule shows from its start until its end`() = scenario {
    m Given "rules that start or end about now"

    m When "it is noon"

    m Then "the start counts and the end does not"
    assertTrue(select(rule(startsAt = NOON, endsAt = NOON + 1)) is CompetitiveDecision.Show)
    assertEquals(none(NOT_NOW), select(rule(startsAt = NOON + 1)))
    assertEquals(none(NOT_NOW), select(rule(endsAt = NOON)))
  }

  @Test
  fun `Countries are included and excluded, and excluding wins`() = scenario {
    m Given "rules for some countries, without some, and both"

    m When "a phone in Portugal asks"

    m Then "the phone in Portugal is in or out as each rule says"
    assertTrue(select(rule(include = setOf("PT"))) is CompetitiveDecision.Show)
    assertTrue(select(rule(exclude = setOf("ES"))) is CompetitiveDecision.Show)
    assertEquals(none(GEO), select(rule(include = setOf("ES"))))
    assertEquals(none(GEO), select(rule(exclude = setOf("PT"))))
    assertEquals(none(GEO), select(rule(include = setOf("PT"), exclude = setOf("PT"))))
    assertTrue(
      select(rule(include = setOf("PT")), conditions = conditions.copy(country = "pt"))
        is CompetitiveDecision.Show
    )
  }

  @Test
  fun `An unknown country is taken only by a rule for every country`() = scenario {
    m Given "a phone whose country is not known"
    val unknown = conditions.copy(country = AdGeoProvider.UNKNOWN_GEO)

    m When "it asks for rules with and without countries"

    m Then "any list of countries leaves it out"
    assertTrue(select(rule(), conditions = unknown) is CompetitiveDecision.Show)
    assertEquals(none(GEO), select(rule(include = setOf("PT")), conditions = unknown))
    assertEquals(none(GEO), select(rule(exclude = setOf("ES")), conditions = unknown))
  }

  @Test
  fun `Another search and another page bring nothing up`() = scenario {
    m Given "the rule of the contract"

    m When "another word is searched for, and another page opened"

    m Then "neither is the competitor"
    assertEquals(none(NO_TRIGGER), select(rule(), CompetitiveTrigger.Search("blast")))
    assertEquals(none(NO_TRIGGER), select(rule(), CompetitiveTrigger.Page("com.other")))
  }

  @Test
  fun `A game that is installed, or whose page this is, is not promoted`() = scenario {
    m Given "a rule that Blockamo's own page would match"
    val own = rule(packages = listOf(BLOCKAMO))

    m When "the game is on the phone, or its page is the one open"

    m Then "neither shows"
    assertEquals(
      none(INSTALLED),
      select(rule(), conditions = conditions.copy(isInstalled = { it == BLOCKAMO })),
    )
    assertEquals(none(OWN_PAGE), select(own, CompetitiveTrigger.Page(BLOCKAMO)))
  }

  @Test
  fun `The cap is counted for the promoted game`() = scenario {
    m Given "three impressions of a game a moment ago"
    val shown: (String) -> (String) -> List<Long> = { shownPackage ->
      { asked -> if (asked == shownPackage) List(3) { NOON - 1 } else emptyList() }
    }

    m When "the rule is asked for"

    m Then "it stops that game and no other"
    assertEquals(
      none(CAPPED),
      select(rule(), conditions = conditions.copy(impressions = shown(BLOCKAMO))),
    )
    assertTrue(
      select(rule(), conditions = conditions.copy(impressions = shown("com.other")))
        is CompetitiveDecision.Show
    )
  }

  @Test
  fun `A share gives the rule to that part of the phones, always the same ones`() = scenario {
    m Given "a thousand phones and a rule for 30 in 100"
    val rule = rule(share = 30)
    fun shownTo(rule: CompetitiveRule, maxShare: Int = 100) = (1..1000).filter {
      val phone = conditions.copy(
        installationId = "install-$it",
        maxShare = maxShare,
      )
      select(rule, conditions = phone) is CompetitiveDecision.Show
    }

    m When "each decides, twice"
    val first = shownTo(rule)

    m Then "about 30 in 100 get it, and the same ones again"
    assertTrue(first.size in 220..380, "shown to ${first.size}")
    assertEquals(first, shownTo(rule))

    m And "the store's ceiling cuts any share, also that of a rule for everyone"
    val capped = shownTo(rule(share = 100), maxShare = 10)
    assertTrue(capped.size in 40..160, "shown to ${capped.size}")
    assertTrue(first.containsAll(shownTo(rule, maxShare = 10)))
    assertEquals(emptyList<Int>(), shownTo(rule(share = 100), maxShare = 0))
    assertEquals(emptyList<Int>(), shownTo(rule(share = 0)))
  }

  @Test
  fun `A phone with no stable id gets only what is for everyone`() = scenario {
    m Given "a phone with no id"
    val anonymous = conditions.copy(installationId = null)

    m When "it asks for a rule for all and one for almost all"

    m Then "a partial share leaves it out"
    assertTrue(select(rule(share = 100), conditions = anonymous) is CompetitiveDecision.Show)
    assertEquals(none(SHARE), select(rule(share = 99), conditions = anonymous))
  }

  @Test
  fun `The highest priority wins, then the lowest id, among those that can show`() = scenario {
    m Given "rules of two priorities, the highest one not for this country"
    val abroad = rule(id = "A", priority = 90, include = setOf("ES"))
    val second = rule(id = "C", priority = 50)
    val first = rule(id = "B", priority = 50)
    val low = rule(id = "0", priority = 1)

    m When "one is picked"
    val decision =
      CompetitiveAdSelector.select(ruleset(low, second, abroad, first), search, conditions)

    m Then "it is the first of the highest that can show"
    assertEquals(CompetitiveDecision.Show(first), decision)
  }

  @Test
  fun `When nothing shows, the reason is that of the rule that came closest`() = scenario {
    m Given "a rule for another search and one whose game is installed"
    val other = rule(id = "A", terms = listOf(CompetitiveTerm("candy", CompetitiveMatch.WORD)))
    val installed = rule(id = "B")

    m When "a search matches the second"
    val decision = CompetitiveAdSelector.select(
      ruleset(other, installed), search, conditions.copy(isInstalled = { true }),
    )

    m Then "the installed game is the reason"
    assertEquals(none(INSTALLED), decision)
  }

  @Test
  fun `The gates are asked in the order of the specification`() = scenario {
    m Given "the reasons for showing nothing"

    m When "they are listed"

    m Then "the reasons are declared in it"
    assertEquals(
      listOf(
        UNAVAILABLE, NO_RULES, SURFACE, UNKNOWN_HEADLINE, STORE_BUILD, NOT_NOW, GEO,
        NO_TRIGGER, INSTALLED, OWN_PAGE, CAPPED, SHARE,
      ),
      CompetitiveSkipReason.entries.toList(),
    )
  }
}
