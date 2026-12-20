package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource

internal class PaEMmpClickUrlBuilderTest {

  private val baseUrl = "https://aptoide-mmp.aptoide.com/api/v1/"

  private val params = PaEMmpClickParams(
    packageName = "com.game",
    oemId = "oem-1",
    guestUid = "guest-1",
    campaignId = "23",
    campaignName = "Autumn launch",
    clickId = "click-1",
    advertisingId = "38400000-8cf0-11bd-b23e-10b96e40000d",
    position = 2,
  )

  private val withoutOptionals = "https://aptoide-mmp.aptoide.com/api/v1/download" +
    "?package_name=com.game&oemid=oem-1" +
    "&utm_source=aptoide&utm_medium=play-earn&utm_content=home-rewards" +
    "&aclid=click-1&pae_campaign_id=23"

  @Test
  fun `Builds Aptoide-MMP's download call with every value`() = scenario {
    m Given "a Play & Earn install with every value known"
    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, params)

    m Then "it is the download call, with the click id, the campaign and the advertising id"
    assertEquals(
      "https://aptoide-mmp.aptoide.com/api/v1/download" +
        "?package_name=com.game&oemid=oem-1&guest_uid=guest-1" +
        "&utm_source=aptoide&utm_medium=play-earn&utm_content=home-rewards" +
        "&utm_campaign=Autumn%20launch&utm_term=2" +
        "&aclid=click-1&pae_campaign_id=23" +
        "&advertising_id=38400000-8cf0-11bd-b23e-10b96e40000d",
      url
    )
  }

  @Test
  fun `Carries no wallet`() = scenario {
    m Given "a Play & Earn install"
    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, params)!!

    m Then "the wallet's old parameters are not in it: the click id names the user"
    assertFalse(url.contains("af_sub1") || url.contains("label="))
  }

  @Test
  fun `Leaves out what is not known`() = scenario {
    m Given "no guest, a campaign with no name, no position and no advertising id"
    val bare = params.copy(
      guestUid = null,
      campaignName = null,
      position = null,
      advertisingId = null,
    )

    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, bare)

    m Then "those parameters are left out, never sent empty"
    assertEquals(withoutOptionals, url)
  }

  @ParameterizedTest(name = "advertising id \"{0}\"")
  @NullSource
  @ValueSource(strings = ["", " ", "00000000-0000-0000-0000-000000000000", "----"])
  fun `Leaves out a missing or reset advertising id`(advertisingId: String?) = scenario {
    m Given "a user without a usable advertising id"
    val bare = params.copy(
      guestUid = null,
      campaignName = null,
      position = null,
      advertisingId = advertisingId,
    )

    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, bare)

    m Then "advertising_id is not sent"
    assertEquals(withoutOptionals, url)
  }

  @ParameterizedTest(name = "blank \"{0}\"")
  @ValueSource(strings = ["", "  "])
  fun `Leaves out blank values`(blank: String) = scenario {
    m Given "a blank guest and a blank campaign name"
    val bare = params.copy(
      guestUid = blank,
      campaignName = blank,
      position = null,
      advertisingId = null,
    )

    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, bare)

    m Then "they are left out"
    assertEquals(withoutOptionals, url)
  }

  @Test
  fun `Encodes the values`() = scenario {
    m Given "a campaign name with characters a URL can't carry as they are"
    val odd = params.copy(campaignName = "50% off & more?", guestUid = null, position = null)

    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, odd)!!

    m Then "the name can't add or break a parameter"
    assertEquals(
      "50%25%20off%20%26%20more%3F",
      url.substringAfter("utm_campaign=").substringBefore("&")
    )
  }

  @Test
  fun `Accepts a base without its trailing slash`() = scenario {
    m Given "the base URL without the last slash"
    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build("https://aptoide-mmp.aptoide.com/api/v1", params)!!

    m Then "the path is still the download call"
    assertEquals("https://aptoide-mmp.aptoide.com/api/v1/download", url.substringBefore("?"))
  }

  @ParameterizedTest(name = "base \"{0}\"")
  @ValueSource(strings = ["http://aptoide-mmp.aptoide.com/api/v1/", "aptoide-mmp.aptoide.com", ""])
  fun `Builds nothing over anything but https`(base: String) = scenario {
    m Given "a base URL that is not https"
    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(base, params)

    m Then "there is none: the call carries the click id and the advertising id"
    assertNull(url)
  }

  @Test
  fun `The first card's position is sent, a negative one is not`() = scenario {
    m Given "an install from the first card, and one with a position that is none"
    m When "the click URLs are built"
    val first = PaEMmpClickUrlBuilder.build(baseUrl, params.copy(position = 0))!!
    val none = PaEMmpClickUrlBuilder.build(baseUrl, params.copy(position = -1))!!

    m Then "position 0 is a position, and -1 is left out"
    assertEquals("0", first.substringAfter("utm_term=").substringBefore("&"))
    assertFalse(none.contains("utm_term"))
  }

  @Test
  fun `Encodes every value, the package and the click id too`() = scenario {
    m Given "values with characters that would add or break a parameter"
    val odd = params.copy(packageName = "com.game&x=1", clickId = "a b#c", guestUid = "g=1")

    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, odd)!!

    m Then "each stays inside its own parameter"
    assertEquals("com.game%26x%3D1", url.substringAfter("package_name=").substringBefore("&"))
    assertEquals("a%20b%23c", url.substringAfter("aclid=").substringBefore("&"))
    assertEquals("g%3D1", url.substringAfter("guest_uid=").substringBefore("&"))
  }

  @ParameterizedTest(name = "click id \"{0}\"")
  @ValueSource(strings = ["", "  "])
  fun `Builds nothing without a click id`(clickId: String) = scenario {
    m Given "an install with no click id"
    m When "the click URL is built"
    val url = PaEMmpClickUrlBuilder.build(baseUrl, params.copy(clickId = clickId))

    m Then "there is none: no postback could be linked to the user"
    assertNull(url)
  }
}
