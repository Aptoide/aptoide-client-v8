package com.aptoide.android.aptoidegames.ads.competitive.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.test.gherkin.coScenario
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

internal class CompetitiveAdsStoreTest {

  @TempDir
  lateinit var folder: File

  @Test
  fun `What is kept comes back as it was`() = coScenario { scope ->
    m Given "a store with a document, a log, counters and a batch on its way"
    val dataStore = PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
      File(folder, "competitive.preferences_pb")
    }
    val store = StoredCompetitiveAds(dataStore)
    val counter = CompetitiveCounter("rule", "search", "click", "2026-12-30")
    val state = CompetitiveAdsState(
      document = """{"schema":1}""",
      etag = "\"v1\"",
      fetchedAt = 5,
      triedAt = 6,
      impressions = mapOf("com.game" to listOf(1L, 2L)),
      counters = mapOf(counter to 3),
      batch = CompetitiveBatch("id", listOf(CompetitiveCount(counter, 2))),
    )

    m When "it is written and read by another"
    store.update { state }

    m Then "nothing is lost"
    assertEquals(state, StoredCompetitiveAds(dataStore).read())
  }

  @Test
  fun `What cannot be read is an empty store`() = coScenario { scope ->
    m Given "a file something else wrote"
    val dataStore = PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
      File(folder, "broken.preferences_pb")
    }
    dataStore.edit { it[stringPreferencesKey("competitiveAds")] = "{\"impressions\":7" }

    m When "it is read"
    val state = StoredCompetitiveAds(dataStore).read()

    m Then "it starts again"
    assertEquals(CompetitiveAdsState(), state)
  }
}
