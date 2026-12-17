package com.aptoide.android.aptoidegames.categories.presentation

import androidx.annotation.StringRes
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import com.aptoide.android.aptoidegames.R

/** The arm of [categorySort] that puts the sort chips above a category's list. */
internal const val SORT_CHIPS = "chips"

/** Where a category's list is, on its screen or beside the genres, as its exposure reports it. */
internal const val CATEGORY_LIST_SURFACE = "category_list"

/**
 * An order a category's list can be read in, as its chip offers it.
 *
 * @property sort the order as the services are asked for it, named the v7 way: what the new
 *   services are asked is mapped from it.
 * @property eventId the chip as the analytics report it: an id of its own, kept when the
 *   services rename their orders.
 * @property title the chip's text.
 */
internal enum class CategorySort(
  val sort: String,
  val eventId: String,
  @StringRes val title: Int,
) {
  TOP(sort = "pdownloads", eventId = "top", title = R.string.category_sort_top),
  NEW(sort = "latest", eventId = "new", title = R.string.category_sort_new),
  AZ(sort = "alpha", eventId = "az", title = R.string.category_sort_az);

  /**
   * The sort a list in this order asks for: none for [TOP], whose list is today's, read with
   * today's request and kept under today's key.
   */
  val request: String? get() = sort.takeUnless { this == DEFAULT }

  /**
   * Whether a list in this order draws its first game large, with its art: only [TOP], where
   * the first is the category's most downloaded. The first by date or by name is whichever
   * game it happens to be, and gets a row as the others.
   */
  val firstLarge: Boolean get() = this == TOP

  companion object {
    /** The order a list starts in: today's. */
    val DEFAULT = TOP

    /** The order kept as [saved], or [DEFAULT] when what was kept is no order. */
    fun saved(saved: String?): CategorySort = entries.find { it.name == saved } ?: DEFAULT
  }
}

/**
 * The order the list changes to when the chip of [tapped] is tapped over a list in this order:
 * null when it is the order already shown, which a tap leaves as it is.
 */
internal fun CategorySort.change(tapped: CategorySort): CategorySort? = tapped.takeIf { it != this }

/**
 * Whether a list left in this state is read again when its order is picked again: one that
 * failed, which has nothing to show. A list that was read, or is being read, is kept.
 */
internal fun AppsListUiState.readAgainWhenPicked(): Boolean =
  this is AppsListUiState.Error || this is AppsListUiState.NoConnection
