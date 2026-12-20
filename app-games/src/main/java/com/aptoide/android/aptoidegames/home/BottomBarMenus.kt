package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_updates.presentation.UpdatesUiState
import cm.aptoide.pt.feature_updates.presentation.rememberUpdates
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withBundleMeta
import com.aptoide.android.aptoidegames.categories.presentation.buildAllCategoriesRoute
import com.aptoide.android.aptoidegames.drawables.icons.getCategories
import com.aptoide.android.aptoidegames.drawables.icons.getDownloadIcon
import com.aptoide.android.aptoidegames.drawables.icons.getGamesIcon
import com.aptoide.android.aptoidegames.drawables.icons.getSearch
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getRewardsNavIcon
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getSmallCoinIcon
import com.aptoide.android.aptoidegames.gamegenie.presentation.genieSearchRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnRewardsRoute
import com.aptoide.android.aptoidegames.search.presentation.buildSearchRoute
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.updates.presentation.updatesRoute

sealed class BottomBarMenus(
  val route: String,
  val titleId: Int,
) {
  object Games : BottomBarMenus(
    route = gamesRoute,
    titleId = R.string.games
  )

  object Search : BottomBarMenus(
    route = buildSearchRoute().withBundleMeta(BundleMeta("search", "app")),
    titleId = R.string.search
  )

  object GenieSearch : BottomBarMenus(
    route = genieSearchRoute.withBundleMeta(BundleMeta("geniesearch", "app")),
    titleId = R.string.search
  )

  /** Play & Earn's hub (AND-1010), shown only when [shouldShowRewardsItem] says so. */
  object Rewards : BottomBarMenus(
    route = playAndEarnRewardsRoute,
    titleId = R.string.tag_rewards
  )

  object Categories : BottomBarMenus(
    route = buildAllCategoriesRoute()
      .withBundleMeta(BundleMeta("categories-more", "app")),
    titleId = R.string.categories
  )

  object Updates : BottomBarMenus(
    route = updatesRoute.withBundleMeta(BundleMeta("updates", "app")),
    titleId = R.string.bottom_navigation_updates
  )
}

@Composable
fun BottomBarMenus.Icon(isSelected: Boolean) = when (this) {
  BottomBarMenus.Games -> getGamesIcon(Palette.GreyLight).AsBottomBarIcon()
  BottomBarMenus.Search -> getSearch(Palette.GreyLight).AsBottomBarIcon()
  BottomBarMenus.GenieSearch -> getSearch(Palette.GreyLight).AsBottomBarIcon()
  BottomBarMenus.Rewards -> Box {
    getRewardsNavIcon(Palette.GreyLight).AsBottomBarIcon()
    // The coin mark is always drawn, whatever the user's rewards, where the Updates dot sits.
    // Image, not Icon, so it keeps its own gold instead of the item's tint.
    Image(
      imageVector = getSmallCoinIcon(),
      contentDescription = null,
      modifier = Modifier
        .offset(x = 4.dp, y = (-2).dp)
        .size(width = 10.dp, height = 11.dp)
        .align(Alignment.TopEnd)
    )
  }
  BottomBarMenus.Categories -> getCategories(Palette.GreyLight).AsBottomBarIcon()
  BottomBarMenus.Updates -> {
    val updatesUiState = rememberUpdates()

    Box {
      getDownloadIcon(Palette.GreyLight).AsBottomBarIcon()
      if (updatesUiState is UpdatesUiState.Idle) {
        Box(
          modifier = Modifier
            .padding(top = 3.dp)
            .size(10.dp)
            .background(Palette.Error, CircleShape)
            .align(Alignment.TopEnd)
        )
      }
    }
  }
}

@Composable
private fun ImageVector.AsBottomBarIcon() = Icon(
  imageVector = this,
  contentDescription = null,
)
