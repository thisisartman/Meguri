package io.github.thisisartman.collectibles.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

/**
 * The Ekitag app's "stamp acquired" screen in Add photos (owner, 2026-12-31: Higashi-Hanno's screen was taken for
 * Minami-Senju, Kawagoe's was not recognised either). The texts are shaped like the phone reader's output for these
 * screens: the clock, the dimmed header behind the card, the stamp's own text, the 10P bubble, the name, スタンプ獲得！ and
 * the day. No picture of the owner's is used.
 */
class EkitagScreenTest {
    private val higashiHanno = """
        12:41
        エリアで探す
        東飯能駅
        Higashi-Hannō Sta.
        10P
        獲得！
        東飯能駅
        スタンプ獲得！
        2026.12.31
        ×
    """.trimIndent()

    private val kawagoe = """
        9:05
        エリアで探す
        JR東日本
        川越駅
        KAWAGOE Sta.
        10P獲得！
        川越駅
        スタンプ獲得 ！
        2026.12.31
    """.trimIndent()

    private val hanno = """
        13:02
        エリアで探す
        飯能駅
        Hannō Sta.
        10P獲得！
        飯能 駅
        スタンプ獲得！
        2026.12.31
    """.trimIndent()

    // A station no catalogue has
    private val nowhere = """
        10:15
        エリアで探す
        稚内駅
        Wakkanai Sta.
        10P獲得！
        稚内駅
        スタンプ獲得！
        2026.12.30
    """.trimIndent()

    // The catalogue after the Hanno data: one Ekitag per company at Higashi-Hanno and Kawagoe, Seibu's alone at Hanno,
    // Minami-Senju's JR one, and names a letter off that a loose match would take
    private val known = listOf(
        PhotoSuggest.Known("hh-tag-jr", ItemType.EKITAG, "東飯能駅", "Higashi-Hanno Station", prefecture = "埼玉県", operator = "JR"),
        PhotoSuggest.Known("hh-tag-seibu", ItemType.EKITAG, "東飯能駅", "Higashi-Hanno Station", prefecture = "埼玉県", operator = "SEIBU"),
        PhotoSuggest.Known("hh-stamp-jr", ItemType.EKI_STAMP, "東飯能駅", "Higashi-Hanno Station", prefecture = "埼玉県", operator = "JR"),
        PhotoSuggest.Known("kw-tag-jr", ItemType.EKITAG, "川越駅", "Kawagoe Station", prefecture = "埼玉県", operator = "JR"),
        PhotoSuggest.Known("kw-tag-tobu", ItemType.EKITAG, "川越駅", "Kawagoe Station", prefecture = "埼玉県", operator = "TOBU"),
        PhotoSuggest.Known("hanno-tag", ItemType.EKITAG, "飯能駅", "Hanno Station", prefecture = "埼玉県", operator = "SEIBU"),
        PhotoSuggest.Known("ms-tag", ItemType.EKITAG, "南千住駅", "Minami-Senju Station", prefecture = "東京都", operator = "JR"),
        PhotoSuggest.Known("ms-stamp", ItemType.EKI_STAMP, "南千住駅", "Minami-Senju Station", prefecture = "東京都"),
        PhotoSuggest.Known("near1", ItemType.EKITAG, "稚内西駅", "Wakkanai-Nishi Station", prefecture = "東京都", operator = "JR"),
        PhotoSuggest.Known("near2", ItemType.EKITAG, "椎内駅", "Shiinai Station", prefecture = "東京都", operator = "JR"),
    )

    // As 0.8.4 had it: Higashi-Hanno's two station stamps, no Ekitag there; Minami-Senju's Ekitag
    private val known084 = listOf(
        PhotoSuggest.Known("hh-stamp-jr", ItemType.EKI_STAMP, "東飯能駅", "Higashi-Hanno Station", prefecture = "埼玉県", operator = "JR"),
        PhotoSuggest.Known("hh-stamp-seibu", ItemType.EKI_STAMP, "東飯能駅", "Higashi-Hanno Station", prefecture = "埼玉県", operator = "SEIBU"),
        PhotoSuggest.Known("ms-tag", ItemType.EKITAG, "南千住駅", "Minami-Senju Station", prefecture = "東京都", operator = "JR"),
        PhotoSuggest.Known("ms-stamp", ItemType.EKI_STAMP, "南千住駅", "Minami-Senju Station", prefecture = "東京都"),
    )

    private fun noon(y: Int, m: Int, d: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis

    /** Read as the app does: the suggester over the batch (the file not named as a screenshot), then the review. */
    private fun review(text: String, k: List<PhotoSuggest.Known> = known, photo: SharedPhoto = SharedPhoto("u")): AddPhotos.P {
        val screenshot = PhotoSuggest.looksLikeEkitag(text)
        val found = PhotoSuggest.suggestAll(listOf(PhotoSuggest.Read(text, screenshot)), k)
        return AddPhotos.build(photo, text, screenshot, found[0], k)
    }

    @Test fun `the screen is known by スタンプ獲得, spaced out or not`() {
        listOf(higashiHanno, kawagoe, hanno, nowhere, "ス タ ン プ 獲 得 ！", "スタンプを獲得しました", "スタンプ\n獲得！").forEach {
            assertTrue(it, EkitagScreen.isScreen(it))
        }
        // The 10P bubble alone, a points banner, a station stamp, an event page: not the screen
        listOf("10P獲得！", "ポイント獲得！\nキャンペーン中", "JR東日本\n十日町駅\n2026.12.20", "スタンプラリー\n獲得ポイント").forEach {
            assertFalse(it, EkitagScreen.isScreen(it))
        }
    }

    @Test fun `スタンプ misread as ス夕ンプ, a kanji for タ, is still the screen, its name and day read`() {
        val misread = higashiHanno.replace("スタンプ獲得！", "ス夕ンプ獲得！")
        assertTrue(EkitagScreen.isScreen(misread))
        assertEquals("東飯能駅", EkitagScreen.station(misread))
        assertEquals(noon(2026, 12, 31), EkitagScreen.date(misread))
        assertEquals(AddPhotos.Problem.WHICH_COMPANY, review(misread).problem)
        // The line lost altogether: the 10P bubble's 獲得 with the stamp's name above it
        val lost = "エリアで探す\n川越駅\nKAWAGOE Sta.\n10P獲得！\n2026.12.31"
        assertTrue(EkitagScreen.isScreen(lost))
        assertEquals("川越駅", EkitagScreen.station(lost))
    }

    @Test fun `a JR line on the dimmed page does not name the company`() {
        val p = review(kawagoe.replace("JR東日本\n", "").replace("エリアで探す", "エリアで探す\nJR川越線"))
        assertNull(p.pick)
        assertEquals(AddPhotos.Problem.WHICH_COMPANY, p.problem)
    }

    @Test fun `the name is the 駅 line above スタンプ獲得, not the header or the stamp's text`() {
        assertEquals("東飯能駅", EkitagScreen.station(higashiHanno))
        assertEquals("川越駅", EkitagScreen.station(kawagoe))
        assertEquals("飯能駅", EkitagScreen.station(hanno))
        assertEquals("稚内駅", EkitagScreen.station(nowhere))
        // Read as one line with スタンプ獲得
        assertEquals("東飯能駅", EkitagScreen.station("エリアで探す\n10P獲得！\n東飯能駅 スタンプ獲得！\n2026.12.31"))
        // The line under the stamp not read: the name the stamp prints, JR東日本 beside it left out
        assertEquals("川越駅", EkitagScreen.station("エリアで探す\nJR東日本川越駅\n10P獲得！\nスタンプ獲得！\n2026.12.31"))
    }

    @Test fun `the day under スタンプ獲得 is the day collected, over the file's day`() {
        assertEquals(noon(2026, 12, 31), EkitagScreen.date(higashiHanno))
        // A day printed above (in the stamp) is not the day collected
        assertEquals(noon(2026, 12, 31), EkitagScreen.date("開業 2015.03.14\n東飯能駅\nスタンプ獲得！\n2026.12.31"))
        // Saved a week later: the screen's day counts
        val later = SharedPhoto("u", takenAt = noon(2027, 1, 7))
        val p = review(higashiHanno, photo = later)
        assertEquals(noon(2026, 12, 31), p.date)
        assertEquals(noon(2026, 12, 31), p.tagDate)
        // A file with no time takes the screen's clock on its day
        val untimed = review(higashiHanno)
        val c = Calendar.getInstance().apply { timeInMillis = untimed.date!! }
        assertEquals(31, c.get(Calendar.DAY_OF_MONTH)); assertEquals(12, c.get(Calendar.HOUR_OF_DAY)); assertEquals(41, c.get(Calendar.MINUTE))
    }

    @Test fun `Higashi-Hanno with an Ekitag per company asks which, never another station`() {
        val p = review(higashiHanno)
        assertEquals(PhotoKind.EKITAG, p.kind)
        assertTrue(p.screenshot)
        assertEquals("東飯能駅", p.read)
        assertNull(p.pick)
        assertEquals(AddPhotos.Problem.WHICH_COMPANY, p.problem)
        assertEquals(listOf("hh-tag-jr", "hh-tag-seibu"), p.cands.map { it.itemId })
        // Each says its company, as both are "Higashi-Hanno Station"
        assertEquals(listOf("JR", "SEIBU"), p.cands.map { it.part })
        assertEquals(AddPhotos.Line.WhichCompany, AddPhotos.needsLine(p))
        // No Yes in the row: Yes would take the first company
        assertFalse(AddPhotos.canSayYes(p))
        assertTrue(AddPhotos.logLines(1, 1, p)[0].contains("which company"))
    }

    @Test fun `Kawagoe with JR東日本 in its stamp is JR East's Ekitag, taken`() {
        val p = review(kawagoe)
        assertEquals(0, p.pick)
        assertNull(p.problem)
        assertEquals("kw-tag-jr", p.chosen?.itemId)
        assertEquals(PhotoKind.EKITAG, p.kind)
        assertEquals(AddPhotos.Section.READY, p.section)
        assertEquals("kw-tag-jr", (PhotoSuggest.suggest(kawagoe, true, known)?.target as PhotoSuggest.Target.Existing).id)
    }

    @Test fun `Kawagoe with no company in its stamp asks which`() {
        val p = review(kawagoe.replace("JR東日本\n", ""))
        assertNull(p.pick)
        assertEquals(listOf("kw-tag-jr", "kw-tag-tobu"), p.cands.map { it.itemId })
        assertNull(PhotoSuggest.suggest(kawagoe.replace("JR東日本\n", ""), true, known))
    }

    @Test fun `Hanno with one Ekitag is taken`() {
        val p = review(hanno)
        assertEquals("hanno-tag", p.chosen?.itemId)
        assertNull(p.problem)
        // Not Higashi-Hanno, whose name holds Hanno's
        assertTrue(p.cands.none { it.itemId!!.startsWith("hh") })
    }

    @Test fun `a station not in the catalogue says so and guesses nothing`() {
        val p = review(nowhere)
        assertEquals("稚内駅", p.read)
        assertNull(p.pick)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, p.problem)
        // Only a spot of your own, on a tap; not 稚内西駅 or 椎内駅, a letter off
        assertEquals(listOf<String?>(null), p.cands.map { it.itemId })
        // No region of the catalogue has it (none found by the catalogue's stations; never by a town of its name)
        assertEquals(AddPhotos.Line.NotInCatalogue, AddPhotos.needsLine(p))
        assertNull(PhotoSuggest.suggestAll(listOf(PhotoSuggest.Read(nowhere, true)), known)[0])
        assertTrue(AddPhotos.logLines(1, 1, p)[0].contains("not in catalogue"))
        assertNull(AddPhotos.regionFor("稚内駅", mapOf("川越" to "埼玉県"), emptyList()))
        // A station in a region the phone does not have: that region's download, as for any name
        val inPack = p.copy(region = "埼玉県")
        assertEquals(AddPhotos.Line.NotInRegions, AddPhotos.needsLine(inPack))
        assertTrue(AddPhotos.logLines(1, 1, inPack)[0].contains("not on phone"))
    }

    @Test fun `in 0_8_4 Higashi-Hanno's screen offers its stamps, saying it has no Ekitag yet, never Minami-Senju`() {
        val p = review(higashiHanno, known084)
        assertEquals(AddPhotos.Problem.NO_EKITAG, p.problem)
        assertNull(p.pick)
        assertEquals(listOf("hh-stamp-jr", "hh-stamp-seibu"), p.cands.map { it.itemId })
        assertEquals(AddPhotos.Line.NoEkitag, AddPhotos.needsLine(p))
        assertTrue(p.cands.none { it.itemId!!.startsWith("ms") })
        assertTrue(AddPhotos.logLines(1, 1, p)[0].contains("no tag in catalogue"))
    }

    @Test fun `a screen that looks like a Minami-Senju screen already added is not Already added`() {
        val p = review(higashiHanno, known084)
        // Every stamp-acquired screen is the same card on a dimmed page: its look matched a Minami-Senju screenshot
        val (on, off) = AddPhotos.lookCounts(p, AddPhotos.Already("ms-stamp", byLook = true), known084)
        assertNull(on)
        assertEquals("Minami-Senju Station", off)
        val shown = p.copy(already = on, lookOff = off)
        assertEquals(AddPhotos.Section.CHECK, shown.section)
        assertTrue(AddPhotos.logLines(1, 1, shown).last().contains("looks like a photo on Minami-Senju Station"))
        // The same file is always already added; a look on the station it names counts too
        assertNotNull(AddPhotos.lookCounts(p, AddPhotos.Already("ms-stamp", byLook = false), known084).first)
        assertNotNull(AddPhotos.lookCounts(p, AddPhotos.Already("hh-stamp-seibu", byLook = true), known084).first)
        // Any other photo goes by its look on the thing it names (Poco, 2027-01-01: a stamp read as 八色駅 was Already
        // added to Kawagoe Station), and by its look alone when nothing is named
        val stamp = AddPhotos.build(SharedPhoto("s"), "南千住駅", false, null, known084)
        assertNull(AddPhotos.lookCounts(stamp, AddPhotos.Already("hh-stamp-jr", byLook = true), known084).first)
        assertNotNull(AddPhotos.lookCounts(stamp, AddPhotos.Already("ms-stamp", byLook = true), known084).first)
        val unnamed = AddPhotos.build(SharedPhoto("s"), "", false, null, known084)
        assertNotNull(AddPhotos.lookCounts(unnamed, AddPhotos.Already("hh-stamp-jr", byLook = true), known084).first)
    }

    @Test fun `a company comes from the key, else the line, else JR East for an Ekitag`() {
        assertEquals("TOBU", EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:川越駅:TOBU", "東武東上線"))
        assertEquals("SEIBU", EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:飯能駅", "西武池袋線"))
        assertEquals("METRO", EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:上野駅:METRO", null))
        assertEquals("JR", EkitagScreen.operatorOf(ItemType.EKITAG, "EKITAG:川越駅", null))
        assertNull(EkitagScreen.operatorOf(ItemType.EKI_STAMP, "EKI_STAMP:川越駅", null))
    }

    // ---- The catalogue that ships in the app, with the Hanno data (experimental/data/hanno_ekitags) ----

    private val rows = Csv.parseWithHeader(File("src/main/assets/catalogue/trip-niigata.csv").readText()).map { CatalogRow.from(it).getOrThrow() }
    private val bundled by lazy {
        val keyed = StationOperators.keys(rows)
        var n = 0
        PhotoSuggest.known(CatalogImportPlan.items(rows, keyed, emptyMap(), 1000L) { "new-${n++}" }.values.toList())
    }
    private fun idOf(type: ItemType, name: String, op: String) = bundled.single { it.type == type && it.nameJa == name && it.operator == op }.id

    @Test fun `with the shipped catalogue each screen goes where it should`() {
        val hh = review(higashiHanno, bundled)
        assertEquals(AddPhotos.Problem.WHICH_COMPANY, hh.problem)
        assertEquals(setOf(idOf(ItemType.EKITAG, "東飯能駅", "JR"), idOf(ItemType.EKITAG, "東飯能駅", "SEIBU")), hh.cands.map { it.itemId }.toSet())
        assertEquals(idOf(ItemType.EKITAG, "川越駅", "JR"), review(kawagoe, bundled).chosen?.itemId)
        val h = review(hanno, bundled)
        assertEquals(idOf(ItemType.EKITAG, "飯能駅", "SEIBU"), h.chosen?.itemId)
        val w = review(nowhere, bundled)
        assertNull(w.pick)
        assertEquals(AddPhotos.Problem.NOT_ON_PHONE, w.problem)
        assertTrue(w.cands.all { it.itemId == null })
    }
}
