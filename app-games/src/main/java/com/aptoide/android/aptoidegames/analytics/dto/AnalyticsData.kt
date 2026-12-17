package com.aptoide.android.aptoidegames.analytics.dto

import androidx.annotation.Keep
import com.aptoide.android.aptoidegames.percentEncoded
import java.net.URLDecoder

@Keep
@Suppress("unused")
enum class InstallAction {
  INSTALL,
  UPDATE,
  MIGRATE,
  MIGRATE_ALIAS,
  DOWNGRADE,
  UPDATE_ALL,
  RETRY,
  UNINSTALL
}

@Keep
data class AnalyticsUIContext(
  var currentScreen: String,
  val previousScreen: String?,
  val bundleMeta: BundleMeta?,
  val searchMeta: SearchMeta?,
  val itemPosition: Int?,
  val isApkfy: Boolean,
  val installAction: InstallAction? = null,
  val homeTab: String? = null,
  val isPlayAndEarn: Boolean = false,
  val experiment: String? = null,
) {
  companion object {
    val Empty = AnalyticsUIContext(
      currentScreen = "",
      previousScreen = null,
      bundleMeta = null,
      searchMeta = null,
      itemPosition = null,
      isApkfy = false,
      homeTab = null,
      isPlayAndEarn = false
    )
  }
}

@Keep
data class BundleMeta(
  val tag: String,
  val bundleSource: String,
) {
  override fun toString(): String = "$tag~$bundleSource"

  companion object {
    fun fromString(source: String) = source.split("~").let { BundleMeta(it[0], it[1]) }
  }
}

@Keep
data class SearchMeta(
  val insertedKeyword: String,
  val searchKeyword: String,
  val searchType: String,
) {
  val searchTerm get() = searchKeyword
  val searchTermSource get() = searchType

  /**
   * The search as a route carries it: its three parts, each percent-encoded so that a "~"
   * typed in a search is not taken for the one that parts them, and the whole encoded once
   * more, which is the encoding the navigation takes off before [fromString] reads it.
   */
  override fun toString(): String =
    listOf(insertedKeyword, searchKeyword, searchType)
      .joinToString(PARTS_SEPARATOR) { it.percentEncoded() }
      .percentEncoded()

  companion object {
    private const val PARTS_SEPARATOR = "~"

    /**
     * Reads what [toString] wrote, once the navigation has decoded the argument: the input
     * is not the output of [toString] itself, which is encoded once more. What does not
     * have the three parts of a search is none.
     */
    fun fromString(source: String): SearchMeta? = source.split(PARTS_SEPARATOR)
      .takeIf { it.size == 3 }
      ?.let { (inserted, searched, type) ->
        SearchMeta(
          insertedKeyword = inserted.percentDecoded(),
          searchKeyword = searched.percentDecoded(),
          searchType = type.percentDecoded()
        )
      }

    // A part that is not what toString writes is kept as it came
    private fun String.percentDecoded(): String =
      runCatching { URLDecoder.decode(this, Charsets.UTF_8.name()) }.getOrDefault(this)
  }
}
