package io.github.thisisartman.collectibles.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.thisisartman.collectibles.BuildConfig

/** The release a build belongs to: "0.8.5" for "0.8.5-devrelease" (review H1, #324). */
internal fun releaseName(versionName: String): String = versionName.substringBefore('-')

/**
 * "What's new" on the first open after an update (#77), in the owner's changelog format (2026-11-07): short sections,
 * one item per line, each starting with the feature's name. Never shown on a fresh install.
 */
object WhatsNew {
    private const val PREFS = "whats_new"
    private const val KEY_SEEN = "seen_version_code"

    class Section(val en: String, val ja: String, val items: List<Pair<String, String>>)

    /** Notes for this version; empty means nothing to show. */
    val current: List<Section> = listOf(
        Section(
            "New in 0.8.5", "0.8.5の新機能",
            listOf(
                "Item pages: one page for every place and collectible, with Info, its collectibles and Photos" to "アイテムのページ：場所と集めるものごとに1ページ。「情報」・集めるもの・「写真」のタブ",
                "Place cards and Ferry stamps, and a Back photo for every card" to "山やロープウェイのカードと、フェリーのスタンプ。カードの裏の写真も",
                "Report: a short form, and your mail app opens with the report ready to send" to "報告：短いフォームに答えると、メールアプリに送るだけの報告ができます",
                "Bulk add: tick what you collected from the whole catalogue and add it at once" to "まとめて追加：カタログ全体から集めたものにチェックして、一度に追加",
                "My Book: My Map and Timeline squares under the totals" to "コレクション：合計の下にマイマップとタイムライン",
                "Map: tiles like My Book, and the blue dot always on top" to "地図：コレクションと同じタイル。現在地の青い点はいつもいちばん上に",
                "Stations: lines in their official colours, and Ekitags across Saitama, Tokyo and Gunma" to "駅：路線名を公式の色で表示。埼玉・東京・群馬の駅にエキタグ",
                "Notifications: a failed backup, 14 days with no backup, and region updates" to "通知：バックアップの失敗、14日間バックアップがないとき、地域の更新",
                // Pending PRs: delete a line on release day if its branch has not merged.
                // pending: experimental/feature/custom_spots
                "Custom spots: any photo with no match can be one, and Meguri asks before merging it" to "カスタムスポット：見つからない写真もカスタムスポットに。まとめる前に確認します",
                // pending: experimental/feature/station_lines_fold
                "Station page: many lines fold behind \"+N more\"" to "駅のページ：路線が多いときは「ほかN路線」にまとめます",
                // pending: experimental/feature/line_availability
                "Station page: each line shows its stamp or Ekitag; the rest go to Hidden lines" to "駅のページ：路線ごとにスタンプとエキタグを表示。どちらもない路線は「非表示の路線」へ",
                // pending: experimental/feature/stamps_with_ekitag
                "My Book: Ekitag is in Stamps, and the Digital group is gone" to "コレクション：エキタグは「スタンプ」の中に。「デジタル」はなくなりました",
                // pending: experimental/feature/background_downloads
                "Background downloads: Download, then Install, from the notification, or Install automatically" to "バックグラウンドでダウンロード：通知から「ダウンロード」、次に「インストール」。「自動でインストール」も",
            ),
        ),
        Section(
            "Fixed in 0.8.5", "0.8.5の修正",
            listOf(
                "Add photos: stamps and Ekitags are no longer swapped, and red or yellow framed cards read as cards" to "写真の追加：駅スタンプとエキタグが入れ替わらず、赤や黄色の枠のカードもカードとして読みます",
                "A manhole cover photo no longer collects its card" to "マンホールの写真だけでは、カードを集めたことになりません",
                "Back and Done go one step back, never to an empty page or out of Meguri" to "戻るも「完了」も1つ前へ。空の画面にも、Meguriが閉じることもありません",
                "Open now reads many more opening hours" to "「営業中」がもっと多くの営業時間を読めるようになりました",
            ),
        ),
    )

    /** 0.8.4's notes as it shipped, for the version chips and Changelog. */
    private val v084: List<Section> = listOf(
        Section(
            "New in 0.8.4", "0.8.4の新機能",
            listOf(
                "Add photos: photos grouped by what will happen, one plain line each, and the list stays after Add" to "写真の追加：これからどうなるかでまとめ、1行で説明。追加後も一覧が残ります",
                "Already added: a photo already in Meguri is skipped, with Add anyway" to "追加済み：Meguriにある写真は追加しません。「それでも追加」もできます",
                "Photo editor: Circle, Square and Free; Free puts handles on your shape" to "写真の編集：円・四角・自由。「自由」で形にハンドルが付きます",
                "Stations with two operators: a stamp for each operator and an Ekitag for each line" to "2社の駅：会社ごとのスタンプと、路線ごとの駅タグ",
                "My Book: your categories in four groups, Stamps, Cards, Digital and Your own" to "マイブック：カテゴリーを「スタンプ」「カード」「デジタル」「自分の」の4つにまとめました",
                "Search finds every city, town and village in Japan, offline" to "検索：日本のすべての市町村をオフラインで探せます",
                "Every railway line in Niigata, Tokyo and Saitama" to "新潟・東京・埼玉のすべての鉄道路線",
            ),
        ),
        Section(
            "Fixed in 0.8.4", "0.8.4の修正",
            listOf(
                "Stamps are named only when the name is read in full, never from a misread" to "スタンプの名前は、全部読めたときだけ表示します。読み間違いからは出しません",
                "Photos you added before are cut the new way: round covers, oval stamps, flat cards" to "追加済みの写真も新しい切り抜きに：丸いふた、楕円のスタンプ、まっすぐなカード",
                "Your photos no longer sit on top of the station page's squares" to "駅のページで「あなたの写真」が枠に重ならなくなりました",
                "Typing a station name in Trip no longer freezes the app" to "トリップで駅名を入力しても止まらなくなりました",
                "Timeline, Trip report and My Book count a day the same way" to "タイムライン・旅のまとめ・マイブックで1日の数がそろいます",
            ),
        ),
    )

    /** 0.8.3's notes as it shipped, for the version chips and Changelog. */
    private val v083: List<Section> = listOf(
        Section(
            "New in 0.8.3", "0.8.3の新機能",
            listOf(
                "Station page: a big picture of the station, chips to collect its stamp, Ekitag or goshuin, and your photos grouped by kind" to "駅のページ：駅の大きな画像、スタンプ・駅タグ・御朱印を集めるチップ、種類ごとにまとめた写真",
                "Driving trips: share a Google Maps driving route to Meguri, or plan one in Trip; train and car in one trip" to "車のトリップ：Googleマップの車のルートをMeguriに共有するか、トリップで作れます。電車と車を1つのトリップに",
                "Trip: choose how far from your stops counts, and Nearby shows what is near them while a trip runs" to "トリップ：立ち寄り先からの距離を選べます。トリップ中は「近く」に立ち寄り先の近くのものを表示します",
                "Welcome: start fresh, or bring in the collection you already have" to "ようこそ画面：新しく始めるか、今のコレクションを読み込むかを選べます",
                "New status bar icon: the 駅 stamp, tilted" to "ステータスバーの新しいアイコン：少し傾いた「駅」のスタンプ",
            ),
        ),
        Section(
            "Fixed in 0.8.3", "0.8.3の修正",
            listOf(
                "Remove on a region says how many places go, and how to bring them back" to "地域の「削除」で、消える場所の数と元に戻す方法を表示します",
                "A share that opens Meguri finds what you already have" to "共有でMeguriを開いたときも、持っているものを見つけます",
                "The same drive shared again replaces it instead of adding it twice" to "同じ車のルートをもう一度共有すると、二重にならず置き換わります",
                "A drive's notification says Next stop, not Get off" to "車のトリップの通知は「降りる駅」ではなく「次の立ち寄り先」と表示します",
                "Station names keep Station on tiles; titles are capitalised" to "タイルの駅名に「駅」を付けたままにしました。タイトルの表記もそろえました",
                "Trip works better with TalkBack" to "トリップがTalkBackで使いやすくなりました",
            ),
        ),
    )

    /** 0.8.2's notes as it shipped, for the version chips and Changelog. */
    private val v082: List<Section> = listOf(
        Section(
            "New in 0.8.2", "0.8.2の新機能",
            listOf(
                "New collectible, From your photos: pick many photos, check what Meguri read, then add them in one go" to "新しいコレクション「写真から」：何枚も選んで、読み取った内容を確認してからまとめて追加できます",
                "Catalogue, now inside Data & Backup: one list of regions, each with its cards and stamps, offline map and card pictures; downloads wait in a queue you can cancel" to "「データとバックアップ」の中の「カタログ」：地域を1つのリストに。カードとスタンプ、オフライン地図、カードの画像をまとめて扱えます。ダウンロードは順番待ちで、取り消しもできます",
                "Your lists: import your own list of places from a template file, in Catalogue" to "自分のリスト：テンプレートのファイルから自分の場所のリストを読み込めます（カタログ内）",
                "Spots: \"What is this place?\" sets a station, town, shrine, roadside station or dam, and its icon on the map" to "スポット：「どんな場所？」で駅・市町村・寺社・道の駅・ダムを選べます。地図のアイコンも変わります",
                "Help & About: Check for updates, Last checked, a daily check and the update channel" to "ヘルプと情報：「アップデートを確認」、最終確認日時、毎日の自動確認、アップデートの種類",
                "Photo or gallery: a photo from the gallery keeps the day it was taken, and its place if it has one" to "写真：ギャラリーの写真は撮った日と、あれば撮った場所で記録します",
            ),
        ),
        Section(
            "Fixed in 0.8.2", "0.8.2の修正",
            listOf(
                "A second photo no longer takes over the display picture" to "2枚目の写真で表示画像が変わらなくなりました",
                "Backing out of the camera no longer collects the item" to "カメラを閉じただけでは取得済みになりません",
                "Your Photos keeps its count up to date" to "「あなたの写真」の枚数がすぐ更新されます",
                "Extra photos sit next to their own square" to "追加の写真は同じ種類の枠の隣に並びます",
                "A station's first tip no longer talks about manhole cards" to "駅のページの最初のヒントに、マンホールカードの説明が出なくなりました",
                "A photo with no date shows Date unavailable, with Add date" to "日付のない写真は「日付なし」と表示し、「日付を追加」できます",
            ),
        ),
    )

    /** 0.8.1's notes as it shipped, for the version chips and Changelog. */
    private val v081: List<Section> = listOf(
        Section(
            "New in 0.8.1", "0.8.1の新機能",
            listOf(
                "Tablets and foldables: the map fills the screen, with every page in a sheet beside the corner islands" to "タブレットと折りたたみ端末：地図が画面いっぱいに。どのページも角のボタンの横のシートに開きます",
                "Tablets: One-handed Mode in Settings, Appearance puts every button and the sheet on one side" to "タブレット：設定の「外観」の「片手モード」で、ボタンとシートを片側にまとめられます",
                "Tablets: My Book and Settings open full (half in one-handed mode sideways); stow them to see the map, and they come back" to "タブレット：コレクションと設定は全画面で開きます（横向きの片手モードでは半分）。しまうと地図が見え、また戻せます",
                "New icon: a stamp with 駅 on it" to "新しいアイコン：「駅」のスタンプ",
                "Photo editor: Circle and Square reach the photo's edge after straightening, and Auto-crop finds the card, stamp or cover again" to "写真の編集：まっすぐにした写真でも、円と四角が端まで届きます。「自動で切り抜く」でカード・スタンプ・マンホールを探し直せます",
                "Edit the item's own picture from its full-screen view" to "アイテムの画像も、全画面表示から編集できます",
                "The update notification opens Meguri, and Update downloads it there" to "アップデートの通知からMeguriが開き、「更新」でそのままダウンロードします",
                "Help: Installing updates, for Play Protect warnings" to "ヘルプ：「アップデートのインストール」（Play プロテクトの警告について）",
            ),
        ),
        Section(
            "Fixed in 0.8.1", "0.8.1の修正",
            listOf(
                "Rapid Check asks before downloading card pictures, and says how many are missing" to "クイックチェックで、カードの画像をダウンロードする前に確認し、足りない枚数を表示します",
                "Prefectures in the usual order, Hokkaido to Okinawa" to "都道府県は北海道から沖縄の順に並びます",
                "A failed weekly backup shows in red" to "毎週のバックアップに失敗したときは赤で表示します",
                "Edit Details no longer undoes a display picture set meanwhile" to "詳細の編集で、その間に設定した表示画像が元に戻らなくなりました",
                "Search results show the category and prefecture in full" to "検索結果にカテゴリーと都道府県が最後まで表示されます",
                "Rapid Check counts the same as My Book; your own places are called Spots" to "クイックチェックの数がコレクションと同じになりました",
                "Trip: Paste a Google Maps link is under From and To" to "トリップ：「Googleマップのリンクを貼り付け」は出発・到着の下にあります",
            ),
        ),
    )

    /** 0.8.0's notes as it shipped, for the version chips and Changelog. */
    private val v080: List<Section> = listOf(
        Section(
            "New in 0.8.0", "0.8.0の新機能",
            listOf(
                "Nearby: pull the list down to its handle and the map has the whole screen. Tap Nearby or the handle to bring it back" to "近く：リストを下に引くとハンドルだけ残り、地図が画面いっぱいに。「近く」かハンドルをタップで戻ります",
                "Photo editor: in Free, drag each corner on its own with a magnifier; Save straightens the shape" to "写真の編集：「フリー」で角を1つずつ動かせます（拡大表示つき）。保存するとまっすぐに整えます",
                "Photo editor: a Filter switch on every photo. The paper goes white and the colours stay" to "写真の編集：すべての写真に「フィルター」。紙は白く、色はそのまま残ります",
                "A place's picture comes from the first thing you collected there" to "場所の画像は、そこで最初に集めたものの写真になります",
                "Add the English name (or Japanese) under a name in only one language" to "名前が一方の言語だけのときは「英語名を追加」（または日本語名）を表示",
                "My Book: Collected or All, Rapid Check under Your Categories, and a Timeline through your days" to "コレクション：「取得済み」と「すべて」、カテゴリーの下に「クイックチェック」、日ごとのタイムライン",
                "Photo files: a stamp or goshuin for your Place goes to the stamp or goshuin there, or becomes your own" to "写真ファイル：自分の場所のスタンプや御朱印は、そこにあるスタンプや御朱印へ。なければ自分のものとして追加できます",
                "What's new: a chip for each recent version, and a Changelog page with every version" to "新機能：最近のバージョンごとのチップと、すべてのバージョンを見られる「変更履歴」ページ",
                "Tile size: + makes tiles bigger, - smaller (1 to 4)" to "タイルの大きさ：＋で大きく、−で小さく（1〜4）",
                "Settings: clearer names, Restore backup in one row with three choices, and a Shortcuts page" to "設定：わかりやすい名前に。「バックアップを復元」は1行で3つから選べます。「ショートカット」のページも追加",
            ),
        ),
        Section(
            "Fixed in 0.8.0", "0.8.0の修正",
            listOf(
                "A find collected while a restore runs is no longer lost" to "復元中に集めた記録が消えなくなりました",
                "Add from a backup no longer adds a second copy of something you renamed" to "名前を変えたものが、バックアップからの追加で二重にならなくなりました",
                "Backups keep the last good copy and say when space is short" to "バックアップは正常な最後のコピーを残し、空き容量が足りないときはそう表示します",
                "Trip keeps going when Android stops Meguri, and Stop clears its notification" to "Androidに止められてもトリップは続き、「停止」で通知も消えます",
                "The map picks the downloaded or online map once it knows where you are" to "現在地がわかると、ダウンロード済みの地図とオンラインの地図を選び直します",
                "One picture no longer shows twice on a place page" to "場所のページで同じ写真が二度表示されなくなりました",
            ),
        ),
    )

    /** 0.7.4's notes as it shipped, for the version chips and Changelog. */
    private val v074: List<Section> = listOf(
        Section(
            "Fixed in 0.7.4", "0.7.4の修正",
            listOf(
                "An extra tap on My Book while it's open no longer crashes Meguri" to "「コレクション」を開いているときにもう一度タップしても、アプリが落ちなくなりました",
            ),
        ),
    )

    /** A release's notes, for the version chips (owner, 2026-12-01: chips at the bottom, where the thumb is). */
    class Release(val version: String, val sections: List<Section>) {
        /** When it came out on GitHub (yyyy-mm-dd), or null for this build and releases with no known date. */
        val date: String? get() = DATES[version]
    }

    /** Release dates from GitHub; 0.4.0 and older were put on GitHub later, so their dates there are not theirs. */
    private val DATES = mapOf(
        "0.8.4" to "2026-12-27", "0.8.3" to "2026-12-13", "0.8.2" to "2026-12-08", "0.8.1" to "2026-12-04", "0.8.0" to "2026-12-02",
        "0.7.4" to "2026-11-29", "0.7.3" to "2026-11-29", "0.7.2" to "2026-11-29", "0.7.1" to "2026-11-28",
        "0.7.0" to "2026-11-26", "0.6.0" to "2026-11-19", "0.5.0" to "2026-11-19",
    )

    /** The newest releases What's new offers as chips (owner, 2026-12-01: the recent three, then More). */
    val recent: List<Release> get() = releases.take(3)

    /**
     * This version first, then the last releases' notes as they shipped (taken from this file's history). Keep about
     * five: add the new version at the top when [current] changes, drop the oldest.
     */
    val releases: List<Release> = listOf(
        Release(releaseName(BuildConfig.VERSION_NAME), current),
        Release("0.8.4", v084),
        Release("0.8.3", v083),
        Release("0.8.2", v082),
        Release("0.8.1", v081),
        Release("0.8.0", v080),
        Release("0.7.4", v074),
        Release(
            "0.7.3",
            listOf(
            Section(
                "New in 0.7.3", "0.7.3の新機能",
                listOf(
                    "Shortcuts: tap Nearby again to search, hold + to scan, hold My Book for Settings" to "ショートカット：「近く」をもう一度タップで検索、＋の長押しでスキャン、「コレクション」の長押しで設定",
                    "Hold a tile, then slide to Stamp, Ekitag or Card to collect" to "タイルを長押しして、スタンプ・エキタグ・カードまで指をずらして集める",
                    "Tips the first time you open a page. Show tips again is in Help & About" to "ページを初めて開いたときにヒントを表示。「ヘルプと情報」でもう一度表示できます",
                    "A short tour after setup, with Skip tour. Take the tour again is in Help & About" to "設定のあとに使い方ガイド（スキップできます）。「ヘルプと情報」からもう一度見られます",
                    "Photo suggestion after you collect" to "集めたあとに写真を提案",
                    "Settings, Notifications: a switch each for Alerts, Suggestions, Backups and Updates" to "設定 › 通知の種類：近くの通知・提案・バックアップ・アップデートをそれぞれオン・オフ",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Nearby shows the nearest few in each section, the rest fold away" to "近くは各セクションで近い順に表示、残りは折りたためます",
                    "Stamps and Cards are tabs; tile size is − and + in the sort menu" to "スタンプとカードはタブに。タイルの大きさは並べ替えメニューの−と＋で",
                    "The Alerts page says when notifications are off, with Turn on" to "「通知の種類」で近くの通知がオフのときはお知らせ、「オンにする」で戻せます",
                    "Get off alerts ring" to "降りる駅のお知らせが鳴るように",
                    "Asks before throwing away what you typed" to "入力した内容を消す前に確認します",
                    "Clearing a trip plan can be undone" to "トリップの予定を消しても元に戻せます",
                ),
            )
            ),
        ),
        Release(
            "0.7.2",
            listOf(
            Section(
                "New in 0.7.2", "0.7.2の新機能",
                listOf(
                    "Roadside stations, manhole and dam cards alert from 1 km" to "道の駅・マンホールカード・ダムカードは1km手前から通知",
                    "Location updates: Low power or High priority (Settings, Alerts)" to "位置の更新：省電力または高精度（設定 › 通知）",
                    "Stamp photos crop to their shape: circle or square" to "スタンプの写真は形に合わせて切り抜き：円または四角",
                    "Photo editor: Circle, Square or Free, and an Edit button on the photo" to "写真の編集：円・四角・自由、写真の上に編集ボタン",
                    "Update from inside the app (Help & About)" to "アプリ内でアップデート（ヘルプと情報）",
                    "Add from a backup: merge another phone's collection, pick what to keep" to "バックアップから追加：別のスマホのコレクションを統合、残す方を選べます",
                    "Shared photos get a suggested place from the text on them" to "共有した写真は、写っている文字から行き先を提案",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Travelling Alerts no longer crash without location access" to "位置情報の許可がなくても移動中の通知が落ちなくなりました",
                    "Your best backup is never replaced by a much smaller one" to "いちばん良いバックアップが小さなものに置き換わりません",
                    "Place search sends only a rounded position" to "場所の検索はおおよその位置だけを送ります",
                ),
            )
            ),
        ),
        Release(
            "0.7.1",
            listOf(
            Section(
                "New in 0.7.1", "0.7.1の新機能",
                listOf(
                    "Places on Nearby: one page per station or shrine, with a ring that fills as you collect" to "近くに「場所」：駅や神社ごとに1ページ、集めるほど埋まるリング",
                    "Edit a photo: crop, rotate, straighten" to "写真の編集：切り抜き、回転、傾き補正",
                    "Add photos from a file, without replacing anything" to "ファイルから写真を追加（何も置き換えません）",
                    "Cover directions, read off the manhole card" to "マンホールカードから蓋の場所へ道案内",
                    "Long-press the icon for Add, My Book and Trip" to "アイコンの長押しで追加・コレクション・トリップ",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Every find has the date it was added" to "すべての記録に追加した日付が入ります",
                    "Photos sort themselves: cards to the card, screenshots to the Ekitag" to "写真は自動で振り分け：カードはカードへ、スクリーンショットはエキタグへ",
                    "Alert distances: each category's distance in one list" to "通知の距離：カテゴリーごとの距離を1つの一覧に",
                    "Backups show their progress and when they finished" to "バックアップの進み具合と完了がわかります",
                ),
            )
            ),
        ),
        Release(
            "0.7.0",
            listOf(
            Section(
                "New in 0.7.0", "0.7.0の新機能",
                listOf(
                    "Ibaraki: download it in Settings, Catalogue, Regions" to "茨城県：設定 › カタログ › 地域からダウンロード",
                    "Ekitags can alert, at stations you get off at" to "エキタグも通知：降りる駅で",
                    "Check for updates, off unless you switch it on (Help & About)" to "アップデートの確認（オンにしたときだけ、ヘルプと情報）",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "The first region you load comes in whole, with its offline map" to "最初に読み込む地域がすべて、オフライン地図と一緒に入ります",
                    "Maps open on your finds, not the whole world" to "地図は世界全体ではなく、記録の場所から開きます",
                    "Times follow your phone's 12 or 24-hour setting" to "時刻はスマホの12時間・24時間の設定に合わせます",
                    "Clearer words and counts on many screens" to "多くの画面で言葉と数をわかりやすく",
                ),
            )
            ),
        ),
        Release(
            "0.6.0",
            listOf(
            Section(
                "New in 0.6.0", "0.6.0の新機能",
                listOf(
                    "Backups to Google Drive, replaced each week" to "Googleドライブにバックアップ（毎週上書き）",
                    "Backups to your own server: Nextcloud or any WebDAV, and restore from it" to "自分のサーバーにバックアップ：NextcloudやWebDAV。そこから復元も",
                    "Report from an item's page: availability, a correction, or something new (the ⋮ menu)" to "詳細ページから報告：配布状況、修正、新しいもの（⋮メニュー）",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Places you add go under their prefecture" to "追加したスポットが都道府県の下に入ります",
                    "Maps redraw after a map download" to "地図のダウンロード後に地図が描き直されます",
                    "Send and Save stay on screen above the keyboard" to "送信・保存ボタンがキーボードの上に表示されたままに",
                ),
            )
            ),
        ),
        Release(
            "0.5.0",
            listOf(
            Section(
                "New in 0.5.0", "0.5.0の新機能",
                listOf(
                    "Regions: each prefecture is its own download (Settings, Catalogue, Regions): its cards and stamps, and an offline map if you want one. The app itself is much smaller" to "地域：都道府県ごとにダウンロード（設定 › カタログ › 地域）。カード・スタンプと、必要ならオフライン地図。アプリ本体はかなり小さくなりました",
                    "Places: for a spot with several things to collect, like a mountain with a stamp and a goshuin. Add one with Add, Category, Place" to "スポット：スタンプと御朱印がある山など、いくつも集められる場所に。追加 › カテゴリー › スポット",
                    "Change type: the pencil on something you added has a Type row (a station stamp can become a Place; photos stay)" to "種類の変更：自分で追加したものの鉛筆ボタンに「種類」。駅スタンプをスポットに変えられます（写真はそのまま）",
                    "Opening hours: Open now, Opens at or Closed today, with holidays and the closed-Monday rule; Trip warns about closed stops" to "営業時間：営業中・何時から・本日休みを表示。祝日と月曜休みのルールにも対応。旅程では休みの場所をお知らせ",
                    "Send feedback: a note and screenshots by email (Settings, Help & About)" to "フィードバック：メモとスクリーンショットをメールで（設定 › ヘルプと情報）",
                    "One station page: a station's stamp and its Ekitag together, each with its own Collect" to "駅のページを1つに：駅スタンプとエキタグを一緒に。それぞれ「集めた」ボタン付き",
                ),
            ),
            Section(
                "Better", "改善",
                listOf(
                    "Scan: a misread card code offers the closest cards and Type code" to "スキャン：読み違えたカード番号には近いカードと入力を提案",
                    "Map: category icons when zoomed out, pictures up close, road numbers on the offline map, smoother groups" to "地図：縮小時はカテゴリーのアイコン、拡大で写真。オフライン地図に道路番号。グループの動きもなめらかに",
                    "Motion: pages and steps slide and fade instead of jumping" to "動き：ページや手順が急に切り替わらず、スライド・フェードします",
                    "Ekitag pictures: a saved stamp image becomes the whole stamp on its tile" to "エキタグの画像：保存したスタンプ画像がタイルいっぱいに表示されます",
                    "My Book: started prefectures and lines first" to "マイブック：集め始めた都道府県・路線を先頭に",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Card Pictures: the site's \"image coming soon\" picture is no longer kept as a card" to "カード画像：サイトの「画像準備中」をカード画像として保存しません",
                    "A card's code shows once on its page" to "カードのページで番号が二重に表示されなくなりました",
                    "Your collection, photos and edits carry over unchanged" to "コレクション・写真・編集内容はそのまま引き継がれます",
                ),
            )
            ),
        ),
        Release(
            "0.4.0",
            listOf(
            Section(
                "New in 0.4.0", "0.4.0の新機能",
                listOf(
                    "Map: every pin is its picture, or its category icon; grey until collected. Crowded places show how many; tap to zoom in" to "地図：ピンは写真またはカテゴリーのアイコン。未取得はグレー。多い場所は数で表示、タップで拡大",
                    "Collection check: choose a category and a prefecture, then swipe right for each one you have, left to skip" to "コレクションチェック：カテゴリーと都道府県を選び、持っているものは右へ、まだのものは左へスワイプ",
                    "Scan a notebook page: Meguri finds each stamp, cleans it and reads the station; choose a date or leave it as had before Meguri" to "手帳のページをスキャン：スタンプを見つけて整え、駅名を読み取り。日付を選ぶか、Meguri以前のものとして保存",
                    "Scan a card: when the code can't be read, Retake photo or Type code" to "カードのスキャン：コードが読めないときは撮り直しか入力",
                    "Search: any part of a card code, either language, nearest first, in every search box" to "検索：カード番号の一部、どちらの言語でも、近い順。すべての検索で",
                    "Stations: a station's stamp and its Ekitag are one tile; the badge fills in when you have the Ekitag" to "駅：駅スタンプとエキタグを1つのタイルに。エキタグを持つとバッジが塗られます",
                    "Remove: an item you added, or a catalogue item from your collection (More options on its page)" to "削除：自分で追加したアイテム、またはコレクションから外す（アイテムの「その他のオプション」）",
                    "Photos: name an Other photo; Remove asks first" to "写真：「その他」の写真に名前を。削除の前に確認",
                ),
            ),
            Section(
                "Settings", "設定",
                listOf(
                    "Appearance: Phone, Light or Dark; Meguri or Wallpaper colours" to "表示：端末・ライト・ダーク、Meguriか壁紙の色",
                    "Alerts: Off, Travelling or Always; one distance slider, with custom distances for any category" to "通知：オフ・移動中・常に。距離のスライダー1つ、カテゴリーごとのカスタム距離も",
                    "Backup and data: weekly backup with or without photos, how many to keep, Photos kept in Meguri, your categories" to "バックアップとデータ：毎週のバックアップ（写真あり・なし、残す数）、Meguriに保存した写真、自分のカテゴリー",
                    "About: credits with links to every source and licence, and a Privacy page" to "情報：すべての出典とライセンスへのリンク、プライバシー",
                ),
            ),
            Section(
                "Fixed", "修正",
                listOf(
                    "Dates look the same everywhere" to "日付の表示をアプリ全体でそろえました",
                    "Work started in Settings (backups, card pictures) keeps going when you leave" to "設定で始めた作業（バックアップ・カード画像）は画面を離れても続きます",
                    "Distances on Nearby update as you move" to "「近く」の距離は移動に合わせて更新",
                ),
            )
            ),
        ),
    )

    fun shouldShow(context: Context): Boolean {
        if (current.isEmpty()) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = prefs.getLong(KEY_SEEN, -1L)
        if (seen >= BuildConfig.VERSION_CODE) return false
        val info = runCatching {
            if (Build.VERSION.SDK_INT >= 33) context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        // A fresh install has nothing "new" to tell: remember this version quietly
        if (info != null && info.firstInstallTime == info.lastUpdateTime) { markSeen(context); return false }
        return true
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_SEEN, BuildConfig.VERSION_CODE.toLong()).apply()
    }
}

@Composable
fun WhatsNewDialog(onDismiss: () -> Unit, onMore: () -> Unit) {
    val ja = isJapanese()
    var picked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    // Laid out like AFinity's changelog (owner, 2026-11-10: "difficult to tell whether the changelog is scrollable"):
    // an icon, the title and the version in a pill, then the notes in an inset box whose rounded edge cuts them off,
    // so it reads as a box that scrolls; Close at the bottom
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        androidx.compose.material3.Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                androidx.compose.material3.Icon(
                    androidx.compose.ui.res.painterResource(io.github.thisisartman.collectibles.R.drawable.ic_new_releases),
                    contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(whatsNewTitle(), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                // The recent three versions on one line; More goes to the bottom beside Close (owner, S23, 2026-12-01:
                // wrapped under the chips it sat "awkwardly at the bottom" of the row)
                WhatsNewChips(picked, { picked = it }, onMore, withMore = false)
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    // A visibly different tone from the dialog (the lowest container was the same white in light mode)
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                ) { WhatsNewReleases(picked, Modifier.heightIn(max = 440.dp)) }
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onMore, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (ja) "もっと見る" else "More")
                        Spacer(Modifier.width(6.dp))
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp),
                        )
                    }
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (ja) "閉じる" else "Close") }
                }
            }
        }
    }
}

/** The title of What's new, in the dialog and in the tablet's sheet. */
@Composable
fun whatsNewTitle(): String = if (isJapanese()) "新しくなったこと" else "What's new"

/**
 * This version's notes, section by section; scrolls inside [modifier]'s height (the dialog and the tablet's sheet).
 * Settings' own page on a tablet (#300) passes [scroll] false: the page already scrolls, and a scroll inside a scroll
 * with no height of its own would crash.
 */
@Composable
fun WhatsNewNotes(modifier: Modifier = Modifier, scroll: Boolean = true) {
    val ja = isJapanese()
    Column(
        (if (scroll) modifier.verticalScroll(rememberScrollState()) else modifier).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        WhatsNew.current.forEach { s ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (ja) s.ja else s.en, style = MaterialTheme.typography.titleMedium)
                // Bullets hang: a wrapped line starts under the text, not under the dot
                s.items.forEach { (en, jp) ->
                    androidx.compose.foundation.layout.Row {
                        Text("•", Modifier.width(16.dp), style = MaterialTheme.typography.bodyMedium)
                        Text(if (ja) jp else en, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/**
 * The tablet sheet's notes: only release [picked] of [WhatsNew.releases] (owner, 2026-12-01: a chip shows that
 * version's notes only); scrolls back to the top when another release is picked. Settings' own page on a tablet
 * (#300) passes [scroll] false, as for [WhatsNewNotes]: the page already scrolls.
 */
@Composable
fun WhatsNewReleases(picked: Int, modifier: Modifier = Modifier, scroll: Boolean = true) {
    val ja = isJapanese()
    val state = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(picked) { state.scrollTo(0) }
    Column(
        (if (scroll) modifier.verticalScroll(state) else modifier).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        WhatsNew.releases.getOrNull(picked)?.sections?.forEach { ReleaseSection(it) }
    }
}

/**
 * What's new's chips (owner, 2026-12-01): the recent three versions, each showing only its own notes, then More,
 * which opens the changelog page with every version. At the top of the dialog and the tablet's sheet.
 */
@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun WhatsNewChips(picked: Int, onPick: (Int) -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, withMore: Boolean = true) {
    val ja = isJapanese()
    // Wraps to a second line rather than running off a phone's dialog (phone pass, 2026-12-01: More was cut off)
    androidx.compose.foundation.layout.FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        WhatsNew.recent.forEachIndexed { i, r ->
            androidx.compose.material3.FilterChip(
                selected = picked == i, onClick = { onPick(i) }, label = { Text(r.version) }, modifier = Modifier.heightIn(min = 48.dp),
            )
        }
        if (withMore) androidx.compose.material3.AssistChip(
            onClick = onMore, label = { Text(if (ja) "もっと見る" else "More") }, modifier = Modifier.heightIn(min = 48.dp),
            trailingIcon = {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp),
                )
            },
        )
    }
}

/** The version as a pill under the title, in the dialog and in the tablet's sheet. */
@Composable
fun WhatsNewVersion(modifier: Modifier = Modifier) {
    androidx.compose.material3.Surface(
        modifier, shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            BuildConfig.VERSION_NAME, Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
