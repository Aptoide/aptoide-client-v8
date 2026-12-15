package com.aptoide.android.aptoidegames.design_system

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The field a code of [length] digits is typed in, as sent by email: one line, the keyboard
 * of numbers, nothing but digits and no more of them than the code has. It is named by its
 * [label], inside while empty and on its border once written in.
 */
@Composable
fun CodeTextField(
  value: String,
  label: String,
  isError: Boolean,
  onValueChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  length: Int = 6,
) {
  val contentColor = if (isError) Palette.Error else Palette.White
  val style = AGTypography.DescriptionGames.copy(
    color = contentColor,
    textAlign = TextAlign.Center,
    letterSpacing = 8.sp,
  )
  OutlinedTextField(
    // Said to be a code sent to the user, and typed on the keys of a number: called a
    // password, the phone offers to keep it as one, for an account it would never open again
    modifier = modifier
      .fillMaxWidth()
      .semantics { contentType = ContentType.SmsOtpCode },
    value = value,
    // The ten digits a code is made of, and not those of other scripts
    onValueChange = { typed -> onValueChange(typed.filter { it in '0'..'9' }.take(length)) },
    label = { Text(text = label) },
    enabled = enabled,
    singleLine = true,
    isError = isError,
    shape = RectangleShape,
    textStyle = style,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    placeholder = {
      Text(
        text = "0".repeat(length),
        style = style.copy(color = Palette.White.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
      )
    },
    colors = TextFieldDefaults.outlinedTextFieldColors(
      textColor = Palette.White,
      cursorColor = Palette.White,
      errorCursorColor = Palette.Error,
      focusedBorderColor = Palette.White,
      unfocusedBorderColor = Palette.White,
      errorBorderColor = Palette.Error,
      disabledBorderColor = Palette.White.copy(alpha = 0.5f),
      disabledTextColor = Palette.White.copy(alpha = 0.5f),
      focusedLabelColor = Palette.White,
      unfocusedLabelColor = Palette.GreyLight,
      errorLabelColor = Palette.Error,
      disabledLabelColor = Palette.White.copy(alpha = 0.5f),
    ),
  )
}
