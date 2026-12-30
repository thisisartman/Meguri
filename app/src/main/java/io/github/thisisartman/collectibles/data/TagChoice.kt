package io.github.thisisartman.collectibles.data

/**
 * An Ekitag screenshot's line (owner, 2026-12-15): read from the picture and offered on the tag's page, where Yes or
 * Change sets it. The screenshot itself is filed at once, on the station's tag or as a new tag of your own.
 */
object TagChoice {
    /**
     * The line an Ekitag screenshot names: the first of the station's lines whose name, in Japanese or in rōmaji,
     * appears in the text read from it. Null when none does; the sheet still asks either way.
     */
    fun guessLine(text: String, lines: List<Line>): Line? {
        val t = squash(text)
        if (t.isEmpty()) return null
        return lines.firstOrNull { l -> listOfNotNull(l.nameJa, l.nameRomaji).map(::norm).any { it.length >= 2 && it in t } }
    }

    private fun squash(s: String) = s.lowercase().filterNot { it.isWhitespace() || it == '・' || it == '-' }

    /** A line name without spaces and its "Line" or 線 ending, so "Ginza Line", "ginza" and 銀座線 compare as 銀座/ginza. */
    fun norm(s: String) = squash(s).removeSuffix("line").removeSuffix("線")
}
