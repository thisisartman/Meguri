package io.github.thisisartman.collectibles.data

/**
 * The kept looks of stored pictures ([PictureLook]), one line each: the picture's address, a tab, its look in hex. Kept
 * by address, so a photo cut again or edited (a new file name) is looked at again. Only looks worked out are kept: a
 * picture that could not be read has no line, so it is tried again next time. Pure, for tests.
 */
object LookCache {
    /**
     * The cache file's name. A new name for each way of working out looks, so looks kept by an older build are never
     * used: 0.8.4's first build kept them by photo id, read straight down to 72 px, with "-" for one it could not read
     * and never tried again (Poco, 2026-12-27).
     */
    const val FILE = "picture_looks_v2.txt"

    /** Files kept by older builds, deleted when the cache is first read. */
    val OLD = listOf("picture_looks.txt")

    fun parse(lines: Sequence<String>): HashMap<String, Long> {
        val m = HashMap<String, Long>()
        for (line in lines) {
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) continue
            val look = line.substring(tab + 1).toULongOrNull(16)?.toLong() ?: continue
            m[line.substring(0, tab)] = look
        }
        return m
    }

    fun format(looks: Map<String, Long?>): String =
        looks.entries.filter { it.value != null && '\n' !in it.key && '\t' !in it.key }
            .joinToString("") { (address, look) -> address + "\t" + look!!.toULong().toString(16) + "\n" }
}
