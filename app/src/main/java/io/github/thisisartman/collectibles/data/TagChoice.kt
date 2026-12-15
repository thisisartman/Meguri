package io.github.thisisartman.collectibles.data

/**
 * Where an Ekitag screenshot added at a station goes (owner, 2026-12-15, board 13 A: one sheet with the line, the
 * design and a note). One Ekitag per station comes from the catalogue; more exist only when you add them.
 */
object TagChoice {
    sealed interface Target {
        /** On a tag that is already here: its photo and find go on it. */
        data class Existing(val itemId: String) : Target
        /** A new Ekitag of your own at the station, with this line and design. */
        data object New : Target
    }

    /**
     * The station's catalogue tag while it is still to collect and the design is Regular (no sub-category); the same
     * tag again (same line and design) when it was collected before; else one of your own with that line and design;
     * else a new one.
     */
    fun target(catalogue: Item?, catalogueCollected: Boolean, own: List<Item>, sub: String?, line: String?): Target {
        if (catalogue != null && sub == null && (!catalogueCollected || sameLine(catalogue.lineName, line))) return Target.Existing(catalogue.id)
        own.firstOrNull { it.subTypeId == sub && sameLine(it.lineName, line) }?.let { return Target.Existing(it.id) }
        return Target.New
    }

    fun sameLine(a: String?, b: String?) = norm(a.orEmpty()) == norm(b.orEmpty())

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
