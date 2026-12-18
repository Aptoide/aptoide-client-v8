package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable

// What the search screen keeps of a search while another screen is in front of it.
internal class SearchMetaSaverTest {

  private fun MutableState<SearchMeta?>.savedAndRestored(): MutableState<SearchMeta?> {
    val saved = with(searchMetaSaver) { SaverScope { true }.save(this@savedAndRestored) }
    return searchMetaSaver.restore(saved!!)!!
  }

  @Test
  fun `A search of two words comes back as it was typed`() = scenario {
    m Given "a search for two words, typed by hand"
    val typed = SearchMeta(
      insertedKeyword = "bus sim",
      searchKeyword = "bus simulator",
      searchType = "suggested",
    )

    m When "the screen is left and come back to"
    val back = mutableStateOf<SearchMeta?>(typed).savedAndRestored()

    m Then "the search is the one typed, spaces and all"
    assertEquals(typed, back.value)
  }

  @Test
  fun `Leaving and coming back twice changes nothing`() = scenario {
    m Given "a search with a space, an accent and letters of another script"
    val typed = SearchMeta(
      insertedKeyword = "juegos sin conexión",
      searchKeyword = "العاب 100%",
      searchType = "manual",
    )

    m When "the screen is left and come back to, twice"
    val back = mutableStateOf<SearchMeta?>(typed).savedAndRestored().savedAndRestored()

    m Then "the search is still the one typed"
    assertEquals(typed, back.value)
  }

  @Test
  fun `A search that holds the separator of the route comes back whole`() = scenario {
    m Given "a search whose words hold a tilde"
    val typed = SearchMeta(
      insertedKeyword = "a~b",
      searchKeyword = "a~b~c",
      searchType = "manual",
    )

    m When "the screen is left and come back to"
    val back = mutableStateOf<SearchMeta?>(typed).savedAndRestored()

    m Then "its three parts are the ones it had"
    assertEquals(typed, back.value)
  }

  @Test
  fun `No search comes back as no search`() = scenario {
    m Given "a search screen that was opened with no search made yet"
    m When "the screen is left and come back to"
    val back = mutableStateOf<SearchMeta?>(null).savedAndRestored()

    m Then "there is still no search"
    assertNull(back.value)
  }

  @Test
  fun `What is kept can be written down and read again by the system`() = scenario {
    m Given "a search, kept as the screen keeps it"
    val typed = SearchMeta("bus sim", "bus simulator", "suggested")
    val kept = with(searchMetaSaver) { SaverScope { true }.save(mutableStateOf(typed)) }

    m When "it is written out and read back, as when the app is closed by the system"
    assertTrue(kept is Serializable, "what is kept has to be something a saved state can hold")
    val written = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(kept) }
    val readBack = ObjectInputStream(ByteArrayInputStream(written.toByteArray())).readObject()

    m Then "the search read back is the one typed"
    assertEquals(typed, searchMetaSaver.restore(readBack)!!.value)
  }

  @Test
  fun `What is not a search is read as no search`() = scenario {
    m Given "things kept that are not the three parts of a search"
    val notSearches = listOf<Any>(
      "bus%20sim~bus%20simulator~suggested", // what an earlier version kept
      "null",
      arrayListOf<String>(),
      arrayListOf("a", "b"),
      arrayListOf("a", "b", "c", "d"),
      arrayListOf<Any>("a", 1, "c"),
      arrayListOf<Any>("a", 1, "c", "d"),
    )

    m When "each is read"
    val read = notSearches.map { searchMetaSaver.restore(it) }

    m Then "each gives a screen with no search, and none fails"
    read.forEach { assertNull(it!!.value) }
  }
}
