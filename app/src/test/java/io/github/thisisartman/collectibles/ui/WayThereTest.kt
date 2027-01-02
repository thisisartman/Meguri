package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Acquisition
import io.github.thisisartman.collectibles.data.Csv
import io.github.thisisartman.collectibles.data.FindWithPhotos
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import io.github.thisisartman.collectibles.data.Via
import io.github.thisisartman.collectibles.ui.ItemPageTest.Companion.row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Item pages, Task 5.2: Way there, with Last confirmed from your own visits and the address opening Google Maps. */
class WayThereTest {
    private fun day(s: String) = LocalDate.parse(s).atTime(12, 0).atZone(ZoneId.of("Asia/Tokyo")).toInstant().toEpochMilli()
    private fun find(s: String, itemId: String = "a001") = FindWithPhotos(Acquisition(id = "f-$s", itemId = itemId, acquiredAt = day(s), via = Via.MANUAL, createdAt = 1), emptyList())
    private val a001Row = row("a001", ItemType.MANHOLE_CARD, found = 2, code = "15-100-A001", address = "新潟県新潟市中央区古町通七番町995-7")
    private val a001 = a001Row.item.copy(placeName = "新潟古町まちみなと情報館", municipality = "新潟市")

    @Test fun lastConfirmedIsYourLatestVisit() {
        val c = lastConfirmed(a001Row, listOf(find("2026-11-06"), find("2026-04-01")))!!
        assertEquals(day("2026-11-06"), c.day)
        assertEquals(LastConfirmed.Source.YOUR_VISIT, c.source)
        assertEquals(R.string.way_confirmed_card, c.what)
    }

    @Test fun aStampSaysTheStampIsStillThere() =
        assertEquals(R.string.way_confirmed_stamp, lastConfirmed(row("s", ItemType.EKI_STAMP, found = 1), listOf(find("2026-12-22", "s")))!!.what)

    // Ekitag is in Stamps (2027-01-02), but there is no stamp to find: it reads Still there, as before
    @Test fun anEkitagSaysStillThere() {
        assertEquals(R.string.way_confirmed_other, lastConfirmed(row("t", ItemType.EKITAG, found = 1), listOf(find("2026-12-22", "t")))!!.what)
        val own = row("o", ItemType.CUSTOM, found = 1)
        val stamps = io.github.thisisartman.collectibles.data.CollectibleGroup.STAMPS
        assertEquals(R.string.way_confirmed_other, lastConfirmed(own, listOf(find("2026-12-22", "o")), stamps, onPhone = true)!!.what)
        assertEquals(R.string.way_confirmed_stamp, lastConfirmed(own, listOf(find("2026-12-22", "o")), stamps, onPhone = false)!!.what)
    }

    @Test fun nothingCollectedNothingConfirmed() = assertNull(lastConfirmed(a001Row, emptyList()))

    @Test fun theAddressOpensMapsAtTheAddress() =
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=%E6%96%B0%E6%BD%9F%E7%9C%8C%E6%96%B0%E6%BD%9F%E5%B8%82%E4%B8%AD%E5%A4%AE%E5%8C%BA" +
                "%E5%8F%A4%E7%94%BA%E9%80%9A%E4%B8%83%E7%95%AA%E7%94%BA995-7",
            addressUrl(a001),
        )

    @Test fun noAddressFallsBackToThePlace() {
        val url = addressUrl(a001.copy(address = null))!!
        assertTrue(url, url.endsWith(mapsEncode(placeQuery(a001))))
        assertTrue(url, url.contains("%20"))
    }

    @Test fun everythingRoutesByThePlaceName() =
        ItemType.entries.forEach { assertTrue(it.name, directionsByName(it)) }

    // Round 3 part 2: every address shown must open at that address. Each item in the bundled catalogue with an
    // address gives a Maps link holding exactly that address
    @Test fun everyCatalogueAddressOpensMapsAtThatAddress() {
        val file = listOf(File("src/main/assets/catalogue/trip-niigata.csv"), File("app/src/main/assets/catalogue/trip-niigata.csv")).first { it.exists() }
        val rows = Csv.parseWithHeader(file.readText())
        var checked = 0
        rows.forEach { r ->
            val address = r["address"]?.takeIf { it.isNotBlank() } ?: return@forEach
            val type = runCatching { ItemType.valueOf(r["type"].orEmpty()) }.getOrNull() ?: return@forEach
            val item = Item(
                id = r["catalog_key"].orEmpty(), type = type, nameJa = r["name_ja"].orEmpty(), address = address, placeName = r["place_name"],
                municipality = r["municipality"], origin = Origin.SEED, createdAt = 0, updatedAt = 0,
            )
            assertEquals(item.id, "https://www.google.com/maps/search/?api=1&query=" + mapsEncode(address.trim()), addressUrl(item))
            checked++
        }
        assertTrue("no addresses read", checked > 10)
    }
}
