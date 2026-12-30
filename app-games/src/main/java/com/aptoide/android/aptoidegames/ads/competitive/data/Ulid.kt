package com.aptoide.android.aptoidegames.ads.competitive.data

import java.math.BigInteger
import java.security.SecureRandom

private const val DIGITS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
private const val LENGTH = 26
private const val RANDOM_BYTES = 10
private val random = SecureRandom()

/** An id for a batch sent [now]. The live-ops server takes ULIDs, and refuses a UUID. */
internal fun newUlid(now: Long): String =
  ulid(now, ByteArray(RANDOM_BYTES).also(random::nextBytes))

/** 48 bits of [time] in milliseconds and 80 of [noise], five to a digit, as a ULID is. */
internal fun ulid(time: Long, noise: ByteArray): String {
  val bits = BigInteger.valueOf(time).shiftLeft(noise.size * Byte.SIZE_BITS)
    .or(BigInteger(1, noise))
  return String(
    CharArray(LENGTH) { DIGITS[bits.shiftRight((LENGTH - 1 - it) * 5).toInt() and 31] }
  )
}
