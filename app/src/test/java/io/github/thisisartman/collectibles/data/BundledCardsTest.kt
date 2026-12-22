package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The manhole cards in the catalogue that ships in the app, checked against GKP's card list (read 2026-12-22). */
class BundledCardsTest {
    private val cards = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText())
        .map { CatalogRow.from(it).getOrThrow() }.filter { it.type == ItemType.MANHOLE_CARD }
    private val byCode = cards.associateBy { it.code }

    @Test fun eachCodeIsOneRow() {
        assertEquals(cards.size, byCode.size)
    }

    @Test fun seriesThirtyAndTheUrCard() {
        val added = mapOf(
            "15-202-H001" to "新潟県", "15-204-B001" to "新潟県", "15-224-J001" to "新潟県",
            "13-100-S101" to "東京都", "13-209-C001" to "東京都", "00-102-B001" to "東京都",
            "11-207-A001" to "埼玉県", "11-214-A001" to "埼玉県",
        )
        added.forEach { (code, pref) ->
            val row = byCode[code] ?: error("$code missing")
            assertEquals(code, pref, row.prefecture)
            assertTrue(code, row.sourceUrl!!.startsWith("https://"))
            assertEquals(code, if (code == "00-102-B001") "27" else "30", row.series)
        }
        // Not handed out yet: the start date is in the notes, and Kasukabe has no place, so no pin
        assertTrue(byCode["13-100-S101"]!!.notes!!.startsWith("2026-12-26から配布"))
        val kasukabe = byCode["11-214-A001"]!!
        assertTrue(kasukabe.notes!!.startsWith("2027-01-17から配布予定"))
        assertNull(kasukabe.lat)
        assertNull(kasukabe.hoursText)
    }

    @Test fun promotionCardsStayOut() {
        // Never handed out to the public, and not on GKP's list
        assertFalse(byCode.containsKey("13-100-P001"))
        assertFalse(byCode.containsKey("13-203-P001"))
    }

    @Test fun nakanoEndedAndTochoIsSeries29() {
        assertTrue(byCode["13-100-R101"]!!.notes!!.contains("配布終了（2026-10-30時点）"))
        assertEquals("29", byCode["13-100-P101"]!!.series)
    }

    @Test fun countsPerPrefecture() {
        // GKP lists Niigata 51 and Tokyo 104 (with the UR card). Saitama: GKP's 74 less the Japan Sewage Works Agency
        // card (00-101-A001, not in Meguri yet), plus Tokorozawa's two English cards as rows of their own
        assertEquals(mapOf("新潟県" to 51, "東京都" to 104, "埼玉県" to 75), cards.groupingBy { it.prefecture }.eachCount())
    }
}
