package cm.aptoide.pt.feature_editorial.domain

/**
 * This text when it is an address an article may open or load, null otherwise: one of the
 * web, whole, with nothing in it that hides where it leads.
 *
 * The editorial service only stores web addresses. Should anything else ever come, it is not
 * for the app to open it in a browser or to hand it to an image loader, which would read a
 * file or another app's content as readily. What a reader sees of a link is its label, so an
 * address that names one host before another (`https://aptoide.com@evil.test`), or that a
 * browser reads differently than it is written (a backslash, a character that is not seen),
 * is refused as well.
 */
fun String?.asWebAddress(): String? = this?.trim()?.takeIf { WEB_ADDRESS.matches(it) }

// A host, and then nothing or what follows it. The two parts cannot match the same text, so
// that telling a long text is no address takes one pass over it
private val WEB_ADDRESS = Regex(
  "https?://[^\\s/\\\\@?#\\p{Cntrl}\\p{Zl}\\p{Zp}]+([/?#][^\\s\\p{Cntrl}\\p{Zl}\\p{Zp}]*)?",
  RegexOption.IGNORE_CASE,
)
