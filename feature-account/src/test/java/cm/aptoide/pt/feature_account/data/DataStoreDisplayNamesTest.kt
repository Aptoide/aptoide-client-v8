package cm.aptoide.pt.feature_account.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

/**
 * The name a review or a comment is signed with. The service keeps none, so it lives on the
 * device: asked once, and "no name" is an answer too.
 */
@ExperimentalCoroutinesApi
internal class DataStoreDisplayNamesTest {

  @TempDir
  lateinit var tempDir: File

  private fun names(scope: TestScope): DataStoreDisplayNames {
    val data: DataStore<Preferences> = PreferenceDataStoreFactory.create(
      scope = CoroutineScope(scope.backgroundScope.coroutineContext),
      produceFile = { File(tempDir, "names.preferences_pb") },
    )
    return DataStoreDisplayNames(data)
  }

  @Test
  fun `Before anything is chosen the name was not asked for`() = coScenario { scope ->
    m Given "a device where nothing was chosen"
    val names = names(scope)

    m When "the name is read"
    val name = names.name.first()

    m Then "it says the question is still to be put"
    assertEquals(DisplayName.NotAsked, name)
  }

  @Test
  fun `A chosen name is kept without the space around it`() = coScenario { scope ->
    m Given "a device where nothing was chosen"
    val names = names(scope)

    m When "a name is chosen with space around it"
    names.choose("  Maria  ")

    m Then "it is kept as the name itself"
    assertEquals(DisplayName.Named("Maria"), names.name.first())
  }

  @Test
  fun `Choosing no name is an answer, not a question left open`() = coScenario { scope ->
    m Given "a device with a name"
    val names = names(scope)
    names.choose("Maria")

    m When "no name, and then only spaces, is chosen"
    names.choose(null)
    val none = names.name.first()
    names.choose("   ")
    val blank = names.name.first()

    m Then "both mean anonymous, and neither asks again"
    assertEquals(DisplayName.Anonymous, none)
    assertEquals(DisplayName.Anonymous, blank)
  }

  @Test
  fun `A name keeps only what can be seen`() = coScenario { scope ->
    m Given "names that turn the text around, hide characters, or break the line"
    val names = names(scope)
    val typed = listOf(
      "\u202Eerutpac",
      "Ma\u200Bri\u2066a\u2069",
      "Maria\n\tSilva\u00A0 Costa",
      "\u200E\u200F\u061C",
    )

    m When "each is chosen"
    val kept = typed.map {
      names.choose(it)
      names.name.first()
    }

    // Shown beside the names of others, such a name could pass for another's
    m Then "each is kept as it reads, on one line, and one with nothing to read is no name"
    assertEquals(
      listOf(
        DisplayName.Named("erutpac"),
        DisplayName.Named("Maria"),
        DisplayName.Named("Maria Silva Costa"),
        DisplayName.Anonymous,
      ),
      kept,
    )
  }

  @Test
  fun `What joins an emoji or a script is not taken out of a name`() = coScenario { scope ->
    m Given "a family of joined emoji, a flag spelled in tags, and a Persian word with its joiner"
    val names = names(scope)
    val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
    val england = "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65" +
      "\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F"
    val persian = "\u0645\u06CC\u200C\u062E\u0648\u0627\u0647\u0645"

    m When "each is chosen"
    val kept = listOf(family, england, persian).map {
      names.choose(it)
      names.name.first()
    }

    m Then "each is kept whole"
    assertEquals(listOf(family, england, persian).map { DisplayName.Named(it) }, kept)
  }

  @Test
  fun `A name longer than the services take is cut to what they take`() = coScenario { scope ->
    m Given "a name of seventy letters"
    val names = names(scope)

    m When "it is chosen"
    names.choose("a".repeat(70))

    m Then "sixty-four are kept: more would have every review and comment refused"
    assertEquals(DisplayName.Named("a".repeat(64)), names.name.first())
  }

  @Test
  fun `A name is cut between characters, never inside one`() = coScenario { scope ->
    m Given "a name of sixty-three letters and two emoji, and one of exactly sixty-four"
    val names = names(scope)
    val long = "a".repeat(63) + "\uD83D\uDE00\uD83D\uDE00"

    m When "each is chosen"
    names.choose(long)
    val cut = names.name.first()
    names.choose("b".repeat(64))
    val whole = names.name.first()

    // The services count characters. An emoji is two units of text: a cut at sixty-four
    // units would leave half of one, which no service takes
    m Then "the first keeps sixty-four characters with one whole emoji, the second is whole"
    assertEquals(DisplayName.Named("a".repeat(63) + "\uD83D\uDE00"), cut)
    assertEquals(DisplayName.Named("b".repeat(64)), whole)
  }

  @Test
  fun `A file that cannot be read asks for the name again`() = coScenario {
    m Given "a file that fails to be read"
    val unreadable = object : DataStore<Preferences> {
      override val data: Flow<Preferences> = flow { throw IOException("unreadable") }
      override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) =
        error("not written here")
    }

    m When "the name is read"
    val name = DataStoreDisplayNames(unreadable).name.first()

    m Then "it was not asked for, and nothing fails"
    assertEquals(DisplayName.NotAsked, name)
  }

  @Test
  fun `Forgetting goes back to not asked`() = coScenario { scope ->
    m Given "a device with a name"
    val names = names(scope)
    names.choose("Maria")

    m When "it is forgotten, as when signing out"
    names.forget()

    m Then "the next person is asked again"
    assertEquals(DisplayName.NotAsked, names.name.first())
  }
}
