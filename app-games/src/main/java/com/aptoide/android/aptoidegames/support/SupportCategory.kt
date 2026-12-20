package com.aptoide.android.aptoidegames.support

import androidx.annotation.StringRes
import com.aptoide.android.aptoidegames.R

/**
 * What a message to support is about (AND-984).
 *
 * @param tag goes in the e-mail's subject and body, always in English: support's mailbox filters
 * match it, so it must not change or be translated.
 * @param analyticsValue the `feedback_type` of the `feedback_sent` event.
 * @param carriesAccount support needs the account to act on it, so the e-mail carries the
 * signed-in wallet address.
 */
enum class SupportCategory(
  val tag: String,
  val analyticsValue: String,
  @StringRes val labelRes: Int,
  @StringRes val descriptionRes: Int,
  val carriesAccount: Boolean = false,
) {
  APP_REQUEST(
    tag = "App Request",
    analyticsValue = "app_request",
    labelRes = R.string.support_category_app_request_title,
    descriptionRes = R.string.support_category_app_request_body,
  ),
  APTOIDE_APP(
    tag = "Aptoide App",
    analyticsValue = "aptoide_app",
    labelRes = R.string.support_category_aptoide_app_title,
    descriptionRes = R.string.support_category_aptoide_app_body,
  ),
  APPS_SUPPORT(
    tag = "Apps Support",
    analyticsValue = "apps_support",
    labelRes = R.string.support_category_apps_support_title,
    descriptionRes = R.string.support_category_apps_support_body,
  ),
  ACCOUNT_DELETE(
    tag = "Account Delete",
    analyticsValue = "account_delete",
    labelRes = R.string.support_category_account_delete_title,
    descriptionRes = R.string.support_category_account_delete_body,
    carriesAccount = true,
  ),
  PLAY_AND_EARN(
    tag = "Play and Earn",
    analyticsValue = "play_and_earn",
    labelRes = R.string.play_and_earn_title,
    descriptionRes = R.string.support_category_play_and_earn_body,
    carriesAccount = true,
  ),
  OTHERS(
    tag = "Others",
    analyticsValue = "others",
    labelRes = R.string.support_category_others_title,
    descriptionRes = R.string.support_category_others_body,
  ),
}
