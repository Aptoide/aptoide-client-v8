package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.ThrowingSupplier
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

// The texts of an article of the new services mark bold, italic and links the way markdown
// does, on one line. Whatever else is written is text, and nothing written can fail.
internal class InlineMarkdownTest {

  @Test
  fun `A line without marks is one plain span`() = scenario {
    m Given "a line of plain text"
    m When "it is read"
    val spans = parseInlineMarkdown("Drop in, squad up.")

    m Then "it is all there, as one span with no style"
    assertEquals(listOf(InlineSpan("Drop in, squad up.")), spans)
  }

  @Test
  fun `Bold, italic and a link are told apart from the text around them`() = scenario {
    m Given "a line with a bold word, two ways of writing italic and a link"
    val line = "**Fortnite** is *back* on _Aptoide_: [get it](https://aptoide.com/x) now"

    m When "it is read"
    val spans = parseInlineMarkdown(line)

    m Then "each marked part carries its style and loses its marks"
    assertEquals(
      listOf(
        InlineSpan("Fortnite", bold = true),
        InlineSpan(" is "),
        InlineSpan("back", italic = true),
        InlineSpan(" on "),
        InlineSpan("Aptoide", italic = true),
        InlineSpan(": "),
        InlineSpan("get it", link = "https://aptoide.com/x"),
        InlineSpan(" now"),
      ),
      spans,
    )
  }

  @Test
  fun `Marks inside marks add up`() = scenario {
    m Given "italic inside bold, bold inside italic, both at once and a bold link"
    val lines = listOf(
      "**all *of* it**",
      "*a **b** c*",
      "***both***",
      "[**Fortnite**](https://aptoide.com/x)",
    )

    m When "each is read"
    val spans = lines.map(::parseInlineMarkdown)

    m Then "the inner part has both styles"
    assertEquals(
      listOf(
        listOf(
          InlineSpan("all ", bold = true),
          InlineSpan("of", bold = true, italic = true),
          InlineSpan(" it", bold = true),
        ),
        listOf(
          InlineSpan("a ", italic = true),
          InlineSpan("b", bold = true, italic = true),
          InlineSpan(" c", italic = true),
        ),
        listOf(InlineSpan("both", bold = true, italic = true)),
        listOf(InlineSpan("Fortnite", bold = true, link = "https://aptoide.com/x")),
      ),
      spans,
    )
  }

  @ParameterizedTest(name = "\"{0}\" is shown as written")
  @ValueSource(
    strings = [
      "**never closed",
      "*never closed",
      "_never closed",
      "2 * 3 * 4",
      "a ** b ** c",
      "snake_case_name and a_b",
      "**",
      "*",
      "[",
      "[label](",
      "[label] (https://aptoide.com)",
      "]( )",
      "",
    ]
  )
  fun `A mark that marks nothing is text`(line: String) = scenario {
    m Given "a line whose marks are not closed, or close around nothing"
    m When "it is read"
    val spans = parseInlineMarkdown(line)

    m Then "it is shown as it was written"
    assertEquals(listOfNotNull(line.takeIf { it.isNotEmpty() }?.let(::InlineSpan)), spans)
  }

  @Test
  fun `An unclosed mark does not take what follows it`() = scenario {
    m Given "a line with a bold never closed before an italic word"
    m When "it is read"
    val spans = parseInlineMarkdown("**unclosed and *this* word")

    m Then "the unclosed mark is text, and the italic word is italic"
    assertEquals(
      listOf(
        InlineSpan("**unclosed and "),
        InlineSpan("this", italic = true),
        InlineSpan(" word"),
      ),
      spans,
    )
  }

  @ParameterizedTest(name = "a link to \"{0}\" leads nowhere")
  @ValueSource(
    strings = [
      "javascript:alert`1`",
      "intent://x#Intent;scheme=file;end",
      "file:///data/data/x",
      "content://media/1",
      "market://details?id=a.b",
      "//host.test/path",
      "/relative",
      "aptoide.com",
      "",
    ]
  )
  fun `A link that does not lead to a web page keeps its label and leads nowhere`(
    address: String,
  ) = scenario {
    // The service only stores web addresses. Should another ever come, it is not for the
    // app to open it
    m Given "a link whose address is not one of the web"
    m When "it is read"
    val spans = parseInlineMarkdown("See [this]($address).")

    m Then "its label is plain text"
    assertEquals(listOf(InlineSpan("See this.")), spans)
  }

  @Test
  fun `Brackets that are not a link do not make one of what follows them`() = scenario {
    m Given "lines with a bracketed word before a link, and a link inside brackets"
    val lines = listOf(
      "Use [beta] mode, see [docs](https://x.test)",
      "[ see [a](https://x.test)",
      "[[a](https://x.test)]",
    )

    m When "each is read"
    val spans = lines.map(::parseInlineMarkdown)

    m Then "only the label next to the address is a link, and the brackets stay as written"
    assertEquals(
      listOf(
        listOf(InlineSpan("Use [beta] mode, see "), InlineSpan("docs", link = "https://x.test")),
        listOf(InlineSpan("[ see "), InlineSpan("a", link = "https://x.test")),
        listOf(InlineSpan("["), InlineSpan("a", link = "https://x.test"), InlineSpan("]")),
      ),
      spans,
    )
  }

  @Test
  fun `An address that hides its host makes no link`() = scenario {
    m Given "a link whose address names one host before another"
    m When "it is read"
    val spans = parseInlineMarkdown("[Aptoide](https://aptoide.com@evil.test/x)")

    m Then "its label is plain text"
    assertEquals(listOf(InlineSpan("Aptoide")), spans)
  }

  @ParameterizedTest(name = "a long line of \"{0}\" is read at once")
  @ValueSource(strings = ["*a ", "**a ", "_a ", " _a_b", "[", "[a](", "[a]", "]("])
  fun `A long line of marks that mark nothing does not take its time`(piece: String) = scenario {
    // The text is read where the screen is drawn
    m Given "a line that repeats a mark never closed a hundred thousand times"
    val line = piece.repeat(100_000)

    m When "it is read"
    val spans = assertTimeoutPreemptively(
      Duration.ofSeconds(5),
      ThrowingSupplier { parseInlineMarkdown(line) },
    )

    m Then "it is shown as written"
    assertEquals(listOf(InlineSpan(line)), spans)
  }

  @Test
  fun `A long run of asterisks does not take its time either`() = scenario {
    m Given "a hundred thousand asterisks and nothing else"
    val line = "*".repeat(100_000)

    m When "it is read"
    val spans = assertTimeoutPreemptively(
      Duration.ofSeconds(5),
      ThrowingSupplier { parseInlineMarkdown(line) },
    )

    m Then "what is shown is asterisks, however they are taken"
    assertTrue(spans.all { span -> span.text.all { it == '*' } })
  }

  @Test
  fun `An underscore inside the words of an italic does not end it`() = scenario {
    m Given "an italic whose words hold an underscore"
    m When "it is read"
    val spans = parseInlineMarkdown("_a_b_ and _snake_case_")

    m Then "the italic ends at the underscore after the last word"
    assertEquals(
      listOf(
        InlineSpan("a_b", italic = true),
        InlineSpan(" and "),
        InlineSpan("snake_case", italic = true),
      ),
      spans,
    )
  }

  @Test
  fun `A web address is taken whatever its case, without the spaces around it`() = scenario {
    m Given "links written with capitals and with spaces inside the brackets"
    m When "they are read"
    val spans = parseInlineMarkdown("[a](HTTPS://A.test/x) [b]( http://b.test )")

    m Then "both lead to their address as written"
    assertEquals(
      listOf(
        InlineSpan("a", link = "HTTPS://A.test/x"),
        InlineSpan(" "),
        InlineSpan("b", link = "http://b.test"),
      ),
      spans,
    )
  }
}
