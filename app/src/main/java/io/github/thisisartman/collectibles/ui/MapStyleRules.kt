package io.github.thisisartman.collectibles.ui

import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

/** Which style a map draws, and loading it (#266). Pure, for tests. */
internal object MapStyleRules {
    /**
     * Where the map is, to a tenth of a degree (about 10 km): the key the offline-or-online choice is remembered
     * under, so it is made again once a position comes, but not on every fix. Null with no position or pin yet.
     */
    fun rough(at: Pair<Double, Double>?): Pair<Int, Int>? = at?.let { (it.first * 10).roundToInt() to (it.second * 10).roundToInt() }

    /**
     * The offline style only without a connection ([online] false), and then inside a downloaded map (with nothing to go
     * on yet, if there is one). With a connection the online map, which covers the world: the offline style draws only
     * the downloaded prefectures, so a map zoomed out from one was blank around them (owner, S23, 2026-12-01).
     */
    fun offline(available: Boolean, at: Pair<Double, Double>?, online: Boolean = false, covers: (Double, Double) -> Boolean): Boolean =
        available && !online && (at == null || covers(at.first, at.second))

    /** Runs [load]; null when it fails, but a cancelled load stays cancelled, so the map is never set after it (C13). */
    suspend fun <T> loadOrNull(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /**
     * Whether a layer filter is in the old (legacy) filter syntax, by the rule MapLibre itself uses: `in`, `!in`, `!has`
     * and `none` are legacy; a comparison is legacy when it is `[op, "key", value]` with no array in it; `all` and `any`
     * are legacy as soon as one part is. A filter mixing the two is read as legacy, and its expression parts then fail
     * (the offline pack's rail layer has `["==", "kind", "rail"]`).
     */
    fun isLegacyFilter(f: com.google.gson.JsonElement?): Boolean {
        if (f == null || !f.isJsonArray || f.asJsonArray.size() == 0) return false
        val a = f.asJsonArray
        val op = a[0].takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: return false
        return when (op) {
            "in", "!in", "!has", "none" -> true
            "==", "!=", ">", ">=", "<", "<=" -> a.size() == 3 && !a[1].isJsonArray && !a[2].isJsonArray
            "all", "any" -> (1 until a.size()).any { isLegacyFilter(a[it]) }
            else -> false
        }
    }

    /**
     * A rail layer's filter split in two (look C, owner 2026-12-31): open-air track, then tunnels, each the layer's own
     * filter [old] and a tunnel test (the offline pack's `is_tunnel`, the online maps' `brunnel`), written in the same
     * syntax as [old] so MapLibre reads each as one filter. JSON text, for Expression.raw.
     */
    fun railFilters(old: com.google.gson.JsonElement?): Pair<String, String> {
        val base = old?.toString()
        fun all(vararg parts: String?) = parts.filterNotNull().let { if (it.size == 1) it[0] else it.joinToString(", ", "[\"all\", ", "]") }
        return if (old == null || isLegacyFilter(old)) {
            all(base, "[\"!has\", \"is_tunnel\"]", "[\"!=\", \"brunnel\", \"tunnel\"]") to
                all(base, "[\"any\", [\"has\", \"is_tunnel\"], [\"==\", \"brunnel\", \"tunnel\"]]")
        } else {
            val tunnel = "[\"any\", [\"has\", \"is_tunnel\"], [\"==\", [\"get\", \"brunnel\"], \"tunnel\"]]"
            all(base, "[\"!\", $tunnel]") to all(base, tunnel)
        }
    }
}
