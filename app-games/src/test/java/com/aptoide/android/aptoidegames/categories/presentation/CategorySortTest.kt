package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.categorySort
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.newservices.toNewServicesSort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// The sort chips above a category's list: which orders they offer, what each asks the
// services for, and what each reports
internal class CategorySortTest {

  @Test
  fun `The experiment is declared with its key and its two arms`() = scenario {
    m Given "the experiments this build declares"
    val declared = declaredExperiments

    m When "the category sort experiment is looked up"
    val experiment = declared.single { it.key == "category_sort" }

    m Then "it has today's fixed order as control and the chips as the other arm"
    assertEquals("category_sort", categorySort.key)
    assertEquals(listOf("fixed", SORT_CHIPS), experiment.arms)
    assertEquals("fixed", experiment.control)
  }

  @Test
  fun `The chips are Top, New and A to Z, Top first and picked until the user picks`() =
    scenario {
      m Given "the orders a category can be read in"
      val sorts = CategorySort.entries

      m When "the order a list starts in is looked up"
      val default = CategorySort.DEFAULT

      m Then "the chips are Top, New and A to Z, in that order"
      assertEquals(listOf(CategorySort.TOP, CategorySort.NEW, CategorySort.AZ), sorts)
      m And "Top is the order a list starts in"
      assertEquals(CategorySort.TOP, default)
    }

  @Test
  fun `Top asks for no sort, so its list is today's, and the others ask for theirs`() =
    scenario {
      m Given "the three chips"
      m When "the sort each asks the services for is read"
      val requests = CategorySort.entries.map { it.request }

      m Then "Top asks for none, New for the latest and A to Z for alpha"
      assertEquals(listOf(null, "latest", "alpha"), requests)
    }

  @Test
  fun `Each order reaches the new services as their own sort`() = scenario {
    m Given "the three chips"
    m When "each order is mapped to the new services"
    val mapped = CategorySort.entries.map { it.sort.toNewServicesSort() }

    m Then "Top is by downloads, New by latest and A to Z alphabetical"
    assertEquals(listOf("downloads", "latest", "alpha"), mapped)
  }

  @Test
  fun `A kept order that is no order falls back to Top`() = scenario {
    m Given "an order kept as New, one kept under a name no chip has, and nothing kept"
    m When "the order to show is read back from each"
    val new = CategorySort.saved(CategorySort.NEW.name)
    val unknown = CategorySort.saved("TRENDING")
    val none = CategorySort.saved(null)

    m Then "New is New, and the others are Top"
    assertEquals(CategorySort.NEW, new)
    assertEquals(CategorySort.TOP, unknown)
    assertEquals(CategorySort.TOP, none)
  }

  @Test
  fun `Tapping the chip already picked changes nothing`() = scenario {
    m Given "a list shown in the order of New"
    val shown = CategorySort.NEW

    m When "New and then A to Z are tapped"
    val same = shown.change(tapped = CategorySort.NEW)
    val other = shown.change(tapped = CategorySort.AZ)

    m Then "New changes nothing, and A to Z is the new order"
    assertNull(same)
    assertEquals(CategorySort.AZ, other)
  }

  @Test
  fun `The chips are reported by ids of their own`() = scenario {
    m Given "the three chips"
    m When "the id each is reported with is read"
    val ids = CategorySort.entries.map { it.eventId }

    m Then "they are top, new and az"
    assertEquals(listOf("top", "new", "az"), ids)
  }

  @Test
  fun `An order that failed is read again when it is picked again`() = scenario {
    m Given "the lists of an order as they can be left: failed, offline, read, empty, loading"
    val left = listOf(
      AppsListUiState.Error,
      AppsListUiState.NoConnection,
      AppsListUiState.Idle(apps = emptyList()),
      AppsListUiState.Empty,
      AppsListUiState.Loading,
    )

    m When "the order is picked again"
    val readAgain = left.map { it.readAgainWhenPicked() }

    m Then "the two that failed are read again, and the others are kept as they are"
    assertEquals(listOf(true, true, false, false, false), readAgain)
  }

  @Test
  fun `Only the Top list draws its first game large`() = scenario {
    m Given "the three orders"
    val sorts = CategorySort.entries

    m When "which of them draws its first game large is asked"
    val large = sorts.filter { it.firstLarge }

    m Then "only Top does: its first game is the most downloaded of the category"
    assertEquals(listOf(CategorySort.TOP), large)
  }
}
