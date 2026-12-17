package io.github.thisisartman.collectibles.data

/**
 * What a region pack update takes away (#269 D3): an update used to only add and change, so a station moved off a line
 * or a withdrawn card stayed on the phone. Pure, so it can be tested; [CatalogAndBackup] applies it inside the import.
 *
 * Only one pack's own ground is looked at: its prefecture and type. Items go only if untouched (no find, not edited,
 * not marked, no display picture: the same rule as removing a region), and only when their key is gone from the new
 * file. A station's place on a line goes when the new file no longer puts it there; stations of the same line in
 * another prefecture belong to another pack and are never passed in.
 */
object PackPrune {
    data class Plan(val itemIds: List<String>, val lineStations: List<LineStation>)

    /**
     * [untouched]: (item id, catalogue key) of the pack's untouched items now on the phone. [onLines]: the pack's
     * items' places on lines now. [newKeys]: the keys in the new file. [newPlaces]: (line id, item id) pairs the new
     * file makes. [complete]: the file was read whole (nothing skipped, not empty); otherwise nothing goes.
     */
    fun plan(
        untouched: List<Pair<String, String?>>,
        onLines: List<LineStation>,
        newKeys: Set<String>,
        newPlaces: Set<Pair<String, String>>,
        complete: Boolean,
    ): Plan {
        if (!complete || newKeys.isEmpty()) return Plan(emptyList(), emptyList())
        val items = untouched.filter { (_, key) -> key != null && key !in newKeys }.map { it.first }
        val gone = items.toSet()
        // Places of items going anyway leave with them (the foreign key cascades); only the others are listed
        val places = onLines.filter { (it.lineId to it.itemId) !in newPlaces && it.itemId !in gone }
        return Plan(items, places)
    }
}
