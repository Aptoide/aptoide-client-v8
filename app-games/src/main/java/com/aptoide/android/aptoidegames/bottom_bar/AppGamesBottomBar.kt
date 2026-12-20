package com.aptoide.android.aptoidegames.bottom_bar

import android.annotation.SuppressLint
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.BottomNavigationItem
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Scaffold
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.material.contentColorFor
import androidx.compose.material.primarySurface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.analytics.GeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.gamegenie.presentation.rememberSearchGameGenie
import com.aptoide.android.aptoidegames.home.BottomBarMenuHandler
import com.aptoide.android.aptoidegames.home.BottomBarMenus
import com.aptoide.android.aptoidegames.home.Icon
import com.aptoide.android.aptoidegames.home.gamesRoutePattern
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.rememberIsSignedIn
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaERewardsNavEnabled
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import kotlin.random.Random

@SuppressLint("UnusedMaterialScaffoldPaddingParameter")
@PreviewDark
@Composable
fun AppGamesBottomBarPreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Scaffold(
      bottomBar = {
        AppGamesBottomBar(
          navController = rememberNavController()
        )
      }
    ) {}
  }
}

@Composable
fun AppGamesBottomBar(navController: NavController) {
  val generalAnalytics = rememberGeneralAnalytics()
  val paeAnalytics = rememberPaEAnalytics()
  val shouldSearchGameGenie = rememberSearchGameGenie()
  val showRewards = shouldShowRewardsItem(
    showPlayAndEarn = rememberShouldShowPlayAndEarn(),
    navEnabled = rememberPaERewardsNavEnabled(),
  )
  val isSignedIn = rememberIsSignedIn()
  val filteredBottomNavigationItems =
    bottomNavigationItems.filter(shouldSearchGameGenie, showRewards)
  val selection =
    selectionIndex(items = filteredBottomNavigationItems, navController = navController)
  val labels = filteredBottomNavigationItems.map { stringResource(id = it.titleId) }
  val textMeasurer = rememberTextMeasurer()
  val density = LocalDensity.current
  if (selection >= 0) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
    ) {
      val barWidthPx = constraints.maxWidth
      val labelScale = remember(labels, barWidthPx, density) {
        val itemCount = labels.size.coerceAtLeast(1)
        val labelMarginPx = with(density) { (LabelMinGap * 2).roundToPx() }
        bottomBarLabelScale(
          widestLabelPx = labels.maxOfOrNull { label ->
            // Measured bold: the selected label is the widest form of each label.
            textMeasurer.measure(label, AGTypography.BodyBold, maxLines = 1, softWrap = false)
              .size.width
          } ?: 0,
          availablePx = barWidthPx / itemCount - labelMarginPx,
        )
      }
      AppGamesBottomNavigation(backgroundColor = Color.Transparent) {
        filteredBottomNavigationItems.forEachIndexed { index, item ->
          val isSelected = selection == index
          if (isSelected) BottomBarMenuHandler.menuSelected(item)

          AddBottomNavigationItem(
            item = item,
            isSelected = isSelected,
            onItemClicked = {
              when (item) {
                BottomBarMenus.Games -> generalAnalytics.sendBottomBarHomeClick()
                BottomBarMenus.Search -> generalAnalytics.sendBottomBarSearchClick()
                BottomBarMenus.GenieSearch -> generalAnalytics.sendBottomBarSearchClick()
                BottomBarMenus.Rewards -> paeAnalytics.sendPaENavRewardsClick(isSignedIn)
                BottomBarMenus.Categories -> generalAnalytics.sendBottomBarCategoriesClick()
                BottomBarMenus.Updates -> generalAnalytics.sendBottomBarUpdatesClick()
              }
              if (!isSelected) {
                navController.navigate(item.route) {
                  popUpTo(gamesRoutePattern)
                  launchSingleTop = true
                }
              }
              BottomBarMenuHandler.menuSelected(item)
            },
            labelScale = labelScale,
            modifier = Modifier.weight(1f)
          )
        }
      }
    }
  }
}

/**
 * The Rewards item (AND-1010) is shown to users who see Play & Earn (its flag and a country in
 * pae_countries) once the pae_rewards_nav_enabled switch is on. Otherwise the bar is today's.
 */
fun shouldShowRewardsItem(showPlayAndEarn: Boolean, navEnabled: Boolean): Boolean =
  showPlayAndEarn && navEnabled

/**
 * The factor every bar label is drawn at (AND-1010). With five items, long labels ("Categories",
 * "Belohnungen", "Ενημερώσεις") no longer fit an item on narrow screens, so all labels shrink
 * together, just enough for the widest, never below [MIN_LABEL_SCALE]: past that a label is cut
 * with an ellipsis as before. Labels that fit are drawn at full size, so a bar of four items is
 * unchanged. An unmeasured width (0) leaves the size alone.
 */
fun bottomBarLabelScale(widestLabelPx: Int, availablePx: Int): Float = when {
  widestLabelPx <= 0 || availablePx <= 0 || widestLabelPx <= availablePx -> 1f
  else -> (availablePx.toFloat() / widestLabelPx).coerceAtLeast(MIN_LABEL_SCALE)
}

private const val MIN_LABEL_SCALE = 0.75f

// Material's BottomNavigationItem pads its content by 12 dp on each side, inside the item's width.
// With five items that is a third of an item at 360 dp, so a label may draw into it
// ([labelOverMaterialPadding]) up to a gap of 2 dp on each side.
private val MaterialItemPadding = 12.dp
private val LabelMinGap = 2.dp

/**
 * Lets the label be measured wider than the slot Material gives it, by the item padding less
 * [LabelMinGap] on each side, and centres it over the slot. A label that fits is unchanged.
 */
private fun Modifier.labelOverMaterialPadding() = layout { measurable, constraints ->
  val extraPx = ((MaterialItemPadding - LabelMinGap) * 2).roundToPx()
  val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth + extraPx else Int.MAX_VALUE
  val placeable = measurable.measure(constraints.copy(maxWidth = maxWidth))
  val width = placeable.width.coerceIn(constraints.minWidth, constraints.maxWidth)
  layout(width, placeable.height) { placeable.place((width - placeable.width) / 2, 0) }
}

fun List<BottomBarMenus>.filter(shouldSearchGameGenie: Boolean, showRewards: Boolean) =
  filter {
    when (it) {
      BottomBarMenus.Search -> shouldSearchGameGenie.not()
      BottomBarMenus.GenieSearch -> shouldSearchGameGenie
      BottomBarMenus.Rewards -> showRewards
      else -> true
    }
  }

@Composable
fun RowScope.AddBottomNavigationItem(
  item: BottomBarMenus,
  isSelected: Boolean,
  onItemClicked: () -> Unit,
  modifier: Modifier = Modifier,
  labelScale: Float = 1f,
) {
  BottomNavigationItem(
    modifier = modifier
      .fillMaxHeight(),
    selected = isSelected,
    onClick = onItemClicked,
    alwaysShowLabel = true,
    icon = { item.Icon(isSelected) },
    label = {
      Text(
        text = stringResource(id = item.titleId),
        modifier = Modifier.labelOverMaterialPadding(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = (if (isSelected) AGTypography.BodyBold else AGTypography.Body).let {
          if (labelScale < 1f) it.copy(fontSize = it.fontSize * labelScale) else it
        },
        color = if (isSelected) {
          Palette.Primary
        } else {
          Palette.GreyLight
        }
      )
    },
    selectedContentColor = Palette.Primary,
    unselectedContentColor = Palette.GreyLight,
  )
}

@Composable
private fun selectionIndex(
  items: List<BottomBarMenus>,
  navController: NavController,
): Int = runPreviewable(
  preview = { Random.nextInt(items.size) },
  real = {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry
      ?.destination
      ?.route
      ?.split("?")
      ?.firstOrNull()
    items.indexOfFirst { it.route.split("?").firstOrNull() == currentRoute }
  }
)

val bottomNavigationItems = listOf(
  BottomBarMenus.Games,
  BottomBarMenus.Search,
  BottomBarMenus.GenieSearch,
  BottomBarMenus.Rewards,
  BottomBarMenus.Categories,
  BottomBarMenus.Updates,
)

/**
Custom implementation of the Material Design BottomNavigation, that receives
a customizable horizontal arrangement
 */
@Composable
private fun AppGamesBottomNavigation(
  modifier: Modifier = Modifier,
  horizontalArrangement: Arrangement.Horizontal = Arrangement.Center,
  backgroundColor: Color = MaterialTheme.colors.primarySurface,
  contentColor: Color = contentColorFor(backgroundColor),
  elevation: Dp = 0.dp,
  content: @Composable RowScope.() -> Unit,
) {
  Surface(
    color = backgroundColor,
    contentColor = contentColor,
    elevation = elevation,
    modifier = modifier
  ) {
    Row(
      Modifier
        .fillMaxWidth()
        .height(BottomNavigationHeight)
        .selectableGroup(),
      horizontalArrangement = horizontalArrangement,
      content = content
    )
  }
}

private val BottomNavigationHeight = 74.dp
