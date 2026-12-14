package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * How a session is sealed before it is written, with a key made here: on a device the key
 * lives in the Android Keystore, which a unit test does not have.
 */
internal class AesGcmSessionCipherTest {

  private fun key(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

  private val plain = "access-1 and refresh-1".toByteArray()

  @Test
  fun `What is sealed opens to what it was`() = scenario {
    m Given "a cipher"
    val cipher = AesGcmSessionCipher(key = key().let { { it } })

    m When "a value is sealed and opened"
    val opened = cipher.open(cipher.seal(plain))

    m Then "it is the value"
    assertArrayEquals(plain, opened)
  }

  @Test
  fun `What is sealed does not show what it holds, and is never twice the same`() = scenario {
    m Given "a cipher"
    val cipher = AesGcmSessionCipher(key = key().let { { it } })

    m When "the same value is sealed twice"
    val first = cipher.seal(plain)
    val second = cipher.seal(plain)

    m Then "neither holds the value in the clear, and they differ"
    assertFalse(String(first, Charsets.ISO_8859_1).contains("access-1"))
    assertFalse(first.contentEquals(second))
  }

  @Test
  fun `A value that was changed does not open`() = scenario {
    m Given "a sealed value with one byte flipped"
    val cipher = AesGcmSessionCipher(key = key().let { { it } })
    val sealed = cipher.seal(plain).also { it[it.lastIndex] = (it.last() + 1).toByte() }

    m When "it is opened"
    val opened = cipher.open(sealed)

    m Then "there is nothing to read"
    assertNull(opened)
  }

  @Test
  fun `A value sealed with another key does not open`() = scenario {
    m Given "a value sealed with a key that is gone, as after a restore to another device"
    val sealed = AesGcmSessionCipher(key = key().let { { it } }).seal(plain)

    m When "it is opened with the key of this device"
    val opened = AesGcmSessionCipher(key = key().let { { it } }).open(sealed)

    m Then "there is nothing to read"
    assertNull(opened)
  }

  @Test
  fun `What is too short to be a sealed value does not open`() = scenario {
    m Given "a few bytes and no bytes"
    val cipher = AesGcmSessionCipher(key = key().let { { it } })

    m When "each is opened"
    val opened = listOf(cipher.open(byteArrayOf(1, 2, 3)), cipher.open(byteArrayOf()))

    m Then "there is nothing to read, and nothing fails"
    assertNull(opened[0])
    assertNull(opened[1])
  }

  @Test
  fun `A key that stopped working is replaced, and what is sealed opens with the new one`() =
    scenario {
      m Given "a keystore whose key fails, and that can make another"
      val good = key()
      var current: () -> SecretKey = { error("key permanently invalidated") }
      var replaced = 0
      val cipher = AesGcmSessionCipher(
        key = { current() },
        freshKey = {
          replaced++
          good.also { current = { good } }
        },
      )

      m When "a value is sealed, and then opened"
      val opened = cipher.open(cipher.seal(plain))

      // Without it nobody could sign in on that device again: every session would fail to
      // be written, for as long as the broken key stayed
      m Then "the key was replaced once, and the value opens"
      assertEquals(1, replaced)
      assertArrayEquals(plain, opened)
    }

  @Test
  fun `A key that works is never replaced`() = scenario {
    m Given "a keystore whose key works"
    var replaced = 0
    val good = key()
    val cipher = AesGcmSessionCipher(key = { good }, freshKey = { replaced++; key() })

    m When "values are sealed and opened"
    cipher.open(cipher.seal(plain))
    cipher.open(byteArrayOf(1, 2, 3))

    // Replacing it loses the session it sealed: a value that does not open is no reason
    m Then "the key is left alone, even after a value that did not open"
    assertEquals(0, replaced)
  }

  @Test
  fun `A key that cannot be had opens nothing`() = scenario {
    m Given "a sealed value, and a keystore that fails"
    val sealed = AesGcmSessionCipher(key = key().let { { it } }).seal(plain)
    val broken = AesGcmSessionCipher(key = { error("keystore unavailable") })

    m When "it is opened"
    val opened = broken.open(sealed)

    m Then "there is nothing to read, and nothing fails"
    assertNull(opened)
  }
}
