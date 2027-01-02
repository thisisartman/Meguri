package io.github.thisisartman.collectibles.ui

import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemRow
import io.github.thisisartman.collectibles.data.ItemType
import io.github.thisisartman.collectibles.data.Origin
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which Ekitags a station page gives a square (Places.stationThings). Phone check 2027-01-02 with the 2027-01 packs:
 * JR East's Ekitag (a catalogue row without a line) was hidden beside another railway's lined tag at 27 stations, Ueno
 * and Omiya among them, so the page could not collect it.
 */
class StationEkitagsTest {
    private fun tag(id: String, line: String? = null, finds: Int = 0, origin: Origin = Origin.CSV_IMPORT) = ItemRow(
        Item(id = id, type = ItemType.EKITAG, nameJa = "上野駅", origin = origin, lat = 35.713413, lng = 139.776542, lineName = line, createdAt = 1, updatedAt = 1),
        findCount = finds, lastAt = null, photoUri = null,
    )

    private fun shown(vararg t: ItemRow) = Places.stationThings(t.toList()).map { it.item.id }

    @Test fun `JR East's tag without a line shows beside another railway's`() {
        assertEquals(listOf("jr", "metro"), shown(tag("jr"), tag("metro", line = "東京メトロ銀座線")))
        // In the file's order, whichever comes first (Shinbashi: Yurikamome's row before JR East's)
        assertEquals(listOf("yurikamome", "jr"), shown(tag("yurikamome", line = "ゆりかもめ"), tag("jr")))
    }

    @Test fun `three railways at Omiya each have a square`() {
        assertEquals(listOf("jr", "ns", "tobu"), shown(tag("jr"), tag("ns", line = "ニューシャトル"), tag("tobu", line = "東武アーバンパークライン")))
    }

    @Test fun `your own tag without a line stands for the one without a line`() {
        // Omiya on the phone: your own Ekitag ("Which line?") and JR East's catalogue tag, both without a line: one square
        val yours = tag("yours", origin = Origin.USER)
        assertEquals(listOf("yours", "ns"), shown(yours, tag("jr"), tag("ns", line = "ニューシャトル")))
        // JR East's collected tag keeps its square beside yours
        assertEquals(listOf("yours", "jr", "ns"), shown(yours, tag("jr", finds = 1), tag("ns", line = "ニューシャトル")))
    }

    @Test fun `unchanged where no tag or every tag has a line`() {
        assertEquals(listOf("jr"), shown(tag("jr")))
        // Two catalogue tags without a line, none collected: the first still to get, as before
        assertEquals(listOf("jr"), shown(tag("jr"), tag("jr2")))
        assertEquals(listOf("iiyama", "hokuhoku"), shown(tag("iiyama", line = "飯山線"), tag("hokuhoku", line = "ほくほく線")))
        // A pack that names JR East's tag (JR東日本) shows both as before
        assertEquals(listOf("jr", "metro"), shown(tag("jr", line = "JR東日本"), tag("metro", line = "東京メトロ銀座線")))
    }
}
