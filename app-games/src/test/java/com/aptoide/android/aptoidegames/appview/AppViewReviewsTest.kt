package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.domain.Review
import cm.aptoide.pt.feature_apps.domain.Votes
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * What the Details tab of an app shows once there are reviews: the description folded into
 * its first paragraph, the stars as bars, and the first reviews.
 */
internal class AppViewReviewsTest {

  private fun review(id: String) =
    Review(id = id, author = null, rating = 5, title = null, body = "Good", date = "")

  @Test
  fun `The description is folded into its first paragraph`() = scenario {
    m Given "descriptions of several paragraphs, split by an empty line or by a line break"
    val byEmptyLine = "  A game of cards.\nFor two.\n\nFeatures:\n- Decks\n\nContact us.  "
    val byLineBreak = "A game of cards.\r\nFeatures: decks.\r\nContact us."

    m When "each is folded"
    val folded = listOf(aboutText(byEmptyLine), aboutText(byLineBreak))

    // An empty line is what a writer parts paragraphs with; without one, a line is one
    m Then "the first paragraph leads, and the whole is there to read on"
    assertEquals(
      listOf(
        AboutText(
          lead = "A game of cards.\nFor two.",
          whole = "A game of cards.\nFor two.\n\nFeatures:\n- Decks\n\nContact us.",
        ),
        AboutText(
          lead = "A game of cards.",
          whole = "A game of cards.\nFeatures: decks.\nContact us.",
        ),
      ),
      folded,
    )
    assertEquals(listOf(true, true), folded.map { it?.hasMore })
  }

  @Test
  fun `A description of one paragraph has nothing to read on, and an empty one is none`() =
    scenario {
      m Given "a description of one paragraph, and ones with nothing written"
      val one = " Just a game. \n"

      m When "each is folded"
      val folded = aboutText(one)
      val none = listOf(aboutText(""), aboutText(" \n\n "))

      m Then "the one paragraph is all there is, and the empty ones are no text at all"
      assertEquals(AboutText(lead = "Just a game.", whole = "Just a game."), folded)
      assertEquals(false, folded?.hasMore)
      assertEquals(listOf<AboutText?>(null, null), none)
    }

  @Test
  fun `The stars are bars, five first, as long as their share of the longest`() =
    scenario {
      m Given "an app whose stars the service counts, out of order and with one count missing"
      val rating = Rating(
        avgRating = 4.2,
        totalVotes = 120,
        votes = listOf(Votes(1, 10), Votes(5, 80), Votes(4, 20), Votes(2, 10), Votes(9, 7)),
      )

      m When "the bars are worked out"
      val bars = ratingBars(rating)

      m Then "there are five, from five stars to one, and three stars has an empty bar"
      assertEquals(
        listOf(
          RatingBar(stars = 5, share = 1f, percent = 67),
          RatingBar(stars = 4, share = 0.25f, percent = 17),
          RatingBar(stars = 3, share = 0f, percent = 0),
          RatingBar(stars = 2, share = 0.125f, percent = 8),
          RatingBar(stars = 1, share = 0.125f, percent = 8),
        ),
        bars,
      )
    }

  @Test
  fun `An app whose stars the service does not count has no bars`() = scenario {
    m Given "ratings without counts, with an empty list of them, and with every count at zero"
    val ratings = listOf(
      Rating(avgRating = 4.2, totalVotes = 120, votes = null),
      Rating(avgRating = 4.2, totalVotes = 120, votes = emptyList()),
      Rating(avgRating = 0.0, totalVotes = 0, votes = (1..5).map { Votes(it, 0) }),
    )

    m When "the bars are worked out for each"
    val bars = ratings.map { ratingBars(it) }

    // The dev service sends none today: five empty bars would say nobody rated the app
    m Then "there are none to draw"
    assertEquals(listOf<List<RatingBar>?>(null, null, null), bars)
  }

  @Test
  fun `The app shows its first three reviews, and a way to all when there are more`() =
    scenario {
      m Given "apps with two reviews, with three and more to come, and with five"
      val two = ReviewsUiState(reviews = listOf(review("a"), review("b")))
      val threeAndMore = ReviewsUiState(
        reviews = listOf(review("a"), review("b"), review("c")),
        hasMore = true,
      )
      val five = ReviewsUiState(reviews = (1..5).map { review("r$it") })

      m When "what the app shows of each is worked out"
      val shown = listOf(two, threeAndMore, five).map { reviewsPreview(it) }

      m Then "at most three are shown, and only the last two lead to all of them"
      assertEquals(
        listOf(
          ReviewsPreview(reviews = two.reviews, seeAll = false),
          ReviewsPreview(reviews = threeAndMore.reviews, seeAll = true),
          ReviewsPreview(reviews = five.reviews.take(3), seeAll = true),
        ),
        shown,
      )
    }

  @Test
  fun `What stands in for the reviews says why there are none to show`() = scenario {
    m Given "reviews on their way, ones that failed, an app without any, and one with some"
    val states = listOf(
      ReviewsUiState(hasMore = true, loadingMore = true),
      ReviewsUiState(hasMore = true, loadMoreFailed = true),
      ReviewsUiState(),
      ReviewsUiState(reviews = listOf(review("a"))),
    )

    m When "what stands in for them is worked out"
    val notes = states.map { reviewsPreview(it).note }

    // A failed read keeps to its own place: the app itself is shown all the same
    m Then "it is a wait, a way to ask again, a word that there are none, and nothing"
    assertEquals(
      listOf(ReviewsNote.LOADING, ReviewsNote.RETRY, ReviewsNote.NONE_YET, null),
      notes,
    )
  }

  @Test
  fun `Exactly three reviews with no more are all there is, and lead nowhere`() = scenario {
    m Given "an app with three reviews and no more, and one with four"
    val three = ReviewsUiState(reviews = (1..3).map { review("r$it") })
    val four = ReviewsUiState(reviews = (1..4).map { review("r$it") })

    m When "what the app shows of each is worked out"
    val shown = listOf(reviewsPreview(three), reviewsPreview(four))

    // A way to "all" that showed the same three again would be a button to nothing
    m Then "the three stand alone, and the four lead to the screen with all of them"
    assertEquals(
      listOf(
        ReviewsPreview(reviews = three.reviews, seeAll = false),
        ReviewsPreview(reviews = four.reviews.take(3), seeAll = true),
      ),
      shown,
    )
  }

  @Test
  fun `What parts paragraphs may hold spaces, and a line may end the old way`() = scenario {
    m Given "a description whose empty line holds a space and a tab, and one of lone returns"
    val spaced = "A game of cards.\n \t\nFeatures: decks."
    val returns = "A game of cards.\rFeatures: decks."

    m When "each is folded"
    val folded = listOf(aboutText(spaced), aboutText(returns))

    m Then "both open with the first paragraph alone"
    assertEquals(listOf("A game of cards.", "A game of cards."), folded.map { it?.lead })
    assertEquals(listOf(true, true), folded.map { it?.hasMore })
  }

  @Test
  fun `Counts that make no sense draw no bar longer than the row`() = scenario {
    m Given "stars counted below zero, and a star counted twice"
    val rating = Rating(
      avgRating = 3.0,
      totalVotes = 10,
      votes = listOf(Votes(5, -4), Votes(4, 2), Votes(4, 8), Votes(1, 4)),
    )

    m When "the bars are worked out"
    val bars = ratingBars(rating)

    m Then "the one below zero is empty, the one counted twice takes its last count"
    assertEquals(
      listOf(
        RatingBar(stars = 5, share = 0f, percent = 0),
        RatingBar(stars = 4, share = 1f, percent = 67),
        RatingBar(stars = 3, share = 0f, percent = 0),
        RatingBar(stars = 2, share = 0f, percent = 0),
        RatingBar(stars = 1, share = 0.5f, percent = 33),
      ),
      bars,
    )
  }

  @Test
  fun `A bar says its part of all the stars given, and the only one says all of them`() =
    scenario {
      m Given "an app with one kind of stars only, and one with two kinds given as often"
      val one = Rating(avgRating = 5.0, totalVotes = 3, votes = listOf(Votes(5, 3)))
      val two = Rating(avgRating = 3.0, totalVotes = 2, votes = listOf(Votes(5, 1), Votes(1, 1)))

      m When "the bars are worked out"
      val parts = listOf(one, two).map { rating -> ratingBars(rating)?.map { it.percent } }

      m Then "the first reads all for five stars, the second half for five and half for one"
      assertEquals(listOf(listOf(100, 0, 0, 0, 0), listOf(50, 0, 0, 0, 50)), parts)
    }

  @Test
  fun `Counts too large to add up and a part too small to show still read as parts`() =
    scenario {
      m Given "two kinds of stars with the largest count there is, and one star among many"
      val largest = Rating(
        avgRating = 4.5,
        totalVotes = Long.MAX_VALUE,
        votes = listOf(Votes(5, Int.MAX_VALUE), Votes(4, Int.MAX_VALUE)),
      )
      val lone = Rating(
        avgRating = 5.0,
        totalVotes = 100_001,
        votes = listOf(Votes(5, 100_000), Votes(1, 1)),
      )

      m When "the bars are worked out"
      val parts = listOf(largest, lone).map { rating -> ratingBars(rating)?.map { it.percent } }

      // The lone star reads as none, as its bar shows none: both say the same
      m Then "the largest are half each, and the lone star rounds to none"
      assertEquals(listOf(listOf(50, 50, 0, 0, 0), listOf(100, 0, 0, 0, 0)), parts)
    }
}
