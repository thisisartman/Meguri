package io.github.thisisartman.collectibles.data

import java.util.Locale

/**
 * A trip in parts, by train and by road (owner, 2026-12-09: "include driving in trip mode", train and car in one trip).
 * A train part runs between two stations on the bundled lines; a road part goes through places in order, from a Google
 * Maps driving link or picked in the app, along a road route fetched once when the trip is planned.
 */
sealed interface TripPart {
    /** By train between two stations; an end is null while it is still being picked. */
    data class Rail(val from: String?, val to: String?, val localOnly: Boolean = false) : TripPart

    /** By road through [points] in order; [shape] is the road route, empty until it has been fetched. */
    data class Road(val points: List<RoadPoint>, val shape: List<Pair<Double, Double>> = emptyList()) : TripPart

    val complete: Boolean
        get() = when (this) {
            is Rail -> from != null && to != null
            is Road -> points.size >= 2
        }
}

/** A place a road part goes through. Its [id] is its position, so a tick on it survives the part being edited. */
data class RoadPoint(val name: String, val lat: Double, val lng: Double) {
    val id: String get() = roadId(lat, lng)
}

/** A stop that is a place rather than a station: "pt:37.17,138.92" to about a metre. */
fun roadId(lat: Double, lng: Double): String = String.format(Locale.US, "pt:%.5f,%.5f", lat, lng)

fun isRoadId(id: String): Boolean = id.startsWith("pt:")

/** One stop of the whole trip with its name and place, for Trip mode's "get off next" and the alerts. */
data class StopPoint(val id: String, val name: String, val lat: Double, val lng: Double)

/** Parts to and from text for preferences and saved state: no JSON library, so unit tests run on the JVM. */
object TripParts {
    private const val PART = '\u001e'
    private const val FIELD = '\u001f'
    private const val POINT = '\u001d'
    private const val VALUE = '\u001c'

    fun encode(parts: List<TripPart>): String = parts.joinToString(PART.toString()) { p ->
        when (p) {
            is TripPart.Rail -> listOf("R", p.from.orEmpty(), p.to.orEmpty(), if (p.localOnly) "1" else "0").joinToString(FIELD.toString())
            is TripPart.Road -> listOf(
                "D",
                p.points.joinToString(POINT.toString()) { listOf(clean(it.name), it.lat.toString(), it.lng.toString()).joinToString(VALUE.toString()) },
                Polyline.encode(p.shape),
            ).joinToString(FIELD.toString())
        }
    }

    fun decode(text: String?): List<TripPart> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.split(PART).mapNotNull { s ->
            val f = s.split(FIELD)
            when (f.firstOrNull()) {
                "R" -> TripPart.Rail(f.getOrNull(1)?.ifEmpty { null }, f.getOrNull(2)?.ifEmpty { null }, f.getOrNull(3) == "1")
                "D" -> TripPart.Road(
                    f.getOrNull(1).orEmpty().split(POINT).filter { it.isNotEmpty() }.mapNotNull { pt ->
                        val v = pt.split(VALUE)
                        val lat = v.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
                        val lng = v.getOrNull(2)?.toDoubleOrNull() ?: return@mapNotNull null
                        RoadPoint(v[0], lat, lng)
                    },
                    runCatching { Polyline.decode(f.getOrNull(2).orEmpty()) }.getOrDefault(emptyList()),
                )
                else -> null
            }
        }
    }

    private fun clean(s: String) = s.filter { it != PART && it != FIELD && it != POINT && it != VALUE }
}

/** Google's encoded polyline (precision 5), which OSRM returns: a road route in a few kB of text. */
object Polyline {
    fun decode(s: String): List<Pair<Double, Double>> {
        val out = ArrayList<Pair<Double, Double>>()
        var i = 0
        var lat = 0
        var lng = 0
        while (i < s.length) {
            for (k in 0..1) {
                var shift = 0
                var result = 0
                var b: Int
                do {
                    b = s[i++].code - 63
                    result = result or ((b and 0x1f) shl shift)
                    shift += 5
                } while (b >= 0x20)
                val d = if (result and 1 != 0) (result shr 1).inv() else result shr 1
                if (k == 0) lat += d else lng += d
            }
            out += lat / 1e5 to lng / 1e5
        }
        return out
    }

    fun encode(points: List<Pair<Double, Double>>): String = buildString {
        var pLat = 0
        var pLng = 0
        for ((la, ln) in points) {
            val lat = Math.round(la * 1e5).toInt()
            val lng = Math.round(ln * 1e5).toInt()
            part(lat - pLat); part(lng - pLng)
            pLat = lat; pLng = lng
        }
    }

    private fun StringBuilder.part(v: Int) {
        var x = if (v < 0) (v shl 1).inv() else v shl 1
        while (x >= 0x20) { append(((0x20 or (x and 0x1f)) + 63).toChar()); x = x shr 5 }
        append((x + 63).toChar())
    }
}

/** A train part's lines: the fastest, or local lines only when [TripPart.Rail.localOnly] and there are any. */
fun RailGraph.legsFor(p: TripPart.Rail): List<Leg>? {
    val f = p.from ?: return null
    val t = p.to ?: return null
    val fast = route(f, t)
    val local = route(f, t, avoid = setOf(RailGraph.SHINKANSEN))
    return if (p.localOnly && local != null) local else fast ?: local
}
