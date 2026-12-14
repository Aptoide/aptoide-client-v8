package cm.aptoide.pt.feature_account.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.feature_account.domain.Session
import cm.aptoide.pt.feature_account.domain.SessionTokens
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Base64

/** Where the session is kept between runs. */
interface SessionStore {
  val session: Flow<Session?>
  suspend fun write(session: Session)
  suspend fun clear()
}

/**
 * Keeps the session sealed, in one value of a DataStore. One value and not one per token: a
 * renewal replaces both tokens, and a write that kept the old one of the two would leave a
 * pair the service ends the session for.
 *
 * A value that does not open, or opens to something else, is no session: the key does not
 * leave the device, so that is what a restore to another one looks like. So is a file that
 * cannot be read.
 */
class EncryptedSessionStore(
  private val dataStore: DataStore<Preferences>,
  private val cipher: SessionCipher,
) : SessionStore {

  // The file holds other values too: only a change of this one is opened and told
  override val session: Flow<Session?> = dataStore.data
    .map { preferences -> preferences[SESSION] }
    .catch { failure -> if (failure is IOException) emit(null) else throw failure }
    .distinctUntilChanged()
    .map { stored -> stored?.let(::opened) }

  override suspend fun write(session: Session) {
    val sealed = cipher.seal(session.toJson().toByteArray(Charsets.UTF_8))
    dataStore.edit { it[SESSION] = Base64.getEncoder().encodeToString(sealed) }
  }

  override suspend fun clear() {
    dataStore.edit { it.remove(SESSION) }
  }

  private fun opened(stored: String): Session? = runCatching {
    val plain = cipher.open(Base64.getDecoder().decode(stored)) ?: return null
    val json = JsonParser.parseString(String(plain, Charsets.UTF_8)).asJsonObject
    Session(
      email = json[EMAIL].asString,
      tokens = SessionTokens(
        access = json[ACCESS].asString,
        refresh = json[REFRESH].asString,
        accessExpiresAt = json[EXPIRES_AT].asLong,
      ),
    )
  }.getOrNull()

  // Written field by field, without reflection: nothing here depends on a name R8 may change
  private fun Session.toJson(): String = JsonObject().apply {
    addProperty(EMAIL, email)
    addProperty(ACCESS, tokens.access)
    addProperty(REFRESH, tokens.refresh)
    addProperty(EXPIRES_AT, tokens.accessExpiresAt)
  }.toString()

  private companion object {
    val SESSION = stringPreferencesKey("session")
    const val EMAIL = "email"
    const val ACCESS = "access"
    const val REFRESH = "refresh"
    const val EXPIRES_AT = "expires_at"
  }
}
