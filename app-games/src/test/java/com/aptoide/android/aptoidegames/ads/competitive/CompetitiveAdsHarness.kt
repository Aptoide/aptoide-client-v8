package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsApi
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsRepository
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsState
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveEventsBody
import com.aptoide.android.aptoidegames.ads.competitive.data.InMemoryCompetitiveAdsStore
import com.aptoide.android.aptoidegames.ads.native_ads.RecordingAnalytics
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import okhttp3.ResponseBody
import retrofit2.Response

/** A [CompetitiveAds] with everything around it on this machine, and a record of what it did. */
internal class CompetitiveAdsHarness {

  val search = CompetitiveTrigger.Search("block blast")
  val blockamo = randomApp.copy(packageName = BLOCKAMO, campaigns = null)
  val recorded = RecordingAnalytics()
  val store = InMemoryCompetitiveAdsStore()
  val lookups = mutableListOf<String>()
  var idReads = 0
  var installed = CompletableDeferred<Boolean>()
  val campaign = RecordingCampaign()

  suspend fun ads(
    scope: TestScope,
    document: String? = document(),
    findApp: suspend (String) -> App = { blockamo },
  ): CompetitiveAds {
    store.update { CompetitiveAdsState(document = document, fetchedAt = NOON) }
    val analytics = CompetitiveAdAnalytics(recorded.generic(), versionCode = 711)
    return CompetitiveAds(
      repository = CompetitiveAdsRepository(
        api = NoServer,
        store = store,
        analytics = analytics,
        storeName = "aptoide",
        storeBuild = 711,
        clock = { NOON },
        newBatchId = { "id" },
      ),
      analytics = analytics,
      mmp = CompetitiveAdMmp { campaign },
      maxShare = { 100 },
      geoProvider = { "PT" },
      storeBuild = 711,
      clock = { NOON },
      installationId = {
        idReads++
        "installation"
      },
      isInstalled = { false },
      awaitInstall = { installed.await() },
      findApp = {
        lookups += it
        findApp(it)
      },
      scope = CoroutineScope(scope.backgroundScope.coroutineContext),
    )
  }

  suspend fun counted() =
    store.read().counters.map { (counter, count) -> "${counter.surface} ${counter.type} $count" }

  fun document(share: Int = 100) = """
    {"schema":1,"version":1,"ttl_seconds":21600,"caps":{"per_day":2,"per_week":8},"rules":[
      {"rule_id":"A","campaign":"blockamo-vs-block-blast","priority":10,
      "promoted":{"game_id":"blockamo","package":"$BLOCKAMO"},
      "competitor":{"name":"Block Blast"},
      "triggers":{"packages":["$BLOCK_BLAST"],
        "terms":[{"text":"block blast","match":"prefix"}]},
      "surfaces":["search","app_view"],"headline":"like","share":$share}]}
  """

  private object NoServer : CompetitiveAdsApi {
    override suspend fun ruleset(store: String, etag: String?): Response<ResponseBody> =
      throw IOException()

    override suspend fun events(
      batchId: String,
      events: CompetitiveEventsBody,
    ): Response<ResponseBody> = throw IOException()
  }
}
