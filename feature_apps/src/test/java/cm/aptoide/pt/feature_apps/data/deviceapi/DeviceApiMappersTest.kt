package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.AppCategoryResponse
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryTrustResponse
import cm.aptoide.pt.device_api.generated.model.ArtifactKind
import cm.aptoide.pt.device_api.generated.model.ArtifactResponse
import cm.aptoide.pt.device_api.generated.model.RatingBucketResponse
import cm.aptoide.pt.device_api.generated.model.RatingResponse
import cm.aptoide.pt.device_api.generated.model.ReleaseResponse
import cm.aptoide.pt.device_api.generated.model.ScanVerdict
import cm.aptoide.pt.device_api.generated.model.ScreenshotResponse
import cm.aptoide.pt.device_api.generated.model.TrustResponse
import cm.aptoide.pt.device_api.generated.model.VideoResponse
import cm.aptoide.pt.feature_apps.domain.AppCatalogCategory
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.domain.Votes
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

// A device API summary describes an app with far fewer fields than a v7 one. What the rest of
// the app reads from the resulting App - above all where it came from and whether it installs
// through Aptoide - is pinned here.
internal class DeviceApiMappersTest {

  private val summary = AppSummaryResponse(
    packageName = "com.kiloo.subwaysurf",
    name = "Subway Surfers",
    iconUrl = "https://img/icon",
    downloads = 1_000L,
    rating = RatingResponse(average = 4.5, count = 10, distribution = null),
    featureGraphicUrl = "https://img/graphic",
    updatedAt = "2026-08-13T12:02:28.423000Z",
    aptoideBilling = false,
  )

  @Test
  fun `A summary keeps what identifies and shows the app`() = scenario {
    m Given "a complete summary"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "name, package and images are carried over"
    assertEquals("Subway Surfers", app.name)
    assertEquals("com.kiloo.subwaysurf", app.packageName)
    assertEquals("https://img/icon", app.icon)
    assertEquals("https://img/graphic", app.featureGraphic)
    assertEquals("a-store", app.store.storeName)
  }

  @Test
  fun `A mapped app is marked as read from the device API`() = scenario {
    m Given "any summary"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "its origin says so, and it is addressed by package as it has no v7 id"
    assertEquals(AppOrigin.DEVICE_API, app.origin)
    assertEquals("package_name=com.kiloo.subwaysurf", app.asSource())
  }

  @Test
  fun `A summary flagged for Aptoide billing maps to an AppCoins app`() = scenario {
    m Given "a summary with the billing flag on"
    val flagged = summary.copy(aptoideBilling = true)

    m When "it is mapped"
    val app = flagged.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "it is an AppCoins app, without pretending to carry v7 store flags"
    assertTrue(app.isAppCoins)
    assertNull(app.bdsFlags)
  }

  @Test
  fun `A summary without the billing flag is not an AppCoins app`() = scenario {
    m Given "a summary where the flag is absent"
    val unflagged = summary.copy(aptoideBilling = null)

    m When "it is mapped"
    val app = unflagged.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "it is not an AppCoins app"
    assertFalse(app.isAppCoins)
  }

  @Test
  fun `A summary the service does not track carries no campaigns`() = scenario {
    m Given "a summary with no tracking urls, as most apps are"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "there is nothing to report campaign events with"
    assertNull(app.campaigns)
  }

  @Test
  fun `The rating is carried over with its distribution`() = scenario {
    m Given "a summary rated 4.5 by 10 people, with a distribution"
    val rated = summary.copy(
      rating = RatingResponse(
        average = 4.5,
        count = 10,
        distribution = listOf(RatingBucketResponse(stars = 5, count = 7)),
      )
    )

    m When "it is mapped"
    val app = rated.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "both ratings hold the same values"
    val expected = Rating(avgRating = 4.5, totalVotes = 10, votes = listOf(Votes(5, 7)))
    assertEquals(expected, app.rating)
    assertEquals(expected, app.pRating)
  }

  @Test
  fun `A missing rating maps to no votes`() = scenario {
    m Given "a summary without a rating, as the Play catalog sends"
    val unrated = summary.copy(rating = null)

    m When "it is mapped"
    val app = unrated.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the rating has no votes, which is how its absence is told"
    assertEquals(Rating(avgRating = 0.0, totalVotes = 0, votes = null), app.rating)
  }

  @Test
  fun `Downloads beyond what the app model holds are capped`() = scenario {
    m Given "a summary with more downloads than an Int can hold"
    val popular = summary.copy(downloads = 5_000_000_000L)

    m When "it is mapped"
    val app = popular.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "they are capped instead of wrapping around to a negative number"
    assertEquals(Int.MAX_VALUE, app.downloads)
    assertEquals(Int.MAX_VALUE, app.pDownloads)
  }

  @Test
  fun `Missing downloads map to zero`() = scenario {
    m Given "a summary without downloads"
    val unknown = summary.copy(downloads = null)

    m When "it is mapped"
    val app = unknown.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "they are zero, which is how their absence is told"
    assertEquals(0, app.downloads)
    assertEquals(0, app.pDownloads)
  }

  @Test
  fun `The update date is converted to the format the app uses`() = scenario {
    m Given "a summary updated at an ISO-8601 instant"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the dates are in the v7 format, in UTC"
    assertEquals("2026-08-13 12:02:28", app.updateDate)
    assertEquals("2026-08-13 12:02:28", app.modifiedDate)
  }

  @Test
  fun `An update date that cannot be read is left out`() = scenario {
    m Given "a summary whose update date is not a date"
    val broken = summary.copy(updatedAt = "yesterday")

    m When "it is mapped"
    val app = broken.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "there is no date rather than a wrong one"
    assertNull(app.updateDate)
    assertEquals("", app.modifiedDate)
  }

  @Test
  fun `A summary that says nothing of its release carries no version nor file`() = scenario {
    m Given "a summary with no version, size, publisher, trust, summary nor first release"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "they are empty rather than made up, and it still needs its details fetched"
    assertEquals("", app.versionName)
    assertEquals(0, app.versionCode)
    assertEquals("", app.file.path)
    assertEquals(0L, app.appSize)
    assertNull(app.developerName)
    assertNull(app.malware)
    assertNull(app.summary)
    assertNull(app.firstReleasedAt)
    assertFalse(app.hasMeta)
  }

  @Test
  fun `A summary's size and version name carry over`() = scenario {
    m Given "a summary of a 600 MB build named 3.2.1"
    val sized = summary.copy(sizeBytes = 600_000_000L, versionName = "3.2.1")

    m When "it is mapped"
    val app = sized.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the row knows the size and the version, as a v7 row does"
    assertEquals(600_000_000L, app.file.size)
    assertEquals(600_000_000L, app.appSize)
    assertEquals("3.2.1", app.versionName)
    m And "it still has nothing to install with, and still needs its details fetched"
    assertEquals("", app.file.path)
    assertEquals(0, app.versionCode)
  }

  @Test
  fun `A summary carries the version and the size of the release its page serves`() = scenario {
    m Given "a summary with a version name and an install size"
    val described = summary.copy(versionName = "3.41.0", sizeBytes = 187_695_104L)

    m When "it is mapped"
    val app = described.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has that version and that size"
    assertEquals("3.41.0", app.versionName)
    assertEquals(187_695_104L, app.appSize)

    m And "still nothing to install it with: the size is of files it does not list"
    assertEquals(0, app.versionCode)
    assertEquals("", app.file.path)
    assertEquals("", app.file.md5)
    assertNull(app.aab)
    assertNull(app.obb)
    assertFalse(app.hasMeta)
  }

  @Test
  fun `A summary's category carries over with its parent`() = scenario {
    m Given "a summary listed under the action games"
    val categorised = summary.copy(
      category = AppCategoryResponse(slug = "game_action", title = "Action", parent = "games")
    )

    m When "it is mapped"
    val app = categorised.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the row names the category, its title and its parent"
    assertEquals(
      AppCatalogCategory(name = "game_action", title = "Action", parent = "games"),
      app.category,
    )
  }

  @Test
  fun `A summary without a category has none`() = scenario {
    m Given "a summary that names no category"

    m When "it is mapped"
    val app = summary.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the category is unknown"
    assertNull(app.category)
  }

  @Test
  fun `A category the summary names in part keeps what it can`() = scenario {
    m Given "a summary whose category has a blank title and no parent"
    val partial = summary.copy(
      category = AppCategoryResponse(slug = "tools", title = " ", parent = null)
    )

    m When "it is mapped"
    val app = partial.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the slug stands in for the title, and the parent stays unknown"
    assertEquals(AppCatalogCategory(name = "tools", title = "tools", parent = null), app.category)
  }

  @Test
  fun `A build larger than two gigabytes keeps its size`() = scenario {
    m Given "a summary of a 3 GB build, more bytes than an Int counts"
    val huge = summary.copy(sizeBytes = 3_000_000_000L)

    m When "it is mapped"
    val app = huge.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the size is whole"
    assertEquals(3_000_000_000L, app.appSize)
  }

  @ParameterizedTest
  @ValueSource(longs = [0L, -1L, Long.MIN_VALUE])
  fun `A size that is no size reads as unknown`(sizeBytes: Long) = scenario {
    m Given "a summary whose size is zero or less"
    val odd = summary.copy(sizeBytes = sizeBytes)

    m When "it is mapped"
    val app = odd.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has no size, which screens hide, rather than a negative one"
    assertEquals(0L, app.appSize)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", " ", "\t"])
  fun `A version name with nothing in it reads as none`(versionName: String) = scenario {
    m Given "a summary whose version name is blank"
    val odd = summary.copy(versionName = versionName)

    m When "it is mapped"
    val app = odd.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has no version name, so a row prints no empty line for it"
    assertEquals("", app.versionName)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", " ", "Games", "a/b"])
  fun `A parent that is no plain name reads as unknown`(parent: String) = scenario {
    m Given "a summary whose category names a parent that could not be browsed by"
    val odd = summary.copy(
      category = AppCategoryResponse(slug = "game_action", title = "Action", parent = parent)
    )

    m When "it is mapped"
    val app = odd.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the category is kept, without a parent"
    assertEquals(AppCatalogCategory("game_action", "Action", parent = null), app.category)
  }

  @ParameterizedTest
  @ValueSource(strings = ["a/b=1", "Tools", "a b", ""])
  fun `A category that could not be browsed is dropped`(slug: String) = scenario {
    m Given "a summary whose category has no usable slug"
    val odd = summary.copy(
      category = AppCategoryResponse(slug = slug, title = "Odd", parent = "games")
    )

    m When "it is mapped"
    val app = odd.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "there is no category rather than one that leads nowhere"
    assertNull(app.category)
  }

  @Test
  fun `A version of nothing but spaces reads as none`() = scenario {
    m Given "a summary whose version is blank"
    val blank = summary.copy(versionName = "  ")

    m When "it is mapped"
    val app = blank.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has no version, as when the row says none"
    assertEquals("", app.versionName)
  }

  @Test
  fun `A summary carries its publisher and its one line summary`() = scenario {
    m Given "a summary with a publisher and a summary, each with spaces around it"
    val described = summary.copy(
      publisherName = " SYBO Games ",
      summary = " Run as fast as you can! ",
    )

    m When "it is mapped"
    val app = described.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has them, trimmed"
    assertEquals("SYBO Games", app.developerName)
    assertEquals("Run as fast as you can!", app.summary)

    m And "the summary is not the description, which only the details have"
    assertNull(app.description)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", "   "])
  fun `A blank publisher or summary reads as none`(blank: String) = scenario {
    m Given "a summary whose publisher and summary are blank"
    val described = summary.copy(publisherName = blank, summary = blank)

    m When "it is mapped"
    val app = described.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has neither"
    assertNull(app.developerName)
    assertNull(app.summary)
  }

  @ParameterizedTest
  @CsvSource("TRUSTED, TRUSTED", "UNKNOWN, UNKNOWN", "WARNING, WARNING", "CRITICAL, CRITICAL")
  fun `A summary's scan verdict is the app's trust rank, spelt as v7 spells it`(
    verdict: ScanVerdict,
    rank: String,
  ) = scenario {
    m Given "a summary with a scan verdict"
    val scanned = summary.copy(trust = AppSummaryTrustResponse(scanVerdict = verdict))

    m When "it is mapped"
    val app = scanned.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has the rank install events report"
    assertEquals(rank, app.malware)
  }

  @Test
  fun `A trust that names no verdict leaves the app without a rank`() = scenario {
    m Given "a summary whose trust has no verdict this build knows"
    val scanned = summary.copy(trust = AppSummaryTrustResponse(scanVerdict = null))

    m When "it is mapped"
    val app = scanned.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has no rank"
    assertNull(app.malware)
  }

  @Test
  fun `A summary carries the day the app was first released`() = scenario {
    m Given "a summary with a first release date"
    val dated = summary.copy(firstReleasedAt = "2012-05-24")

    m When "it is mapped"
    val app = dated.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has that day"
    assertEquals("2012-05-24", app.firstReleasedAt)

    m And "it is not the date of a version, which a summary does not say"
    assertNull(app.releaseDate)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", "yesterday", "2012-13-40", "2012-05-24T10:00:00Z", "24/05/2012"])
  fun `A first release that is not a day reads as unknown`(odd: String) = scenario {
    m Given "a summary whose first release date is not a calendar day"
    val dated = summary.copy(firstReleasedAt = odd)

    m When "it is mapped"
    val app = dated.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has none rather than a wrong one"
    assertNull(app.firstReleasedAt)
  }

  @Test
  fun `A summary without a package cannot become an app`() = scenario {
    m Given "a summary with no package name"
    val anonymous = summary.copy(packageName = null)

    m When "it is mapped"
    val app = anonymous.toApp(storeName = "a-store", campaignRepository = null)

    m Then "there is no app"
    assertNull(app)
  }

  private val detail = AppResponse(
    packageName = "com.my.defense",
    name = "Rush Royale",
    iconUrl = "https://img/icon",
    publisherName = "MY.GAMES",
    summary = "Tower defense",
    description = "A long description",
    downloads = 2_000L,
    aptoideDownloads = 10L,
    rating = RatingResponse(average = 4.2, count = 300, distribution = null),
    screenshots = listOf(ScreenshotResponse(url = "https://img/s1", width = 1920, height = 1080)),
    videos = listOf(VideoResponse(url = "https://video/v1", thumbnailUrl = null, kind = null)),
    featureGraphicUrl = "https://img/graphic",
    whatsNew = "Update 37.1",
    developerWebsite = "https://rr.my.games",
    developerEmail = "support@my.games",
    privacyPolicyUrl = "https://my.games/privacy",
    aptoideBilling = true,
    release = ReleaseResponse(
      versionName = "37.1.135194",
      versionCode = 135194,
      minSdk = 24,
      sizeBytes = 902_932_742L,
      releasedAt = "2026-08-18T13:33:50Z",
      artifacts = listOf(
        ArtifactResponse(
          kind = ArtifactKind.APK,
          url = "https://dl/app.apk",
          sizeBytes = 902_932_742L,
          md5 = "96fb146242d4cbffd306e1c8464d133f",
          filename = null,
        )
      ),
      permissions = listOf("android.permission.INTERNET"),
    ),
  )

  @Test
  fun `A detail keeps what the app view shows`() = scenario {
    m Given "a complete detail"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "description, news, developer and links are carried over"
    assertEquals("A long description", app.description)
    assertEquals("Update 37.1", app.news)
    assertEquals("MY.GAMES", app.developerName)
    assertEquals("https://rr.my.games", app.website)
    assertEquals("support@my.games", app.email)
    assertEquals("https://my.games/privacy", app.privacyPolicy)
    assertEquals(listOf("https://img/s1"), app.screenshots?.map { it.url })
    assertEquals(listOf("https://video/v1"), app.videos)
    assertEquals(listOf("android.permission.INTERNET"), app.permissions)
    assertEquals(AppOrigin.DEVICE_API, app.origin)
  }

  @Test
  fun `A detail carries its scan verdict as the trust rank, as its row does`() = scenario {
    m Given "a detail whose trust says the release was scanned and trusted"
    val scanned = detail.copy(trust = TrustResponse(scanVerdict = ScanVerdict.TRUSTED))

    m When "it is mapped"
    val app = scanned.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has the rank install events report"
    assertEquals("TRUSTED", app.malware)
  }

  @Test
  fun `A detail without trust has no rank`() = scenario {
    m Given "a detail that says nothing of trust"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has no rank"
    assertNull(app.malware)
  }

  @ParameterizedTest(name = "a publisher of \"{0}\"")
  @ValueSource(strings = ["", "   "])
  fun `A detail with a blank publisher has none, as its row has`(blank: String) = scenario {
    m Given "a detail whose publisher is blank"
    val unnamed = detail.copy(publisherName = blank)

    m When "it is mapped"
    val app = unnamed.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app names no developer, so its page shows no empty line for one"
    assertNull(app.developerName)
  }

  @Test
  fun `A detail carries its publisher without the spaces around it`() = scenario {
    m Given "a detail whose publisher has spaces around it"
    val named = detail.copy(publisherName = " SYBO Games ")

    m When "it is mapped"
    val app = named.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the developer is the publisher, as its row names it"
    assertEquals("SYBO Games", app.developerName)
  }

  @Test
  fun `A detail carries its summary beside its description`() = scenario {
    m Given "a detail with a summary and a description"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app has both"
    assertEquals("Tower defense", app.summary)
    assertEquals("A long description", app.description)
  }

  @Test
  fun `A screenshot without dimensions gets a landscape shape`() = scenario {
    m Given "a detail whose screenshots come without width and height, as the Play catalog sends"
    val undimensioned = detail.copy(
      screenshots = listOf(ScreenshotResponse(url = "https://img/s1", width = null, height = null))
    )

    m When "it is mapped"
    val screenshot = undimensioned.toApp(storeName = "a-store", campaignRepository = null)!!
      .screenshots!!.single()

    m Then "it has a landscape shape to be laid out with, as a zero one cannot be"
    assertEquals(16, screenshot.width / (screenshot.height / 9))
    assertTrue(screenshot.width > 0 && screenshot.height > 0)
  }

  @Test
  fun `A detail carries its version and its release date`() = scenario {
    m Given "a detail with a release"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the version and the dates are those of the release"
    assertEquals("37.1.135194", app.versionName)
    assertEquals(135194, app.versionCode)
    assertEquals("2026-08-18 13:33:50", app.releaseDate)
    assertEquals("2026-08-18 13:33:50", app.updateDate)
    assertEquals("2026-08-18 13:33:50", app.modifiedDate)
  }

  @Test
  fun `A detail with an apk artifact carries it as its file`() = scenario {
    m Given "a detail whose release has an apk artifact"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the file points at it, with its size and checksum"
    assertEquals("https://dl/app.apk", app.file.path)
    assertEquals(902_932_742L, app.file.size)
    assertEquals("96fb146242d4cbffd306e1c8464d133f", app.file.md5)
    assertEquals("96fb146242d4cbffd306e1c8464d133f", app.md5)
    assertNull(app.aab)
    assertNull(app.obb)
  }

  @Test
  fun `Split and expansion artifacts map to the app bundle and its expansion files`() =
    scenario {
      m Given "a detail whose release ships a base apk, two splits and both expansion files"
      val artifact = ArtifactResponse(kind = ArtifactKind.APK, url = "https://dl/base.apk", sizeBytes = 100)
      val bundled = detail.copy(
        release = detail.release?.copy(
          artifacts = listOf(
            artifact,
            artifact.copy(kind = ArtifactKind.SPLIT, url = "https://dl/config.arm64.apk", filename = "arm64"),
            artifact.copy(
              kind = ArtifactKind.SPLIT,
              url = "https://dl/config.xxhdpi.apk",
              filename = "xxhdpi",
            ),
            artifact.copy(kind = ArtifactKind.OBB_MAIN, url = "https://dl/main.obb", sizeBytes = 1_000),
            artifact.copy(kind = ArtifactKind.OBB_PATCH, url = "https://dl/patch.obb", sizeBytes = 10),
          )
        )
      )

      m When "it is mapped"
      val app = bundled.toApp(storeName = "a-store", campaignRepository = null)!!

      m Then "the splits, the expansion files and the size follow"
      assertEquals(listOf("arm64", "xxhdpi"), app.aab?.baseSplits?.map { it.type })
      assertEquals("https://dl/main.obb", app.obb?.main?.path)
      assertEquals("https://dl/patch.obb", app.obb?.patch?.path)
      assertEquals(100L + 100 + 100 + 1_000 + 10, app.appSize)
    }

  // An expansion file is found by the game under the name it was published with, so that
  // name is kept. An apk is named by its checksum, as it always was.
  @Test
  fun `An expansion file keeps the name it was published with`() = scenario {
    m Given "a detail whose release ships both expansion files, each with its name"
    val artifact = ArtifactResponse(kind = ArtifactKind.APK, url = "https://dl/base.apk", sizeBytes = 100)
    val expanded = detail.copy(
      release = detail.release?.copy(
        artifacts = listOf(
          artifact.copy(md5 = "0".repeat(32)),
          artifact.copy(
            kind = ArtifactKind.OBB_MAIN,
            md5 = "1".repeat(32),
            filename = "main.135194.com.my.defense.obb",
          ),
          artifact.copy(
            kind = ArtifactKind.OBB_PATCH,
            md5 = "2".repeat(32),
            filename = "patch.135194.com.my.defense.obb",
          ),
        )
      )
    )

    m When "it is mapped"
    val app = expanded.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "each expansion file is called what the service calls it"
    assertEquals("main.135194.com.my.defense.obb", app.obb?.main?.fileName)
    assertEquals("patch.135194.com.my.defense.obb", app.obb?.patch?.fileName)
  }

  @Test
  fun `An apk is named by its checksum, whatever the service calls it`() = scenario {
    m Given "a detail whose base apk and split both come with a name"
    val artifact = ArtifactResponse(kind = ArtifactKind.APK, url = "https://dl/base.apk", sizeBytes = 100)
    val named = detail.copy(
      release = detail.release?.copy(
        artifacts = listOf(
          artifact.copy(md5 = "0".repeat(32), filename = "base.apk"),
          artifact.copy(
            kind = ArtifactKind.SPLIT,
            md5 = "1".repeat(32),
            filename = "com-my-defense-135194-config-arm64-v8a.apk",
          ),
        )
      )
    )

    m When "it is mapped"
    val app = named.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "both are named by the checksum the installer checks them by"
    assertEquals("0".repeat(32), app.file.fileName)
    assertEquals(listOf("1".repeat(32)), app.aab?.baseSplits?.map { it.file.fileName })
  }

  // The name becomes a path on the device's storage: one that is more than a file name
  // could put the file somewhere else
  @ParameterizedTest(name = "[{0}]")
  @ValueSource(
    strings = [
      "../../../data/main.1.com.my.defense.obb",
      "obb/main.1.com.my.defense.obb",
      "main.1.com.my.defense.obb/",
      "..",
      "main 1.obb",
      "",
    ]
  )
  fun `An expansion file whose name is more than a file name is left unnamed`(name: String) =
    scenario {
      m Given "a detail whose expansion file comes with a name that is not a plain file name"
      val artifact = ArtifactResponse(kind = ArtifactKind.APK, url = "https://dl/base.apk", sizeBytes = 100)
      val odd = detail.copy(
        release = detail.release?.copy(
          artifacts = listOf(
            artifact.copy(md5 = "0".repeat(32)),
            artifact.copy(kind = ArtifactKind.OBB_MAIN, md5 = "1".repeat(32), filename = name),
          )
        )
      )

      m When "it is mapped"
      val app = odd.toApp(storeName = "a-store", campaignRepository = null)!!

      m Then "the name is dropped, and the file is known by its checksum alone"
      assertEquals("1".repeat(32), app.obb?.main?.fileName)
    }

  // The package names folders on the device, among them the one an app's expansion files
  // are put in - and emptied first. Only what a package can be called is one.
  @ParameterizedTest(name = "[{0}]")
  @ValueSource(strings = ["../../Download", "com.my/defense", "com.my defense", ".", "..", "a"])
  fun `An app whose package could not be one is no app`(packageName: String) = scenario {
    m Given "a detail and a summary that come with something that is no package name"
    val odd = detail.copy(packageName = packageName)
    val oddSummary = summary.copy(packageName = packageName)

    m When "they are mapped"
    val app = odd.toApp(storeName = "a-store", campaignRepository = null)
    val listed = oddSummary.toApp(storeName = "a-store", campaignRepository = null)

    m Then "there is no app"
    assertNull(app)
    assertNull(listed)
  }

  @Test
  fun `A detail without artifacts has nothing to install with`() = scenario {
    m Given "a detail as the Play catalog sends it, with no version and no artifacts"
    val playCatalog = detail.copy(
      release = detail.release?.copy(
        versionName = "",
        versionCode = 0,
        sizeBytes = 0,
        artifacts = emptyList(),
      ),
      rating = null,
    )

    m When "it is mapped"
    val app = playCatalog.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "version, size and file are empty, and it still needs no further details"
    assertEquals("", app.versionName)
    assertEquals(0, app.versionCode)
    assertEquals("", app.file.path)
    assertEquals(0L, app.appSize)
    assertEquals(0L, app.rating.totalVotes)
  }

  @Test
  fun `A detail's category carries over with its parent`() = scenario {
    m Given "a detail listed under the strategy games"
    val categorised = detail.copy(
      category = AppCategoryResponse(slug = "game_strategy", title = "Strategy", parent = "games")
    )

    m When "it is mapped"
    val app = categorised.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app keeps the category its row had"
    assertEquals(
      AppCatalogCategory(name = "game_strategy", title = "Strategy", parent = "games"),
      app.category,
    )
  }

  @Test
  fun `The release's minimum Android carries over`() = scenario {
    m Given "a detail whose release runs from Android 7"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the app knows its minimum, which apkfy checks against the device"
    assertEquals(24, app.minSdk)
  }

  @Test
  fun `A release without a minimum Android leaves it unknown`() = scenario {
    m Given "a detail whose release does not state its minimum Android"
    val unstated = detail.copy(release = detail.release?.copy(minSdk = null))

    m When "it is mapped"
    val app = unstated.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "the minimum is unknown"
    assertNull(app.minSdk)
  }

  @Test
  fun `Every split keeps its own checksum, which the installer names and checks it by`() =
    scenario {
      m Given "a detail whose release ships a base apk and two splits, each with its checksum"
      val artifact = ArtifactResponse(
        kind = ArtifactKind.APK,
        url = "https://dl/base.apk",
        sizeBytes = 100,
        md5 = "md5-base",
      )
      val bundled = detail.copy(
        release = detail.release?.copy(
          artifacts = listOf(
            artifact,
            artifact.copy(kind = ArtifactKind.SPLIT, url = "https://dl/arm64.apk", md5 = "md5-arm64"),
            artifact.copy(kind = ArtifactKind.SPLIT, url = "https://dl/xxhdpi.apk", md5 = "md5-xxhdpi"),
          )
        )
      )

      m When "it is mapped"
      val app = bundled.toApp(storeName = "a-store", campaignRepository = null)!!

      m Then "the base and each split have distinct checksums and file names"
      val files = listOf(app.file) + app.aab!!.baseSplits.map { it.file }
      assertEquals(listOf("md5-base", "md5-arm64", "md5-xxhdpi"), files.map { it.md5 })
      assertEquals(3, files.map { it.fileName }.toSet().size)
    }

  @Test
  fun `Empty permissions read as unknown`() = scenario {
    m Given "a detail whose release lists no permissions"
    val bare = detail.copy(release = detail.release?.copy(permissions = emptyList()))

    m When "it is mapped"
    val app = bare.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "there is no list, as the app view hides an absent one"
    assertNull(app.permissions)
  }

  @Test
  fun `A detail flagged for Aptoide billing maps to an AppCoins app`() = scenario {
    m Given "a detail with the billing flag on"

    m When "it is mapped"
    val app = detail.toApp(storeName = "a-store", campaignRepository = null)!!

    m Then "it is an AppCoins app"
    assertTrue(app.isAppCoins)
  }
  @Test
  fun `Votes beyond what the app counts in are capped, and odd counts read as none`() = scenario {
    m Given "a rating whose buckets count three billion votes, none at all, and a negative"
    val rating = RatingResponse(
      average = 4.0,
      count = 3_000_000_001,
      distribution = listOf(
        RatingBucketResponse(stars = 5, count = 3_000_000_000),
        RatingBucketResponse(stars = 4, count = null),
        RatingBucketResponse(stars = 3, count = -1),
      ),
    )

    m When "it is mapped"
    val mapped = rating.toRating()

    m Then "the total is whole, as the app counts it in a Long"
    assertEquals(3_000_000_001L, mapped.totalVotes)
    m And "each bucket fits an Int: capped at the top, never below zero"
    assertEquals(
      listOf(Votes(5, Int.MAX_VALUE), Votes(4, 0), Votes(3, 0)),
      mapped.votes,
    )
  }

  @Test
  fun `A release with only artifacts of a kind this build does not know has no file`() =
    scenario {
      m Given "a detail whose only artifact has no kind, as an unknown one reads"
      val response = AppResponse(
        packageName = "com.app",
        release = ReleaseResponse(
          versionCode = 3,
          artifacts = listOf(
            ArtifactResponse(kind = null, url = "https://dl/pack", sizeBytes = 9, md5 = "m"),
          ),
        ),
      )

      m When "it is mapped"
      val app = response.toApp("a-store", campaignRepository = null)

      m Then "there is an app, with its version and nothing to install it with"
      assertEquals(3, app?.versionCode)
      assertEquals("", app?.file?.path)
      assertEquals("", app?.md5)
      assertNull(app?.aab)
      assertNull(app?.obb)
    }

}
