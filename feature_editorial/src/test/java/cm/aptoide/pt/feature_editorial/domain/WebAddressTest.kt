package cm.aptoide.pt.feature_editorial.domain

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.ThrowingSupplier
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

// What an article may open or load: an address of the web, on a host that is plain to see.
internal class WebAddressTest {

  @ParameterizedTest(name = "\"{0}\" is an address of the web")
  @ValueSource(
    strings = [
      "https://aptoide.com",
      "https://aptoide.com/app/com.epicgames.fortnite",
      "http://a.test/x?y=1&z=a@b#c",
      "HTTPS://A.test/x",
      "https://pool.img.aptoide.com:8443/a/b.png",
      "https://a.test?x=1",
      "https://a.test/path_(with)_brackets",
    ]
  )
  fun `An address of the web is taken as written`(address: String) = scenario {
    m Given "an address of the web"
    m When "it is checked, with spaces around it"
    val checked = "  $address ".asWebAddress()

    m Then "it is that address, without the spaces"
    assertEquals(address, checked)
  }

  @ParameterizedTest(name = "\"{0}\" is not")
  @ValueSource(
    strings = [
      "javascript:alert(1)",
      "intent://x#Intent;scheme=file;end",
      "file:///data/data/x.png",
      "content://media/1",
      "android.resource://a.b/1",
      "data:image/png;base64,AAAA",
      "market://details?id=a.b",
      "//host.test/path",
      "/relative",
      "aptoide.com",
      "https://",
      "https:///path",
      "https://a.test/a b",
      "",
      " ",
    ]
  )
  fun `Anything else is no address`(address: String) = scenario {
    m Given "an address that is not of the web, or is not whole"
    m When "it is checked"
    val checked = address.asWebAddress()

    m Then "there is none"
    assertNull(checked)
  }

  @ParameterizedTest(name = "\"{0}\" hides where it leads")
  @ValueSource(
    strings = [
      "https://aptoide.com@evil.test/x",
      "https://aptoide.com:pw@evil.test",
      "https://evil.test\\@aptoide.com/x",
      "https://evil.test\\aptoide.com",
      "https://a.test/x\u0000y",
      "https://a\u0007.test/",
      "https://a.test/x\u2028y",
    ]
  )
  fun `An address that hides its host is no address`(address: String) = scenario {
    // What is shown of a link is its label. An address made to look like another host's
    // is not one an article should lead to
    m Given "an address with a name before its host, a backslash in it or an unseen character"
    m When "it is checked"
    val checked = address.asWebAddress()

    m Then "there is none"
    assertNull(checked)
  }

  @Test
  fun `A missing address is none`() = scenario {
    m Given "no address"
    m When "it is checked"
    val checked = (null as String?).asWebAddress()

    m Then "there is none"
    assertNull(checked)
  }

  @Test
  fun `A long address that is not one is told so at once`() = scenario {
    m Given "a very long host with a space near its end"
    val address = "https://" + "a".repeat(200_000) + " b"

    m When "it is checked"
    val checked = assertTimeoutPreemptively(
      Duration.ofSeconds(2),
      ThrowingSupplier { address.asWebAddress() },
    )

    m Then "there is none, without the check taking its time"
    assertNull(checked)
  }
}
