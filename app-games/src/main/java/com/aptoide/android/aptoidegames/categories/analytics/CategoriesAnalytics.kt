package com.aptoide.android.aptoidegames.categories.analytics

import cm.aptoide.pt.feature_categories.domain.categorySlug
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_CATEGORY
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_ITEM_POSITION
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.mapOfNonNull
import com.aptoide.android.aptoidegames.analytics.toGenericParameters

/**
 * What the category screens tell Firebase. A category is told by its slug, as it was before the
 * new services' parent joined its name: the same slug under both halves of a catalog is then
 * told alike.
 */
class CategoriesAnalytics(
  private val genericAnalytics: GenericAnalytics,
) {

  fun sendCategoryClick(
    categoryName: String,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "category_clicked",
    params = mapOfNonNull(
      P_CATEGORY to categorySlug(categoryName),
      P_ITEM_POSITION to analyticsContext.itemPosition
    )
  )

  /**
   * The order of the list of [categoryName] was changed by its chip at [position]: [sort] is
   * the chip's id, `top`, `new` or `az`.
   */
  fun sendCategorySortClick(
    categoryName: String,
    sort: String,
    position: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "category_sort_clicked",
    params = analyticsContext.copy(itemPosition = position).toGenericParameters(
      P_CATEGORY to categorySlug(categoryName),
      P_SORT to sort,
    )
  )

  companion object {
    internal const val P_SORT = "sort"
  }
}
