# Trip catalogue

Builds the CSV that "More → Load catalogue" reads (format: `docs/CSV_FORMAT.md`).

```
python tools/trip-catalog/make_catalog.py tools/trip-catalog/joetsu.json tools/trip-catalog/niigata-lines.json tools/trip-catalog/trip-niigata.csv
```

- `joetsu.json`: JR Joetsu Line station positions from OpenStreetMap (ODbL), keyed by Japanese name.
- `niigata-lines.json`: Yahiko, Echigo and Shin'etsu Line station positions from OpenStreetMap (ODbL), read 2026-11-03.
- `make_catalog.py`: station order per line, and the manhole cards with their hand-out places.
- `trip-niigata.csv`: the generated file (96 line rows: Joetsu 35, Yahiko 8, Echigo 32, Shin'etsu 21; 8 Niigata manhole cards; 18 more cards the owner already has; 1 goshuin the owner already has).

## Sources for the cards (read 2026-11-03)
- Nagaoka A–G: https://www.city.nagaoka.niigata.jp/kurashi/cate05/gesui/mhcard.html and, for G (water supply 100 years), https://www.city.nagaoka.niigata.jp/suidou/suidou/manhole.html. Card C moved to Aore Nagaoka West 3F on 2026-11-02.
- Tsubame E (fifth card, merger 20th anniversary): https://www.city.tsubame.niigata.jp/material/files/group/1/20260707_PRESS.pdf
- Niigata A, B: https://www.city.niigata.lg.jp/kurashi/jyogesuido/gesui/oshirase/mhcard.html (updated 2026-08-06).
- Niigata prefecture A: http://www.niigata-gesuikou.or.jp/manhole2017
- Hand-out building positions: OpenStreetMap.
- Line colours: OpenStreetMap contributors (ODbL) and Japanese Wikipedia (CC BY-SA); see Line colours below.

## All Niigata cards (#65, 2026-11-07)
`add_niigata_cards.py` edits the asset CSV in place (it is the source since phase 5 added dam rows to it directly): it adds the 31 Niigata cards that were missing and fills hand-out places into the owner's cards that had none, keyed by code. Source: Eki kara Manhole's Niigata list and its hand-out map feed (`/ext/manholecard/lmap/getJSON.cgi`), snapshot in `sources/`. Shibata D (15-206-D001, series 28) has no place in the feed or on the city's pages yet. Saitama and Tokyo followed, see below.

## Saitama and Tokyo cards (#65, 2026-11-07)
`add_cards_by_prefecture.py <code> <csv>` is the rerunnable version of the Niigata script; the same merge rules apply. The curated cards are in `data/cards-11.json` (Saitama, 73) and `data/cards-13.json` (Tokyo, 101), and the feed snapshots are in `sources/ekikaramanhole-{saitama,tokyo}-2026-11-07.json`. To refresh a snapshot, run `add_cards_by_prefecture.py <code> --fetch <out.json>`. It also prints any listed codes that the data file does not cover yet.

- The position is the main hand-out place, taken from the feed's "ここに行く" link. Second places, places used on closed days and seasonal places go in notes. Hours were condensed by hand.
- Left out: the promotion cards (13-100-P001, 13-203-P001) and the gold special editions (`S-`), which are no longer handed out. Each one is listed under `skipped` in the data file.
- Setagaya G001 and Higashiyamato A001 appear on the site only as `S-13-100-G001` and `S-13-220-A001`. They are added under their plain codes, on the assumption that the regular card is the one handed out now.
- Tokorozawa's English cards (`E-11-208-C001`, `E-11-208-D001`) are rows of their own at the same place as the Japanese card.
- Hachioji A001 (13-201-A001) has no place in the feed.

## Series 30 and the UR card (2026-12-22)
Eight cards were missing against GKP's card search (https://www.gk-p.jp/mhcard/?pref=15, 13, 11, read 2026-12-22): the seven series 30 cards in these prefectures (15-202-H001, 15-204-B001, 15-224-J001, 13-100-S101, 13-209-C001, 11-207-A001, 11-214-A001) and UR都市機構 B001 (series 27), which Eki kara Manhole lists as `00-102-B001` under its organisation cards (`search.cgi?m=00`). Niigata's three are in `add_niigata_cards.py`, the rest in the data files; both scripts now write `release_date` for new rows.

- Places, hours and phones follow GKP's rows; positions come from the hand-out map feed as before (snapshots of 2026-12-22 for 15, 13, 11 and the organisation cards). S101 has no feed entry: its position is OpenStreetMap node 13270321229 (TAKANAWA GATEWAY Travel Service Center).
- Not handed out yet: S101 from 2026-12-26, Kasukabe A001 from 2027-01-17 with no place announced, so no position.
- 13-100-R101 ended (Nakano's page, updated 2026-10-30: stock ran out). 13-100-P101 is series 29 on GKP, not 28. Rows with a position are kept by the merge scripts, so these two were changed in the asset CSV as well as in `cards-13.json`.
- Still left out: the Japan Sewage Works Agency card (00-101-A001, listed by GKP under Saitama).

## Cards the owner already has
Read from the owner's video of their cards (2026-11-03): the coordinates printed on each card, matched to https://ekikaramanhole.whitebeach.org/ext/manholecard/search.cgi?m=15 and ?m=13.

## Lines
Positions come from OpenStreetMap `railway=station` nodes by name (route relations for these lines are not tagged under these names; large Overpass queries time out, so query 0.25-degree tiles of `37.30,138.50,38.05,139.25`).

The Yahiko, Echigo and Shin'etsu orders were written from memory; on 2026-11-08 all five orders were checked against the 駅一覧 tables on ja.wikipedia and matched, except that Kamitokoro (上所, opened 2025-03-15) was missing from the Echigo Line. A station on two lines (吉田, 東三条, 新潟, 宮内) is one item in several line stamp books. The Shin'etsu list covered Miyauchi to Niigata only until 2026-12-22 (see below).

Goshuin and the light-up stamp rally are not in the catalogue; add ad-hoc in the app.

## Niigata refinement (2026-11-08)
`refine_niigata.py <csv>` edits the Niigata rows in place and leaves every other prefecture's rows alone (it refuses to write if one changed). `--check` writes nothing; it reports stations more than 300 m from their OSM node and dam rows that differ from the MLIT list. Data: `data/niigata-stations.json`, `data/niigata-ekitag.json`, `data/niigata-dams.json`. Snapshots in `sources/`: `osm-niigata-stations-2026-11-08.json`, `osm-niigata-dams-2026-11-08.json`, `mlit-damcard-niigata-2026-01-16.json`, `ekitag-niigata-2026-11-08.txt`.

- Stations: Kamitokoro (上所) added to the Echigo Line between Hakusan and Niigata, which moves Niigata to line_seq 33. All 76 Niigata stations are within 100 m of their OSM node. No source lists paper stamps for the Niigata branch, so no station is marked "スタンプなし". The `no_stamp` list in the data file is empty until someone checks a station in person.
- Ekitag: 20 EKITAG rows, one for each station on these lines named in JR East Niigata branch releases (2024-03-18, 2024-07-05, 2024-10-24). ekitag.jp only gives counts per prefecture (新潟県 50駅, 2026-07-31), so a station added after 2024-11 is missing. jreast.co.jp returns 403 to scripts; the PDFs were read from Wayback Machine captures.
- Dam cards: the 2026-01-16 MLIT list was still the latest on 2026-11-08, and the 32 rows already matched it. Okumiomote (奥三面) stays out because distribution is suspended. Shirokawa (城川) and Yamamoto Choseichi (山本調整池) have no position.
- Museum stamps: none added. The only Niigata lists found were summer rallies that have ended (Niigata University museum, 2025 and 2026).

## Every Niigata line (2026-12-22)
The owner stood at Tokamachi (十日町) and could not find it. `refine_niigata.py` now also adds whole lines from `data/niigata-new-lines.json`, which `build_niigata_lines.py` makes from `data/niigata-line-defs.json`:

```
python tools/trip-catalog/fetch_osm_lines.py JP-15 tools/trip-catalog/sources/osm-niigata-lines-2026-12-22.json
python tools/trip-catalog/build_niigata_lines.py --fetch
python tools/trip-catalog/refine_niigata.py app/src/main/assets/catalogue/trip-niigata.csv
```

- Lines added: Iiyama, Hakushin, Uetsu, Ban'etsu West, Tadami, Yonesaka, Oito (JR West part), the Gala Yuzawa branch of the Joetsu Line (a line of its own, since a line in the app is one straight list), Hokuriku Shinkansen, Hokuhoku, and Echigo Tokimeki's Myoko Haneuma and Nihonkai Hisui lines. The Shin'etsu Line now starts at Naoetsu: Miyauchi moves from line_seq 1 to 22. 122 new stations, 139 new line rows.
- Order: the 駅一覧 tables of ja.wikipedia (revisions in `data/niigata-new-lines.json`), cut to each line's own ends, without freight terminals (南長岡, 焼島, 新潟貨物ターミナル) and the closed 猪苗代湖畔. OSM has route relations for only some of these lines (Tadami, Uetsu, Yonesaka, the Tokimeki lines, part of Iiyama), all on stop positions, so they were not used for the order.
- line_seq is the position on the whole line, as for Saitama and Tokyo; only stations inside Niigata have rows (an OSM station node inside the prefecture's area). Ashitaki (足滝, Tsunan) is in Niigata; Morimiyanohara is not.
- Positions and romaji: the OSM station node and its name:en without macrons. A station already in the catalogue keeps its row (name, romaji, position), so a second line row is the same item. Every Niigata station node in OSM is now on a line. The 122 new stations match the checked Niigata place list of 2026-12-03 by name, all within 200 m.
- Yonesaka Line: no trains between Imaizumi and Sakamachi since August 2022 (replacement buses, ja.wikipedia read 2026-12-22); its four Niigata stations short of Sakamachi say so in their notes.
- Ekitag: the 20 stations of the releases above that are now on a line (not 小国, which is in Yamagata). 40 Niigata Ekitag rows.
- `make_packs.py`: JP-15 stations 77 → 199 items, JP-15 Ekitag 20 → 40; every other pack is byte-identical.

## Every Tokyo line (2026-12-22)
Every railway line with a station in Tokyo, by the Niigata method. `refine_tokyo.py` adds the lines of `data/tokyo-new-lines.json`, which `build_tokyo_lines.py` makes from `data/tokyo-line-defs.json`:

```
python tools/trip-catalog/fetch_osm_stations.py JP-13 tools/trip-catalog/sources/osm-tokyo-stations-2026-12-22.json
python tools/trip-catalog/fetch_osm_stations.py JP-11 tools/trip-catalog/sources/osm-saitama-stations-2026-12-22.json
python tools/trip-catalog/build_tokyo_lines.py --fetch
python tools/trip-catalog/refine_tokyo.py app/src/main/assets/catalogue/trip-niigata.csv
```

- Lines added: the Tokaido and Tohoku Shinkansen, the Yokosuka Line (for Nishi-Oi), the nine Tokyo Metro lines, the four Toei subway lines, the Arakawa tram and the Nippori-Toneri Liner, seven Tokyu lines, seven Keio lines (the New Line among them), the Odakyu Odawara and Tama lines, ten Seibu lines, four Tobu lines, the Keisei Main, Oshiage and Kanamachi lines, the Hokuso Line, the Keikyu Main and Airport lines, the Tokyo and Tama monorails, the Yurikamome, the Rinkai Line, the Tsukuba Express, the Saitama Railway, and the Takao and Mitake cable cars. The Hokuriku Shinkansen now has its Tokyo and Saitama stations. 586 new stations, 814 new line rows. Branches are lines of their own: Marunouchi to Honancho, Chiyoda to Kita-Ayase, Tobu's Oshiage to Hikifune.
- `fetch_osm_stations.py` saves station, halt and tram stop nodes only: the Arakawa stops are `railway=tram_stop`, and the route relations of a whole prefecture are too much. Wakabadai's node lies just over the border in Kawasaki, so it is in the defs (`extra_nodes`).
- Stations inside Tokyo or Saitama get rows, since both have packs: the Tobu Tojo, Tobu Skytree, Seibu Ikebukuro and Shinjuku lines, Yurakucho and Fukutoshin (Wakoshi), the Tsukuba Express and the Saitama Railway keep their Saitama stations. Lines leaving for Kanagawa or Chiba stop at the border; Odakyu, Den-en-toshi and Keio Sagamihara leave and come back, so their line_seq skips the Kanagawa part. Gunma has no pack, so the Skytree Line ends at Hanyu.
- Order as before, with these exceptions in the defs: tables that start with through trains are cut with `from`; the Oedo Line is one list from Hikarigaoka round the loop to Shinjuku (`rotate`), which leaves out only Shinjuku back to Tochomae; the Tokyo Monorail table's first row (モノレール浜松町) is added by hand.
- One station is one item (catalog key) on every line. Of several OSM nodes of one name, the one whose operator runs the line is used. A same-name station joins an item within 500 m, which here are all real transfers (the furthest: Ryogoku on the Oedo Line, 419 m). Further away it is a station of its own whose key names its line: 浅草駅 (つくばエクスプレス), 白山駅 (都営三田線) and 青海駅 (ゆりかもめ), the last two apart from the Niigata stations of those names. 小川町 on the Toei Shinjuku Line is apart from Ogawamachi in Saitama. 永山 and 多摩センター are one station each for Keio, Odakyu and the monorail (`osm_names`).
- Arakawa stops are named …停留場 as on ja.wikipedia, so Waseda on the tram is not the Tozai Line's Waseda. Four stops are linked in ja.wikipedia's table to the station beside them (町屋駅前, 熊野前, 王子駅前, 大塚駅前), and are that station's item.
- Transfers under another name are not joined, since an item is one name: within 300 m for example 上野御徒町/御徒町, 浜松町/大門, 馬喰町/馬喰横山, 秋津/新秋津, 新宿西口/西武新宿, 三ノ輪/三ノ輪橋 (54 pairs, printed by `build_tokyo_lines.py`), and a little further 上野/京成上野 and 高尾山口/清滝. The cable cars are on no other line for that reason.
- Tokyo station nodes on no line, with the reason: freight (東京貨物ターミナル), the Asukayama park slope car (山頂, 公園入口), two JR East nodes with no station (大田, 志茂田), and three temple nodes mistagged as stations. Placed under another name, so not on the list by their own: 新線新宿 (Keio New Line, at 新宿), モノレール浜松町 (at 浜松町) and the 町屋駅前, 王子駅前 and 大塚駅前 tram stop nodes.
- `refine_niigata.py` now leaves alone the rows of a Niigata line outside Niigata (the Hokuriku Shinkansen from Tokyo), so both refine scripts rerun with no change.
- No place list for Tokyo or Saitama, so positions are OSM only. No Ekitag added then (Tokyo's came on 2026-12-31, see the Ekitag section below).
- `make_packs.py`: JP-13 stations 141 → 648 items (6,096 → 28,684 bytes), JP-11 stations 76 → 155 (3,310 → 6,429); every other pack is byte-identical.

## Every Saitama line (2026-12-22)
The Saitama lines the Tokyo pass did not reach, by the same method and from the same OSM snapshots. `build_saitama_lines.py` and `refine_saitama.py` are the Tokyo scripts run with `data/saitama-line-defs.json` and `data/saitama-new-lines.json`:

```
python tools/trip-catalog/build_saitama_lines.py --fetch
python tools/trip-catalog/refine_saitama.py app/src/main/assets/catalogue/trip-niigata.csv
```

- Lines added: the Chichibu Railway's Chichibu Main Line (Hanyu to Mitsumineguchi, 38), the Seibu Chichibu (6) and Sayama (3) lines, the Tobu Urban Park (Noda) Line from Omiya to Minami-Sakurai (12; Kawama onwards is in Chiba), the Tobu Nikko Line from Tobu-Dobutsu-Koen to Yagyu (7; Itakura-Toyodaimae onwards is in Gunma), the Tobu Ogose Line (8) and the New Shuttle (13). 74 new stations, 87 new line rows.
- The JR lines already in the catalogue (Keihin-Tohoku, Saikyo, Kawagoe, Musashino, Hachiko, Takasaki, Utsunomiya, the Tohoku, Joetsu and Hokuriku Shinkansen) and the lines of the Tokyo pass needed no change: with these lines added, every Saitama station node in OSM is on a line (the list below is all that is left).
- Exceptions in the defs: the Seibu Chichibu table starts at Hanno, where its trains start, so it is cut `from` Agano; Hirosegawara (広瀬川原), a Chichibu Railway freight yard and depot, is dropped. Bushu-Haraya (武州原谷) is a station and a freight yard, and its OSM node is tagged `railway=yard`, so it is in `extra_nodes`.
- Transfers joined (same name within 500 m, all within 250 m): Omiya, Kasukabe, Tobu-Dobutsu-Koen, Kurihashi, Sakado, Ogose, Agano, Nishi-Tokorozawa, Seibu-Kyujo-mae, Hanyu, Kumagaya and Yorii. Not joined, since an item is one name: Seibu-Chichibu and Ohanabatake (about 260 m apart).
- Saitama station nodes on no line: the Tobu Zoo park train (東ゲート, リバティーランド, ハートフルランド) and the Railway Museum's miniature line (はくぶつかんちゅうおう, はくぶつかんきた). The Hodosan Ropeway is an aerial ropeway, not a railway, and is not added.
- No Ekitag: no list in this repository named Saitama stations with one (added 2026-12-31, see the Ekitag section below).
- `make_packs.py`: JP-11 stations 155 → 229 items (6,429 → 9,181 bytes); every other pack is byte-identical.

## Line colours (2026-12-30, 2026-12-31)
Each line's official colour for its labels on station pages (item pages, schema 12): the `line_colour` column, `#RRGGBB`, the same on every row of a line. `line_colours.py` reads the `colour` tags of OpenStreetMap's rail route_master and route relations, and of the track's railway relations, saved by `fetch_osm_lines.py --colours` (one request per prefecture, cached); `data/line-colour-sources.json` decides the lines OpenStreetMap leaves open:

```
python tools/trip-catalog/fetch_osm_lines.py --colours JP-15 <dir>/osm-colours-JP-15.json
python tools/trip-catalog/fetch_osm_lines.py --colours JP-13 <dir>/osm-colours-JP-13.json
python tools/trip-catalog/fetch_osm_lines.py --colours JP-11 <dir>/osm-colours-JP-11.json
python tools/trip-catalog/line_colours.py app/src/main/assets/catalogue/trip-niigata.csv <dir>/osm-colours-JP-*.json
python -m unittest tools/trip-catalog/test_line_colours.py
```

- Matching: the catalogue's `line_name_ja` against each relation's `name`, `name:ja` and `official_name`, with full-width letters as half-width (ＪＲ is JR), without termini in brackets, spaces or a leading JR, with operators' long names in their short form (京王電鉄京王線 is 京王線), a small operator's name in front optional (北越急行ほくほく線, 秩父鉄道秩父本線), and 本線 or a final 線 optional. The big operators' names stay, so 東武日光線 never matches JR日光線. A branch the catalogue keeps as its own line takes its line's colour (丸ノ内線（方南町支線）). Where the names differ, `ALIASES` in the script names the OSM line. No line, station or row is added; only the column changes.
- OSM: a colour is written only when every matching train relation, and every route of a matching route_master, that has a colour tag gives the same hex value. The track's railway relations count only when no train relation has a colour (Seibu Shinjuku's track says #01A4B0, its trains #00A6BF).
- The 12 lines "not found" on 2026-12-30 were not name mismatches: OSM maps the Niigata JR lines, ほくほく線, 秩父本線 and the Shinkansen only as track relations or as trains' masters (とき, かがやき, こだま), and none of those Niigata relations has a colour tag (re-read 2026-12-31 with the track relations).
- Other sources (owner, 2026-12-30; open sources only, no Google Maps): a railway operator's own line-colour page, or Japanese Wikipedia (路線色 in the infobox, ラインカラー in the text, and the list article 日本の鉄道ラインカラー一覧, which takes the JR East Niigata colours from the Niigata branch's route map). Each decision is in `data/line-colour-sources.json` with its source, and `data/line-colours.json` records every line's colour, its source (`osm`, `operator:<url>` or `wikipedia:<ja article title>`), what OSM alone gave and the relations read. Where the sources disagree or none states a colour, the line stays empty and the app draws it in neutral grey. Wikipedia's text is CC BY-SA; a colour value is a fact, and the README credits the sources.
- Read 2026-12-31: 107 lines, 99 with a colour: 73 from OSM (for example 山手線 #B1CB39, 東京メトロ銀座線 #FF9500, 都営浅草線 #E85298) and 26 from Japanese Wikipedia (上越線 #00B3E6, 越後線 #40934D, 磐越西線 #CB7B35, 中央線快速 #F15A22, 常磐線 #00B261, 東武スカイツリーライン #0067C0, 東北新幹線 #008000, 東海道新幹線 #0072BA ...). No operator page stated a value: a web search for Keisei, Tobu, Seibu, Tokyo Monorail, Hokuetsu Express, Chichibu Railway and the two cable-car operators found none (2026-12-31). Two shades of one named colour (京成本線 #005AAA in the article, #0060B0 in the list, both 青) count as agreeing. 8 without:
  - 大糸線: the catalogue's stations are JR West's section, and JR West's Kanazawa branch has no line colours.
  - 北陸新幹線: green on JR East's section, blue on JR West's; the catalogue's stations span both.
  - ほくほく線: the line article says red (#E8204E), the colour list purple (#6633FF).
  - 京成押上線: the line article and OSM's route master say blue (#005AAA), the colour list #CD66FF.
  - 東武日光線: orange, but Wikipedia gives no value and OSM gives two (#F68B1E, #F5A300).
  - 秩父鉄道秩父本線: OSM's only colour (#4169E1, the CSS name royalblue) is on the track, and Wikipedia gives none.
  - The Takao and Mitake cable cars: no colour in OSM or the colour list.
- A colour fixed in OpenStreetMap reaches the catalogue at the next fetch and run, unless `line-colour-sources.json` decides that line. Saved snapshots are not in the repository; the record files are.

## Ekitag in Saitama, Tokyo and Gunma (2026-12-31)
ekitag.jp lists counts per prefecture only (its map of 2026-11-30: 新潟県 50, 埼玉県 227, 東京都 373, 群馬県 64), so the stations come from the news releases of jeki (株式会社ジェイアール東日本企画, which runs Ekitag), https://www.jeki.co.jp/info/, read 2026-12-31. `data/ekitag-stations.json` has one batch per release (its PDF, date and the stations it names); `add_ekitags.py` adds the rows:

```
python tools/trip-catalog/add_ekitags.py app/src/main/assets/catalogue/trip-niigata.csv
```

- One EKITAG row per station and operator, copied from the station row. A JR East tag has no line, as before; another operator's tag takes that operator's line at the station (no line_seq), so the app keys it `EKITAG:池袋駅:SEIBU` and points it to the station, as at Tokamachi. Ikebukuro has four (JR East, Tokyo Metro, Tobu, Seibu).
- Rows: 埼玉県 3 → 228 (218 stations), 東京都 0 → 364 (335 stations), 群馬県 0 → 8, 新潟県 41 → 65 (the 13 Echigo Tokimeki and 12 Hokuetsu Express tags of the release of 2024-10-07; Tokamachi's Hokuetsu tag was there). Hanno's tag, added as JR East's, is Seibu's.
- A release that only names a station as one with a tag (a stamp rally, for example) counts as a source, with the release date in the note instead of a start date: Fukaya only.
- Release names that differ from the catalogue are in `aliases` (ケ/ヶ, モノレール浜松町, 小田急永山, and 西大塚 for 西大家 in the Ogose Line list).
- Not placed: 57 Gunma tags the releases name, on lines the catalogue does not have (Ryomo, Shin'etsu, Agatsuma, Hachiko, the Takasaki Line in Gunma, the Hokuriku Shinkansen, Tobu, Watarase Keikoku, Jomo, Joshin), listed under `unplaced`; Takasaki is there but has no Joshin line. Stations in Chiba, Kanagawa and elsewhere were not taken.
- How the map counts: one per operator tag, so rows, not stations. The tables in the releases show it: on 2024-10-07 Saitama 71 and Tokyo 169, on 2025-02-21 Saitama 72, Tokyo 169 and Gunma 25, each equal to the rows (for Gunma with the unplaced tags) of the releases up to that day.
- Gap to the map of 2026-11-30, rows started by then against its count: Saitama 228/227, Tokyo 347/373 (Odakyu's 17 Tokyo tags of 2026-12-05 come after it), Gunma 8 placed and 57 unplaced against 64, Niigata 65/50. Tokyo's 26 are likely in JR East's own branch releases, which the jeki releases do not repeat: release 1549 points to https://www.jreast.co.jp/press/2026/hachioji/20260520_hc01.pdf for the 73 tagged stations of the Tama and Musashino area, and jreast.co.jp refuses scripted reads. Niigata's 50 has not moved since February 2025 while the releases name 65 tags there, so that figure looks stale.
- No release names an Ekitag on Toei, Keikyu, Hokuso, the Tsukuba Express, the Nippori-Toneri Liner, the Arakawa tram or the cable cars.
- `refine_niigata.py`, `refine_tokyo.py` and `refine_saitama.py` rerun with no change. Packs were not rebuilt.

## Every Gunma line (2027-01-02)
Gunma had 17 station items, all on lines reaching it from Niigata and Saitama (Joetsu Line, Joetsu Shinkansen). The Tokyo method again, with a Gunma OSM snapshot (141 station nodes, read 2027-01-02) and `data/gunma-line-defs.json`:

```
python tools/trip-catalog/fetch_osm_stations.py JP-10 tools/trip-catalog/sources/osm-gunma-stations-2027-01-02.json
python tools/trip-catalog/build_gunma_lines.py
python tools/trip-catalog/refine_gunma.py app/src/main/assets/catalogue/trip-niigata.csv
python <job>/fill_cities.py app/src/main/assets/catalogue/trip-niigata.csv --write
python tools/trip-catalog/add_ekitags.py app/src/main/assets/catalogue/trip-niigata.csv
python tools/trip-catalog/line_colours.py app/src/main/assets/catalogue/trip-niigata.csv tools/packs/catalogue-regions.csv <dir>/osm-colours-JP-*.json
```

- Lines (station rows in Gunma): Takasaki (3), Hachiko (3, to Kuragano), Hokuriku Shinkansen (2), Tobu Isesaki (13, under the Skytree Line's id and colour, as one line from Asakusa to Isesaki), Tobu Nikko (1), Koizumi (7) and its Ota branch (3), Kiryu (8), Sano (2), Ryomo (8, to Shin-Maebashi), Shin'etsu Line to Yokokawa (8; the planned Toyooka-Daruma station has no node, so its number stays free), Agatsuma (18), Jomo (23), Joshin (21), Watarase Keikoku (13). 117 new stations, 133 new rows, all with a city.
- Two names needed the line in the key, since Tokyo has a station of the name: `EKI_STAMP:赤坂駅 (上毛電気鉄道上毛線)`, `EKI_STAMP:中野駅 (わたらせ渓谷線)`.
- Gunma station nodes on no line: the Usui Pass Railway Heritage Park's trains (とうげのゆ, ぶんかむら, まるやま) and the Agatsuma Gorge rail bikes (吾妻峡八ッ場, 雁ヶ沢).
- Ekitag: the 57 unplaced tags are placed (`unplaced` is empty), with batches added for the releases of 2024-10-04 and later that name them. JP-10 Ekitag rows 8 → 65 (JR East 24, Tobu 28, Watarase 7, Joshin 4, Jomo 2), against ekitag.jp's count of 64.
- Colours: Agatsuma #0F5474 from the colour list (the infobox agrees); Jomo, Joshin and Watarase Keikoku stay neutral (sources disagree or only an infobox grey), as does the Tobu Nikko Line.
- `build_tokyo_lines.py` now stops before writing if a station already on a line would get another line_seq, and reads several catalogues, so a line can cross from the bundled catalogue into the regional one.

## Every Ibaraki line (2027-01-02)
Ibaraki's pack (JR East's six lines, built 2026-11-23 from `data/lines-08.json` in the Ibaraki pack folder) lives in the regional catalogue `tools/packs/catalogue-regions.csv` (see tools/packs/README.md), seeded from the published pack. The lines it lacked are added there, with an Ibaraki OSM snapshot (142 nodes) and `data/ibaraki-line-defs.json`:

```
python tools/trip-catalog/fetch_osm_stations.py JP-08 tools/trip-catalog/sources/osm-ibaraki-stations-2027-01-02.json
python tools/trip-catalog/build_ibaraki_lines.py
python tools/trip-catalog/refine_ibaraki.py tools/packs/catalogue-regions.csv
```

- Lines (rows in Ibaraki): Tsukuba Express (6, Moriya to Tsukuba, numbered on the whole line as in Tokyo), Kanto Railway Joso (25) and Ryugasaki (3), Kashima Rinkai Oarai-Kashima (15), Hitachinaka Minato (11), Moka (4, Shimodate to Higuchi), Mount Tsukuba Cable Car (2). 58 new stations, 66 new rows; every row has a city.
- Ibaraki station nodes on no line: Sanuki (佐貫, the Joban Line's Ryugasaki-shi under its old name, a duplicate node) and Kamisu and Onoyahama (Kashima Rinkai's freight-only Rinko Line).
- Colours: Suigun Line #368C44 from the line article (the colour list has no row and OSM no colour); Kanto Railway #0000FF and the Tsukuba Express #000084 from OSM; Kashima Rinkai (OSM has only the word red), Hitachinaka, Moka and the cable car stay neutral.
- Ekitag (`add_ibaraki_ekitags.py tools/packs/catalogue-regions.csv`): seven JR East tags from the jeki releases that the published pack lacked: Koga (2024-01-25), Hitachi-Konosu, Yamagatajuku, Inada and Yuki (2025-10-04), Katsuta (2026-02-01) and Kashima Soccer Stadium (2026-08-07). ekitag.net, a fan site, lists about 14 more Ibaraki stations whose official releases are not cached; they are not added. The published rows are not changed, except that their city is filled; the Kanto Railway and Kashima Rinkai tags there (Shimotsuma, Ryugasaki, Oarai, Shin-Hokota) carry no line, so app 0.8.5 shows them as JR East's.

## Every Aichi line (2027-01-02)
Aichi had Ekitag rows but no station rows. Its stations go to the regional catalogue, with an Aichi OSM snapshot (517 nodes) and `data/aichi-line-defs.json`:

```
python tools/trip-catalog/fetch_osm_stations.py JP-23 tools/trip-catalog/sources/osm-aichi-stations-2027-01-02.json
python tools/trip-catalog/build_aichi_lines.py
python tools/trip-catalog/refine_aichi.py tools/packs/catalogue-regions.csv
```

- 36 lines, 532 rows, 472 stations, every row with a city: JR Central's Tokaido Shinkansen (the Tokyo line, numbered as there), Tokaido Main Line (`JR_TOKAIDO_CENTRAL`, numbered from Atami over the Shizuoka and Nagoya area tables, a `then` of another article), Chuo Main Line (Nagoya to Nakatsugawa), Kansai Main Line (Nagoya to Kameyama), Taketoyo and Iida lines; 17 Meitetsu lines (Nagoya Main, Toyokawa, Nishio, Gamagori, Mikawa, Toyota, Tokoname, Airport, Chikko, Kowa, Chita New, Seto, Tsushima, Bisai, Inuyama, Hiromi, Komaki); the six Nagoya subway lines; Kintetsu Nagoya, Aonami, Linimo, Johoku, Aichi Loop, and Toyohashi Railway's Atsumi Line and Azumada tram.
- Lines running on into Shizuoka, Nagano, Gifu or Mie are numbered over their whole length; `rows_from`/`rows_to` in the defs keep rows to the Aichi stations, so a station of the same name in Aichi (Shizuoka's 清水 and 原 against Nagoya's) never stands in for one outside, and a later pack adds rows without renumbering. Kuroda is the Meitetsu Nagoya Line's last Aichi station: Kisogawa-Zutsumi is in Gifu although its OSM node lies in the Aichi area.
- Meiden-Chiko (名電築港) is a station whose OSM node is tagged as a yard, so it is in `extra_nodes`.
- Keys naming their line (the name is taken elsewhere): 戸田駅 (近鉄名古屋線), 山崎駅 (名鉄尾西線), 春日井駅 and 羽黒駅 (名鉄小牧線), 青山駅 (名鉄河和線), 若林駅 (名鉄三河線), 本宿駅 and 牛田駅 (名鉄名古屋本線), 南桜井駅 (名鉄西尾線), 三郷駅 and 森下駅 (名鉄瀬戸線), 日進駅 (名鉄豊田線), 日比野駅 (名古屋市営地下鉄名港線), 吹上駅 (名古屋市営地下鉄桜通線), 植田駅 and 神戸駅 (豊橋鉄道渥美線).
- Different names within 300 m, not joined (one item is one name): Nagoya, Meitetsu-Nagoya and Kintetsu-Nagoya; Sakae and Sakaemachi; Toyohashi, Shin-Toyohashi and the tram's Ekimae; Owari-Ichinomiya and Meitetsu-Ichinomiya; and 13 more pairs.
- Aichi station nodes on no line: Meiji-mura's museum trains (市電 京都七條駅, SL名古屋駅, SL 東京駅, 市電 品川燈台駅, 市電 名古屋駅), a children's train, a second Kachigawa node, and Kisogawa-Zutsumi.
- Colours: 25 lines from OSM (the Meitetsu lines' colours, the subway, Aichi Loop, Linimo, Aonami, Iida, Taketoyo), the Tokaido Shinkansen as in Tokyo; from the line articles' infoboxes: Tokaido #F77321, Chuo #3B6C9C, Kansai #3DBC87, Higashiyama #FAB123 (OSM has two yellows), Kintetsu Nagoya #153F97, Atsumi #008085, Chikko grey #6C6D70 (OSM says gray). Neutral: Meitetsu Mikawa (one colour per section), the Azumada tram (sources disagree), Johoku (none).
- `line_colours.py` now reads, for each line, only the snapshots of the prefectures it has stations in: the Aichi snapshot's JR Central Tokaido Line would otherwise have made Tokyo's JR East Tokaido Line neutral. No colour already written changed.
- Ekitag: JR Central has none. The published Aichi rows (Meitetsu, Kintetsu, Aonami, Linimo, Johoku, named with their operator in brackets) are left as they are, with their city filled. The cached releases name no other Aichi station.

## Every Kyoto line (2027-01-02)
Kyoto's published pack (2026-12) had only the stations with a listed paper stamp, on seven JR lines and the Keihan Main Line. With a Kyoto OSM snapshot (250 nodes) and `data/kyoto-line-defs.json`, in the regional catalogue:

```
python tools/trip-catalog/fetch_osm_stations.py JP-26 tools/trip-catalog/sources/osm-kyoto-stations-2027-01-02.json
python tools/trip-catalog/build_kyoto_lines.py
python tools/trip-catalog/refine_kyoto.py tools/packs/catalogue-regions.csv
```

- The published lines keep their numbers (the builder checks every published station) and get their other Kyoto stations: San'in (the Sagano Line article's table, then the main article's, to Kami-Yakuno), Nara, Katamachi, Maizuru, Keihan Main. New lines: Tokaido Shinkansen (Kyoto), Kosei (Yamashina), Obama (Matsunoo-dera, Higashi-Maizuru), Kansai Main Line's Kameyama to Kamo section, Keihan Uji, Keishin and the Iwashimizu cable car, the Kyoto subway's Karasuma and Tozai lines, Kintetsu Kyoto, Hankyu Kyoto (Oyamazaki onwards) and Arashiyama, Randen's Arashiyama and Kitano lines, the Eizan Cable, Eizan Electric's Eizan and Kurama lines, Kyoto Tango Railway's three lines and the Sagano Scenic Railway. 29 lines, 262 rows, 231 stations, all with a city.
- A new station's row is unconfirmed; a station already published as having a stamp keeps its availability on its new lines (17 rows).
- Keys naming their line: 岩倉駅 (叡山電鉄鞍馬線), 大宮駅 (阪急京都本線), 石原駅 (山陰本線), 嵐山駅 (嵐電嵐山本線), 宇治駅 (京阪宇治線), 伏見駅, 十条駅 and 大久保駅 (近鉄京都線), 十条駅 (京都市営地下鉄烏丸線), 大江駅 (京都丹後鉄道宮福線), 東雲駅 (京都丹後鉄道宮舞線).
- Eizan's Demachiyanagi is its own station, `EKI_STAMP:出町柳駅（叡電）` (the defs' `separate`): joined to the published `出町柳駅（京阪）`, the app would make Eizan the main operator there (one line each, Eizan first) and move Keihan finds to it; the compat check showed the Keihan line place pruned.
- No OSM node: Keihan's Cable Hachimangu-Sanjo, and the Sagano Scenic Railway's Torokko Hozukyo and Torokko Kameoka. Nodes on no line: an amusement train and the Kasamatsu cable car (丹後海陸交通).
- Colours: from OSM for the Nara, Katamachi, Maizuru, Kosei and Obama lines, the subway, Kintetsu Kyoto, Hankyu Arashiyama, Keihan Uji, Randen Kitano, Kurama and the Tango lines (Kyoto's OSM names with the operator's long name are in `ALIASES`). Keishin takes its colour from OSM since the Osaka pass read the Kansai operators' long names. Neutral: the San'in Line (JR West colours only the Sagano section), Hankyu Kyoto and Randen Arashiyama (two colours each in OSM), the Eizan Line (only the word green), the cable cars and the Sagano Scenic Railway.
- Ekitag: JR West has none. The published Keihan, Hankyu, Kintetsu and Eizan tags already cover what the cached releases name; a Shiga campaign (2026-09) is a stamp rally and is not added.

## Every Osaka line (2027-01-02)
Osaka's published pack (2026-12) had only the stations with a listed paper stamp, on the JR lines, the Keihan Main Line and Hankyu Kyoto. With an Osaka OSM snapshot (594 nodes) and `data/osaka-line-defs.json`, in the regional catalogue:

```
python tools/trip-catalog/fetch_osm_stations.py JP-27 tools/trip-catalog/sources/osm-osaka-stations-2027-01-02.json
python tools/trip-catalog/build_osaka_lines.py
python tools/trip-catalog/refine_osaka.py tools/packs/catalogue-regions.csv
```

- The published lines keep their numbers and get their other Osaka stations (Hanwa to Yamanakadani, Sakurajima, Kansai Airport, Katamachi, Keihan Main to Kuzuha, Hankyu Kyoto to Minase). New lines: the nine Osaka Metro lines, Kita-Osaka Kyuko, Keihan Nakanoshima and Katano, Hankyu Senri, Takarazuka, Minoo and Kobe, Hanshin Main and Namba, Nankai Main, Koya (with the Shiomibashi section), Airport, Takashinohama, Tanagawa and Semboku, Kintetsu Osaka, Nara, Namba, Keihanna, Minami-Osaka, Nagano, Domyoji and Shigi, the Osaka Monorail and its Saito line, Hankai's two tram lines, Mizuma, Nose Electric Myoken (Kofudai onwards) and the Tokaido Shinkansen at Shin-Osaka. 54 lines, 599 rows, 480 stations, all with a city.
- Lines running into Hyogo, Nara, Wakayama or Kyoto are numbered over their whole length; `rows_from`/`rows_to` keep rows to Osaka's stations.
- Hankai's stop list names its first stops without 停留場; the defs give an `order` with the tram stops 恵美須町, 新今宮駅前, 天王寺駅前 and 阿倍野. OSM spells 瓢箪山 with 箪 (`osm_names`). Ten tram stops and three Nankai stations have romaji in the defs.
- A new station's row is unconfirmed; a station already published as having a stamp keeps its availability on its new lines (27 rows).
- Colours: from OSM for the Osaka Metro lines, Kita-Osaka Kyuko, Keihan Katano, Hankyu Senri, Takarazuka and Minoo, Nankai Koya, Takashinohama, Tanagawa and Semboku, the Kintetsu lines, the monorail and Nose Electric. `line_colours.py` reads the operators' long names (大阪市高速電気軌道, 近畿日本鉄道, 阪急電鉄, 阪神電気鉄道, 南海電気鉄道, 京阪電気鉄道) and drops Kintetsu's and Hanshin's 普通; this also gives the Yamatoji, Hanwa (with Hagoromo), Keihan Main and Keishin lines a colour (they had none; no colour changed). Neutral: Hankyu Kyoto and Kobe and Nankai Main (several colours in OSM), Keihan Nakanoshima, Hanshin, Nankai Airport, the Hankai trams and Mizuma (no colour or no matching name).
- Ekitag: the published Osaka tags (Keihan, Hankyu, the monorail, Kintetsu, Kita-Osaka Kyuko, Nose Electric, Hanshin) already cover what the cached releases name; JR West has none.

## Fukui, Shizuoka, Okayama and Hiroshima (2027-01-02)
Four prefectures with no pack before. Per prefecture, in this order (each build sees the stations the ones before added, so a name used in another prefecture gets its line in the key: 福井駅 (水島本線), 大原駅 (アストラムライン), 原駅 (東海道本線) ...):

```
python tools/trip-catalog/fetch_osm_stations.py JP-18 tools/trip-catalog/sources/osm-fukui-stations-2027-01-02.json
python tools/trip-catalog/build_fukui_lines.py
python tools/trip-catalog/refine_fukui.py tools/packs/catalogue-regions.csv
(the same for shizuoka JP-22, okayama JP-33, hiroshima JP-34)
python tools/trip-catalog/add_new_ekitags.py tools/packs/catalogue-regions.csv
```

- Each builder reads only its own prefecture's OSM snapshot, so a station of the same name elsewhere (Tokyo's 大門, 京橋) is never taken. Lines that run on (the Tokaido, Sanyo and Hokuriku Shinkansen, JR Central's Tokaido Line from Aichi, the Iida Line, the Sanyo Line from Okayama into Hiroshima, Geibi, Ibara) are numbered over their whole length; `rows_from`/`rows_to` keep each prefecture's rows. The published Shinkansen and Aichi stations keep their numbers.
- Fukui: 8 lines, 130 stations (Hokuriku Shinkansen, the JR Hokuriku Line's Shin-Hikida and Tsuruga, Hapi-Line Fukui, Obama, Etsumi-Hoku, Echizen Railway's two lines, Fukui Railway). Shizuoka: 14 lines, 216 stations (Tokaido Shinkansen and Main Line, Gotemba, Minobu, Iida, Ito, Izukyu, Izuhakone Sunzu, Gakunan, Shizuoka Railway, Enshu Railway, Tenryu Hamanako, Oigawa Main and Ikawa). Okayama: 16 lines, 162 stations (Sanyo Shinkansen and Line, Ako, Uno, Honshi-Bisan, Tsuyama, Kibi, Hakubi, Kishin, Inbi, Geibi, Ibara, Mizushima, Chizu, Okayama's two tram lines). Hiroshima: 16 lines, 234 stations (Sanyo Shinkansen and Line, Kure, Kabe, Geibi, Fukuen, Kisuki, Ibara, Hiroden's seven lines, Astram). Every row has a city.
- `build_tokyo_lines.CELL` now reads a station link written with an underscore before the bracket (`[[山王駅_(福井県)|山王駅]]`); only Echizen Railway's two articles and the Tobu Koizumi Line's have one, and the Gunma build is unchanged by it.
- Defs by hand: Okayama's Higashiyama tram line starts at 岡山駅前 (the stop list starts after it); OSM names some stops by their short name or with figures (`osm_names`: 西大寺町, 宇品2丁目, 紙屋町東/西, 祗園新橋北 ...).
- Not on a line: JR West's freight terminals, Okayama's 京橋 tram stop and Hiroden's temporary Miyajima race-course stop (no OSM node), the Jukkoku cable car, the preserved Katetsu line at Kirigahara, Hiroden's 的場町 and 段原一丁目 stops (not in the line tables) and Fukui Railway's spur to Fukui Station.
- Colours from OSM: Obama, Fukui Railway, Tokaido (JR Central), Gotemba, Minobu, Ito, Izukyu, Shizuoka Railway, Ikawa, Ako, Uno, Honshi-Bisan (as the Seto-Ohashi Line), Kibi, Kabe, Geibi. `ALIASES` has the OSM names with the operator's name. Most other JR West lines, the Hiroden lines (OSM colours its route numbers, not its lines) and lines whose OSM colour is a word (Izuhakone, Enshu, Astram, Okayama's trams) stay neutral.
- Ekitag (`add_new_ekitags.py`, 73 rows): Fukui Railway 7, Echizen Railway 5 and Hapi-Line Fukui 5 (2024-10); JR East's Ito Line 2 (Atami, Ito), Izukyu 15 (Minami-Ito to Izukyu-Shimoda), Tenryu Hamanako 9 and Shizuoka Railway 3; Mizushima Rinkai 5; Astram 22 (2026-11). The debut leaflets of Izuhakone, Oigawa, Enshu, Ibara, Gakunan and JR Central's Minobu and Gotemba lines show their stations only in pictures and are not added. JR West has none. Astram's 大塚駅 and 牛田駅 take （アストラムライン）, as Tokyo has tags of those names. A private railway's tag carries its line, as Gunma's do, so the app gives Fukui Station's Echizen Railway and Hapi-Line tags an item each.
- Maps: see `tools/packs/README.md` (the regional catalogue).
