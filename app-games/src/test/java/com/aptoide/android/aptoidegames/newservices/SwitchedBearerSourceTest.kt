package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.BearerSource
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The token of the session, which is there only while the config has the account on. */
@ExperimentalCoroutinesApi
internal class SwitchedBearerSourceTest {

  private class Session : BearerSource {
    val asked = mutableListOf<String>()

    override suspend fun token(): String {
      asked += "token"
      return "access-1"
    }

    override suspend fun renewed(rejected: String): String {
      asked += "renewed:$rejected"
      return "access-2"
    }
  }

  private class World(account: Boolean?) {
    val session = Session()
    var opened = 0
    val source = SwitchedBearerSource(
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean) =
            account.takeIf { key == "v1_account" } ?: default
        },
        forced = null,
      ),
      session = {
        opened++
        session
      },
    )
  }

  @Test
  fun `With the account on, the token is the one of the session`() = coScenario {
    m Given "a config that turns the account on"
    val world = World(account = true)

    m When "a token is asked for, and then a renewal"
    val token = world.source.token()
    val renewed = world.source.renewed(rejected = "access-1")

    m Then "both come from the session"
    assertEquals("access-1", token)
    assertEquals("access-2", renewed)
    assertEquals(listOf("token", "renewed:access-1"), world.session.asked)
  }

  @Test
  fun `With the account off there is no token, and the session is not opened`() = coScenario {
    m Given "a config that turns the account off, on a device that signed in before"
    val world = World(account = false)

    m When "a token is asked for, and then a renewal"
    val token = world.source.token()
    val renewed = world.source.renewed(rejected = "access-1")

    // Off means that nothing of the account happens: no request carries a token, none is
    // renewed, and what is stored is neither read nor touched until the key is back on
    m Then "there is none, and the stored session was never reached"
    assertNull(token)
    assertNull(renewed)
    assertEquals(0, world.opened)
  }

  @Test
  fun `With no word from the config the account is off`() = coScenario {
    m Given "a config that says nothing of the account"
    val world = World(account = null)

    m When "a token is asked for"
    val token = world.source.token()

    m Then "there is none, and the stored session was never reached"
    assertNull(token)
    assertEquals(0, world.opened)
  }
}
