package cm.aptoide.pt.feature_home.domain

/**
 * How a build draws the rows of a home of the new services that its home of v7 draws its own
 * way, by the name of the row: the service sends no layout, only the kind of each section.
 * Today's home gives Editors' Choice, Just Arrived and the charts a look of their own, and the
 * experiments on those rows take that look for their control.
 *
 * [byName] gives the type of a row by its name (`trending`, `editors-choice`, ...).
 */
class HomeRowLayouts(private val byName: Map<String, Type>) {

  /**
   * The type the row named [name] is drawn as: the one this build gives that name, else
   * [kindDefault], the type of its kind of section.
   *
   * This is the one place a row's layout is chosen. When the service sends a layout with a
   * section, it is to win here, over the build's and the kind's. The experiments on the named
   * rows tell their row by its name and its type: a row sent another layout than the build
   * gives its name is drawn as sent and is in no experiment.
   */
  fun layoutOf(name: String, kindDefault: Type): Type = byName[name] ?: kindDefault

  companion object {
    /** No row drawn by its name: each by the kind of its section. */
    val BY_KIND = HomeRowLayouts(emptyMap())
  }
}
