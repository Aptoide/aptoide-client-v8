package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

// AND-961: the backend computes the same hashes; these pin the exact formulas.
internal class PaEIntegrityRequestHashTest {

  @Test
  fun `The session hash is the SHA-256 of pae-session, the wallet and the game`() = scenario {
    m Given "a wallet in mixed case and a game"
    val wallet = WALLET

    m When "the session hash is computed"
    val hash = sessionRequestHash(wallet, "com.example.game")

    m Then "it is the lower-case hex SHA-256 of pae-session:<wallet lower-cased>:<game>"
    assertEquals("ff990e6aaec83b709cce919111df66d4a8576c89b473a10d7230072b121b6266", hash)
  }

  @Test
  fun `The redeem hash is the SHA-256 of pae-redeem, the wallet and the request id`() =
    scenario {
      m Given "a wallet in mixed case and a redeem's request id"
      val requestId = "0b6c3e5e-2f7a-4c55-9d3e-2a1f4b8c9d10"

      m When "the redeem hash is computed"
      val hash = redeemRequestHash(WALLET, requestId)

      m Then "it is the lower-case hex SHA-256 of pae-redeem:<wallet lower-cased>:<id>"
      assertEquals("e5bf90fdb1b00d0b305ea61fcc2bf69638c3419a759895ad0e8c439ca8a0dd44", hash)
    }

  @Test
  fun `The bonus hash is the SHA-256 of pae-bonus and the wallet`() = scenario {
    m Given "a wallet in mixed case"
    val wallet = WALLET

    m When "the sign-in bonus hash is computed"
    val hash = bonusRequestHash(wallet)

    m Then "it is the lower-case hex SHA-256 of pae-bonus:<wallet lower-cased>"
    assertEquals("0b8575e7b36a6e6994d915822a4a71135f874ab90522a16f866ba08d389f09f4", hash)
  }

  @Test
  fun `The wallet's case does not change the hashes`() = scenario {
    m Given "the same wallet in mixed and in lower case"
    val lower = WALLET.lowercase()

    m When "the three hashes are computed for each"
    val mixed = listOf(
      sessionRequestHash(WALLET, "g"), redeemRequestHash(WALLET, "r"), bonusRequestHash(WALLET)
    )
    val lowered = listOf(
      sessionRequestHash(lower, "g"), redeemRequestHash(lower, "r"), bonusRequestHash(lower)
    )

    m Then "they are the same"
    assertEquals(mixed, lowered)
  }

  @Test
  fun `Another game or request id gives another hash`() = scenario {
    m Given "one wallet"
    val wallet = WALLET

    m When "hashes are computed for two games and two request ids"
    val games = sessionRequestHash(wallet, "game.a") to sessionRequestHash(wallet, "game.b")
    val redeems = redeemRequestHash(wallet, "id-1") to redeemRequestHash(wallet, "id-2")

    m Then "each differs, and a session hash is never a redeem hash"
    assertNotEquals(games.first, games.second)
    assertNotEquals(redeems.first, redeems.second)
    assertNotEquals(sessionRequestHash(wallet, "x"), redeemRequestHash(wallet, "x"))
  }

  private companion object {
    const val WALLET = "0xAbCdEf0123456789abcdef0123456789ABCDEF01"
  }
}
