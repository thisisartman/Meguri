package io.github.thisisartman.collectibles.data

/**
 * A station with several operators (owner, 2026-12-22: "per station, possibility to have multiple lines"): each
 * operator has its own stamp, and an Ekitag belongs to a line. Tokamachi has JR East's stamp on the Iiyama Line and
 * Hokuetsu Express's on the Hokuhoku Line, and an Ekitag for each.
 *
 * The catalogue keys a station by its name (`EKI_STAMP:十日町駅`), so it used to be one item on every line. Now the
 * import gives each operator its own item. The main operator keeps the name's key, so the item you already collected
 * stays the same item with its finds: JR when JR is there, else the operator with the most lines there, else the first
 * in the file. Any other operator gets `EKI_STAMP:十日町駅:HOKUETSU` and points to the main item as its station
 * ([Item.parentItemId]). Ekitag rows work the same way; a tag row without a line is JR East's (Ekitag is JR East's).
 * Trains still change at the station: [RailGraph.from] treats a station's items as one stop.
 */
object StationOperators {
    const val JR = "JR"

    /** The operator a line belongs to, from its id: `JR_IIYAMA` is JR, `HOKUETSU_HOKUHOKU` is HOKUETSU, `YURIKAMOME` itself. */
    fun operatorOf(lineId: String): String = lineId.substringBefore('_')

    /** One row's item: its key, and the key of the station's main item when this is another operator's. */
    data class Keyed(val key: String, val parentKey: String?)

    private fun splits(type: ItemType) = type == ItemType.EKI_STAMP || type == ItemType.EKITAG

    /** A row's operator; a station row with no line is the main operator's, an Ekitag row with none JR East's. */
    private fun operatorOf(row: CatalogRow): String? = row.lineId?.let(::operatorOf) ?: if (row.type == ItemType.EKITAG) JR else null

    /** Each row's item key, in the order of [rows]. Only rows keyed by name are split; a key given in the file stays. */
    fun keys(rows: List<CatalogRow>): List<Keyed> {
        val main = HashMap<String, String>()
        rows.withIndex().filter { (_, r) -> splits(r.type) && r.catalogKey == "${r.type}:${r.nameJa}" }
            .groupBy { it.value.catalogKey }
            .forEach { (key, group) ->
                val lines = LinkedHashMap<String, MutableSet<String>>()
                group.forEach { (_, r) -> operatorOf(r)?.let { op -> lines.getOrPut(op) { mutableSetOf() } += (r.lineId ?: "") } }
                if (lines.size < 2) return@forEach
                main[key] = mainOf(lines)
            }
        return rows.map { r ->
            val op = main[r.catalogKey]?.let { m -> m to (operatorOf(r) ?: m) }
            if (op == null || op.second == op.first || !splits(r.type) || r.catalogKey != "${r.type}:${r.nameJa}") Keyed(r.catalogKey, null)
            else Keyed("${r.catalogKey}:${op.second}", parentKeyOf(r))
        }
    }

    /**
     * The main operator of a station, from its lines by operator: JR when JR is there, else the one with the most lines
     * there, else the first by name. The same from a file and from the database ([splitExisting]), so both give one key.
     */
    fun mainOf(lines: Map<String, Set<String>>): String =
        if (JR in lines) JR else lines.entries.sortedWith(compareBy({ -it.value.size }, { it.key })).first().key

    /** Items and line rows to add, and line rows to take away, to split stations already in the database. */
    data class Split(val items: List<Item>, val add: List<LineStation>, val remove: List<Pair<String, String>>)

    /**
     * The split done on the phone's own data, from each station's lines (2026-12-22): a phone on region packs keeps the
     * packs it has until they change, and a restored backup comes from before, so the import alone would not split
     * them. Gives the same items and keys as importing the station's rows would; an operator item already there is used.
     */
    fun splitExisting(items: List<Item>, lineStations: List<LineStation>, now: Long, newId: () -> String): Split {
        val byKey = items.filter { it.catalogKey != null }.associateBy { it.catalogKey }
        val linesOf = lineStations.groupBy { it.itemId }
        val add = mutableListOf<Item>()
        val addLs = mutableListOf<LineStation>()
        val remove = mutableListOf<Pair<String, String>>()
        items.filter { it.type == ItemType.EKI_STAMP && it.parentItemId == null && it.catalogKey == "${ItemType.EKI_STAMP}:${it.nameJa}" }.forEach { st ->
            val rows = linesOf[st.id].orEmpty()
            val byOp = rows.groupBy { operatorOf(it.lineId) }.mapValues { (_, l) -> l.map { it.lineId }.toSet() }
            if (byOp.size < 2) return@forEach
            val main = mainOf(byOp)
            byOp.keys.filter { it != main }.forEach { op ->
                val key = "${st.catalogKey}:$op"
                val child = byKey[key] ?: st.copy(
                    id = newId(), catalogKey = key, parentItemId = st.id, coverPhotoId = null, noneHereAt = null, editedAt = null,
                    lineName = null, subTypeId = null, createdAt = now, updatedAt = now,
                ).also { add += it }
                rows.filter { operatorOf(it.lineId) == op }.forEach { r ->
                    addLs += LineStation(r.lineId, child.id, r.seq)
                    remove += r.lineId to st.id
                }
            }
        }
        return Split(add, addLs, remove)
    }

    /** The rows the start-up pass imports, and the items it may write (by key). */
    data class TagPass(val rows: List<Map<String, String>>, val keys: Set<String>)

    /**
     * The start-up pass over the app's own catalogue ([CatalogAndBackup.ensureStationOperators]): the Ekitags by line
     * at stations on the phone ([has]: a key on the phone). Each such station's tag rows go in whole, JR East's row
     * without a line too, so the keys come out as a pack's do. Keyed alone, another railway's row took the station's
     * own key and wrote its date and line onto JR East's Ekitag (Ueno and Omiya, phone check 2027-01-02). Only tags
     * by line the phone does not have are written: a pack's rows stay as the pack gave them.
     */
    fun tagPass(maps: List<Map<String, String>>, has: (String) -> Boolean): TagPass {
        val tags = maps.filter { it["type"]?.trim() == ItemType.EKITAG.name }
        val stations = tags.filter { !it["line_id"].isNullOrBlank() }.mapNotNull { it["name_ja"]?.trim() }
            .filter { has("${ItemType.EKI_STAMP}:$it") }.toSet()
        val rows = tags.filter { it["name_ja"]?.trim() in stations }
        val parsed = rows.mapNotNull { CatalogRow.from(it).getOrNull() }
        val write = keys(parsed).zip(parsed).filter { (k, r) -> r.lineId != null && !has(k.key) }.map { it.first.key }.toSet()
        return TagPass(rows, write)
    }

    /** The station's main item: the main stamp, for a stamp or an Ekitag alike. */
    private fun parentKeyOf(r: CatalogRow) = "${ItemType.EKI_STAMP}:${r.nameJa}"

    /**
     * What an import writes for station rows, worked out on the whole file at once: items by key, each line's stations
     * pointing to the right operator's item, and the old line rows that pointed another operator's line to the main
     * item (they must go: an upsert keeps them, and only a pack update prunes).
     */
    data class LinePlan(val stations: List<LineStation>, val stale: List<Pair<String, String>>)

    fun linePlan(rows: List<CatalogRow>, keyed: List<Keyed>, idOf: (String) -> String?): LinePlan {
        val stations = mutableListOf<LineStation>()
        val stale = mutableListOf<Pair<String, String>>()
        rows.forEachIndexed { i, r ->
            if (r.lineId == null || r.lineSeq == null) return@forEachIndexed
            val id = idOf(keyed[i].key) ?: return@forEachIndexed
            stations += LineStation(r.lineId, id, r.lineSeq)
            keyed[i].parentKey?.let { p -> idOf(p)?.takeIf { it != id }?.let { stale += r.lineId to it } }
        }
        return LinePlan(stations, stale)
    }
}

/** The items a catalogue import writes, by key, from the whole file at once (pure, for tests). */
object CatalogImportPlan {
    /**
     * One item per key in [keyed] (a station on two lines of one operator is two rows of one item). An item you
     * edited stays as you made it (owner, 2026-11-08). Another operator's item points to its station's main item, here
     * or in [existing].
     */
    fun items(
        rows: List<CatalogRow>, keyed: List<StationOperators.Keyed>, existing: Map<String?, Item>, now: Long,
        /** Only these items are written ([StationOperators.TagPass.keys]); null: every one. */
        only: Set<String>? = null, newId: () -> String,
    ): Map<String, Item> {
        val items = LinkedHashMap<String, Item>()
        rows.forEachIndexed { i, row ->
            items.getOrPut(keyed[i].key) {
                val before = existing[keyed[i].key]
                if (before?.editedAt != null) before else row.toItem(before, newId(), now).copy(catalogKey = keyed[i].key)
            }
        }
        keyed.filter { it.parentKey != null }.associate { it.key to it.parentKey!! }.forEach { (key, parentKey) ->
            val parent = (items[parentKey] ?: existing[parentKey])?.id ?: return@forEach
            items[key]?.let { if (it.parentItemId != parent) items[key] = it.copy(parentItemId = parent) }
        }
        return if (only == null) items else items.filterKeys { it in only }
    }

    /**
     * The rows that would change the kind of something with finds (adding matrix, 2026-12-31: a row reusing the
     * collected Matsudai stamp's key as a goshuin turned the stamp into a goshuin): such a row is left out and reported,
     * and the thing keeps its kind and finds. [existing] by catalogue key; [hasFinds] by item id, cover finds included.
     */
    fun kindChanges(rows: List<CatalogRow>, existing: Map<String?, Item>, hasFinds: (String) -> Boolean): List<IndexedValue<CatalogRow>> =
        rows.withIndex().filter { (_, r) -> existing[r.catalogKey]?.let { it.type != r.type && hasFinds(it.id) } == true }
}
