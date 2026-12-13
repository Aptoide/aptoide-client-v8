package com.aptoide.android.aptoidegames.editorial

/**
 * A line of an article as the new services write it: plain text with bold, italic and links
 * marked the way markdown marks them, and nothing else of markdown.
 *
 * [parseInlineMarkdown] turns the line into [spans][InlineSpan] and never fails: a mark that
 * is not closed, or closes around nothing, stays in the text as it was written.
 */
internal data class InlineSpan(
  val text: String,
  val bold: Boolean = false,
  val italic: Boolean = false,
  /** Where the text leads, when it is a link to a web page. */
  val link: String? = null,
)

internal fun parseInlineMarkdown(line: String): List<InlineSpan> =
  InlineMarkdown(line).parse(from = 0, until = line.length, InlineSpan(text = "")).merged()

private class InlineMarkdown(private val line: String) {

  fun parse(from: Int, until: Int, style: InlineSpan): List<InlineSpan> {
    val spans = mutableListOf<InlineSpan>()
    val plain = StringBuilder()
    fun flush() {
      if (plain.isNotEmpty()) spans += style.copy(text = plain.toString())
      plain.clear()
    }

    var i = from
    while (i < until) {
      val opensBold = i + BOLD.length <= until && line.startsWith(BOLD, i)
      val marked = if (opensBold) {
        bold(i, until, style)
      } else {
        italic(i, until, style) ?: link(i, until, style)
      }
      if (marked != null) {
        flush()
        spans += marked.spans
        i = marked.end
      } else {
        // A bold that is not closed is two characters of text, not the start of an italic
        val written = if (opensBold) BOLD.length else 1
        plain.append(line, i, i + written)
        i += written
      }
    }
    flush()
    return spans
  }

  private class Marked(val spans: List<InlineSpan>, val end: Int)

  private fun bold(at: Int, until: Int, style: InlineSpan): Marked? {
    var close = closing(BOLD, from = at + BOLD.length, until) ?: return null
    // Of three in a row the last two close the bold: the first closes an italic inside it
    if (close + BOLD.length < until && line[close + BOLD.length] == '*') close++
    return Marked(parse(at + BOLD.length, close, style.copy(bold = true)), close + BOLD.length)
  }

  private fun italic(at: Int, until: Int, style: InlineSpan): Marked? {
    val mark = line[at].takeIf { it in ITALIC }?.toString() ?: return null
    // An underscore inside a word is part of the word: snake_case, a_b
    if (mark == "_" && at > 0 && line[at - 1].isLetterOrDigit()) return null
    val close = closing(mark, from = at + 1, until) ?: return null
    if (mark == "_" && close + 1 < line.length && line[close + 1].isLetterOrDigit()) return null
    return Marked(parse(at + 1, close, style.copy(italic = true)), close + 1)
  }

  /** `[label](address)`. A label that leads nowhere on the web is shown as plain text. */
  private fun link(at: Int, until: Int, style: InlineSpan): Marked? {
    if (line[at] != '[') return null
    val labelEnd = line.indexOf("](", at + 1).takeIf { it in (at + 2) until until } ?: return null
    val addressEnd = line.indexOf(')', labelEnd + 2).takeIf { it in 0 until until } ?: return null
    val address = line.substring(labelEnd + 2, addressEnd).trim()
    val target = address.takeIf { WEB_ADDRESS.matches(it) }
    return Marked(parse(at + 1, labelEnd, style.copy(link = target)), addressEnd + 1)
  }

  /**
   * Where [mark] closes what it opened just before [from]: the next one with something
   * between the two that neither starts nor ends in a space, as markdown asks.
   */
  private fun closing(mark: String, from: Int, until: Int): Int? {
    if (from >= until || line[from].isWhitespace()) return null
    var at = line.indexOf(mark, from)
    while (at in from until until) {
      val closes = at > from && at + mark.length <= until && !line[at - 1].isWhitespace()
      if (closes && !(mark == "*" && inBold(at, until))) return at
      at = line.indexOf(mark, at + 1)
    }
    return null
  }

  // Whether the asterisk at [at] is one of the two of a bold mark, which no italic ends at.
  // The last of a run does end one: `***` closes an italic and then a bold
  private fun inBold(at: Int, until: Int): Boolean {
    val before = at > 0 && line[at - 1] == '*'
    val after = at + 1 < until && line[at + 1] == '*'
    return after || (before && !(at >= 2 && line[at - 2] == '*'))
  }

  private companion object {
    const val BOLD = "**"
    const val ITALIC = "*_"
    val WEB_ADDRESS = Regex("https?://[^\\s/]+\\S*", RegexOption.IGNORE_CASE)
  }
}

/** Neighbours that look the same become one span. */
private fun List<InlineSpan>.merged(): List<InlineSpan> =
  fold(mutableListOf<InlineSpan>()) { merged, span ->
    val last = merged.lastOrNull()
    if (last != null && last.copy(text = "") == span.copy(text = "")) {
      merged[merged.lastIndex] = last.copy(text = last.text + span.text)
    } else {
      merged += span
    }
    merged
  }
