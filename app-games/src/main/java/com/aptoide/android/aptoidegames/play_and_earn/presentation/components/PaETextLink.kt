package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * An underlined text link in the brand colour, with a full touch target: "See your history"
 * (AND-1012, AND-1025), "Why?" (AND-1026).
 */
@Composable
fun PaETextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Text(
    text = text,
    // A full touch target, the text centred in it.
    modifier = modifier
      .clickable(role = Role.Button, onClick = onClick)
      .heightIn(min = 48.dp)
      .wrapContentHeight(),
    style = AGTypography.DescriptionGames,
    color = Palette.Primary,
    textDecoration = TextDecoration.Underline,
  )
}
