package com.aptoide.android.aptoidegames

import java.net.URLEncoder

/**
 * This text as it travels in a route: percent-encoded, so that the characters a route gives a
 * meaning to ("/", "?", "&", "#", "%") stay part of it. Navigation decodes an argument with
 * Uri.decode, which keeps "+" literal: a space has to travel as %20, not as the "+" that
 * URLEncoder writes.
 */
internal fun String.percentEncoded(): String =
  URLEncoder.encode(this, Charsets.UTF_8.name()).replace("+", "%20")
