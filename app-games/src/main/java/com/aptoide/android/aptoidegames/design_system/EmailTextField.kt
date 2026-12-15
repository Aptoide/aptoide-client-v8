package com.aptoide.android.aptoidegames.design_system

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aptoide.android.aptoidegames.drawables.icons.getError
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The field an email address is typed in: one line, the keyboard of addresses, and the
 * colours and mark of an error while [isError]. With a [label] it is named by it, inside
 * while empty and on its border once written in; a screen that names it above passes none.
 */
@Composable
fun EmailTextField(
  value: String,
  isError: Boolean,
  onValueChange: (String) -> Unit,
  label: String? = null,
) {
  val contentColor = if (isError) Palette.Error else Palette.White
  OutlinedTextField(
    modifier = Modifier.fillMaxWidth(),
    value = value,
    onValueChange = onValueChange,
    label = label?.let { { Text(text = it) } },
    singleLine = true,
    isError = isError,
    shape = RectangleShape,
    textStyle = AGTypography.DescriptionGames.copy(color = contentColor),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    placeholder = {
      Text(
        text = "you@example.com",
        style = AGTypography.DescriptionGames,
      )
    },
    trailingIcon = if (isError) {
      {
        Image(
          imageVector = getError(Palette.Error),
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
      }
    } else null,
    colors = TextFieldDefaults.outlinedTextFieldColors(
      textColor = Palette.White,
      cursorColor = Palette.White,
      errorCursorColor = Palette.Error,
      focusedBorderColor = Palette.White,
      unfocusedBorderColor = Palette.White,
      errorBorderColor = Palette.Error,
      placeholderColor = Palette.White.copy(alpha = 0.5f),
      focusedLabelColor = Palette.White,
      unfocusedLabelColor = Palette.GreyLight,
      errorLabelColor = Palette.Error,
    ),
  )
}
