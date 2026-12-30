package io.github.thisisartman.collectibles.ui

import androidx.annotation.StringRes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.thisisartman.collectibles.R
import io.github.thisisartman.collectibles.data.Item
import io.github.thisisartman.collectibles.data.ItemType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** English mode: romaji everywhere (Japanese if no romaji); Japanese mode: Japanese. */
fun Item.displayName(japanese: Boolean): String = if (japanese) nameJa else nameRomaji ?: nameJa

/**
 * A tile's name, short enough for two lines (owner, 2026-11-09: "Urasa Station · Ekit…", "Michi-no-Eki Kurosu Ten T…"
 * were cut off). "Michi-no-Eki" goes, and an Ekitag is told apart from its station by a badge on the tile. A station
 * keeps "Station" (owner, 2026-12-09: "Yairo" alone did not say it was a station). Item pages keep the full name.
 */
fun Item.tileLabel(japanese: Boolean): String = TileName.short(displayName(japanese), type, japanese)

object TileName {
    fun short(name: String, type: ItemType, japanese: Boolean): String = when (type) {
        ItemType.ROADSIDE_STATION ->
            if (japanese) name.removePrefix("道の駅").trim() else name.removePrefix("Michi-no-Eki").removePrefix("Michi-no-eki").trim()
        // "Niigata-ken (Ryuiki Gesuido) A001" was cut before its code (#146): the part in brackets goes
        // and the data's " · " shows as a comma (trial 0.8.2: no middle-dot joins on screen)
        ItemType.MANHOLE_CARD -> name.replace(Regex("\\s*[(（][^)）]*[)）]\\s*"), " ").replace(" · ", ", ").trim()
        else -> name
    }.ifBlank { name }
}

/**
 * A short name for lists inside one collection (owner, 2026-11-08): a manhole card loses the part in brackets,
 * so "Saitama-ken (Ryuiki Gesuido) A001" reads "Saitama-ken A001"; everything else keeps its tile name.
 */
@androidx.compose.runtime.Composable
fun Item.shortName(japanese: Boolean): String =
    if (type == ItemType.MANHOLE_CARD) displayName(japanese).replace(Regex("\\s*[(（][^)）]*[)）]\\s*"), " ").replace(" · ", ", ").trim()
    else tileLabel(japanese)

/**
 * A manhole card's name as a title and a subtitle (owner, 2026-11-09: "Tsubame · 20 years as one city" in one line
 * was hard to read). The design is the title ("20 years as one city"), the place and code the subtitle
 * ("Tsubame · 15-213-E001"). A card with no design name ("Niigata-shi B001") keeps its name, with the code under it.
 * Pure, for tests.
 */
object CardName {
    fun split(nameJa: String, nameRomaji: String?, municipality: String?, code: String?, japanese: Boolean): Pair<String, String?> {
        val (place, design) = if (japanese || nameRomaji == null) {
            val m = municipality?.takeIf { it.isNotBlank() && nameJa.startsWith("$it ") }
            if (m != null) m to nameJa.removePrefix("$m ").trim() else nameJa to null
        } else {
            val i = nameRomaji.indexOf(" · ")
            if (i > 0) nameRomaji.substring(0, i) to nameRomaji.substring(i + 3).trim() else nameRomaji to null
        }
        val short = code?.substringAfterLast('-')
        // "新潟市 B001" splits as place and "B001", which is the code, not a design
        if (design.isNullOrBlank() || design == short) {
            if (short != null && place.endsWith(" $short")) return place.removeSuffix(" $short").trim() to code
            return place to code?.takeIf { it !in place }
        }
        return design to listOfNotNull(place, code).joinToString(", ")
    }
}

fun Item.cardTitle(japanese: Boolean): Pair<String, String?> =
    if (type == ItemType.MANHOLE_CARD) CardName.split(nameJa, nameRomaji, municipality, code, japanese) else displayName(japanese) to null

/** The other script, shown on the item page in English mode only. */
fun Item.secondaryName(japanese: Boolean): String? = if (japanese) null else nameJa.takeIf { nameRomaji != null && it != nameRomaji }

private val PREFECTURES_EN = mapOf(
    "北海道" to "Hokkaido", "青森県" to "Aomori", "岩手県" to "Iwate", "宮城県" to "Miyagi", "秋田県" to "Akita",
    "山形県" to "Yamagata", "福島県" to "Fukushima", "茨城県" to "Ibaraki", "栃木県" to "Tochigi", "群馬県" to "Gunma",
    "埼玉県" to "Saitama", "千葉県" to "Chiba", "東京都" to "Tokyo", "神奈川県" to "Kanagawa", "新潟県" to "Niigata",
    "富山県" to "Toyama", "石川県" to "Ishikawa", "福井県" to "Fukui", "山梨県" to "Yamanashi", "長野県" to "Nagano",
    "岐阜県" to "Gifu", "静岡県" to "Shizuoka", "愛知県" to "Aichi", "三重県" to "Mie", "滋賀県" to "Shiga",
    "京都府" to "Kyoto", "大阪府" to "Osaka", "兵庫県" to "Hyogo", "奈良県" to "Nara", "和歌山県" to "Wakayama",
    "鳥取県" to "Tottori", "島根県" to "Shimane", "岡山県" to "Okayama", "広島県" to "Hiroshima", "山口県" to "Yamaguchi",
    "徳島県" to "Tokushima", "香川県" to "Kagawa", "愛媛県" to "Ehime", "高知県" to "Kochi", "福岡県" to "Fukuoka",
    "佐賀県" to "Saga", "長崎県" to "Nagasaki", "熊本県" to "Kumamoto", "大分県" to "Oita", "宮崎県" to "Miyazaki",
    "鹿児島県" to "Kagoshima", "沖縄県" to "Okinawa",
)

/** Prefecture in the current language (romaji in English mode; unknown names unchanged). */
fun prefectureName(ja: String, japanese: Boolean): String = if (japanese) ja else PREFECTURES_EN[ja] ?: ja

@StringRes
fun ItemType.label(): Int = when (this) {
    ItemType.MANHOLE_CARD -> R.string.type_manhole
    ItemType.GOSHUIN -> R.string.type_goshuin
    ItemType.EKI_STAMP -> R.string.type_eki
    ItemType.EKITAG -> R.string.type_ekitag
    ItemType.CUSTOM -> R.string.type_custom
    ItemType.DAM_CARD -> R.string.type_dam
    ItemType.MUSEUM_STAMP -> R.string.type_museum
    ItemType.ROADSIDE_STATION -> R.string.type_roadside
    ItemType.PLACE -> R.string.type_place
    ItemType.PLACE_CARD -> R.string.type_place_card
    ItemType.FERRY_STAMP -> R.string.type_ferry
}

/** Short text inside a seal: the design code for manhole cards, else the start of the name. */
fun Item.sealLabel(japanese: Boolean): String {
    if (type == ItemType.MANHOLE_CARD && code != null) return code.substringAfterLast('-').take(4)
    val name = displayName(japanese).removeSuffix("駅").removeSuffix("-eki").removeSuffix(" Station")
    return if (japanese || nameRomaji == null) name.take(2) else name.filter { it.isLetter() }.take(3).uppercase()
}

fun formatDistance(meters: Double): Pair<Int, String> =
    if (meters < HERE_M) R.string.here to ""
    else if (meters < 1000) R.string.m to (Math.round(meters / 10.0) * 10).toString()
    else R.string.km to if (meters < 10_000) String.format(Locale.US, "%.1f", meters / 1000) else Math.round(meters / 1000).toString()

/** "21 finds, 119 items, 1 photo" in the app's language; photos left out when null. */
fun countsText(res: android.content.res.Resources, finds: Int, items: Int, photos: Int? = null): String =
    listOfNotNull(
        res.getQuantityString(R.plurals.finds, finds, finds),
        res.getQuantityString(R.plurals.items, items, items),
        photos?.let { res.getQuantityString(R.plurals.photos, it, it) },
    ).joinToString(res.getString(R.string.count_sep))

/** What a screen reader says for a control, when its visible label alone would not say which item it acts on. */
fun androidx.compose.ui.Modifier.spoken(text: String): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.semantics { contentDescription = text })

/** "Collected" or "Still to get", read with a row or a stamp slot. */
fun androidx.compose.ui.Modifier.collectedState(text: String): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.semantics { stateDescription = text })

/**
 * The catalogue's station notes are one of two fixed English sentences (the generator wrote them, and an older
 * backup carries the earlier one). Japanese mode shows them in Japanese; any other note is shown as written.
 * A proper fix is a Japanese notes column in the catalogue (open item, schema v2).
 */
private val GENERATED_STATION_NOTES = setOf(
    "Paper stamp not confirmed at this station. Map data © OpenStreetMap contributors.",
    "Station position from OpenStreetMap (ODbL). Whether this station has a paper stamp is not checked.",
)

// Shown in place of the generator's notes, in the app's own voice (the OpenStreetMap credit is in About)
private const val STATION_NOTE_EN = "Not every station has a stamp. If you can't see one, ask at the ticket gate."
private const val STATION_NOTE_JA = "スタンプがない駅もあります。見当たらないときは改札で聞いてみてください。"

/** The generated "not every station has a stamp" note: a tip for finding one, useless once you have it (review St4, #324). */
fun isStationTip(note: String?): Boolean = note?.trim() in GENERATED_STATION_NOTES

fun localNote(note: String, japanese: Boolean): String =
    if (note.trim() in GENERATED_STATION_NOTES) (if (japanese) STATION_NOTE_JA else STATION_NOTE_EN) else ekitagNote(note, japanese) ?: note

// The catalogue's Ekitag notes: "Ekitag since 2024-07-12 (JR East Niigata branch). Where the tag is ... Map data ©
// OpenStreetMap contributors." Four lines of raw text with an ISO date (review St5, #324); the map credit is in About
private val EKITAG_NOTE = Regex("""^\s*Ekitag since (\d{4})-(\d{2})-(\d{2})(?:\s*\(([^)]*)\))?\..*""", RegexOption.DOT_MATCHES_ALL)
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** An Ekitag note in the app's own words, or null when [note] isn't one. Pure, for tests. */
internal fun ekitagNote(note: String, japanese: Boolean): String? {
    val m = EKITAG_NOTE.matchEntire(note) ?: return null
    val (y, mo, d) = m.destructured
    val month = mo.toInt(); val day = d.toInt()
    if (month !in 1..12 || day !in 1..31) return null
    val branch = m.groups[4]?.value?.takeIf { it.isNotBlank() }
    return if (japanese) "${y}年${month}月${day}日からエキタグあり" + (branch?.let { "（$it）" } ?: "") + "。タッチする場所はエキタグアプリで確認できます。"
    else "Ekitag since $day ${MONTHS[month - 1]} $y" + (branch?.let { " ($it)" } ?: "") + ". The Ekitag app shows where to tap it."
}

/** The separator between parts of a line: ", " in English (owner, 2026-12-07, trial board 1B; " | " from 2026-12-02, the dot before), "・" in Japanese. */
@androidx.compose.runtime.Composable
fun sep(): String = androidx.compose.ui.res.stringResource(R.string.sep)

fun formatDate(ms: Long, japanese: Boolean): String =
    SimpleDateFormat(if (japanese) "yyyy/MM/dd" else "yyyy-MM-dd", Locale.US).format(Date(ms))

fun formatDateTime(ms: Long, japanese: Boolean): String =
    SimpleDateFormat(if (japanese) "yyyy/MM/dd" else "yyyy-MM-dd", Locale.US).format(Date(ms)) + " " + Dates.time(ms)

fun formatTime(ms: Long): String = Dates.time(ms)

/** Closer than this, a distance reads "here": GPS is not more exact than that. */
const val HERE_M = 25.0

/** Search: case-insensitive, macrons and long-vowel spellings folded (Jōetsu = Joetsu = Jouetsu). */
fun foldForSearch(s: String): String = s.lowercase(Locale.ROOT)
    .replace('ō', 'o').replace('ū', 'u').replace('ā', 'a').replace('ē', 'e').replace('ī', 'i')
    .replace("ou", "o").replace("uu", "u").replace("oo", "o")
    .replace(Regex("[\\s\\-・()（）]"), "")

fun Item.matches(query: String): Boolean {
    val q = foldForSearch(query)
    if (q.isEmpty()) return true
    return listOfNotNull(nameJa, nameRomaji, code, municipality, placeName).any { foldForSearch(it).contains(q) }
}

/** The plural name of a kind, for filters and section titles. */
fun ItemType.pluralLabel(): Int = when (this) {
    ItemType.MANHOLE_CARD -> R.string.type_manhole_plural
    ItemType.EKI_STAMP -> R.string.type_eki_plural
    ItemType.DAM_CARD -> R.string.type_dam_plural
    ItemType.MUSEUM_STAMP -> R.string.type_museum_plural
    ItemType.ROADSIDE_STATION -> R.string.type_roadside_plural
    ItemType.PLACE -> R.string.type_place_plural
    ItemType.EKITAG -> R.string.type_ekitag_plural
    ItemType.PLACE_CARD -> R.string.type_place_card_plural
    ItemType.FERRY_STAMP -> R.string.type_ferry_plural
    else -> label()
}
