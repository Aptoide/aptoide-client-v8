package com.aptoide.android.aptoidegames.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_account.domain.DisplayName
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimaryTextButton
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * Asks for the name reviews and comments are signed with. Saving it empty is an answer too:
 * the writes are then anonymous. The name stays on this device.
 */
@Composable
internal fun DisplayNameDialog(
  current: DisplayName?,
  onSave: (name: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss) {
    DisplayNameDialogContent(current = current, onSave = onSave, onDismiss = onDismiss)
  }
}

@Composable
private fun DisplayNameDialogContent(
  current: DisplayName?,
  onSave: (name: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by rememberSaveable { mutableStateOf((current as? DisplayName.Named)?.name.orEmpty()) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Palette.GreyDark)
      .padding(all = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(
      text = stringResource(R.string.account_display_name_title),
      style = AGTypography.Title,
      color = Palette.White,
    )
    Text(
      text = stringResource(R.string.account_display_name_body),
      style = AGTypography.Body,
      color = Palette.White,
    )
    OutlinedTextField(
      modifier = Modifier.fillMaxWidth(),
      value = name,
      // By characters, as the services count them: an emoji is one. What is pasted too
      // long is kept up to the limit
      onValueChange = { typed ->
        val characters = typed.codePointCount(0, typed.length)
        name = if (characters <= DisplayName.MAX_LENGTH) typed
        else typed.substring(0, typed.offsetByCodePoints(0, DisplayName.MAX_LENGTH))
      },
      label = { Text(text = stringResource(R.string.account_display_name_label)) },
      singleLine = true,
      shape = RectangleShape,
      textStyle = AGTypography.DescriptionGames.copy(color = Palette.White),
      colors = TextFieldDefaults.outlinedTextFieldColors(
        textColor = Palette.White,
        cursorColor = Palette.White,
        focusedBorderColor = Palette.White,
        unfocusedBorderColor = Palette.White,
        focusedLabelColor = Palette.White,
        unfocusedLabelColor = Palette.GreyLight,
      ),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PrimaryTextButton(
        modifier = Modifier.weight(1f),
        onClick = onDismiss,
        text = stringResource(R.string.cancel_button),
      )
      PrimaryButton(
        modifier = Modifier.weight(1f),
        onClick = { onSave(name) },
        title = stringResource(R.string.account_display_name_save_button),
      )
    }
  }
}

/** The name as Settings shows it. */
@Composable
internal fun DisplayName?.label(): String = when (this) {
  is DisplayName.Named -> name
  DisplayName.Anonymous -> stringResource(R.string.account_settings_display_name_anonymous_body)
  DisplayName.NotAsked -> stringResource(R.string.account_settings_display_name_not_set_body)
  // Not read yet: nothing, and not a "not set" that the next frame takes back
  null -> ""
}

@PreviewDark
@Composable
private fun DisplayNameDialogPreview() {
  AptoideTheme {
    DisplayNameDialogContent(current = DisplayName.Named("Maria"), onSave = {}, onDismiss = {})
  }
}
