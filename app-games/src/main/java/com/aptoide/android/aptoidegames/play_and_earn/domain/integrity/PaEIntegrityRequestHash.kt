package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import java.security.MessageDigest
import java.util.Locale

/*
 * The Play Integrity `requestHash` of each request a token goes with (AND-961). Google puts it in
 * the token, and the backend computes the same one from the request it receives: a token only
 * counts for the request it was asked for. The formulas live here and nowhere else.
 */

/** For a session start: SHA-256 of `pae-session:<wallet, lower case>:<game package>`. */
fun sessionRequestHash(walletAddress: String, packageName: String): String =
  sha256Hex("pae-session:${walletAddress.lowercase(Locale.ROOT)}:$packageName")

/** For a redeem: SHA-256 of `pae-redeem:<wallet, lower case>:<request id>`. */
fun redeemRequestHash(walletAddress: String, requestId: String): String =
  sha256Hex("pae-redeem:${walletAddress.lowercase(Locale.ROOT)}:$requestId")

/** For the sign-in bonus claim: SHA-256 of `pae-bonus:<wallet, lower case>`. */
fun bonusRequestHash(walletAddress: String): String =
  sha256Hex("pae-bonus:${walletAddress.lowercase(Locale.ROOT)}")

/** Lower-case hex: 64 characters, well under Google's 500. */
private fun sha256Hex(text: String): String =
  MessageDigest.getInstance("SHA-256")
    .digest(text.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
