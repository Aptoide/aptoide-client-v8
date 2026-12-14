package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.feature_editorial.domain.ArticleMeta

private const val APPARENA_MESSAGE_PREFIX = "apparena-"

/**
 * v7 lists the articles of App Arena among the store's, told by their caption, and the app
 * leaves them out. An article that goes by a slug comes from the new services, which say
 * themselves what the catalog holds: none of those is left out.
 */
internal fun List<ArticleMeta>.filterOutAppArena(): List<ArticleMeta> =
  filterNot { it.slug == null && it.caption.startsWith(APPARENA_MESSAGE_PREFIX) }
