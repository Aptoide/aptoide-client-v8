package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.ReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewsResponse
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiReviewsDataSource
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.ZoneId

/** The reviews of apps, which are there only while the config has them on. */
@ExperimentalCoroutinesApi
internal class SwitchedReviewsRepositoryTest {

  private class Service : AppsApi by notFaked() {
    val asked = mutableListOf<String>()

    override suspend fun listReviews(
      packageName: String,
      cursor: String?,
      limit: Int?,
      variant: String?,
      locale: String?,
      country: String?,
    ): ReviewsResponse {
      asked += packageName
      return ReviewsResponse(items = listOf(ReviewResponse(id = "r1", rating = 5, body = "Good")))
    }
  }

  private class World(scope: TestScope, flags: Map<String, Boolean>) {
    val service = Service()
    var opened = 0
    val repository = SwitchedReviewsRepository(
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean) = flags[key] ?: default
        },
        forced = null,
      ),
      reviews = {
        opened++
        DeviceApiReviewsDataSource(
          api = service,
          variant = CatalogVariant.AptoideGames,
          locale = { null },
          zone = { ZoneId.of("UTC") },
          dispatcher = StandardTestDispatcher(scope.testScheduler),
        )
      },
    )
  }

  @Test
  fun `With the reviews on, they are read from the new services`() = coScenario { scope ->
    m Given "a config that turns the reviews on, with the app view on the new services"
    val world = World(scope, mapOf("v1_reviews" to true, "v1_appview" to true))

    m When "the reviews of an app are read"
    val read = world.repository.reviewsOf("com.some.game")?.next()?.items

    m Then "they are those the service has for it"
    assertEquals(listOf("r1"), read?.map { it.id })
    assertEquals(listOf("com.some.game"), world.service.asked)
  }

  @Test
  fun `Off, untold, or with the app read from v7, there are no reviews and nothing is asked`() =
    coScenario { scope ->
      m Given "a config that turns them off, one that does not say, and one with the app on v7"
      val worlds = listOf(
        World(scope, mapOf("v1_reviews" to false, "v1_appview" to true)),
        World(scope, mapOf("v1_appview" to true)),
        World(scope, mapOf("v1_reviews" to true, "v1_appview" to false)),
      )

      m When "the reviews of an app are read under each"
      val read = worlds.map { it.repository.reviewsOf("com.some.game") }

      // Null is what tells the screen to draw the app as it did before there were reviews.
      // An app read from v7 is another catalog's: its reviews would be of another app
      m Then "there are none, the service was not asked, and its client was never made"
      assertEquals(listOf(null, null, null), read)
      assertEquals(listOf(0, 0, 0), worlds.map { it.service.asked.size })
      assertEquals(listOf(0, 0, 0), worlds.map { it.opened })
    }
}
