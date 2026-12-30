package com.aptoide.android.aptoidegames.ads.competitive.data

import cm.aptoide.pt.test.gherkin.scenario
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The live-ops server refuses a batch whose id is not a ULID. */
internal class UlidTest {

  @Test
  fun `An id is a ULID, with its time first`() = scenario {
    m Given "the example of the ULID specification, and the ends of the range"
    val then = Instant.ofEpochMilli(1_469_918_176_385)

    m When "ids are made"
    val example = ulid(then.toEpochMilli(), ByteArray(10))
    val lowest = ulid(0, ByteArray(10))
    val highest = ulid((1L shl 48) - 1, ByteArray(10) { -1 })

    m Then "they are written as the specification writes them"
    assertEquals("01ARYZ6S410000000000000000", example)
    assertEquals("0".repeat(26), lowest)
    assertEquals("7" + "Z".repeat(25), highest)
  }

  @Test
  fun `Two ids of the same moment are not the same`() = scenario {
    m Given "one moment"
    val now = 1_798_621_200_000

    m When "many ids are made in it"
    val ids = List(1_000) { newUlid(now) }

    m Then "each is its own, and all are ULIDs"
    assertEquals(1_000, ids.toSet().size)
    assertTrue(ids.all { it.matches(Regex("[0-7][0-9A-HJKMNP-TV-Z]{25}")) })
  }
}
