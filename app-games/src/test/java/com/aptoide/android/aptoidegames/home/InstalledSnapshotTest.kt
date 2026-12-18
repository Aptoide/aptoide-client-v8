package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The apps on the phone as Top Charts knew them when a visit began.
internal class InstalledSnapshotTest {

  @Test
  fun `One visit reads the phone once`() = coScenario {
    m Given "a phone with one app, which gets a second one during the visit"
    var onPhone = setOf("a")
    var reads = 0
    val snapshot = InstalledSnapshot { reads++; onPhone }

    m When "the same visit asks twice, before and after the install"
    val before = snapshot.of(visit = "1")
    onPhone = setOf("a", "b")
    val after = snapshot.of(visit = "1")

    m Then "the phone was read once and the answer did not change"
    assertEquals(1, reads)
    assertEquals(setOf("a"), before)
    assertEquals(setOf("a"), after)
  }

  @Test
  fun `What a visit was told is known at once afterwards, and only to that visit`() = coScenario {
    m Given "a phone with one app and a visit that has not asked yet"
    val snapshot = InstalledSnapshot { setOf("a") }
    val before = snapshot.known(visit = "1")

    m When "the visit asks"
    snapshot.of(visit = "1")

    m Then "its answer can be had without waiting, and another visit has none"
    assertNull(before)
    assertEquals(setOf("a"), snapshot.known(visit = "1"))
    assertNull(snapshot.known(visit = "2"))
  }

  @Test
  fun `A new visit reads it again`() = coScenario {
    m Given "a phone with one app, which gets a second one after a visit"
    var onPhone = setOf("a")
    val snapshot = InstalledSnapshot { onPhone }
    snapshot.of(visit = "1")
    onPhone = setOf("a", "b")

    m When "another visit asks"
    val next = snapshot.of(visit = "2")

    m Then "it knows both apps"
    assertEquals(setOf("a", "b"), next)
  }

  @Test
  fun `A read that fails hides nothing`() = coScenario {
    m Given "a phone that cannot be read"
    val snapshot = InstalledSnapshot { error("no package manager") }

    m When "a visit asks"
    val known = snapshot.of(visit = "1")

    m Then "no app counts as on the phone"
    assertEquals(emptySet<String>(), known)
  }

  @Test
  fun `A visit that ends while the phone is read is not told that nothing is hidden`() =
    coScenario {
      m Given "a read that is cancelled, as when the user leaves the tab"
      val snapshot = InstalledSnapshot { throw CancellationException("left") }

      m When "the visit asks"
      val outcome = runCatching { snapshot.of(visit = "1") }

      m Then "the cancellation goes on: it is not an empty answer"
      assertTrue(outcome.exceptionOrNull() is CancellationException)
    }
}
