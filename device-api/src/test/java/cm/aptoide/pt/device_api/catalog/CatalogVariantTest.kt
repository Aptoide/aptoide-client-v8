package cm.aptoide.pt.device_api.catalog

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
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
  fun `Only the catalog curated for Aptoide Games cannot be browsed by category`() = scenario {
    // The service refuses a category inside a curated catalog (422): a build reading one
    // keeps its category screens where they were
    m Given "the three catalogs"

    m When "each is asked whether its apps can be listed by category"
    val browsable = listOf(
      CatalogVariant.Whole,
      CatalogVariant.AptoideGames,
      CatalogVariant.GoogleCertified,
    ).map { it.browsesCategories }

    m Then "all but the curated one can"
    assertEquals(listOf(true, false, true), browsable)
  }

  @Test
  fun `A catalog says which one it is when it is printed`() = scenario {
    m Given "the three catalogs"

    m When "each is printed, as a failed assertion or a log line would"
    val printed = listOf(
      CatalogVariant.Whole,
      CatalogVariant.AptoideGames,
      CatalogVariant.GoogleCertified,
    ).map { it.toString() }

    m Then "each is told apart by its slug"
    assertEquals(
      listOf(
        "CatalogVariant(whole)",
        "CatalogVariant(aptoide-games)",
        "CatalogVariant(google-certified)",
      ),
      printed,
    )
  }
}
