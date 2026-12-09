package cm.aptoide.pt.test.fakes

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

internal class NotFakedTest {

  private interface Api {
    fun used(): String
    fun unused(value: Int): String
  }

  private class FakeApi : Api by notFaked() {
    override fun used() = "faked"
  }

  @Test
  fun `A fake answers what it overrides`() = scenario {
    m Given "a fake that overrides one method of its interface"
    val fake = FakeApi()

    m When "that method is called"
    val answer = fake.used()

    m Then "the fake answers"
    assertEquals("faked", answer)
  }

  @Test
  fun `A method the fake does not override fails, naming itself`() = scenario {
    m Given "a fake that overrides one method of its interface"
    val fake = FakeApi()

    m When "another method is called"
    val failure = assertThrows(IllegalStateException::class.java) { fake.unused(1) }

    m Then "the failure names the interface and the method, so the test says what to fake"
    assertEquals("Api.unused is not faked", failure.message)
  }

  @Test
  fun `What is not faked can still be printed and compared`() = scenario {
    m Given "an interface with nothing faked"
    val notFaked = notFaked<Api>()

    m When "it is printed, hashed and compared, as failure messages and collections do"
    val printed = notFaked.toString()
    val same = notFaked == notFaked
    val inSet = setOf(notFaked).contains(notFaked)

    m Then "none of that fails"
    assertEquals("notFaked<Api>", printed)
    assertEquals(true, same)
    assertEquals(true, inSet)
  }
}
