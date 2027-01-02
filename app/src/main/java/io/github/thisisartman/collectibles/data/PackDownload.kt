package io.github.thisisartman.collectibles.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Region downloads that continue where they stopped (0.8.5, Poco pass 5: Cancel then Download again, and Retry,
 * started at 0). A pack's file is downloaded into a part file named after the pack's checksum, kept on Cancel and on a
 * failure; the next Download or Retry asks the server for the rest with a range, as the update's download does
 * ([UpdateResume]). A newer version of the file has another checksum, so it never continues an older version's bytes;
 * the whole file is still checked against the index's size and SHA-256 before it is used.
 */
object PackDownload {
    /** The part file of [p]: "JP-15-map.pmtiles.0123456789ab.part". */
    fun partName(p: Pack): String = "${p.file}.${p.sha256.take(12)}.part"

    /** True for a part file of a pack whose file is [file], of any version (and the old unversioned ".part"). */
    fun isPartOf(name: String, file: String): Boolean = name.endsWith(".part") && name.startsWith("$file.")

    /** Part files in [names] that belong to no pack of [index] at its current version: they can't be continued. */
    fun staleParts(names: Collection<String>, index: PackIndex?): List<String> {
        val keep = index?.packs?.map { partName(it) }?.toSet().orEmpty()
        return names.filter { it.endsWith(".part") && it !in keep }
    }

    /**
     * Downloads [url] into [part], continuing from the bytes already in it. [limit] is the file's size in the
     * index: more (A6) deletes the part and fails with [SafeFiles.TooBig]; fewer fails with an IOException and keeps it. [stop] ends it with [RegionPacks.Stopped], keeping the
     * part. A lost connection also keeps it. [onBytes] gets the bytes in the part, from where it continued.
     */
    fun fetch(url: String, part: File, limit: Long, userAgent: String, stop: () -> Boolean, onBytes: (Long) -> Unit) {
        var offset = UpdateResume.rangeFrom(part.length(), limit)
        if (offset == 0L) part.delete()
        var c = open(url, offset, userAgent)
        try {
            when (UpdateResume.answer(offset, c.responseCode, c.getHeaderField("Content-Range"))) {
                is UpdateResume.Answer.Append -> Unit
                // The whole file came: the part starts again
                UpdateResume.Answer.Restart -> offset = 0
                // The range was refused (416) or answered from elsewhere: ask for the whole file
                UpdateResume.Answer.Again -> {
                    c.disconnect(); offset = 0; part.delete()
                    c = open(url, 0, userAgent)
                    if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode} for $url")
                }
                UpdateResume.Answer.Fail -> throw IOException("HTTP ${c.responseCode} for $url")
            }
            onBytes(offset)
            c.inputStream.use { input ->
                FileOutputStream(part, offset > 0).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var n = offset
                    var last = offset
                    while (true) {
                        if (stop()) throw RegionPacks.Stopped()
                        val r = input.read(buf)
                        if (r < 0) break
                        n += r
                        if (n > limit) { out.close(); part.delete(); throw SafeFiles.TooBig("more than the $limit bytes the index gives") }
                        out.write(buf, 0, r)
                        if (n - last > 256 * 1024) { onBytes(n); last = n }
                    }
                    onBytes(n)
                    // A connection that ends early can read as the end of the file: the part is kept to continue
                    if (n < limit) throw IOException("ended at $n of $limit bytes")
                }
            }
        } finally {
            c.disconnect()
        }
    }

    private fun open(url: String, from: Long, userAgent: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", userAgent)
        if (from > 0) setRequestProperty("Range", "bytes=$from-")
    }
}
