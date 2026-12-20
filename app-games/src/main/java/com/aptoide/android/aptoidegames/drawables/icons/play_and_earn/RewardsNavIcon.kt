package com.aptoide.android.aptoidegames.drawables.icons.play_and_earn

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.aptoide.android.aptoidegames.theme.FixedColors

@Preview
@Composable
private fun TestRewardsNavIcon() {
  Image(
    imageVector = getRewardsNavIcon(FixedColors.White),
    contentDescription = null,
    modifier = Modifier.size(240.dp)
  )
}

/**
 * The Rewards item of the bottom bar (AND-1010): the Play & Earn coin of [getPaESmallLogo] drawn
 * as an outline with its bolt, in one colour, so it reads like the other bar icons and takes their
 * selected and unselected tint.
 */
fun getRewardsNavIcon(color: Color): ImageVector = ImageVector.Builder(
  name = "RewardsNavIcon",
  defaultWidth = 24.0.dp,
  defaultHeight = 24.0.dp,
  viewportWidth = 24.0f,
  viewportHeight = 24.0f
).apply {
  path(
    fill = null,
    stroke = SolidColor(color),
    strokeLineWidth = 1.8f,
    strokeLineJoin = StrokeJoin.Round,
  ) {
    moveTo(12.0f, 1.411f)
    lineTo(19.488f, 4.512f)
    lineTo(22.589f, 12.0f)
    lineTo(19.488f, 19.488f)
    lineTo(12.0f, 22.589f)
    lineTo(4.512f, 19.488f)
    lineTo(1.411f, 12.0f)
    lineTo(4.512f, 4.512f)
    close()
  }
  path(fill = SolidColor(color)) {
    moveTo(15.338f, 12.245f)
    lineTo(12.447f, 11.478f)
    lineTo(13.883f, 9.027f)
    curveTo(14.01f, 8.776f, 14.025f, 8.499f, 13.936f, 8.24f)
    lineTo(12.709f, 5.336f)
    curveTo(12.625f, 5.147f, 12.483f, 5.108f, 12.349f, 5.233f)
    lineTo(8.152f, 11.629f)
    lineTo(8.661f, 11.755f)
    lineTo(11.552f, 12.522f)
    lineTo(10.116f, 14.973f)
    curveTo(9.989f, 15.224f, 9.974f, 15.501f, 10.064f, 15.76f)
    lineTo(11.29f, 18.664f)
    curveTo(11.374f, 18.854f, 11.516f, 18.892f, 11.65f, 18.767f)
    lineTo(15.847f, 12.371f)
    lineTo(15.338f, 12.245f)
    close()
  }
}.build()
