package cm.aptoide.pt.feature_account.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import javax.crypto.KeyGenerator

/** Where a session is kept: sealed, in one value, so that its two tokens never part. */
@ExperimentalCoroutinesApi
internal class EncryptedSessionStoreTest {

  @TempDir
  lateinit var tempDir: File

  private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
  private val cipher = AesGcmSessionCipher(key = { key })

  private fun dataStore(scope: TestScope): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
      scope = CoroutineScope(scope.backgroundScope.coroutineContext),
      produceFile = { File(tempDir, "account.preferences_pb") },
    )

  @Test
  fun `Nothing stored is no session`() = coScenario { scope ->
    m Given "a store nothing was written to"
    val store = EncryptedSessionStore(dataStore(scope), cipher)

    m When "the session is read"
    val session = store.session.first()

    m Then "there is none"
    assertNull(session)
  }

  @Test
  fun `A session written is read back whole`() = coScenario { scope ->
    m Given "a store"
    val store = EncryptedSessionStore(dataStore(scope), cipher)

    m When "a session is written and read"
    store.write(session(3, expiresAt = 1_765_000_000_000))
    val read = store.session.first()

    m Then "it is that session: address, both tokens and when the access token runs out"
    assertEquals(session(3, expiresAt = 1_765_000_000_000), read)
  }

  @Test
  fun `Both tokens are in one value, and neither is there in the clear`() = coScenario { scope ->
    m Given "a store with a session"
    val data = dataStore(scope)
    EncryptedSessionStore(data, cipher).write(session(3))

    m When "what is on disk is looked at"
    val stored = data.data.first().asMap()

    m Then "it is one value, which shows no token and no address"
    assertEquals(1, stored.size)
    val value = stored.values.single().toString()
    assertFalse(value.contains("access-3"), value)
    assertFalse(value.contains("refresh-3"), value)
    assertFalse(value.contains("someone@example.com"), value)
  }

  @Test
  fun `A newer session replaces the older one`() = coScenario { scope ->
    m Given "a store with a session"
    val store = EncryptedSessionStore(dataStore(scope), cipher)
    store.write(session(1))

    m When "a renewed one is written"
    store.write(session(2))

    m Then "the renewed one is what is read"
    assertEquals(session(2), store.session.first())
  }

  @Test
  fun `Clearing leaves nothing`() = coScenario { scope ->
    m Given "a store with a session"
    val data = dataStore(scope)
    val store = EncryptedSessionStore(data, cipher)
    store.write(session(1))

    m When "it is cleared"
    store.clear()

    m Then "there is no session, and nothing on disk"
    assertNull(store.session.first())
    assertEquals(emptyMap<Preferences.Key<*>, Any>(), data.data.first().asMap())
  }

  @Test
  fun `A value that cannot be opened is no session`() = coScenario { scope ->
    m Given "a session sealed with a key this device no longer has"
    val data = dataStore(scope)
    EncryptedSessionStore(data, cipher).write(session(1))
    val otherKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    val store = EncryptedSessionStore(data, AesGcmSessionCipher(key = { otherKey }))

    m When "the session is read"
    val session = store.session.first()

    m Then "there is none, and nothing fails"
    assertNull(session)
  }

  @Test
  fun `A value that opens to something else is no session`() = coScenario { scope ->
    m Given "a stored value that opens to text that is not a session"
    val data = dataStore(scope)
    val garbled = object : SessionCipher {
      override fun seal(plain: ByteArray) = plain
      override fun open(sealed: ByteArray) = """{"email":"a@b.c"}""".toByteArray()
    }
    val store = EncryptedSessionStore(data, garbled)
    store.write(session(1))

    m When "the session is read"
    val session = store.session.first()

    m Then "there is none, and nothing fails"
    assertNull(session)
  }
}
