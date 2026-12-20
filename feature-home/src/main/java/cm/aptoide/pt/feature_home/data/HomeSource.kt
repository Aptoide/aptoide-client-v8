package cm.aptoide.pt.feature_home.data

import cm.aptoide.pt.feature_home.domain.Bundle

/**
 * A home that is answered whole: its rows in order, each [holding][Bundle.content] what it
 * shows. A build may bind one; one that binds none reads the rows of v7 and lets each read
 * its own content.
 */
interface HomeSource {

  /**
   * The rows of the home, or null when this source does not serve it and the rows of v7 are
   * to be read. [refresh] is true when the person asked for the home anew.
   */
  suspend fun bundles(refresh: Boolean): List<Bundle>?
}
