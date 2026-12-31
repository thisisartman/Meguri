package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.photo.CardTrim
import io.github.thisisartman.collectibles.photo.PhotoSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The clear bugs the adding matrix found (AddMatrixTest, 2026-12-31) and the leftovers of the kind-swap fix, one test
 * each where the rule is pure. The ones that need the repository are in AddFixesTest.
 */
class AddMatrixBugsTest {

    // ---- Two copies of one picture in one Add photos batch ----

    private fun shot(uri: String, item: String?, look: Long?, addAnyway: Boolean = false) = AddPhotos.P(
        uri, SharedPhoto(uri, takenAt = 1_000_000L), false, null, null,
        if (item != null) listOf(AddPhotos.Cand(item, item, null, AddPhotos.Why.PICKED)) else emptyList(),
        if (item != null) 0 else null, PhotoKind.STAMP, 1_000_000L, null, look = look, addAnyway = addAnyway,
    )

    @Test fun `two copies of one picture in a batch add it once`() {
        val rows = AddPhotos.plan(listOf(shot("a", "stamp", 0x0F0F0F0FL), shot("copy", "stamp", 0x0F0F0F0FL)), emptyMap())
        val added = rows.filter(AddPhotos::adds).flatMap { it.group.shots }.map { it.uri }
        assertEquals(listOf("a"), added)
        // The copy shows as Already added, on the thing the first copy goes to
        assertEquals("stamp", rows.single { it.outcome == AddPhotos.Outcome.ALREADY }.first.already?.itemId)
    }

    @Test fun `a copy added anyway is added, and different pictures are both added`() {
        val anyway = AddPhotos.plan(listOf(shot("a", "stamp", 0x0F0F0F0FL), shot("copy", "stamp", 0x0F0F0F0FL, addAnyway = true)), emptyMap())
        assertEquals(2, anyway.filter(AddPhotos::adds).sumOf { it.photos })
        val two = AddPhotos.plan(listOf(shot("a", "stamp", 0L), shot("b", "stamp", -1L)), emptyMap())
        assertEquals(2, two.filter(AddPhotos::adds).sumOf { it.photos })
        // A copy picked onto another thing is that thing's photo
        val elsewhere = AddPhotos.plan(listOf(shot("a", "stamp", 0x0F0F0F0FL), shot("copy", "tag", 0x0F0F0F0FL)), emptyMap())
        assertEquals(2, elsewhere.filter(AddPhotos::adds).sumOf { it.photos })
    }

    // ---- Tokamachi's Ekitag screen naming JR East ----

    // As the catalogue makes them: JR East's tag keeps the station's key and its line (飯山線) names no company
    private val tagJr = PhotoSuggest.Known("toka-tag-jr", ItemType.EKITAG, "十日町駅", "Tokamachi Station",
        operator = EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:十日町駅", "飯山線"))
    private val tagHk = PhotoSuggest.Known("toka-tag-hk", ItemType.EKITAG, "十日町駅", "Tokamachi Station",
        operator = EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:十日町駅:HOKUETSU", "ほくほく線"))

    private fun screen(company: String?) = listOfNotNull("12:41", "エリアで探す", company, "十日町駅", "10P", "獲得！", "十日町駅", "スタンプ獲得！", "2026.12.29", "×").joinToString("\n")

    @Test fun `a Tokamachi screen naming JR East is JR East's tag`() {
        val text = screen("JR東日本")
        assertEquals(EkitagScreen.Answer.One(tagJr), EkitagScreen.answer("十日町駅", text, listOf(tagJr, tagHk)))
        val p = AddPhotos.build(SharedPhoto("s"), text, true, null, listOf(tagJr, tagHk))
        assertEquals("toka-tag-jr", p.chosen?.itemId)
        assertEquals(AddPhotos.Section.READY, p.section)
    }

    @Test fun `a Tokamachi screen naming no company or Hokuetsu is still answered as before`() {
        assertTrue(EkitagScreen.answer("十日町駅", screen(null), listOf(tagJr, tagHk)) is EkitagScreen.Answer.Choose)
        assertEquals(EkitagScreen.Answer.One(tagHk), EkitagScreen.answer("十日町駅", screen("北越急行"), listOf(tagJr, tagHk)))
        // Two tags whose company is unknown: still asked
        val other = tagHk.copy(id = "other", operator = null)
        assertTrue(EkitagScreen.answer("十日町駅", screen("JR東日本"), listOf(tagJr, other)) is EkitagScreen.Answer.Choose)
    }
}
