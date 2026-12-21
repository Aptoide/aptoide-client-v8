package com.aptoide.android.aptoidegames.design_system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.ChipShape
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

private val CHIP_TOUCH_HEIGHT = 48.dp
private val CHIP_HEIGHT = 32.dp
private val CHIP_MIN_WIDTH = 48.dp

/**
 * A chip in the brand's shape, as tall as a finger needs with the chip drawn inside it.
 *
 * @param selected whether it is the one picked among its neighbours: such a chip is read out
 *   as a tab, selected or not. Null for a chip that only opens or does something: a button.
 * @param trailing drawn after the title, inside the chip, e.g. a mark that removes it. It
 *   takes its own taps.
 */
@Composable
internal fun Chip(
  title: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val filled = selected == true
  // The whole height is the touch target; the chip is drawn inside it
  Box(
    modifier = modifier
      .heightIn(min = CHIP_TOUCH_HEIGHT)
      .then(
        if (selected != null) {
          Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
        } else {
          Modifier.clickable(role = Role.Button, onClick = onClick)
        }
      ),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier
        .heightIn(min = CHIP_HEIGHT)
        .widthIn(min = CHIP_MIN_WIDTH)
        .clip(ChipShape)
        .then(
          if (filled) {
            Modifier.background(Palette.Primary)
          } else {
            Modifier.border(width = 1.dp, color = Palette.Grey, shape = ChipShape)
          }
        )
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = title,
        style = AGTypography.InputsS,
        // On the brand colour the text is the buttons' own; elsewhere it follows the theme
        color = if (filled) FixedColors.Dark else Palette.White,
        maxLines = 1,
      )
      trailing?.invoke()
    }
  }
}

/**
 * One row of chips of which one is picked, scrolling sideways when they do not fit.
 *
 * @param key what tells two options apart; the picked one is the option with [selected]'s key.
 * @param onSelect the option tapped and its place in the row, the picked one included.
 * @param state the row's scroll, for a caller that moves a chip into view.
 */
@Composable
internal fun <T> SelectableChips(
  options: List<T>,
  selected: T,
  key: (T) -> Any,
  title: @Composable (T) -> String,
  onSelect: (Int, T) -> Unit,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
  state: LazyListState = rememberLazyListState(),
) {
  val selectedKey = key(selected)
  LazyRow(
    state = state,
    modifier = modifier
      .fillMaxWidth()
      .semantics { collectionInfo = CollectionInfo(1, options.size) },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = contentPadding,
  ) {
    itemsIndexed(options, key = { _, option -> key(option) }) { index, option ->
      Chip(
        title = title(option),
        selected = key(option) == selectedKey,
        onClick = { onSelect(index, option) },
      )
    }
  }
}

@PreviewDark
@Composable
private fun ChipsPreview() {
  AptoideTheme {
    SelectableChips(
      options = listOf("All", "Action", "Strategy"),
      selected = "All",
      key = { it },
      title = { it },
      onSelect = { _, _ -> },
    )
  }
}
