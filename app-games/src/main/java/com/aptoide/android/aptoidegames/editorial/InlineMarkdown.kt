package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.feature_editorial.domain.asWebAddress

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
    return Marked(parse(at + 1, close, style.copy(italic = true)), close + 1)
  }

  /**
   * `[label](address)`, the address right after the label. A label has no bracket of its
   * own: a bracketed word is text, and does not make a link of what follows it. A label that
   * leads nowhere on the web is shown as plain text.
   */
  private fun link(at: Int, until: Int, style: InlineSpan): Marked? {
    if (line[at] != '[') return null
    val labelEnd = closingBrackets.next(from = at + 1).takeIf { it in (at + 2) until until }
      ?: return null
    if (!line.startsWith("](", labelEnd)) return null
    if (line.indexOf('[', at + 1).let { it in 0 until labelEnd }) return null
    val addressEnd = closingParentheses.next(from = labelEnd + 2).takeIf { it in 0 until until }
      ?: return null
    val target = line.substring(labelEnd + 2, addressEnd).asWebAddress()
    return Marked(parse(at + 1, labelEnd, style.copy(link = target)), addressEnd + 1)
  }

  private val closingBrackets = Finder(']')
  private val closingParentheses = Finder(')')

  /**
   * Where [char] next is in the line. It remembers its last answer, which stands for every
   * place between where it was asked from and where it answered: a line of opening brackets
   * is then read once, not once for each of them.
   */
  private inner class Finder(private val char: Char) {
    private var askedFrom = -1
    private var answer = -1

    fun next(from: Int): Int {
      val stands = askedFrom in 0..from && (answer == -1 || answer >= from)
      if (!stands) {
        askedFrom = from
        answer = line.indexOf(char, from)
      }
      return answer
    }
  }

  // Where each mark was last found not to close before the end of a stretch of the line:
  // it does not close from any place further on either
  private val neverCloses = mutableMapOf<Pair<String, Int>, Int>()

  /**
   * Where [mark] closes what it opened just before [from]: the next one with something
   * between the two that neither starts nor ends in a space, as markdown asks. An underscore
   * with a word right after it is part of that word and closes nothing.
   */
  private fun closing(mark: String, from: Int, until: Int): Int? {
    if (from >= until || line[from].isWhitespace()) return null
    val stretch = mark to until
    if (neverCloses[stretch]?.let { from >= it } == true) return null
    var at = line.indexOf(mark, from)
    while (at in from until until) {
      val closes = at > from && at + mark.length <= until && !line[at - 1].isWhitespace()
      val elsewise = when (mark) {
        "*" -> inBold(at, until)
        "_" -> at + 1 < line.length && line[at + 1].isLetterOrDigit()
        else -> false
      }
      if (closes && !elsewise) return at
      at = line.indexOf(mark, at + 1)
    }
    neverCloses[stretch] = from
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
  }
}

/** Neighbours that look the same become one span. */
private fun List<InlineSpan>.merged(): List<InlineSpan> {
  val merged = mutableListOf<InlineSpan>()
  val text = StringBuilder()
  var look: InlineSpan? = null
  fun flush() {
    look?.let { merged += it.copy(text = text.toString()) }
    text.clear()
  }
  for (span in this) {
    val its = span.copy(text = "")
    if (its != look) {
      flush()
      look = its
    }
    text.append(span.text)
  }
  flush()
  return merged
}
