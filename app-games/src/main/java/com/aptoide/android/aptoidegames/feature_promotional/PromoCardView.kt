package com.aptoide.android.aptoidegames.feature_promotional

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.editorial.buildEditorialRouteBySlug
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * A promo card of a home answered whole: its picture with the kind of the card as label,
 * what it tells, and where it leads. A card about an app has the app's row and opens its
 * app view; one about an article opens the article.
 */
@Composable
fun PromoCardView(
  bundle: Bundle,
  promo: BundleContent.Promo,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
) {
  val label = promoLabel(bundle.type)
  val words = @Composable { PromoWords(promo.headline, promo.subtitle) }
  when (val leadsTo = promo.leadsTo) {
    is PromoDestination.ToApp -> NewAppPromotional(
      app = leadsTo.app,
      label = label,
      navigate = navigate,
      featureGraphic = promo.image ?: leadsTo.app.featureGraphic,
      explainsRefusals = true,
      words = words,
    )

    is PromoDestination.ToArticle -> Column(
      modifier = Modifier
        .padding(horizontal = 16.dp)
        .clickable(onClick = { navigate(buildEditorialRouteBySlug(leadsTo.slug)) })
    ) {
      AptoidePromotionalFeatureGraphicImage(featureGraphic = promo.image, label = label)
      words()
    }
  }
  Spacer(Modifier.size(spaceBy.dp))
}

/**
 * The app a home puts forward, drawn as a promo card: its picture, or the app's, with what
 * the home says of it as label. Nothing for a row that holds no such app.
 */
@Composable
fun FeaturedBannerView(
  bundle: Bundle,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
) {
  val featured = bundle.content as? BundleContent.Featured ?: return
  NewAppPromotional(
    app = featured.app,
    label = featured.tagline.orEmpty(),
    navigate = navigate,
    featureGraphic = featured.image ?: featured.app.featureGraphic,
    explainsRefusals = true,
  )
  Spacer(Modifier.size(spaceBy.dp))
}

@Composable
private fun PromoWords(headline: String, subtitle: String?) {
  if (headline.isNotBlank()) {
    Text(
      text = headline,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = AGTypography.InputsL,
      color = Palette.White,
    )
  }
  if (!subtitle.isNullOrBlank()) {
    Text(
      text = subtitle,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = AGTypography.SmallGames,
      color = Palette.White,
    )
  }
}

// The service says the kind of a card and no label for it: the app has its own words
@Composable
private fun promoLabel(type: Type): String = when (type) {
  Type.NEW_APP -> stringResource(R.string.promotional_new_in_aptoide)
  Type.NEW_APP_VERSION -> stringResource(R.string.promotional_new_version)
  Type.IN_GAME_EVENT -> stringResource(R.string.promotional_on_going_event)
  Type.NEWS_ITEM -> stringResource(R.string.editorial_kind_news)
  else -> ""
}
