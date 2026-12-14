package cm.aptoide.pt.feature_apps.data

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.domain.Review

/** The reviews of apps, where a build has them. */
interface ReviewsRepository {

  /**
   * What was written about [packageName], newest first, read a page at a time. Null where
   * there are no reviews to show: the screen then draws nothing of them.
   */
  suspend fun reviewsOf(packageName: String): Pager<Review>?
}
