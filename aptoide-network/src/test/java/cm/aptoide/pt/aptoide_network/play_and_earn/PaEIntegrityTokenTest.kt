package cm.aptoide.pt.aptoide_network.play_and_earn

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-961: a Play Integrity token never goes to a log.
internal class PaEIntegrityTokenTest {

  @Test
  fun `A token prints without its value`() = scenario {
    m Given "a token and the app's package"
    val token = PaEIntegrityToken(token = "token-secret", packageName = "cm.aptoide.pt")

    m When "it is printed"
    val printed = token.toString()

    m Then "only the package shows"
    assertEquals("PaEIntegrityToken(token=<redacted>, packageName=cm.aptoide.pt)", printed)
  }
}
