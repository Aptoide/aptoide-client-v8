package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlsResponse
import cm.aptoide.pt.device_api.generated.model.UpdateVerdictResponse
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// An app the new services track comes with the attribution calls to make for it. They are the
// campaign an app of v7 carries, so that every place that reports a download, a click or an
// impression of an app does it for this one too, unchanged. The urls below are made up: no
// test ever calls the attribution service.
@ExperimentalCoroutinesApi
internal class DeviceApiTrackingTest {

  private val tracked = TrackingUrlsResponse(
    impression = listOf(mmp("https://mmp.test/impression?package_name=com.app&oemid={{OEMID}}")),
    click = listOf(mmp("https://mmp.test/click?package_name=com.app&oemid={{OEMID}}")),
    download = listOf(
      mmp("https://mmp.test/download?package_name=com.app&vercode=7&oemid={{OEMID}}")
    ),
  )

  private val summary = AppSummaryResponse(packageName = "com.app", trackingUrls = tracked)

  private val detail = AppResponse(packageName = "com.app", trackingUrls = tracked)

  @Test
  fun `A tracked summary reports its download with the url the service sent`() = coScenario {
    m Given "a summary the service tracks, and what makes the calls"
    val calls = RecordedCalls()

    m When "it is mapped and its download is reported with a replacement and an append"
    summary.toApp(storeName = "a-store", campaignRepository = calls)!!
      .campaigns!!.sendDownloadEvent(
        type = "aptoide-mmp",
        toReplace = mapOf("{{OEMID}}" to "42"),
        toAppend = mapOf("utm_source" to "aptoide"),
      )

    m Then "the download url is called once, its OEM id filled and the source added"
    assertEquals(
      listOf(
        "https://mmp.test/download?package_name=com.app&vercode=7&oemid=42" +
          "&utm_source=aptoide"
      ),
      calls.made,
    )
    m And "no placeholder is left in it"
    assertFalse(calls.made.single().contains("{{"))
  }

  @Test
  fun `A tracked detail reports its download with the url the service sent`() = coScenario {
    m Given "the details of an app the service tracks"
    val calls = RecordedCalls()

    m When "they are mapped and the download is reported with the OEM id to fill"
    detail.toApp(storeName = "a-store", campaignRepository = calls)!!
      .campaigns!!.sendDownloadEvent(type = "aptoide-mmp", toReplace = mapOf("{{OEMID}}" to "0"))

    m Then "the download url is called once, with the OEM id filled"
    assertEquals(
      listOf("https://mmp.test/download?package_name=com.app&vercode=7&oemid=0"),
      calls.made,
    )
  }

  @Test
  fun `The three kinds of call stay apart`() = coScenario {
    m Given "an app the service tracks on impression, click and download"
    val calls = RecordedCalls()
    val campaign = summary.toApp(storeName = "a-store", campaignRepository = calls)!!.campaigns!!

    m When "a click and then an impression are reported"
    campaign.sendClickEvent(type = "aptoide-mmp")
    campaign.sendImpressionEvent(type = "aptoide-mmp")

    m Then "each calls its own url, and the download is not called"
    assertEquals(
      listOf(
        "https://mmp.test/click?package_name=com.app&oemid={{OEMID}}",
        "https://mmp.test/impression?package_name=com.app&oemid={{OEMID}}",
      ),
      calls.made,
    )
  }

  @Test
  fun `A call for someone this build does not know is never made as the store's own`() =
    coScenario {
      m Given "an app whose only download call is for another receiver"
      val calls = RecordedCalls()
      val app = summary.copy(
        trackingUrls = TrackingUrlsResponse(
          download = listOf(TrackingUrlResponse(name = "someone-else", url = "https://x.test/d")),
        ),
      )

      m When "its download is reported as the store's own"
      app.toApp(storeName = "a-store", campaignRepository = calls)?.campaigns
        ?.sendDownloadEvent(type = "aptoide-mmp")

      m Then "nothing is called"
      assertEquals(emptyList<String>(), calls.made)
    }

  @Test
  fun `An app the service does not track carries no campaign`() = scenario {
    m Given "a summary and a detail with no tracking urls"
    val calls = RecordedCalls()

    m When "they are mapped"
    val listed = summary.copy(trackingUrls = null).toApp("a-store", calls)!!
    val opened = detail.copy(trackingUrls = null).toApp("a-store", calls)!!

    m Then "neither has anything to report with, as on the new services until now"
    assertNull(listed.campaigns)
    assertNull(opened.campaigns)
  }

  @Test
  fun `Tracking urls with no call in them are no campaign`() = scenario {
    m Given "a summary whose lists are empty, or hold only entries that cannot be called"
    val calls = RecordedCalls()
    val empty = summary.copy(trackingUrls = TrackingUrlsResponse())
    val unusable = summary.copy(
      trackingUrls = TrackingUrlsResponse(
        impression = emptyList(),
        click = listOf(TrackingUrlResponse(name = null, url = "https://x.test/c")),
        download = listOf(
          TrackingUrlResponse(name = "aptoide-mmp", url = null),
          TrackingUrlResponse(name = "aptoide-mmp", url = " "),
          TrackingUrlResponse(name = "aptoide-mmp", url = "file:///sdcard/x"),
        ),
      ),
    )

    m When "they are mapped"
    val apps = listOf(empty, unusable).map { it.toApp("a-store", calls)!! }

    m Then "neither carries a campaign: there is nothing it could call"
    assertEquals(listOf(null, null), apps.map { it.campaigns })
  }

  @Test
  fun `A build that makes no attribution calls gets no campaign`() = scenario {
    m Given "a summary and a detail the service tracks"

    m When "they are mapped with nothing to make the calls, as on the Play build"
    val listed = summary.toApp(storeName = "a-store", campaignRepository = null)!!
    val opened = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "neither carries a campaign"
    assertNull(listed.campaigns)
    assertNull(opened.campaigns)
  }

  @Test
  fun `Tracking urls read from the wire with lists and fields missing keep what is there`() =
    coScenario {
      m Given "a summary and a detail as Gson reads them, which applies no default: lists left"
      m And "out or null, and entries without a name or a url, next to one good download"
      val wire = """
        {"package_name":"com.app","tracking_urls":{
          "click":null,
          "download":[
            {"url":"https://mmp.test/no-name"},
            {"name":"aptoide-mmp"},
            {"name":"aptoide-mmp","url":null},
            null,
            {"name":"aptoide-mmp","url":"https://mmp.test/d?oemid={{OEMID}}"}
          ]
        }}
      """
      val listed = Gson().fromJson(wire, AppSummaryResponse::class.java)
      val opened = Gson().fromJson(wire, AppResponse::class.java)
      val calls = RecordedCalls()

      m When "they are mapped and every kind of call is reported"
      listOf(
        listed.toApp("a-store", calls)!!.campaigns!!,
        opened.toApp("a-store", calls)!!.campaigns!!,
      ).forEach {
        it.sendImpressionEvent(type = "aptoide-mmp")
        it.sendClickEvent(type = "aptoide-mmp")
        it.sendDownloadEvent(type = "aptoide-mmp", toReplace = mapOf("{{OEMID}}" to "3"))
      }

      m Then "only the good download is called, once for each, and nothing fails"
      assertEquals(List(2) { "https://mmp.test/d?oemid=3" }, calls.made)
    }

  @ParameterizedTest
  @ValueSource(strings = ["https://", "http://:80", "http://mmp.test/x"])
  fun `An address the client cannot call over https is dropped`(url: String) = scenario {
    m Given "a summary whose only download call is at $url"
    val app = summary.copy(trackingUrls = TrackingUrlsResponse(download = listOf(mmp(url))))

    m When "it is mapped"
    val mapped = app.toApp(storeName = "a-store", campaignRepository = RecordedCalls())!!

    m Then "there is nothing to call, so no campaign"
    assertNull(mapped.campaigns)
  }

  @Test
  fun `An address the client can call is kept as sent, a space in it too`() = coScenario {
    m Given "a summary whose download address has a space in its query, as v7 would call it"
    val app = summary.copy(
      trackingUrls = TrackingUrlsResponse(download = listOf(mmp("https://mmp.test/x?a=b c")))
    )
    val calls = RecordedCalls()

    m When "it is mapped and the download reported"
    app.toApp(storeName = "a-store", campaignRepository = calls)!!
      .campaigns!!.sendDownloadEvent(type = "aptoide-mmp")

    m Then "the address is called as it was sent"
    assertEquals(listOf("https://mmp.test/x?a=b c"), calls.made)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", "\"tracking_urls\":null,", "\"tracking_urls\":{},"])
  fun `An app read from the wire without tracking urls carries no campaign`(field: String) =
    scenario {
      m Given "a summary, a detail and an update as the service writes them, with '$field'"
      val app = """{$field"package_name":"com.app"}"""
      val update = """{"package_name":"com.app","status":"update_available","update":$app}"""
      val gson = Gson()

      m When "each is read and mapped"
      val calls = RecordedCalls()
      val apps = listOf(
        gson.fromJson(app, AppSummaryResponse::class.java).toApp("a-store", calls),
        gson.fromJson(app, AppResponse::class.java).toApp("a-store", calls),
        gson.fromJson(update, UpdateVerdictResponse::class.java).update?.toApp("a-store", calls),
      )

      m Then "each is an app, none with a campaign"
      assertEquals(listOf("com.app", "com.app", "com.app"), apps.map { it?.packageName })
      assertEquals(listOf(null, null, null), apps.map { it?.campaigns })
    }

  private fun mmp(url: String) = TrackingUrlResponse(name = "aptoide-mmp", url = url)
}

/** What makes the attribution calls, recording them instead. */
internal class RecordedCalls : CampaignRepository {
  val made = mutableListOf<String>()

  override suspend fun knock(url: String) {
    made += url
  }
}

