package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiReviewsDataSource
import cm.aptoide.pt.feature_apps.domain.Review

/**
 * The reviews of apps, there only while [SurfaceBackend] has them on. Off, or with the app
 * itself read from v7, there are none: the app is then drawn as it was before there were
 * reviews, and nothing is asked of the service.
 */
internal class SwitchedReviewsRepository(
  private val surfaces: SurfaceBackend,
  private val reviews: () -> DeviceApiReviewsDataSource,
) : ReviewsRepository {

  override suspend fun reviewsOf(packageName: String): Pager<Review>? =
    if (surfaces.readsV1(Surface.REVIEWS)) reviews().reviews(packageName) else null
}
