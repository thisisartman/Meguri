package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * The road route through a road part's places (owner, 2026-12-09: online routing when planning is fine; the trip then
 * works offline). One request when a road part is planned or changed, to an OpenStreetMap car router: FOSSGIS's at
 * routing.openstreetmap.de by default, at most one request a second as its terms ask, the address in the build
 * ([BuildConfig.ROUTER_URL]) rather than in the code, as FOSSGIS recommends. The router keeps requests in its logs.
 */
object RoadRouter {
    sealed interface Result {
        data class Route(val shape: List<Pair<Double, Double>>, val meters: Double) : Result
        data object Offline : Result
        data object NoRoute : Result
    }

    private val lock = Mutex()
    private var lastMs = 0L

    suspend fun route(points: List<RoadPoint>): Result = withContext(Dispatchers.IO) {
        if (points.size < 2) return@withContext Result.NoRoute
        lock.withLock {
            val wait = lastMs + 1_100 - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            lastMs = System.currentTimeMillis()
            val coords = points.joinToString(";") { String.format(Locale.US, "%.6f,%.6f", it.lng, it.lat) }
            val url = BuildConfig.ROUTER_URL + "route/v1/driving/" + coords + "?overview=full&geometries=polyline&steps=false"
            val text = runCatching {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000; readTimeout = 20_000
                    setRequestProperty("User-Agent", UserAgent.value)
                }
                try {
                    if (c.responseCode == 400) return@withLock Result.NoRoute
                    c.inputStream.use { it.readBytes() }.toString(Charsets.UTF_8)
                } finally { c.disconnect() }
            }.getOrElse { return@withLock Result.Offline }
            parse(text) ?: Result.NoRoute
        }
    }

    /** The first route of an OSRM answer: its shape and length. Null when the router found none. */
    fun parse(json: String): Result.Route? {
        val code = Regex("\"code\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.get(1)
        if (code != "Ok") return null
        val geometry = Regex("\"geometry\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1) ?: return null
        val meters = Regex("\"distance\"\\s*:\\s*([0-9.]+)").find(json)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val shape = Polyline.decode(geometry.replace("\\\\", "\\"))
        return if (shape.size >= 2) Result.Route(shape, meters) else null
    }
}
