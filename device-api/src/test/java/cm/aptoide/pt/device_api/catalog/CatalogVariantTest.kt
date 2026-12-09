package cm.aptoide.pt.device_api.catalog

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

// Which catalog a build reads decides every app it can show. The slugs are the service's
// own, so they are pinned here against a change made in passing
internal class CatalogVariantTest {

  @Test
  fun `The catalogs the builds read are named as the service names them`() = scenario {
    m Given "the catalogs this app knows"

    m When "their slugs are read"
    val slugs = listOf(CatalogVariant.AptoideGames.slug, CatalogVariant.GoogleCertified.slug)

    m Then "they are the ones the service serves"
    assertEquals(listOf("aptoide-games", "google-certified"), slugs)
  }

  @Test
  fun `The whole catalog has no slug, so that no variant is sent for it`() = scenario {
    m Given "the whole catalog"

    m When "its slug is read"
    val slug = CatalogVariant.Whole.slug

    m Then "there is none"
    assertNull(slug)
  }

  @Test
  fun `A catalog cannot be named by a blank`() = scenario {
    m Given "a blank where a slug should be"

    m When "a catalog is made of it"
    val make = { CatalogVariant("  ") }

    // Sent as it is, the service would answer as for an unknown catalog
    m Then "it is refused"
    assertThrows(IllegalArgumentException::class.java) { make() }
  }
}
