package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.campaigns.domain.PaEMmpPlatform
import cm.aptoide.pt.test.gherkin.coScenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

internal class PaEMmpClickSenderTest {

  private class FakeClickClient(
    private val outcome: PaEMmpClickOutcome = PaEMmpClickOutcome.OK,
  ) : PaEMmpClickClient {
    val knocked = mutableListOf<String>()
    override suspend fun call(url: String): PaEMmpClickOutcome {
      knocked += url
      return outcome
    }
  }

  private class FakeUrlSource(private val template: PaEMmpClickTemplate?) : PaEMmpClickUrlSource {
    override suspend fun clickTemplate(packageName: String) = template
  }

  private val template = PaEMmpClickTemplate(
    url = "https://app.appsflyer.com/x?pid=aptoide_int&clickid={transaction_id}" +
      "&advertising_id={google_aid}&af_c_id={offer_id}",
    campaignId = "campaign-7",
    mmp = PaEMmpPlatform.APPSFLYER,
  )

  private fun sender(
    repository: PaEMmpClickClient,
    template: PaEMmpClickTemplate? = this.template,
    wallet: String? = "0xAbC123",
  ) = PaEMmpClickSender(
    urlSource = FakeUrlSource(template),
    clickClient = repository,
    walletAddress = { wallet },
    advertisingId = { "gaid-1" },
  )

  @Test
  fun `Sends the built click URL once`() = coScenario {
    m Given "a signed-in user and a click template for the game"
    val repository = FakeClickClient()

    m When "the click is sent"
    sender(repository).sendNow("com.game", clickId = "click-1")

    m Then "the filled-in URL, with the install's click id, is called once"
    assertEquals(
      listOf(
        "https://app.appsflyer.com/x?pid=aptoide_int&clickid=click-1" +
          "&advertising_id=gaid-1&af_c_id=campaign-7&af_sub1=0xAbC123"
      ),
      repository.knocked
    )
  }

  @ParameterizedTest(name = "wallet \"{0}\"")
  @NullSource
  @ValueSource(strings = ["", " "])
  fun `Sends nothing without a wallet`(wallet: String?) = coScenario {
    m Given "no wallet address"
    val repository = FakeClickClient()

    m When "the click is sent"
    sender(repository, wallet = wallet).sendNow("com.game", clickId = "click-1")

    m Then "nothing is called"
    assertTrue(repository.knocked.isEmpty())
  }

  @Test
  fun `Sends nothing without a click template`() = coScenario {
    m Given "a game with no MMP click link"
    val repository = FakeClickClient()

    m When "the click is sent"
    sender(repository, template = null).sendNow("com.game", clickId = "click-1")

    m Then "nothing is called"
    assertTrue(repository.knocked.isEmpty())
  }

  @Test
  fun `An Adjust template gets the wallet in label`() = coScenario {
    m Given "a signed-in user and an Adjust click template for the game"
    val repository = FakeClickClient()
    val adjust = PaEMmpClickTemplate(
      url = "https://app.adjust.com/abc123?click_id={click_id}&gps_adid={gps_adid}",
      campaignId = "campaign-7",
      mmp = PaEMmpPlatform.ADJUST,
    )

    m When "the click is sent"
    sender(repository, template = adjust).sendNow("com.game", clickId = "click-1")

    m Then "the URL carries the wallet as label, with no af_sub1"
    assertEquals(
      listOf("https://app.adjust.com/abc123?click_id=click-1&gps_adid=gaid-1&label=0xAbC123"),
      repository.knocked
    )
  }

  // AND-1000: what became of the click is told, so a click that never reached the MMP shows.

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEMmpClickOutcome::class, names = ["OK", "HTTP_ERROR", "NETWORK_ERROR"])
  fun `A sent click answers what the MMP call came to`(outcome: PaEMmpClickOutcome) =
    coScenario {
      m Given "a signed-in user, a click template, and an MMP call that ends as given"
      val client = FakeClickClient(outcome)

      m When "the click is sent"
      val result = sender(client).sendNow("com.game", clickId = "click-1")

      m Then "that outcome is the answer, after one call"
      assertEquals(outcome, result)
      assertEquals(1, client.knocked.size)
    }

  @Test
  fun `No wallet answers NO_WALLET`() = coScenario {
    m Given "no wallet address"
    val client = FakeClickClient()

    m When "the click is sent"
    val result = sender(client, wallet = null).sendNow("com.game", clickId = "click-1")

    m Then "the answer says so"
    assertEquals(PaEMmpClickOutcome.NO_WALLET, result)
  }

  @Test
  fun `No click template answers NO_LINK`() = coScenario {
    m Given "a game with no MMP click link"
    val client = FakeClickClient()

    m When "the click is sent"
    val result = sender(client, template = null).sendNow("com.game", clickId = "click-1")

    m Then "the answer says so"
    assertEquals(PaEMmpClickOutcome.NO_LINK, result)
  }

  @Test
  fun `A link that cannot be sent safely answers BAD_LINK`() = coScenario {
    m Given "a click template over plain http"
    val client = FakeClickClient()
    val unsafe = template.copy(url = "http://app.appsflyer.com/x?clickid={transaction_id}")

    m When "the click is sent"
    val result = sender(client, template = unsafe).sendNow("com.game", clickId = "click-1")

    m Then "nothing is called, and the answer says so"
    assertEquals(PaEMmpClickOutcome.BAD_LINK, result)
    assertTrue(client.knocked.isEmpty())
  }
}
