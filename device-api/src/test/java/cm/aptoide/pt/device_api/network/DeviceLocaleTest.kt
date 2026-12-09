package cm.aptoide.pt.device_api.network

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Locale

internal class DeviceLocaleTest {

  @Test
  fun `A language and a country are sent as one tag`() = scenario {
    m Given "Portuguese of Brazil and English of the United States"

    m When "each is put as the device API takes it"
    val tags = listOf(Locale("pt", "BR"), Locale.US).map { it.toDeviceApiLocale() }

    m Then "each is its language and its country"
    assertEquals(listOf("pt-BR", "en-US"), tags)
  }

  @Test
  fun `A language without a country is sent alone`() = scenario {
    m Given "Japanese, of no country"

    m When "it is put as the device API takes it"
    val tag = Locale("ja").toDeviceApiLocale()

    m Then "it is the language"
    assertEquals("ja", tag)
  }

  @Test
  fun `A script or a variant is left out`() = scenario {
    // The tag is part of the address answers are cached under, so it is kept to the two parts
    // the service tells languages apart by
    m Given "Chinese in the simplified script of China, and a Spanish with a variant"
    val chinese = Locale.Builder().setLanguage("zh").setScript("Hans").setRegion("CN").build()
    val spanish = Locale("es", "ES", "Traditional")

    m When "each is put as the device API takes it"
    val tags = listOf(chinese, spanish).map { it.toDeviceApiLocale() }

    m Then "each is its language and its country alone"
    assertEquals(listOf("zh-CN", "es-ES"), tags)
  }

  @Test
  fun `A language Android still calls by an old code is sent by its current one`() = scenario {
    // The service matches on the current codes: Indonesian is `id`, which Android calls `in`
    m Given "Indonesian and Hebrew, by the codes Android reports them with"

    m When "each is put as the device API takes it"
    val tags = listOf(Locale("in", "ID"), Locale("iw", "IL")).map { it.toDeviceApiLocale() }

    m Then "each carries the current code of its language"
    assertEquals(listOf("id-ID", "he-IL"), tags)
  }

  @Test
  fun `No language is no tag`() = scenario {
    m Given "a locale with no language, and one with a country alone"

    m When "each is put as the device API takes it"
    val tags = listOf(Locale.ROOT, Locale("", "PT")).map { it.toDeviceApiLocale() }

    m Then "nothing is sent, and the service answers in its default language"
    assertEquals(listOf(null, null), tags)
    assertNull(Locale.ROOT.toDeviceApiLocale())
  }
  @Test
  fun `Tags of other shapes keep their language and their region`() = scenario {
    m Given "Spanish of Latin America, Filipino, and Japanese with a calendar of its own"
    val locales = listOf("es-419", "fil-PH", "ja-JP-u-ca-japanese").map(Locale::forLanguageTag)

    m When "each is put as the device API takes it"
    val tags = locales.map { it.toDeviceApiLocale() }

    m Then "a region of digits and a language of three letters pass, an extension is dropped"
    assertEquals(listOf("es-419", "fil-PH", "ja-JP"), tags)
  }

}
