package com.aptoide.android.aptoidegames.support

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.view.ViewTreeObserver
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Scaffold
import androidx.compose.material.Text
import androidx.compose.material.TextField
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.getRandomString
import cm.aptoide.pt.extensions.sendMail
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.drawables.icons.getArrowDown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGateState
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import com.aptoide.android.aptoidegames.toolbar.SimpleAppGamesToolbar

/**
 * The form to write to support (AND-984): a required category, then the message. Sending opens
 * the user's mail app with the e-mail ready; nothing leaves the device before they send it there.
 *
 * @param walletAddress the signed-in account, null when no one is signed in.
 * @param restricted Play & Earn has restricted the account; null while that is not known yet.
 */
@SuppressLint("UnusedMaterialScaffoldPaddingParameter")
@Composable
fun SupportView(
  title: String,
  placeholderText: String,
  deviceInfo: String,
  email: String,
  context: Context,
  navigateBack: () -> Unit,
  walletAddress: String? = null,
  restricted: Boolean? = false,
) {
  val supportAnalytics = rememberSupportAnalytics()
  var text by remember { mutableStateOf("") }
  var category by remember { mutableStateOf<SupportCategory?>(null) }
  val isKeyboardOpen by keyboardAsState()
  Scaffold(
    topBar = { if (isKeyboardOpen == Keyboard.Closed) SimpleAppGamesToolbar() }
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .wrapContentSize(Alignment.TopCenter)
        .background(Palette.Black)
        .statusBarsPadding()
        .imePadding()
    ) {
      if (isKeyboardOpen == Keyboard.Closed) {
        AppGamesTopBar(navigateBack = { navigateBack() }, title = title)
        Spacer(modifier = Modifier.weight(16f))
        SupportCategoryPicker(
          selected = category,
          onSelect = { category = it },
          modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
        )
      }
      Spacer(modifier = Modifier.weight(16f))
      Text(
        text = stringResource(R.string.settings_payment_support_description_and_limit),
        modifier = Modifier
          .padding(start = 16.dp, end = 16.dp)
          .fillMaxWidth(),
        style = AGTypography.InputsL,
        color = Palette.White,
        maxLines = 1
      )
      Spacer(modifier = Modifier.weight(16f))
      TextField(
        value = text,
        onValueChange = { text = it },
        textStyle = AGTypography.DescriptionGames.copy(color = Palette.White),
        singleLine = false,
        modifier = Modifier
          .padding(start = 16.dp, end = 16.dp)
          .fillMaxWidth()
          .weight(396f)
          .clip(RectangleShape)
          .border(
            width = 1.dp,
            color = if (text.length >= SUPPORT_MAIL_MIN_LENGTH) Palette.White else Palette.Grey,
            shape = RectangleShape
          ),
        colors = TextFieldDefaults.textFieldColors(
          backgroundColor = Color.Transparent,
          focusedIndicatorColor = Color.Transparent,
          unfocusedIndicatorColor = Color.Transparent,
          disabledIndicatorColor = Color.Transparent
        ),
        placeholder = {
          Text(
            text = placeholderText,
            textAlign = TextAlign.Start,
            overflow = TextOverflow.Visible,
            style = AGTypography.DescriptionGames,
            color = Palette.GreyLight
          )
        },
      )
      if (isKeyboardOpen == Keyboard.Closed) {
        Spacer(modifier = Modifier.weight(32f))
      } else {
        Spacer(modifier = Modifier.weight(16f))
      }
      PrimaryButton(
        onClick = {
          val chosen = category
          if (chosen != null && restricted != null) {
            supportAnalytics.sendFeedbackSent(chosen, restricted)
            context.sendMail(
              subject = supportMailSubject(chosen),
              destinationEmail = email,
              body = supportMailBody(text, deviceInfo, chosen, walletAddress, restricted)
            )
            navigateBack()
          }
        },
        modifier = Modifier
          .padding(start = 16.dp, end = 16.dp)
          .imePadding()
          .fillMaxWidth(),
        enabled = canSendSupportMail(text, category, restrictionKnown = restricted != null),
        title = stringResource(R.string.send_button),
      )
      if (isKeyboardOpen == Keyboard.Closed) {
        Spacer(modifier = Modifier.weight(40f))
      } else {
        Spacer(modifier = Modifier.weight(16f))
      }
    }
  }
}

/** The category dropdown, and under it what the chosen category is for. */
@Composable
private fun SupportCategoryPicker(
  selected: SupportCategory?,
  onSelect: (SupportCategory) -> Unit,
  modifier: Modifier = Modifier,
) {
  val appName = stringResource(R.string.app_name)
  var expanded by remember { mutableStateOf(false) }
  Column(modifier = modifier) {
    Text(
      text = stringResource(R.string.support_category_title),
      style = AGTypography.InputsL,
      color = Palette.White,
      maxLines = 1
    )
    Spacer(modifier = Modifier.height(8.dp))
    Box {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .border(
            width = 1.dp,
            color = if (selected != null) Palette.White else Palette.Grey,
            shape = RectangleShape
          )
          .clickable { expanded = true }
          .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
          text = selected?.let { stringResource(it.labelRes, appName) }
            ?: stringResource(R.string.support_category_placeholder),
          modifier = Modifier.weight(1f),
          style = AGTypography.DescriptionGames,
          color = if (selected != null) Palette.White else Palette.GreyLight,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        Image(
          imageVector = getArrowDown(Palette.White),
          contentDescription = null,
          modifier = Modifier.size(16.dp)
        )
      }
      DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        modifier = Modifier.background(Palette.GreyDark)
      ) {
        SupportCategory.entries.forEach {
          DropdownMenuItem(
            onClick = {
              onSelect(it)
              expanded = false
            }
          ) {
            Text(
              text = stringResource(it.labelRes, appName),
              style = AGTypography.DescriptionGames,
              color = Palette.White
            )
          }
        }
      }
    }
    if (selected != null) {
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = stringResource(selected.descriptionRes, appName),
        style = AGTypography.InputsS,
        color = Palette.GreyLight
      )
    }
  }
}

internal const val SUPPORT_MAIL_MIN_LENGTH = 50

/**
 * A message can go once it is long enough, says what it is about, and it is known whether the
 * account is restricted: the e-mail says so, so it must not leave before the answer.
 */
internal fun canSendSupportMail(
  text: String,
  category: SupportCategory?,
  restrictionKnown: Boolean,
): Boolean = text.length >= SUPPORT_MAIL_MIN_LENGTH && category != null && restrictionKnown

/**
 * Whether the account writing to support is restricted, null while still being asked. The form
 * is not held for ever: once it has [waitedEnough] without an answer, it goes unmarked.
 */
internal fun supportRestrictionOf(
  gate: PaERestrictedGateState,
  waitedEnough: Boolean,
): Boolean? = when (gate) {
  PaERestrictedGateState.RESTRICTED -> true
  PaERestrictedGateState.OPEN -> false
  PaERestrictedGateState.LOADING -> if (waitedEnough) false else null
}

/** In English whatever the device's language: support filters its mailbox on the category. */
internal fun supportMailSubject(category: SupportCategory): String =
  "[${category.tag}] Contact support"

/**
 * The e-mail the support form sends: the category, what the user wrote, then the device's
 * details. The wallet address follows when support needs it to find the account: for the
 * categories that are about the account, and always for a [restricted] account, which is also
 * marked as such (AND-951).
 */
internal fun supportMailBody(
  text: String,
  deviceInfo: String,
  category: SupportCategory,
  walletAddress: String?,
  restricted: Boolean,
): String {
  val account = walletAddress
    ?.takeIf { category.carriesAccount || restricted }
    ?.let { "\n\nMy account is\n$it" }
    .orEmpty()
  val status = if (restricted) "\n\nAccount status: Restricted" else ""
  return "Category: ${category.tag}\n\n" + text + "\n\n\nMy Hardware specs are\n" + deviceInfo +
    account + status + "\n\nPowered by Aptoide"
}

enum class Keyboard {
  Opened,
  Closed
}

@Composable
fun keyboardAsState(): State<Keyboard> {
  val keyboardState = remember { mutableStateOf(Keyboard.Closed) }
  val view = LocalView.current
  DisposableEffect(view) {
    val onGlobalListener = ViewTreeObserver.OnGlobalLayoutListener {
      val rect = Rect()
      view.getWindowVisibleDisplayFrame(rect)
      val screenHeight = view.rootView.height
      val keypadHeight = screenHeight - rect.bottom
      keyboardState.value = if (keypadHeight > screenHeight * 0.15) {
        Keyboard.Opened
      } else {
        Keyboard.Closed
      }
    }
    view.viewTreeObserver.addOnGlobalLayoutListener(onGlobalListener)

    onDispose {
      view.viewTreeObserver.removeOnGlobalLayoutListener(onGlobalListener)
    }
  }

  return keyboardState
}

@PreviewDark
@Composable
fun SupportScreenPreview() {
  AptoideTheme {
    SupportView(
      title = getRandomString(1..2),
      placeholderText = getRandomString(10..120),
      deviceInfo = getRandomString(1..2),
      email = getRandomString(1..3),
      context = LocalContext.current,
      navigateBack = {}
    )
  }
}
