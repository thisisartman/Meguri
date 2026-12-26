package io.github.thisisartman.collectibles.data

/**
 * Every city, town, village and Tokyo special ward in Japan (owner, 2026-12-22: "our list of available and searchable
 * locations needs to be widened"), from the app's own copy of OpenStreetMap's boundaries
 * (assets/places/municipalities.csv, made by tools/places/build_municipalities.py; © OpenStreetMap contributors, ODbL).
 * Offline: Nearby's place search finds a place with nothing collectible in it too.
 */
object Municipalities {
    const val ASSET = "places/municipalities.csv"

    enum class Kind { CITY, WARD, TOWN, VILLAGE }

    /** One municipality: its names, kind, prefecture (Japanese), middle and box. */
    data class Town(
        val nameJa: String, val nameEn: String?, val kind: Kind, val prefecture: String,
        val lat: Double, val lng: Double, val south: Double, val west: Double, val north: Double, val east: Double,
    )

    /** The asset's rows; a row that does not read is left out. */
    fun parse(text: String): List<Town> = Csv.parseWithHeader(text).mapNotNull { m ->
        runCatching {
            Town(
                m.getValue("name_ja").trim(), m["name_en"]?.trim()?.ifEmpty { null }, Kind.valueOf(m.getValue("kind").trim()),
                m.getValue("prefecture").trim(), m.getValue("lat").toDouble(), m.getValue("lng").toDouble(),
                m.getValue("south").toDouble(), m.getValue("west").toDouble(), m.getValue("north").toDouble(), m.getValue("east").toDouble(),
            )
        }.getOrNull()?.takeIf { it.nameJa.isNotEmpty() }
    }

    @Volatile private var cache: List<Town>? = null

    /** Read once per run of the app; empty when the asset is missing. */
    fun all(context: android.content.Context): List<Town> = cache ?: synchronized(this) {
        cache ?: runCatching { context.assets.open(ASSET).use { it.readBytes().toString(Charsets.UTF_8) } }
            .map(::parse).getOrDefault(emptyList()).also { cache = it }
    }
}
