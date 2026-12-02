package cm.aptoide.pt.play_and_earn.exchange.data

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.play_and_earn.exchange.data.model.ExchangeRateJson
import cm.aptoide.pt.play_and_earn.exchange.data.model.ExchangeResponseJson
import cm.aptoide.pt.play_and_earn.exchange.data.model.ExchangeUnitsRequestJson
import cm.aptoide.pt.play_and_earn.exchange.domain.RedeemType
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-952: the redeem carries the id that lets the backend answer a repeated request once.
internal class DefaultExchangeRepositoryTest {

  private class RecordingExchangeApi : ExchangeApi {
    val requests = mutableListOf<ExchangeUnitsRequestJson>()
    var failure: Throwable? = null

    override suspend fun exchangeUnitsV2(request: ExchangeUnitsRequestJson): ExchangeResponseJson {
      requests += request
      failure?.let { throw it }
      return ExchangeResponseJson(detail = null, status = null, transactionId = "tx-1")
    }

    override suspend fun getExchangeRate(countryCode: String): ExchangeRateJson =
      throw UnsupportedOperationException()
  }

  private val api = RecordingExchangeApi()
  private val repository = DefaultExchangeRepository(api, Dispatchers.Unconfined)

  @Test
  fun `The redeem request carries its request id`() = coScenario {
    m Given "a redeem with its own request id"
    val requestId = "0b6c3e5e-2f7a-4c55-9d3e-2a1f4b8c9d10"

    m When "the units are exchanged"
    val result = repository.exchangeUnits(
      "user@example.com",
      RedeemType.ROBLOX_ROBUX,
      requestId,
      integrity = null,
    )

    m Then "the API gets the id with the email and the type"
    assertTrue(result.isSuccess)
    assertEquals(
      listOf(
        ExchangeUnitsRequestJson("user@example.com", RedeemType.ROBLOX_ROBUX, requestId, null, null)
      ),
      api.requests
    )
  }

  @Test
  fun `The request id is sent as request_id`() = coScenario {
    m Given "a redeem request"
    val request = ExchangeUnitsRequestJson(
      "user@example.com",
      RedeemType.FREE_FIRE_DIAMOND,
      "id-1",
      integrityToken = null,
      integrityPackage = null,
    )

    m When "it is written as JSON"
    val json = Gson().toJson(request)

    m Then "the id is under the key the backend reads, and no integrity field is written"
    assertEquals(
      """{"email":"user@example.com","redeem_type":"FREE_FIRE_DIAMOND","request_id":"id-1"}""",
      json
    )
  }

  @Test
  fun `The redeem request carries its integrity token and the app's package`() = coScenario {
    m Given "a Play Integrity token for the redeem"
    val integrity = PaEIntegrityToken(token = "token-1", packageName = "cm.aptoide.pt.dev")

    m When "the units are exchanged with it"
    repository.exchangeUnits("user@example.com", RedeemType.ROBLOX_ROBUX, "id-1", integrity)

    m Then "the API gets the token and the package with the redeem"
    assertEquals(
      listOf(
        ExchangeUnitsRequestJson(
          "user@example.com",
          RedeemType.ROBLOX_ROBUX,
          "id-1",
          integrityToken = "token-1",
          integrityPackage = "cm.aptoide.pt.dev",
        )
      ),
      api.requests
    )
  }

  @Test
  fun `The token and the package are written as integrity_token and integrity_package`() =
    coScenario {
      m Given "a redeem body with a token"
      val request = ExchangeUnitsRequestJson(
        "user@example.com",
        RedeemType.ROBLOX_ROBUX,
        "id-1",
        integrityToken = "token-1",
        integrityPackage = "cm.aptoide.pt",
      )

      m When "it is written as JSON"
      val json = Gson().toJson(request)

      m Then "both fields are under the keys the backend reads"
      assertEquals(
        """{"email":"user@example.com","redeem_type":"ROBLOX_ROBUX","request_id":"id-1",""" +
          """"integrity_token":"token-1","integrity_package":"cm.aptoide.pt"}""",
        json
      )
    }

  @Test
  fun `A redeem body never prints its token or the e-mail`() = coScenario {
    m Given "a redeem body with a token"
    val body = ExchangeUnitsRequestJson(
      "user@example.com",
      RedeemType.ROBLOX_ROBUX,
      "id-1",
      integrityToken = "token-secret",
      integrityPackage = "cm.aptoide.pt",
    )

    m When "it is printed, as a log line would"
    val printed = body.toString()

    m Then "neither the token nor the e-mail is in it; the type, id and package are"
    assertFalse("token-secret" in printed, printed)
    assertFalse("user@example.com" in printed, printed)
    assertTrue("ROBLOX_ROBUX" in printed && "id-1" in printed && "cm.aptoide.pt" in printed)
  }

  @Test
  fun `A cancelled redeem stays cancelled`() = coScenario {
    m Given "the redeem's coroutine being cancelled during the call"
    api.failure = CancellationException("screen left")

    m When "the units are exchanged"
    val thrown = runCatching {
      repository.exchangeUnits("user@example.com", RedeemType.ROBLOX_ROBUX, "id-1", null)
    }.exceptionOrNull()

    m Then "the cancellation goes up instead of becoming a failed redeem"
    assertTrue(thrown is CancellationException)
  }
}
