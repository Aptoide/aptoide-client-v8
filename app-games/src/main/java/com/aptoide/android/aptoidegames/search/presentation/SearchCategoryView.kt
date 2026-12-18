package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_categories.domain.Category
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.categories.presentation.rememberCategoriesAnalytics
import com.aptoide.android.aptoidegames.drawables.icons.getForward
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The shortcut to the genre a search means: one line, a single button, that opens [category].
 * What is installed from the genre opened here is reported under its own placement, and with
 * the search: the genre is an answer to it.
 *
 * @param navigate the navigation of the experiment's slot.
 */
@Composable
internal fun SearchCategoryShortcut(
  category: Category,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val categoriesAnalytics = rememberCategoriesAnalytics()
  WithUTM(content = SEARCH_CATEGORY_UTM_CONTENT, navigate = navigate) { navigateWithUtm ->
    OverrideAnalyticsBundleMeta(
      bundleMeta = SEARCH_CATEGORY_META,
      navigate = navigateWithUtm,
    ) { navigateNamed ->
      val analyticsContext = AnalyticsContext.current
      SearchCategoryLine(
        title = category.title,
        onClick = {
          openSearchCategory(
            category = category,
            analyticsContext = analyticsContext,
            categoriesAnalytics = categoriesAnalytics,
            navigate = navigateNamed,
          )
        },
        modifier = modifier,
      )
    }
  }
}

/** The line itself: "Browse by genre" over the genre's [title], and "See All" with its arrow. */
@Composable
private fun SearchCategoryLine(
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    // No space above: the search bar leaves 16 dp under it, and a result 16 dp over its own
    modifier = modifier
      .fillMaxWidth()
      .semantics(mergeDescendants = true) { role = Role.Button }
      .clickable(onClick = onClick)
      .background(Palette.GreyDark)
      .defaultMinSize(minHeight = 56.dp)
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.search_browse_title),
        style = AGTypography.InputsXS,
        color = Palette.GreyLight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = title,
        style = AGTypography.DescriptionGames,
        color = Palette.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    // As a bundle's header draws its "See All": the same label, type and arrow
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = stringResource(R.string.button_see_all_title),
        modifier = Modifier.padding(end = 4.dp),
        style = AGTypography.InputsM,
        color = Palette.White,
        maxLines = 1,
      )
      Image(
        modifier = Modifier
          .requiredSize(24.dp)
          .padding(all = 3.dp),
        imageVector = getForward(Palette.Primary),
        contentDescription = null,
      )
    }
  }
}

@PreviewAll
@Composable
private fun SearchCategoryLinePreview() {
  AptoideTheme {
    SearchCategoryLine(title = "Racing", onClick = {})
  }
}

@PreviewAll
@Composable
private fun SearchCategoryLongTitlePreview() {
  AptoideTheme {
    SearchCategoryLine(title = "Role playing Games of every kind and age", onClick = {})
  }
}
