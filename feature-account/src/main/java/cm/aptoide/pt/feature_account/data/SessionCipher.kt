package cm.aptoide.pt.feature_account.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals what is written to disk, and opens it again. */
interface SessionCipher {
  fun seal(plain: ByteArray): ByteArray

  /** What [sealed] holds, or null when it cannot be opened. */
  fun open(sealed: ByteArray): ByteArray?
}

/**
 * AES-GCM with the [key] it is given. A sealed value is the length of the nonce, the nonce
 * the cipher chose, then what it wrote: all that is needed to open it, bar the key.
 *
 * Nothing that goes wrong on opening is told apart: a changed value, another key and a
 * keystore that fails all read as nothing to open.
 *
 * A key that fails to seal is replaced by [freshKey], once. A keystore can keep a key it can
 * no longer use, and nobody could sign in on that device while it stayed. What the old key
 * sealed is lost with it, which costs nothing: a key that does not seal does not open.
 * Failing to open is never a reason to replace the key, since that would lose a session over
 * one bad read.
 */
class AesGcmSessionCipher(
  private val key: () -> SecretKey,
  private val freshKey: () -> SecretKey = key,
) : SessionCipher {

  override fun seal(plain: ByteArray): ByteArray = try {
    seal(plain, key)
  } catch (e: Exception) {
    seal(plain, freshKey)
  }

  private fun seal(plain: ByteArray, key: () -> SecretKey): ByteArray {
    val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
    val nonce = cipher.iv
    return byteArrayOf(nonce.size.toByte()) + nonce + cipher.doFinal(plain)
  }

  override fun open(sealed: ByteArray): ByteArray? = runCatching {
    val nonceSize = sealed[0].toInt()
    val nonce = sealed.copyOfRange(1, 1 + nonceSize)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, nonce))
    cipher.doFinal(sealed, 1 + nonceSize, sealed.size - 1 - nonceSize)
  }.getOrNull()

  private companion object {
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val TAG_BITS = 128
  }
}

/**
 * The key sessions are sealed with: made in the Android Keystore on first use, where it
 * stays. It cannot be read out, is not backed up and does not move to another device.
 */
object KeystoreSessionKey {

  private const val KEYSTORE = "AndroidKeyStore"
  private const val ALIAS = "aptoide_account_session"

  @Synchronized
  fun get(): SecretKey = (keyStore().getKey(ALIAS, null) as? SecretKey) ?: create()

  /** Throws the key away and makes another: for a key the keystore holds but cannot use. */
  @Synchronized
  fun fresh(): SecretKey {
    keyStore().deleteEntry(ALIAS)
    return create()
  }

  private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

  private fun create(): SecretKey {
    val spec = KeyGenParameterSpec.Builder(
      ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
      .apply { init(spec) }
      .generateKey()
  }
}
