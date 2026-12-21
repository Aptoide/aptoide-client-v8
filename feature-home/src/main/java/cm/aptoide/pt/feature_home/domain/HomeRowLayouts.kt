package cm.aptoide.pt.feature_home.domain

/**
 * How a row of apps of a home of the new services is drawn. The curator may say it, section
 * by section; a row sent no layout is drawn as the build's home of v7 draws the row of that
 * name (Editors' Choice, Just Arrived and the charts have a look of their own there, which the
 * experiments on those rows take for their control), else as the kind of its section.
 *
 * [byName] gives the type of a row by its name (`trending`, `editors-choice`, ...).
 */
class HomeRowLayouts(private val byName: Map<String, Type>) {

  /**
   * The type the row named [name] is drawn as: [sent], the one the service sent with its
   * section, else the one this build gives that name, else [kindDefault], the type of its
   * kind of section.
   *
   * This is the one place a row's layout is chosen. The experiments on the home's rows tell
   * their row by its name, its type or both: a row sent another layout than the build gives
   * its name is drawn as sent, and may then be in another experiment or in none. Where a row
   * stays in its experiment, what is sent is what the control draws.
   */
  fun layoutOf(name: String, kindDefault: Type, sent: Type? = null): Type =
    sent ?: byName[name] ?: kindDefault

  companion object {
    /** No row drawn by its name: each by the kind of its section. */
    val BY_KIND = HomeRowLayouts(emptyMap())

    /**
     * The type of a layout as the service writes it, null for none and for one this build
     * does not know: such a row is drawn as if none had been sent. `brick` is drawn as the
     * home of v7 draws its bricks, which is as a carousel of large cards.
     */
    fun sent(layout: String?): Type? = when (layout) {
      "grid" -> Type.APP_GRID
      "carousel" -> Type.CAROUSEL
      "carousel_large", "brick" -> Type.CAROUSEL_LARGE
      else -> null
    }
  }
}
