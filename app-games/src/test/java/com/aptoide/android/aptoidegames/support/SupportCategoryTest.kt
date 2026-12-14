package com.aptoide.android.aptoidegames.support

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.support.analytics.SupportAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-984: the tags are what support's mailbox filters match and the analytics values are what
// the dashboards read. Changing one breaks them, so they are pinned here.
internal class SupportCategoryTest {

  @Test
  fun `The categories are the ones agreed with support, in order`() = scenario {
    m Given "the contact form"
    m When "its categories are listed"
    val categories = SupportCategory.entries

    m Then "their e-mail tags are the agreed ones"
    assertEquals(
      listOf(
        "App Request", "Aptoide App", "Apps Support", "Account Delete", "Play and Earn", "Others"
      ),
      categories.map { it.tag }
    )

    m And "their analytics values are stable"
    assertEquals(
      listOf(
        "app_request", "aptoide_app", "apps_support", "account_delete", "play_and_earn", "others"
      ),
      categories.map { it.analyticsValue }
    )
  }

  @Test
  fun `Only account matters carry the account`() = scenario {
    m Given "the contact form"
    m When "the categories that carry the account are listed"
    val withAccount = SupportCategory.entries.filter { it.carriesAccount }

    m Then "they are Account Delete and Play and Earn"
    assertEquals(
      listOf(SupportCategory.ACCOUNT_DELETE, SupportCategory.PLAY_AND_EARN),
      withAccount
    )
  }

  @Test
  fun `Sending reports the category and whether the account is restricted`() = scenario {
    m Given "the support analytics"
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    val analytics = SupportAnalytics(
      GenericAnalytics(object : AnalyticsSender {
        override fun logEvent(name: String, params: Map<String, Any?>?) {
          events += name to params
        }
      })
    )

    m When "a restricted account sends a Play and Earn message"
    analytics.sendFeedbackSent(SupportCategory.PLAY_AND_EARN, restricted = true)

    m Then "the event says so"
    assertEquals("feedback_sent", events.single().first)
    assertEquals("play_and_earn", events.single().second?.get("feedback_type"))
    assertEquals("true", events.single().second?.get("pae_restricted"))

    m And "an account that is not restricted is reported as such"
    analytics.sendFeedbackSent(SupportCategory.OTHERS, restricted = false)
    assertEquals("others", events.last().second?.get("feedback_type"))
    assertEquals("false", events.last().second?.get("pae_restricted"))
  }
}
