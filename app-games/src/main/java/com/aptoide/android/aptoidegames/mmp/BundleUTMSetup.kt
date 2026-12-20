package com.aptoide.android.aptoidegames.mmp

import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WHOLE_HOME_TAG_PREFIX
import com.aptoide.android.aptoidegames.home.APPS_GROUP_PREFIX
import com.aptoide.android.aptoidegames.home.FEATURED_APPCOINS_ROW
import com.aptoide.android.aptoidegames.home.seeAllRowName

private const val MORE_SUFFIX = "-more"

private fun getPromoCardCampaign(type: Type): String? = when (type) {
  Type.NEW_APP -> "launch"
  Type.NEW_APP_VERSION -> "update"
  Type.NEWS_ITEM -> "news"
  Type.IN_GAME_EVENT -> "event"
  else -> null
}

// What installs from a row are told by, by the name of the row on either home: the name
// itself, but for the row of the AppCoins bonus, which has always been told as get-rewarded
private fun utmWord(name: String): String = when (name) {
  FEATURED_APPCOINS_ROW -> "get-rewarded"
  else -> name
}

/**
 * What an install from the row tagged [tag] of the home is told to come from: by the name of
 * the row, the same on a home of v7 and on one of the new services (`home-<word>`, see
 * [utmWord]). A row of v7 with a tag of its group that is no name is told by what follows the
 * prefix, and a row of the new services with no name by its tag; a promo card by its kind.
 */
fun getBundleHomeUTMInfo(tag: String, type: Type? = null): UTMInfo {
  type?.let { getPromoCardCampaign(it) }?.let { campaign ->
    return UTMInfo(utmMedium = "promo-card", utmCampaign = campaign, utmContent = "home-promo-card")
  }

  seeAllRowName(tag)?.let { name -> return UTMInfo(utmContent = "home-${utmWord(name)}") }
  val baseTag = tag.removeSuffix(MORE_SUFFIX)
  return if (baseTag.startsWith(APPS_GROUP_PREFIX)) {
    val suffix = baseTag.removePrefix(APPS_GROUP_PREFIX)
    UTMInfo(utmContent = "home-$suffix")
  } else if (baseTag.startsWith(WHOLE_HOME_TAG_PREFIX)) {
    // A row of a home of the new services, by the name the home gives it
    UTMInfo(utmContent = baseTag)
  } else {
    UTMInfo()
  }
}

/**
 * What an install from seeing all of the row whose offer is tagged [tag] is told to come
 * from: `<word>-seeall`, by the name of the row as [getBundleHomeUTMInfo] tells the row.
 */
fun getBundleSeeAllUTMInfo(tag: String): UTMInfo {
  seeAllRowName(tag)?.let { name -> return UTMInfo(utmContent = "${utmWord(name)}-seeall") }
  val baseTag = tag.removeSuffix(MORE_SUFFIX)
  return if (baseTag.startsWith(APPS_GROUP_PREFIX)) {
    val prefix = baseTag.removePrefix(APPS_GROUP_PREFIX)
    UTMInfo(utmContent = "$prefix-seeall")
  } else if (baseTag.startsWith(WHOLE_HOME_TAG_PREFIX)) {
    // All of a row of a home of the new services, by the name the home gives the row
    UTMInfo(utmContent = "${baseTag.removePrefix(WHOLE_HOME_TAG_PREFIX)}-seeall")
  } else {
    UTMInfo()
  }
}
