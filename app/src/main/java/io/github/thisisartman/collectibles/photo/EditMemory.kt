package io.github.thisisartman.collectibles.photo

/**
 * A photo's last saved edit, so the edit screen opens where it was left: each Save cuts the photo again from its kept
 * original, so an edit not remembered was undone by the next Save (owner's screen recording, 2026-12-02: the Sado
 * stamp, straightened and saved, came back crooked when the editor was opened again to switch on Filter).
 *
 * Kept on the photo as one line: `2;turns;degrees;frame;l,t,r,b;corners`, the crop and the corners as shares of the
 * turned picture (so any preview size reads them), `-` for no corners. Pure, for tests.
 *
 * Version 1 lines were saved before round 8 (2026-12-22), when an oval stamp could open in Free and be saved so
 * without the person choosing Free: [legacy] marks them, so [EditReopen] can open such a stamp as Circle with Free again.
 */
data class EditMemory(
    val turns: Int, val degrees: Float, val frame: String, val crop: EditRect, val quad: List<Float>?, val legacy: Boolean = false,
) {
    fun encode(): String = listOf(
        "2", turns.toString(), degrees.toString(), frame,
        listOf(crop.left, crop.top, crop.right, crop.bottom).joinToString(","),
        quad?.joinToString(",") ?: "-",
    ).joinToString(";")

    companion object {
        /** Null for nothing saved, or a line this version can't read (then the edit screen opens as before). */
        fun decode(s: String?): EditMemory? = runCatching {
            val p = s?.split(";") ?: return null
            if (p.size != 6 || (p[0] != "1" && p[0] != "2")) return null
            val c = p[4].split(",").map { it.toFloat() }
            if (c.size != 4 || c.any { it.isNaN() || it < -0.01f || it > 1.01f } || c[2] <= c[0] || c[3] <= c[1]) return null
            val q = if (p[5] == "-") null else p[5].split(",").map { it.toFloat() }.takeIf { l -> l.size == 8 && l.none { it.isNaN() } }
            EditMemory(p[1].toInt(), p[2].toFloat().takeIf { !it.isNaN() } ?: 0f, p[3], EditRect(c[0], c[1], c[2], c[3]), q, legacy = p[0] == "1")
        }.getOrNull()
    }
}
