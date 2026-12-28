package com.aptoide.android.aptoidegames.feature_flags

import com.aptoide.android.aptoidegames.newservices.Surface
import org.json.JSONArray
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.kxml2.io.KXmlParser
import java.io.File
import java.io.StringReader

class FeatureFlagsDefaultsXmlTest {

  @Test
  fun `The shipped defaults file yields the values the code falls back to`() {
    val xml = File(System.getProperty("user.dir"), "src/main/res/xml/remote_config_defaults.xml")
      .readText()

    val defaults = parse(xml)

    assertEquals("false", defaults.getString("show_play_and_earn"))
    assertEquals("30", defaults.getString("appopen_cap_window_minutes"))
    assertEquals("2", defaults.getString("home_native_position"))
    // JSON-valued defaults stay as the JSON text the flags domain parses on read
    assertEquals("US", JSONArray(defaults.getString("appopen_excluded_geos")).getString(0))
    assertEquals(135588859, JSONObject(defaults.getString("pixelblast_app")).getInt("size"))
  }

  @Test
  fun `The Play & Earn revamp switches ship with their safe values`() {
    val xml = File(System.getProperty("user.dir"), "src/main/res/xml/remote_config_defaults.xml")
      .readText()

    val defaults = parse(xml)

    // AND-1003: History stays off until its package passes acceptance; the bottom bar item is on
    // with the hub (AND-1011); the four install states are on; the waits are the plan's 24 hours
    // and 60 minutes.
    assertEquals("true", defaults.getString("pae_rewards_nav_enabled"))
    assertEquals("true", defaults.getString("pae_install_states_enabled"))
    assertEquals("24", defaults.getString("pae_confirm_wait_hours"))
    assertEquals("60", defaults.getString("pae_confirm_grace_minutes"))
    assertEquals("false", defaults.getString("pae_history_enabled"))
  }

  @Test
  fun `Every surface of the new services ships off`() {
    val xml = File(System.getProperty("user.dir"), "src/main/res/xml/remote_config_defaults.xml")
      .readText()

    val defaults = parse(xml)

    // APT-370: a session with no config (a first launch offline, a config saved before the keys
    // existed) reads what ships here, and the rollout decides who reads the new services
    val shipped = Surface.entries.associate { it.key to defaults.optString(it.key, "missing") }
    assertEquals(Surface.entries.associate { it.key to "false" }, shipped)
  }

  @Test
  fun `Entries without a key or a value are skipped`() {
    val defaults = parse(
      """
      <defaultsMap>
        <entry><key>kept</key><value>1</value></entry>
        <entry><key>no_value</key></entry>
        <entry><value>orphan</value></entry>
        <entry><key>empty</key><value></value></entry>
      </defaultsMap>
      """.trimIndent()
    )

    assertEquals("1", defaults.getString("kept"))
    assertFalse(defaults.has("no_value"))
    assertEquals(1, defaults.length())
  }

  private fun parse(xml: String): JSONObject =
    parseFeatureFlagsDefaults(KXmlParser().apply { setInput(StringReader(xml)) })
}
