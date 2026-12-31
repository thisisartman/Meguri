package io.github.thisisartman.collectibles.ui

/**
 * Which Settings page to open next, for a button elsewhere that leads straight to one (empty My book's "Download a
 * region", ergonomics review finding 10). Taken once by Settings when it opens.
 */
object MoreStart {
    private var next: String? = null

    /** The regions to download are on Catalogue itself since #321. */
    fun regions() { next = CATALOGUE }

    /** What's new's More (owner, 2026-12-01). */
    fun changelog() { next = CHANGELOG }

    fun take(): String? = next.also { next = null }

    /** The same name as Settings' own Catalogue page. */
    const val CATALOGUE = "catalogue"

    /** The same name as Settings' own Data & backup page: a backup notice opens it (#363). */
    const val DATA = "data"

    /** The same name as Settings' own Changelog page. */
    const val CHANGELOG = "changelog"
}
