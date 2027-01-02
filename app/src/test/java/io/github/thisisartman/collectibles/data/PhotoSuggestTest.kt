package io.github.thisisartman.collectibles.data

import io.github.thisisartman.collectibles.data.PhotoSuggest.Rule
import io.github.thisisartman.collectibles.data.PhotoSuggest.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * #206: where a photo goes from the text on it. Invented text, and text the Poco's own reader (ML Kit) read off the
 * owner's photos on 2026-11-28 (quoted as read). The photos themselves are in [ownersPhotos].
 */
class PhotoSuggestTest {
    private val niigata = "新潟県"
    private val tokyo = "東京都"
    private val known = listOf(
        PhotoSuggest.Known("card", ItemType.MANHOLE_CARD, "架空区 K001", code = "13-199-K001", prefecture = tokyo),
        PhotoSuggest.Known("card2", ItemType.MANHOLE_CARD, "架空区 L102", code = "13-199-L102", prefecture = tokyo),
        PhotoSuggest.Known("urasa", ItemType.EKI_STAMP, "浦佐駅", "Urasa", prefecture = niigata),
        PhotoSuggest.Known("urasa-tag", ItemType.EKITAG, "浦佐駅", "Urasa", prefecture = niigata),
        PhotoSuggest.Known("omiya", ItemType.EKI_STAMP, "大宮駅", "Omiya", prefecture = "埼玉県"),
        PhotoSuggest.Known("hakusan", ItemType.EKI_STAMP, "白山駅", "Hakusan", prefecture = niigata),
        PhotoSuggest.Known("kashiwazaki", ItemType.EKI_STAMP, "柏崎駅", "Kashiwazaki", prefecture = niigata),
        PhotoSuggest.Known("yahiko", ItemType.EKI_STAMP, "弥彦駅", "Yahiko", prefecture = niigata),
        PhotoSuggest.Known("yoshida", ItemType.EKI_STAMP, "吉田駅", "Yoshida", prefecture = niigata),
        PhotoSuggest.Known("niitsu", ItemType.EKI_STAMP, "新津駅", "Niitsu", prefecture = niigata),
        PhotoSuggest.Known("asakusabashi", ItemType.EKI_STAMP, "浅草橋駅", "Asakusabashi", prefecture = tokyo),
        PhotoSuggest.Known("gotokuji", ItemType.GOSHUIN, "豪徳寺", prefecture = tokyo),
        PhotoSuggest.Known("museum", ItemType.MUSEUM_STAMP, "新津鉄道資料館", prefecture = niigata),
    )
    private val asakusaToei = PhotoSuggest.Known("asakusa-a", ItemType.EKI_STAMP, "浅草駅 (都営浅草線)", prefecture = tokyo)
    private val asakusaGinza = PhotoSuggest.Known("asakusa-g", ItemType.EKI_STAMP, "浅草駅 (銀座線)", prefecture = tokyo)

    private fun s(text: String, screenshot: Boolean = false, with: List<PhotoSuggest.Known> = known, region: Set<String>? = null) =
        PhotoSuggest.suggest(text, screenshot, with, region)

    // Cards

    @Test fun aCardCodeIsThatCardWithItsCoverPosition() {
        val r = s("マンホールカード\n13－199－K001\n北緯35°41'12.3\" 東経139°33'44.5\"")!!
        assertEquals(Rule.CARD, r.rule)
        assertEquals(Target.Existing("card"), r.target)
        assertEquals(PhotoBundle.CARD, r.kind)
        assertEquals(35.687, r.cover!!.lat, 1e-3)
    }

    @Test fun aMisreadCardLetterStillFindsTheOneCard() = assertEquals(Target.Existing("card2"), s("13-199-I102")!!.target)

    @Test fun aCardNotOnThePhoneStaysUnsorted() = assertNull(s("15-999-Z001"))

    // Stations

    @Test fun aStationNameIsItsStamp() {
        val r = s("上越線\n浦佐駅\n毘沙門堂")!!
        assertEquals(Rule.STATION, r.rule)
        assertEquals(Target.Existing("urasa"), r.target)
    }

    @Test fun pocoReadsOfStationsThatAreRight() {
        assertEquals(Target.Existing("urasa"), s("上意峰清佐駅\nJöetsu Line Urasa\nSta.\nVicitedエUTfttire\n上越線浦佐駅\nJõetsu Line Urasa Sta.")!!.target)
        // 線 lost and 柏 read as 格
        assertEquals(Target.Existing("kashiwazaki"), s("·山の自然\n信越本峰格崎駅\nと海·山の自然\n信越ネ線格崎駅)")!!.target)
        assertEquals(Target.Existing("hakusan"), s("白山駅\n寒後線白山駅)")!!.target)
        // The first letter lost: 草橋 is still 浅草橋
        assertEquals(Target.Existing("asakusabashi"), s("ASAKuSABASHI ta\nlearest -to our\noUY Tobyo\n花火。\n草橋駅\nASAKUSABASHI ta")!!.target)
    }

    @Test fun aScreenshotOfAStationIsItsEkitag() {
        val r = s("浦佐駅 URASA", screenshot = true)!!
        assertEquals(Rule.EKITAG, r.rule)
        assertEquals(Target.Existing("urasa-tag"), r.target)
        assertEquals(PhotoKind.EKITAG, r.kind)
    }

    @Test fun aStationNotOnThePhoneStaysUnsorted() = assertNull(s("京成線\n四ツ木駅"))

    @Test fun misreadNamesAreNeverMadeIntoNewStations() {
        // The Poco's reads of 吉田駅 and 新津駅: Unsorted, not 越役田駅 or 警駅
        assertNull(s("越役\n田駅"))
        assertNull(s("☆ x歴史と鉄道と、\n信越本線新\\取\nNittu駅\n歴史と鉄道と、\n信越本線新:警駅"))
        assertNull(s("いハを心三ネ田駅"))
    }

    @Test fun anExactNameBeatsALongerOneStartingWithIt() {
        val read = "浅駅!\nASAKUSA STA\n営浅草線\n|浅草駅\nASAKUSA STA"
        // Only 浅草橋 on the phone: 浅草 read in full before 駅 is not it; nor is 片倉, close to ASAKUSA in English
        val katakura = PhotoSuggest.Known("katakura", ItemType.EKI_STAMP, "片倉駅", "Katakura", prefecture = tokyo)
        assertNull(s(read, with = known + katakura, region = setOf(tokyo)))
        // 浅草駅 of your own: that one
        assertEquals(Target.Existing("asakusa-a"), s(read, with = known + asakusaToei)!!.target)
        // Two 浅草駅: the line on the stamp decides
        assertEquals(Target.Existing("asakusa-a"), s(read, with = known + asakusaToei + asakusaGinza)!!.target)
        // Two and no line to tell them apart: unsorted
        assertNull(s("浅草駅", with = known + asakusaToei + asakusaGinza))
    }

    @Test fun oneLetterOffOnlyWhenTheOneStationThatCloseInTheRegion() {
        // The Poco read 弥彦駅 as 称彦駅
        assertEquals(Target.Existing("yahiko"), s("称彦駅", region = setOf(niigata))!!.target)
        // Not in the photos' region: unsorted
        assertNull(s("称彦駅", region = setOf(tokyo)))
        // Not guessed at all on the first pass
        assertNull(s("称彦駅", region = emptySet()))
        // Two stations that close: unsorted
        assertNull(s("称彦駅", with = known + PhotoSuggest.Known("x", ItemType.EKI_STAMP, "称原駅", prefecture = niigata), region = setOf(niigata)))
    }

    @Test fun photosReadTogetherGiveTheRegion() {
        val found = PhotoSuggest.suggestAll(listOf(PhotoSuggest.Read("白山駅", false), PhotoSuggest.Read("称彦駅", false)), known)
        assertEquals(listOf(Target.Existing("hakusan"), Target.Existing("yahiko")), found.map { it?.target })
    }

    @Test fun aStationWithAShrineWordIsStillTheStation() = assertEquals(Target.Existing("omiya"), s("大宮駅\n鉄道のまち")!!.target)

    // Goshuin and other stamps: only what is on the phone

    @Test fun aShrineOnThePhoneIsThatShrine() = assertEquals(Target.Existing("gotokuji"), s("大谿山\n豪 徳 寺\n釈迦牟尼仏")!!.target)

    @Test fun aShrineNotOnThePhoneStaysUnsorted() {
        assertNull(s("奉拝\n令和八年五月二十四日\n度津神社"))
        // 白山 is a station too, but there is no 駅
        assertNull(s("新潟\n白山神社"))
    }

    @Test fun museumAndFerryStampsAreOnlyWhatIsOnThePhone() {
        assertEquals(Target.Existing("museum"), s("新潟市\n新津鉄道資料館\n入館記念")!!.target)
        // The Poco's reads: nothing of these names on the phone, so unsorted, not 館記念 or ときわ丸記念
        assertNull(s("館\n入\n記\n「新潟市旅道資料\n館記念。\n来\n館"))
        assertNull(s("ときわ丸記念\nときわ丸乗記念"))
        // A ferry stamp beside a station stamp: never the station
        assertNull(s("線新満駅\nNiigata Stalion\nカーフェリー\n乗船記念」\nま録新潟駅"))
    }

    @Test fun nothingReadableStaysUnsorted() {
        assertNull(s(""))
        assertNull(s("JR EAST\nWelcome to Japan"))
        assertNull(s("寺"))
    }

    @Test fun aPhotoFilesUnlistedPhotosAreTheOnesItsListNeverNames() {
        val parsed = PhotoBundle.parse(
            "photo,kind,match,type,key,name,date\n" +
                "a.jpg,stamp,catalogue,EKI_STAMP,EKI_STAMP:浦佐駅,,\n" +
                "b.jpg,stamp,skip,,,,\n",
        )
        assertEquals(setOf("a.jpg", "b.jpg"), parsed.named)
        // A skipped photo was left out on purpose; the list itself and other files are not photos
        assertEquals(listOf("c.JPG", "d.png"), PhotoBundle.unlisted(listOf("d.png", "a.jpg", "b.jpg", "c.JPG", "notes.txt"), parsed.named))
    }

    /**
     * Not a check: with BULKSUGGEST_DIR set to a folder holding truth.csv (the owner's photos of 2026-11-27 and where
     * each belongs), text.csv (file,text: what a reader read off each; the Poco's ML Kit or Windows OCR) and items.csv
     * (a backup's items), runs the photos together as the share page does and prints how each rule did: right, wrong
     * (one tap from a mis-filed photo) or unsorted (left for the person). The photos and their text stay out of the repo.
     */
    @Test fun ownersPhotos() {
        val dir = System.getenv("BULKSUGGEST_DIR")?.let(::File)
        assumeTrue("BULKSUGGEST_DIR not set", dir?.isDirectory == true)
        dir!!
        val items = Csv.parseWithHeader(File(dir, "items.csv").readText().removePrefix("﻿"))
        val known = items.mapNotNull { m ->
            val type = runCatching { ItemType.valueOf(m["type"].orEmpty()) }.getOrNull() ?: return@mapNotNull null
            PhotoSuggest.Known(m["id"]!!, type, m["name_ja"]!!, m["name_romaji"]?.ifEmpty { null }, m["code"]?.ifEmpty { null }, m["prefecture"]?.ifEmpty { null })
        }
        val keyOf = items.associate { it["id"]!! to it["catalog_key"].orEmpty() }
        val text = Csv.parseWithHeader(File(dir, "text.csv").readText().removePrefix("﻿")).associate { it["file"]!! to it["text"].orEmpty() }
        val truth = Csv.parseWithHeader(File(dir, "truth.csv").readText().removePrefix("﻿"))
        val found = PhotoSuggest.suggestAll(truth.map { PhotoSuggest.Read(text[it["file"]].orEmpty(), false) }, known)
        val ruleOf = mapOf(
            ItemType.MANHOLE_CARD to Rule.CARD, ItemType.EKI_STAMP to Rule.STATION, ItemType.EKITAG to Rule.EKITAG,
            ItemType.GOSHUIN to Rule.GOSHUIN, ItemType.MUSEUM_STAMP to Rule.OTHER_STAMP,
        )
        val byRule = linkedMapOf<Rule, IntArray>()
        val lines = mutableListOf<String>()
        truth.forEachIndexed { i, t ->
            val type = ItemType.valueOf(t["type"]!!)
            val key = t["key"].orEmpty()
            val sug = found[i]
            val score = byRule.getOrPut(ruleOf.getValue(type)) { IntArray(3) }
            val outcome = when {
                sug == null -> 2
                // Right: the item it belongs to. A photo whose item isn't on the phone is never right when suggested
                sug.type == type && (sug.target as? Target.Existing)?.let { keyOf[it.id] == key && key.isNotEmpty() } == true -> 0
                else -> 1
            }
            score[outcome]++
            lines += "${t["file"]}\t$type ${key.ifEmpty { t["name"] }}\t${listOf("right", "wrong", "unsorted")[outcome]}\t${sug?.rule} ${(sug?.target as? Target.Existing)?.id?.let { keyOf[it] }}"
        }
        byRule.forEach { (r, s) -> println("$r: ${s[0]} right, ${s[1]} wrong, ${s[2]} unsorted of ${s.sum()}") }
        lines.forEach(::println)
        File(dir, "result.txt").writeText(lines.joinToString("\n"))
    }
}
