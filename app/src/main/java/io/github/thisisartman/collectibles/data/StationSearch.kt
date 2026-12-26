package io.github.thisisartman.collectibles.data

/**
 * The search in Trip's station picker (round 6 on the phone: one letter froze the app for minutes, a pattern made
 * for every comparison of 1,500 stations on the main thread). Each station's keys ([MapsLink.stationKey]) are worked
 * out once per list ([entries]); a search ([rank]) then only compares strings, works out each match's order once, and
 * keeps the first [LIMIT]. The screen runs both off the main thread. Pure, for tests.
 */
object StationSearch {
    /** At most this many stations are listed for a search: the picker shows a few screens of them. */
    const val LIMIT = 200

    /** One station as the search sees it: its names, their keys, the name it sorts by and where it is. */
    class Entry<T>(val row: T, val names: List<String>, val keys: List<String>, val label: String, val lat: Double?, val lng: Double?)

    fun <T> entries(rows: List<T>, names: (T) -> List<String>, label: (T) -> String, position: (T) -> Pair<Double, Double>?): List<Entry<T>> =
        rows.map { r ->
            val n = names(r)
            val p = position(r)
            Entry(r, n, n.map(MapsLink::stationKey), label(r), p?.first, p?.second)
        }

    /**
     * The stations [q] finds, best first: names that are the search ("niigata" is Niigata before Niigata
     * Daigaku-mae), then names that start so, then the rest; within each, nearest to [here] (when known, by
     * [distance]), then by name. All of them, nearest first, for an empty search.
     */
    fun <T> rank(
        entries: List<Entry<T>>, q: String, here: Pair<Double, Double>?,
        distance: (Double, Double, Double, Double) -> Double, limit: Int = LIMIT,
    ): List<T> {
        val blank = q.isBlank()
        val k = MapsLink.stationKey(q)
        val t = q.trim()
        class Hit(val e: Entry<T>, val rank: Int, val dist: Double)
        val hits = ArrayList<Hit>()
        for (e in entries) {
            val found = blank || e.keys.any { it.contains(k) } || e.names.any { it.contains(t, ignoreCase = true) }
            if (!found) continue
            val rank = when {
                blank -> 0
                e.keys.any { it == k } -> 0
                e.keys.any { it.startsWith(k) } -> 1
                else -> 2
            }
            val d = if (here != null && e.lat != null && e.lng != null) distance(here.first, here.second, e.lat, e.lng) else 0.0
            hits += Hit(e, rank, d)
        }
        hits.sortWith(compareBy<Hit> { it.rank }.thenBy { it.dist }.thenBy { it.e.label })
        return hits.asSequence().take(limit).map { it.e.row }.toList()
    }
}
