package cm.aptoide.pt.feature_account.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/** The display name, in a DataStore of the device. It is no secret, so it is not sealed. */
class DataStoreDisplayNames(private val dataStore: DataStore<Preferences>) : DisplayNames {

  // A file that cannot be read is one where nothing was chosen
  override val name: Flow<DisplayName> = dataStore.data
    .catch { failure -> if (failure is IOException) emit(emptyPreferences()) else throw failure }
    .map { preferences ->
      val name = preferences[NAME]
      when {
        name != null -> DisplayName.Named(name)
        preferences[ASKED] == true -> DisplayName.Anonymous
        else -> DisplayName.NotAsked
      }
    }

  override suspend fun choose(name: String?) {
    val kept = name?.readable()?.takeIf { it.isNotEmpty() }?.cutAt(DisplayName.MAX_LENGTH)
    dataStore.edit {
      it[ASKED] = true
      if (kept != null) it[NAME] = kept else it.remove(NAME)
    }
  }

  override suspend fun forget() {
    dataStore.edit {
      it.remove(ASKED)
      it.remove(NAME)
    }
  }

  // A name is shown beside the names of others, so it holds only what can be seen: one that
  // turned the direction of the text, or hid characters inside it, could pass for another's.
  // What joins an emoji or a script stays
  private fun String.readable(): String {
    val spaced = replace(SPACE, " ")
    return buildString {
      spaced.codePoints().forEach { if (!it.isHidden()) appendCodePoint(it) }
    }.trim()
  }

  private fun Int.isHidden(): Boolean = when (Character.getType(this).toByte()) {
    Character.CONTROL, Character.SURROGATE -> true
    Character.FORMAT -> this != ZERO_WIDTH_JOINER && this != ZERO_WIDTH_NON_JOINER && this !in TAGS
    else -> false
  }

  // By characters and not by `Char`s, as the services count: a cut in the middle of an
  // emoji would leave half of one
  private fun String.cutAt(characters: Int): String =
    if (codePointCount(0, length) <= characters) this
    else substring(0, offsetByCodePoints(0, characters))

  private companion object {
    val NAME = stringPreferencesKey("display_name")
    val ASKED = booleanPreferencesKey("display_name_asked")

    // Any run of space, of whatever kind, a line break included
    val SPACE = Regex("[\\s\\p{Z}]+")
    const val ZERO_WIDTH_NON_JOINER = 0x200C
    const val ZERO_WIDTH_JOINER = 0x200D

    // The letters of the flags of regions, as of England
    val TAGS = 0xE0020..0xE007F
  }
}
