package cm.aptoide.pt.feature_updates.domain

import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

// The updates installed without the user asking are installed one after the other, the
// store's own among them: one that cannot be installed must not cost the others theirs
@ExperimentalCoroutinesApi
internal class EachOnItsOwnTest {

  @Test
  fun `An update that cannot be installed costs only itself`() = coScenario {
    m Given "three updates, the second of which cannot be installed"
    val installed = mutableListOf<String>()

    m When "they are installed one after the other"
    listOf("a.b", "c.d", "the.store").eachOnItsOwn { app ->
      check(app != "c.d") { "$app cannot be installed" }
      installed += app
    }

    m Then "the others were installed, the store's own after it too"
    assertEquals(listOf("a.b", "the.store"), installed)
  }

  @Test
  fun `A run that is cancelled stops there`() = coScenario {
    m Given "three updates, with the run cancelled at the second"
    val installed = mutableListOf<String>()

    m When "they are installed one after the other"
    m Then "the cancellation is told, and the third is not installed"
    assertThrows<CancellationException> {
      listOf("a.b", "c.d", "e.f").eachOnItsOwn { app ->
        if (app == "c.d") throw CancellationException("gone")
        installed += app
      }
    }
    assertEquals(listOf("a.b"), installed)
  }
}
