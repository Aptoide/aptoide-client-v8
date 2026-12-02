package com.aptoide.android.aptoidegames.play_and_earn.data

import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.FlakyPreferencesDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

// AND-961: which account's session already carried an accepted Play Integrity token today (UTC).
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEIntegrityDaysTest {

  private val dataStore = FlakyPreferencesDataStore()
  private var now = TimeUnit.DAYS.toMillis(20_000) + TimeUnit.HOURS.toMillis(12)

  private fun days() = PaEIntegrityDays(dataStore = dataStore, nowMillis = { now })

  @Test
  fun `The wallet is kept as a hash, not as it is`() = coScenario {
    m Given "a fresh store"
    val days = days()

    m When "an account's day is recorded"
    days.record(WALLET, days.today())

    m Then "nothing stored contains the wallet, in any case"
    val stored = dataStore.data.first().asMap().values.map { it.toString().lowercase() }
    assertEquals(1, stored.size)
    assertFalse(stored.any { WALLET.lowercase() in it || WALLET.drop(2).lowercase() in it })
  }

  @Test
  fun `The wallet's letter case does not matter`() = coScenario {
    m Given "a day recorded for a wallet in mixed case"
    val days = days()
    days.record(WALLET, days.today())

    m When "the same wallet is looked up in lower case"
    val found = days.hasToken(WALLET.lowercase(), days.today())

    m Then "it is found"
    assertTrue(found)
  }

  @Test
  fun `Another wallet or another day is not found`() = coScenario {
    m Given "a day recorded for one wallet"
    val days = days()
    val today = days.today()
    days.record(WALLET, today)

    m When "another wallet today and the same wallet tomorrow are looked up"
    val found = days.hasToken(OTHER_WALLET, today) to days.hasToken(WALLET, today + 1)

    m Then "neither is found"
    assertEquals(false to false, found)
  }

  @Test
  fun `The day is the calendar day in UTC`() = scenario {
    m Given "times around midnight UTC, and a clock before 1970"
    val midnight = TimeUnit.DAYS.toMillis(20_001)
    val times = listOf(midnight - 1, midnight, -1L)

    m When "today is read at each"
    val today = times.map { now = it; days().today() }

    m Then "the last millisecond before midnight is the day before; before 1970 is day -1"
    assertEquals(listOf(20_000L, 20_001L, -1L), today)
  }

  @Test
  fun `A store that cannot be read has no token yet`() = coScenario {
    m Given "a day recorded, then a store that cannot be read"
    val days = days()
    days.record(WALLET, days.today())
    dataStore.failReads = true

    m When "the day is looked up"
    val found = days.hasToken(WALLET, days.today())

    m Then "nothing is found, and nothing was thrown"
    assertFalse(found)
  }

  @Test
  fun `A store that cannot be written does not throw`() = coScenario {
    m Given "a store that cannot be written"
    dataStore.failWrites = true
    val days = days()

    m When "a day is recorded, then cleared"
    days.record(WALLET, days.today())
    days.clear()

    m Then "nothing was thrown and nothing is found"
    dataStore.failWrites = false
    assertFalse(days.hasToken(WALLET, days.today()))
  }

  @Test
  fun `Clearing forgets the day`() = coScenario {
    m Given "a day recorded"
    val days = days()
    days.record(WALLET, days.today())

    m When "the store is cleared, as on sign-in or sign-out"
    days.clear()

    m Then "the day is not found"
    assertFalse(days.hasToken(WALLET, days.today()))
  }

  private companion object {
    const val WALLET = "0xAbCdEf0123456789abcdef0123456789ABCDEF01"
    const val OTHER_WALLET = "0x2222222222222222222222222222222222222222"
  }
}
