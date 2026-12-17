package com.aptoide.android.aptoidegames.play_and_earn.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact.Entry
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

// AND-1000: what the app knows of each Play & Earn install it started, kept on disk so the
// Rewards tab can say, days later, where a paused install came from.
internal class PaEInstallFactsTest {

  private val dataStore = InMemoryPreferencesDataStore()
  private var now = 1_000_000_000L

  private fun store() = PaEInstallFacts(dataStore = dataStore, nowMillis = { now })

  @Test
  fun `A started install is kept with where it started`() = coScenario {
    m Given "nothing known of the game"
    val store = store()

    m When "its install starts from a Play & Earn view"
    val started = store.started("com.game", OWNER, fromPaEView = true)

    m Then "it is new, and kept with its entry and its time"
    val fact = PaEInstallFact("com.game", OWNER, Entry.PAE_VIEW, null, now, null, false)
    assertTrue(started.isNew)
    assertEquals(fact, started.fact)
    assertEquals(fact, store().get("com.game", OWNER))
  }

  @Test
  fun `The same install told twice is one install, and a Play and Earn view wins`() =
    coScenario {
      m Given "an install the install manager told first, from no Play & Earn view"
      store().started("com.game", OWNER, fromPaEView = false)

      m When "the Play & Earn view tells the same install"
      val again = store().started("com.game", OWNER, fromPaEView = true)

      m Then "it is not new, and it now started from a Play & Earn view"
      assertFalse(again.isNew)
      assertEquals(Entry.PAE_VIEW, again.fact.entry)
    }

  @Test
  fun `An entry from a Play and Earn view is never taken back`() = coScenario {
    m Given "an install started from a Play & Earn view"
    store().started("com.game", OWNER, fromPaEView = true)

    m When "the install manager tells the same install, from no Play & Earn view"
    val again = store().started("com.game", OWNER, fromPaEView = false)

    m Then "it still started from a Play & Earn view"
    assertEquals(Entry.PAE_VIEW, again.fact.entry)
  }

  @Test
  fun `The MMP click's outcome is kept`() = coScenario {
    m Given "a started install"
    store().started("com.game", OWNER, fromPaEView = true)

    m When "its MMP click fails for the network"
    store().setMmpClick("com.game", OWNER, PaEMmpClickOutcome.NETWORK_ERROR)

    m Then "the install says so"
    assertEquals(PaEMmpClickOutcome.NETWORK_ERROR, store().get("com.game", OWNER)?.mmpClick)
  }

  @Test
  fun `An install finishes once`() = coScenario {
    m Given "a started install"
    store().started("com.game", OWNER, fromPaEView = true)

    m When "it is told finished twice, an hour apart"
    now += TimeUnit.MINUTES.toMillis(5)
    val first = store().finished("com.game", OWNER)
    val finishedAt = now
    now += TimeUnit.HOURS.toMillis(1)
    val second = store().finished("com.game", OWNER)

    m Then "only the first tells it, and its time stays"
    assertEquals(finishedAt, first?.finishedAt)
    assertNull(second)
    assertEquals(finishedAt, store().get("com.game", OWNER)?.finishedAt)
  }

  @Test
  fun `An install is confirmed once`() = coScenario {
    m Given "a finished install"
    store().started("com.game", OWNER, fromPaEView = true)
    store().finished("com.game", OWNER)

    m When "it is told confirmed twice"
    val first = store().confirmed("com.game", OWNER)
    val second = store().confirmed("com.game", OWNER)

    m Then "only the first tells it"
    assertEquals(true, first?.confirmed)
    assertNull(second)
  }

  @Test
  fun `Nothing known of a game finishes or confirms nothing`() = coScenario {
    m Given "a game this app never started the install of"
    val store = store()

    m When "it is told finished and confirmed"
    val finished = store.finished("com.game", OWNER)
    val confirmed = store.confirmed("com.game", OWNER)

    m Then "there is nothing to tell, and nothing is kept"
    assertNull(finished)
    assertNull(confirmed)
    assertNull(store.get("com.game", OWNER))
  }

  @Test
  fun `A game installed again after it finished is a new install`() = coScenario {
    m Given "an install that finished and was confirmed, with its click sent"
    store().started("com.game", OWNER, fromPaEView = true)
    store().setMmpClick("com.game", OWNER, PaEMmpClickOutcome.OK)
    store().finished("com.game", OWNER)
    store().confirmed("com.game", OWNER)

    m When "the game is installed again, a day later, from no Play & Earn view"
    now += TimeUnit.DAYS.toMillis(1)
    val again = store().started("com.game", OWNER, fromPaEView = false)

    m Then "it is a new install, with nothing of the old one"
    assertTrue(again.isNew)
    assertEquals(
      PaEInstallFact("com.game", OWNER, Entry.OTHER, null, now, null, false),
      again.fact,
    )
  }

  @Test
  fun `An install belongs to the account that started it`() = coScenario {
    m Given "an install one account started"
    store().started("com.game", OWNER, fromPaEView = true)

    m When "another account asks for the same game"
    val other = store().get("com.game", "0xOther")

    m Then "it has none"
    assertNull(other)
  }

  @Test
  fun `Only the newest installs are kept`() = coScenario {
    m Given "one install more than the store keeps"
    val store = store()
    repeat(PaEInstallFacts.MAX_FACTS + 1) {
      now += 1
      store.started("com.game$it", OWNER, fromPaEView = true)
    }

    m When "the oldest and the newest are asked for"
    val oldest = store.get("com.game0", OWNER)
    val newest = store.get("com.game${PaEInstallFacts.MAX_FACTS}", OWNER)

    m Then "the oldest is gone and the newest is kept"
    assertNull(oldest)
    assertEquals("com.game${PaEInstallFacts.MAX_FACTS}", newest?.packageName)
  }

  @Test
  fun `What cannot be read back is dropped`() = coScenario {
    m Given "a stored value that is not a list of installs"
    dataStore.edit { it[stringPreferencesKey("pae_install_facts")] = "{not json" }

    m When "an install starts"
    val started = store().started("com.game", OWNER, fromPaEView = true)

    m Then "it is kept as the only one"
    assertTrue(started.isNew)
    assertEquals(started.fact, store().get("com.game", OWNER))
  }

  private companion object {
    const val OWNER = "0xOwner"
  }
  @Test
  fun `The account's open installs are the ones never told finished`() = coScenario {
    m Given "a finished install, an open one, and another account's open one"
    val facts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { 1L })
    facts.started("com.done", "0xWallet", fromPaEView = true)
    facts.finished("com.done", "0xWallet")
    facts.started("com.open", "0xWallet", fromPaEView = false)
    facts.started("com.theirs", "0xOther", fromPaEView = false)

    m When "the account's open installs are read"
    val open = facts.open("0xWallet")

    m Then "only its open one is there"
    assertEquals(listOf("com.open"), open.map { it.packageName })
  }

  @Test
  fun `Clearing keeps nothing`() = coScenario {
    m Given "an install on record"
    val facts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { 1L })
    facts.started("com.game", "0xWallet", fromPaEView = true)

    m When "the account changes"
    facts.clearAll()

    m Then "nothing is kept"
    assertEquals(null, facts.get("com.game", "0xWallet"))
  }

  @Test
  fun `An install shown paused remembers it`() = coScenario {
    m Given "an install on record"
    val facts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { 1L })
    facts.started("com.game", "0xWallet", fromPaEView = true)

    m When "it is shown paused, and then told confirmed"
    facts.seenPaused("com.game", "0xWallet")
    val confirmed = facts.confirmed("com.game", "0xWallet")

    m Then "the confirmed install says it was paused"
    assertEquals(true, confirmed?.seenPaused)
  }
}
