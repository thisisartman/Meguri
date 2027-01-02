package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Bug A of the second Poco pass (2027-01-02): a picked photo with EXIF DateTimeOriginal 20 Dec 2026 09:30 and no
 * offset, whose gallery date taken was the file's time (2 Jan 2027 19:24). The find was dated 20 Dec from the EXIF, the
 * photo 2 Jan from the gallery, and the station's square (which prefers the photo's date) said 2 Jan. A photo's date now
 * comes from the same EXIF-first read as its find's.
 */
class PhotoTakenTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(tokyo).toInstant().toEpochMilli()

    private val exifDec20 = SharedPhotoReader.exifMillis("2026:12:20 09:30:00", null, tokyo)!!
    private val fileJan2 = at(2027, 1, 2, 19, 24)

    @Test fun theExifTimeWinsOverTheGallerysDate() {
        assertEquals(at(2026, 12, 20, 9, 30), exifDec20)
        var asked = false
        assertEquals(exifDec20, SharedPhotoReader.firstTime(exifDec20) { asked = true; fileJan2 })
        // The gallery is not even asked when the EXIF has a time
        assertFalse(asked)
    }

    @Test fun withNoExifTimeTheGalleryThenTheName() {
        assertEquals(fileJan2, SharedPhotoReader.firstTime(null) { fileJan2 })
        assertEquals(fileJan2, SharedPhotoReader.storeOrName(fileJan2, "IMG_20261220_093000.jpg"))
        val named = SharedPhotoReader.storeOrName(0, "Screenshot_20261222-094412.png")
        assertEquals(SharedPhotoReader.nameMillis("Screenshot_20261222-094412.png"), named)
        assertNull(SharedPhotoReader.storeOrName(null, "meguri_t_merge_c.jpg"))
        assertNull(SharedPhotoReader.firstTime(null) { null })
    }

    @Test fun aPickedPhotoIsDatedAsItsFind() {
        // The repository's picked-photo info takes its date from SharedPhotoReader, not from the gallery's date taken
        val repo = File("src/main/java/io/github/thisisartman/collectibles/data/CollectionRepository.kt").readText()
        val start = repo.indexOf("private fun pickedInfo(")
        val body = repo.substring(start, repo.indexOf("\n    }\n", start))
        assertTrue(body.contains("SharedPhotoReader.takenAt(context, picked)"))
        assertFalse(body.contains("DATE_TAKEN"))
    }
}
