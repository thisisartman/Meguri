package io.github.thisisartman.collectibles.data

/** Minimal RFC 4180 CSV: quoted fields, doubled quotes, CRLF or LF, UTF-8 BOM stripped. */
object Csv {
    /** [keepBlank]: blank rows stay, so a row's index is its row in the spreadsheet (a list's mistakes are told by row, #326). */
    fun parse(text: String, keepBlank: Boolean = false): List<List<String>> {
        val s = text.removePrefix("﻿")
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(c)
            } else when (c) {
                '"' -> quoted = true
                ',' -> { row.add(field.toString()); field.clear() }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.clear(); rows.add(row); row = mutableListOf() }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return if (keepBlank) rows else rows.filter { r -> r.any { it.isNotBlank() } }
    }

    /** Rows as maps keyed by the header row (trimmed, lower-case). */
    fun parseWithHeader(text: String): List<Map<String, String>> {
        val rows = parse(text)
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }
        return rows.drop(1).map { r -> header.indices.associate { header[it] to (r.getOrNull(it)?.trim() ?: "") } }
    }

    fun escape(v: Any?): String {
        val s = v?.toString() ?: return ""
        return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    fun line(vararg values: Any?): String = values.joinToString(",") { escape(it) } + "\n"
}

/**
 * One catalogue row as read from the CSV (docs/CSV_FORMAT.md). An eki-stamp row may also name the
 * railway line it is on and its place along that line.
 */
data class CatalogRow(
    val type: ItemType,
    val catalogKey: String,
    val code: String?,
    val nameJa: String,
    val nameRomaji: String?,
    val series: String?,
    val releaseDate: String?,
    val prefecture: String?,
    val municipality: String?,
    val placeName: String?,
    val address: String?,
    val placePhone: String?,
    val lat: Double?,
    val lng: Double?,
    val hoursText: String?,
    val closedDays: String?,
    val notes: String?,
    val sourceUrl: String?,
    val lineId: String?,
    val lineNameJa: String?,
    val lineNameRomaji: String?,
    val lineSeq: Int?,
    /** Optional columns `cover_lat`, `cover_lng` (#203): where the card's cover is; older files have neither. */
    val coverLat: Double? = null,
    val coverLng: Double? = null,
    /**
     * Optional column `availability` (`confirmed` or `unconfirmed`, 2026-12): only region packs built without sources
     * carry it. Such a row is the catalogue's whole say on its source and notes, so a reload clears what an older pack left.
     */
    val availability: String? = null,
    /**
     * Optional columns of schema v12 (item pages): `building_spot` (where in the building), `handout_status`
     * (`suspended` or `ended`) with `handout_since` (an ISO day), `official_text` (the hand-out text as published),
     * `price_yen` (the listed price), and `line_colour` (`#RRGGBB`, the row's line). Older files have none of them.
     */
    val buildingSpot: String? = null,
    val handoutStatus: String? = null,
    val handoutSince: String? = null,
    val officialText: String? = null,
    val priceYen: Int? = null,
    val lineColour: Long? = null,
) {
    companion object {
        /** Reads one CSV map; returns null with a reason when the row cannot be used. */
        fun from(m: Map<String, String>): Result<CatalogRow> = runCatching {
            fun v(k: String) = m[k]?.trim()?.ifEmpty { null }
            val type = ItemType.valueOf(v("type")?.uppercase() ?: error("missing type"))
            val nameJa = v("name_ja") ?: error("missing name_ja")
            val code = v("code")
            val key = v("catalog_key") ?: when (type) {
                ItemType.MANHOLE_CARD -> "MANHOLE_CARD:" + (code ?: error("manhole card without code"))
                else -> "$type:$nameJa"
            }
            // A cover position is both numbers in Japan or none: a bad one leaves the card without it rather than unread
            val coverLat = v("cover_lat")?.toDoubleOrNull()
            val coverLng = v("cover_lng")?.toDoubleOrNull()
            val cover = coverLat != null && coverLng != null && CoverCoords.inJapan(coverLat, coverLng)
            // The place position too: half of one (a lat with no lng) leaves the row without it (review C6)
            val lat = v("lat")?.toDouble()
            val lng = v("lng")?.toDouble()
            val placed = lat != null && lng != null
            CatalogRow(
                type, key, code, nameJa, v("name_romaji"), v("series"), v("release_date"), v("prefecture"), v("municipality"),
                v("place_name"), v("address"), v("place_phone"), if (placed) lat else null, if (placed) lng else null,
                v("hours_text"), v("closed_days"), v("notes"), v("source_url"),
                v("line_id"), v("line_name_ja"), v("line_name_romaji"), v("line_seq")?.toInt(),
                coverLat = if (cover) coverLat else null, coverLng = if (cover) coverLng else null,
                availability = v("availability"),
                buildingSpot = v("building_spot"),
                // Only what Meguri knows how to show: the two statuses, a real day, a whole number of yen
                handoutStatus = v("handout_status")?.lowercase()?.takeIf { it in HANDOUT_STATUSES },
                handoutSince = v("handout_since")?.takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess },
                officialText = v("official_text"),
                priceYen = v("price_yen")?.toIntOrNull()?.takeIf { it >= 0 },
                lineColour = lineColour(v("line_colour")),
            )
        }

        val HANDOUT_STATUSES = setOf("suspended", "ended")

        /** A line colour as the packs write it, `#RRGGBB` (the `#` optional), as opaque ARGB; null for anything else. */
        fun lineColour(s: String?): Long? =
            s?.trim()?.removePrefix("#")?.takeIf { it.length == 6 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
                ?.toLong(16)?.or(0xFF000000L)
    }

    /** The item to store, keeping an existing item's id, creation time and anything the CSV leaves empty. */
    fun toItem(existing: Item?, id: String, now: Long): Item = Item(
        id = existing?.id ?: id,
        type = type,
        catalogKey = catalogKey,
        code = code ?: existing?.code,
        nameJa = nameJa,
        nameRomaji = nameRomaji ?: existing?.nameRomaji,
        series = series ?: existing?.series,
        releaseDate = releaseDate ?: existing?.releaseDate,
        prefecture = prefecture ?: existing?.prefecture,
        municipality = municipality ?: existing?.municipality,
        placeName = placeName ?: existing?.placeName,
        address = address ?: existing?.address,
        placePhone = placePhone ?: existing?.placePhone,
        lat = lat ?: existing?.lat,
        lng = lng ?: existing?.lng,
        hoursText = hoursText ?: existing?.hoursText,
        closedDays = closedDays ?: existing?.closedDays,
        // A pack without sources (it has `availability`) replaces the old link and credit notes; places you
        // edited never reach here (the import skips them)
        notes = if (availability != null) notes else notes ?: existing?.notes,
        sourceUrl = if (availability != null) sourceUrl else sourceUrl ?: existing?.sourceUrl,
        origin = existing?.origin ?: Origin.CSV_IMPORT,
        parentItemId = existing?.parentItemId,
        createdAt = existing?.createdAt ?: now,
        updatedAt = now,
        // Yours, not the catalogue's: a reload keeps them
        customTypeId = existing?.customTypeId,
        noneHereAt = existing?.noneHereAt,
        placeKind = existing?.placeKind,
        subTypeId = existing?.subTypeId,
        // An Ekitag's line from the catalogue (a station with several operators' tags) when you have not picked one
        lineName = existing?.lineName ?: lineNameJa.takeIf { type == ItemType.EKITAG },
        coverPhotoId = existing?.coverPhotoId,
        editedAt = existing?.editedAt,
        // The pair together: the catalogue's when it has one, else the one you already had (from a scan, say)
        coverLat = if (coverLat != null) coverLat else existing?.coverLat,
        coverLng = if (coverLat != null) coverLng else existing?.coverLng,
        // The catalogue's when it gives one, else yours or the one already there (item pages, v12)
        buildingSpot = buildingSpot ?: existing?.buildingSpot,
        priceYen = priceYen ?: existing?.priceYen,
        // A pack without sources (it has `availability`) is the whole say on the status and its text, as on notes:
        // a status the pack no longer gives is cleared
        handoutStatus = if (availability != null) handoutStatus else handoutStatus ?: existing?.handoutStatus,
        handoutSince = if (availability != null) handoutSince else handoutSince ?: existing?.handoutSince,
        officialText = if (availability != null) officialText else officialText ?: existing?.officialText,
    )
}
