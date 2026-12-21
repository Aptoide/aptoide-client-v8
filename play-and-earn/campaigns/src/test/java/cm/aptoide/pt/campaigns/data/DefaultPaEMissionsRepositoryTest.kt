package cm.aptoide.pt.campaigns.data

import cm.aptoide.pt.campaigns.data.database.PaeMissionDao
import cm.aptoide.pt.campaigns.data.database.model.PaEMissionEntity
import cm.aptoide.pt.campaigns.data.model.PaECampaignJson
import cm.aptoide.pt.campaigns.data.model.PaEEventMissionsJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionTypeJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionsJson
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.campaigns.domain.PaEMmpPlatform
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-915/AND-901: the campaign's tracking reaches the domain from the network and survives a cached
// read within the process (the Room cache keeps only the missions).
internal class DefaultPaEMissionsRepositoryTest {

  private class FakeApi(var response: PaEMissionsJson) : PaECampaignsApi {
    var calls = 0
    override suspend fun getCampaigns(sections: List<String>): PaECampaignJson =
      throw UnsupportedOperationException()

    override suspend fun getCampaignMissions(packageName: String): PaEMissionsJson {
      calls++
      return response
    }

    override suspend fun getMissions(missionType: String): PaEEventMissionsJson =
      throw UnsupportedOperationException()
  }

  private class FakeDao : PaeMissionDao {
    val rows = mutableListOf<PaEMissionEntity>()
    override suspend fun getAppMissions(packageName: String) =
      rows.filter { it.packageName == packageName }

    override suspend fun insertAll(missions: List<PaEMissionEntity>) {
      rows += missions
    }

    override suspend fun clearAppMissions(packageName: String) {
      rows.removeAll { it.packageName == packageName }
    }

    override suspend fun updateMissionStatus(
      packageName: String,
      missionTitle: String,
      status: PaEMissionStatus,
    ) = Unit
  }

  private fun missionJson(title: String) = PaEMissionJson(
    title = title,
    description = null,
    icon = null,
    type = PaEMissionTypeJson.EVENT,
    arguments = JsonObject(),
    units = 5,
    progress = null,
  )

  private fun responseJson(
    tracking: String?,
    mmp: String? = null,
    campaignName: String? = null,
  ) = PaEMissionsJson(
    checkpoints = emptyList(),
    missions = listOf(missionJson("Level 5")),
    campaignId = 17,
    campaignName = campaignName,
    mmpClickUrl = null,
    attribution = null,
    tracking = tracking,
    mmp = mmp,
  )

  private fun repository(api: PaECampaignsApi, dao: PaeMissionDao = FakeDao()) =
    DefaultPaEMissionsRepository(api, dao, Dispatchers.Unconfined, PaEMissionsFetches())

  private suspend fun fetch(api: PaECampaignsApi) =
    repository(api).getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

  @Test
  fun `A fetch carries the tracking`() = coScenario {
    m Given "a backend that says the campaign is play-time"
    val api = FakeApi(responseJson(tracking = "APTOIDE"))

    m When "the missions are fetched"
    val missions = repository(api).getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m Then "the type is in the domain model"
    assertEquals(PaETracking.APTOIDE, missions.tracking)
  }

  @Test
  fun `An older backend leaves the type unknown`() = coScenario {
    m Given "a backend response without the type"
    val api = FakeApi(responseJson(tracking = null))

    m When "the missions are fetched"
    val missions = repository(api).getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m Then "nothing is made up"
    assertNull(missions.tracking)
  }

  @Test
  fun `A type this app doesn't know maps to none`() = coScenario {
    m Given "a newer backend with a new tracking"
    val api = FakeApi(responseJson(tracking = "GOOGLE"))

    m When "the missions are fetched"
    val missions = repository(api).getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m Then "the missions are kept with no type"
    assertNull(missions.tracking)
    assertTrue(missions.missions.isNotEmpty())
  }

  @Test
  fun `A cached read carries the type of the last fetch`() = coScenario {
    m Given "missions fetched once from a backend that says event"
    val api = FakeApi(responseJson(tracking = "MMP"))
    val repository = repository(api)
    repository.getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m When "the missions are read again without forcing a refresh"
    val cached = repository.getCampaignMissions("com.game", forceRefresh = false).getOrThrow()

    m Then "the cache served them with the backend's type"
    assertEquals(1, api.calls)
    assertEquals(PaETracking.MMP, cached.tracking)
    assertTrue(cached.missions.isNotEmpty())
  }

  @Test
  fun `A fetch without a type forgets the one remembered before`() = coScenario {
    m Given "a game fetched as play-time, then fetched again from a backend without the type"
    val api = FakeApi(responseJson(tracking = "APTOIDE"))
    val repository = repository(api)
    repository.getCampaignMissions("com.game", forceRefresh = true).getOrThrow()
    api.response = responseJson(tracking = null)
    repository.getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m When "the missions are read from the cache"
    val cached = repository.getCampaignMissions("com.game", forceRefresh = false).getOrThrow()

    m Then "the stale type is gone"
    assertNull(cached.tracking)
  }

  @Test
  fun `A cached read of another game does not borrow the type`() = coScenario {
    m Given "one game fetched and another game's rows already in the cache"
    val dao = FakeDao()
    val api = FakeApi(responseJson(tracking = "APTOIDE"))
    val repository = repository(api, dao)
    repository.getCampaignMissions("com.game.one", forceRefresh = true).getOrThrow()
    dao.rows += dao.rows.map { it.copy(packageName = "com.game.two") }

    m When "the other game's missions are read from the cache"
    val cached = repository.getCachedMissions("com.game.two")

    m Then "its type is unknown"
    assertFalse(cached == null)
    assertNull(cached?.tracking)
  }

  // AND-912: which MMP the click link belongs to, as the backend says it (AND-916).
  @Test
  fun `A fetch carries the campaign's MMP, in any case`() = coScenario {
    m Given "a backend that says the campaign is an Adjust one"
    val api = FakeApi(responseJson(tracking = "MMP", mmp = "adjust"))

    m When "the missions are fetched"
    val missions = repository(api).getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m Then "the MMP is Adjust"
    assertEquals(PaEMmpPlatform.ADJUST, missions.mmp)
  }

  @Test
  fun `An older backend, or an MMP this app doesn't know, leaves the MMP unknown`() = coScenario {
    m Given "a response without mmp and one with a new MMP"
    val without = FakeApi(responseJson(tracking = "MMP"))
    val unknown = FakeApi(responseJson(tracking = "MMP", mmp = "BRANCH"))

    m When "the missions are fetched"
    val older = fetch(without)
    val newer = fetch(unknown)

    m Then "neither makes one up, the missions are kept"
    assertNull(older.mmp)
    assertNull(newer.mmp)
    assertTrue(newer.missions.isNotEmpty())
  }

  @Test
  fun `A fetch carries the campaign's name`() = coScenario {
    m Given "a backend that names the campaign"
    val api = FakeApi(responseJson(tracking = "MMP", campaignName = "Autumn launch"))

    m When "the missions are fetched"
    val missions = fetch(api)

    m Then "the name is in the domain model"
    assertEquals("Autumn launch", missions.campaignName)
  }

  @Test
  fun `A campaign without a name, or an older backend, leaves the name unknown`() = coScenario {
    m Given "a backend that sends no name, and one that sends a blank one"
    val none = FakeApi(responseJson(tracking = "MMP"))
    val blank = FakeApi(responseJson(tracking = "MMP", campaignName = "  "))

    m When "the missions are fetched"
    val names = listOf(fetch(none).campaignName, fetch(blank).campaignName)

    m Then "no name is made up"
    assertEquals(listOf<String?>(null, null), names)
  }

  @Test
  fun `The campaign's name is read from the backend's JSON, when it is there`() = coScenario {
    m Given "the answer of a backend that names the campaign, and of one that doesn't"
    val named = """{"checkpoints":[],"missions":[],"campaign_id":17,"campaign_name":"Autumn"}"""
    val older = """{"checkpoints":[],"missions":[],"campaign_id":17}"""
    val nameless = """{"checkpoints":[],"missions":[],"campaign_id":17,"campaign_name":null}"""

    m When "each is parsed"
    val names = listOf(named, older, nameless)
      .map { Gson().fromJson(it, PaEMissionsJson::class.java).campaignName }

    m Then "the name is read, and its absence is no name"
    assertEquals(listOf("Autumn", null, null), names)
  }

  // AND-1005: when the backend saw the install confirmed, and whether missions came from the cache.

  @Test
  fun `The confirmation time is read from the backend's attribution`() = coScenario {
    m Given "an answer confirmed at a given second, one without a time, one with garbage, and one too far out"
    fun answer(confirmedAt: String) = Gson().fromJson(
      """{"checkpoints":[],"missions":[],"campaign_id":17,
        |"attribution":{"status":"active","reason":null$confirmedAt}}""".trimMargin(),
      PaEMissionsJson::class.java,
    )

    m When "each is fetched"
    val times = listOf(
      ""","confirmed_at":"2026-12-20T10:15:30Z"""",
      "",
      ""","confirmed_at":"yesterday"""",
      ""","confirmed_at":"+999999999-12-31T23:59:59Z"""",
    ).map { fetch(FakeApi(answer(it))).attribution?.confirmedAt }

    m Then "the time is kept in epoch milliseconds, and nothing is made up"
    assertEquals(listOf(1_797_761_730_000L, null, null, null), times)
  }

  @Test
  fun `A cached read says it came from the cache, a fetch does not`() = coScenario {
    m Given "missions fetched once"
    val api = FakeApi(responseJson(tracking = "MMP"))
    val repository = repository(api)
    val fetched = repository.getCampaignMissions("com.game", forceRefresh = true).getOrThrow()

    m When "they are read from the cache"
    val cached = repository.getCampaignMissions("com.game", forceRefresh = false).getOrThrow()

    m Then "only the cached read is marked"
    assertFalse(fetched.fromCache)
    assertTrue(cached.fromCache)
  }
}
