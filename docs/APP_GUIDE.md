# Meguri application guide

Written from the source code of version 0.3.0-beta.9 (version code 11) and kept up to date through 0.8.3 and the 0.8.4 polish (sections that changed say so, with their issue number); application id `io.github.thisisartman.collectibles` (`app/build.gradle.kts:22`, `app/build.gradle.kts:30-36`). The dev build adds `.dev` to the id and is labelled "Meguri (dev)" (`app/build.gradle.kts:52-55`). The app runs on Android 10 (API 29) and later and targets API 37 (`app/build.gradle.kts:31-32`).

Line numbers follow the working copy as checked on 2026-11-09: commit `c5e5a75` plus edits not yet committed in `ui/CollectionCheck.kt`, `ui/FindPhotos.kt`, `ui/ItemScreen.kt`, `ui/NearbyScreen.kt` and both `strings.xml` files. The behaviour those uncommitted edits add is not described. Sections changed for 0.8.1 to 0.8.3 cite the code as of commit `89b1dbd` (0.8.3 and the small fixes after it); there the item page is `ui/PlaceScreen.kt`, and older references to `ui/ItemScreen.kt` point at its earlier name.

## How to read this guide

- Words in double quotes are the exact English text the app shows, taken from `app/src/main/res/values/strings.xml`, `values/plurals.xml` or text written in code. Japanese text is in `app/src/main/res/values-ja/`.
- An icon-only control is named by its screen-reader label, in quotes, followed by "(icon)".
- `%1$d`, `%s` and similar marks in quoted text are filled in by the app (a number, a name, a time).
- Where a text has a singular and a plural form, both are given ("%d photo" / "%d photos"), or the guide writes "(s)" to stand for both.
- Quoted examples such as "86 Station stamps · 48 Manhole cards" show how filled-in text looks; they are not fixed strings.
- Source references have the form `path:line`. A path that does not start with `app/` is relative to `app/src/main/java/io/github/thisisartman/collectibles/`. For example `ui/App.kt:205` means `app/src/main/java/io/github/thisisartman/collectibles/ui/App.kt`, line 205.
- Pictures were taken from the 0.5 development build on a phone in light theme; the moving pictures are from 0.4.0 in dark theme, with a real collection; they show taps that were cancelled or undone, so nothing in the collection changed.
- "Not confirmed from code" marks something the code does not settle, or that would need a test on a phone.

## Contents

1. Overview
2. Pages
3. Features
4. Facilities
5. Reference tables

---

## 1. Overview

### 1.1 What the app is for

Meguri is a personal, offline-first record of Japanese collectibles: what you have, what is still uncollected near you, and where to get it. It ships with a catalogue of what there is to collect and where, and an offline map of Niigata, Saitama and Tokyo (`settings_catalogue_note`). You log each thing you collect (a "find"), with the time, your position and your own photos.

The app has no account and no server. Its own words: "Meguri has no account and no server. Your finds, photos and settings stay on this phone, and in the backups you save. Nothing is collected about you." (`privacy_intro`).

### 1.2 Who uses it

One person, on one phone. There is no sign-in, no sharing of a collection between people and no sync. Data moves between phones only through the app's own backup files (section 3.13). Android cloud backup and device-to-device transfer are switched off (`app/src/main/AndroidManifest.xml:31-33`, `app/src/main/res/xml/data_extraction_rules.xml`).

### 1.3 Categories

What you collect is a "category". The app has nine built-in categories, and you can add your own (section 3.15). The internal names are the values of `ItemType` (`data/Entities.kt:13`).

| Internal name | Singular label | Plural label | Card or stamp | Icon | Colour, light theme | Colour, dark theme |
|---|---|---|---|---|---|---|
| `MANHOLE_CARD` | "Manhole card" | "Manhole cards" | Card | `ic_type_manhole` | #3A5BA8 | #6A87D2 |
| `EKI_STAMP` | "Station stamp" | "Station stamps" | Stamp | `ic_type_station` | #C62845 | #F25C6E |
| `EKITAG` | "Ekitag" | "Ekitag" | Stamp | `ic_type_ekitag` | #00806A | #2EA88B |
| `GOSHUIN` | "Goshuin" | "Goshuin" | Stamp | shrine, temple or goshuin icon (below) | #B83A1E | #E2603F |
| `DAM_CARD` | "Dam card" | "Dam cards" | Card | `ic_type_dam` | #5A6470 | #9AA6B2 |
| `MUSEUM_STAMP` | "Museum stamp" | "Museum stamps" | Stamp | `ic_type_museum` | #5F6B12 | #A8B84E |
| `ROADSIDE_STATION` | "Roadside station stamp" | "Roadside stations" | Stamp | `ic_type_roadside` | #B85C00 | #E89A4A |
| `PLACE_CARD` (0.8.5) | "Place card" | "Place cards" | Card | `ic_type_place_card` (Maki aerialway) | #6B5B95 | #A898CC |
| `FERRY_STAMP` (0.8.5) | "Ferry stamp" | "Ferry stamps" | Stamp | `ic_type_ferry` (Maki ferry) | #1F6F9E | #5AA8D6 |
| `CUSTOM` | "Your own category" (fallback) | same | from its icon | its chosen icon | its chosen colour (fallback #7A5AA8) | its chosen colour (fallback #A88AD2) |

Sources: labels `ui/Format.kt:86-95` and `ui/Format.kt:170-177`; card or stamp `ui/CustomTypes.kt:65-69`; icons `ui/Marks.kt:103-113`; colours `ui/Theme.kt:115-116`.

Notes:

- Station stamps and Ekitag share one colour. An Ekitag tile on Nearby carries a small Ekitag badge so the two can be told apart (`ui/NearbyScreen.kt:599-617`).
- A goshuin's icon comes from its Japanese name: a torii for a shrine (神社, 大社, 神宮, 八幡宮, 天満宮, 稲荷, 宮), the GSI temple symbol for a temple (寺, 院, 不動, 観音, 大師, 坊), else the general goshuin icon (`ui/CustomTypes.kt:126-144`).
- Goshuin, museum stamps, place cards and ferry stamps are "open-ended": they count up with no total (`BookKinds.openEnded`). The other built-in categories count against the catalogue ("12/48").
- Place cards (mountain, ropeway and similar cards, such as the Hakkaisan Ropeway's) and ferry stamps are new in 0.8.5 (item pages, part 1). Nothing in the catalogue has them yet: they are added by hand on the Add form, and they show in My Book (Cards and Stamps) with nothing in them until then. They do not alert yet. Colours and names are provisional; the Japanese names are プレイスカード and フェリースタンプ.
- Ekitag is never offered on the Add form ("Ekitags come from the station", `ui/NewItemScreen.kt:57-58`) and never alerts (`data/CollectionDao.kt:40-49`, which leaves out `EKITAG`).

What the bundled catalogue holds (counted from `app/src/main/assets/catalogue/trip-niigata.csv`, 754 rows; a station on two lines is two rows):

| Prefecture | Rows by category |
|---|---|
| 新潟県 Niigata | Station stamps 86, Manhole cards 48, Roadside stations 42, Dam cards 32, Ekitag 20 |
| 埼玉県 Saitama | Station stamps 94, Manhole cards 73, Roadside stations 21, Dam cards 12 |
| 東京都 Tokyo | Station stamps 203, Manhole cards 101, Dam cards 2, Goshuin 1, Roadside stations 1 |
| 群馬県 Gunma | Station stamps 18 |

There are no museum stamps in the bundled catalogue. Museum stamps exist only as items you add yourself or load from a CSV.

### 1.4 The core model

**Item.** One thing that can be collected: a card, a station's stamp, a shrine's goshuin. It has a Japanese name and an optional romaji name, an optional code (manhole cards: "15-202-A001"), series and release date, prefecture and town, the place that hands it out, address, phone, hours, closed days, notes, and a position (`data/Entities.kt:73-105`). Distances are measured to the item's position. An item has an origin: from the catalogue file (`CSV_IMPORT`), seeded (`SEED`), or added by you (`USER`) (`data/Entities.kt:55`).

**Find.** One time you collected an item (stored as an "acquisition", `data/Entities.kt:118-132`). A find has a time, an optional position and accuracy, a quantity (1 to 99, for duplicates), an optional price in yen, optional notes, and how it was logged (`MANUAL`, `NOTIFICATION`, `SUGGESTION` or `BULK`, `data/Entities.kt:57`). An item can have many finds. The page calls each one "a find" ("This find", "Remove this find?").

**Collected and uncollected.** An item with at least one find is "Collected"; with none it is "Not collected" (`data/Entities.kt:194`, `state_collected`, `state_to_get`).

**Every find has a date (#194).** There is no "had before Meguri" any more. Bulk add (on the day picked, today to start with) and Already went (on the trip's day) make a find with no place or photo (`markOn`, via `BULK`); notebook stamps are dated on the day picked, or today. Schema v5 gave every older undated find its `created_at` and cleared `before_app`; the column stays so older backups still read, and they migrate the same way on restore. These finds show on the item page as a day without a time and appear on the Timeline and Trip reports.

**Finds and their time (2026-12-22).** A find made from a photo with a time in it (Add photos, a share, an Ekitag screenshot) keeps the time the photo was taken and is a timed find (`MANUAL`). `BULK` means a catch-up with no time only: Bulk add, Already went, a notebook page saved with no date (today), a notebook page with a date (that day). A photo of something already collected goes on its latest find, unless it was taken on another day, or it is a second stamp or Ekitag taken more than 30 minutes from the one already there: then it starts a find of its own (`data/FindChoice.kt`). A photo file from a backup still joins the latest find when it has no date.

**Stations with several operators (2026-12-22).** A station on lines of different operators has a station stamp for each operator, and an Ekitag for each line that has one (Tokamachi: JR East on the Iiyama Line and Hokuetsu Express on the Hokuhoku Line, each with a stamp and an Ekitag). The catalogue import gives each operator its own item (`data/StationOperators.kt`): the main operator (JR when JR is there, else the one with the most lines there) keeps the station's key `EKI_STAMP:name`, so finds already made stay on it; another operator's item is `EKI_STAMP:name:OPERATOR` and points to the main item (`parent_item_id`). Each line's stations point to their own operator's stamp, and trains still change where operators meet (`RailGraph.from` counts a station's items as one stop). An Ekitag row with a line (`line_id`, no `line_seq`) gives its tag that line. No schema change. Stations already on the phone (from region packs, or a restored backup) are split the same way from their own lines once after the update and after a restore, and the Ekitags by line in the app's own catalogue are added at those stations (`CatalogAndBackup.ensureStationOperators`).

**One count.** Timeline, Trip report and My book's "today" count finds the same way: every find of the day once, catch-ups too (`TripReport.days`, `TripReport.countOn`, from every find's time).

**Repair of older finds** (once after the update and again after a restore, `CollectionRepository.repairStations`, `data/StationRepair.kt`; every change is written to the app log with what it replaced):
- A catch-up whose time is, to the second, a photo's taken time takes that time and is no longer a catch-up (not a day picked by hand at noon, and not a batch saved at one time).
- A station stamp you added yourself with no position, named like a catalogue station in romaji or Japanese ("Tokamachi Station" and 十日町駅), is offered once: "Merge “Tokamachi Station” with 十日町駅?" with "Merge" and "Skip" (owner, 2027-01-02: the same pair as custom spots). Merge moves its finds and photos to the catalogue's station and removes your item.
- A find holding stamp or Ekitag photos from more than one visit (more than 30 minutes apart on the find's day) is split into a find per visit, each at its photo's time. An Ekitag screenshot on a station stamp moves to the station's Ekitag (a new Ekitag of your own there when the catalogue has none) at the screenshot's time; a stamp find made by the screenshot becomes the Ekitag's find. Where the station has a stamp for several operators, or an Ekitag for several lines, a sheet asks once per station "Which line is each?", with each photo and its time and a choice per line, "Leave as is" and "Save".

**Custom spots and region updates** (owner, 2027-01-02; `data/CustomSpots.kt`, `CollectionRepository.answerCustomMatch`). A custom spot is a Spot of your own (type PLACE) with a find, as Add photos makes one. It is never moved by itself. After each region download, update, removal or restore, and after an Add that made a custom spot, Meguri looks for a catalogue place of the same Type whose name is like the spot's:
- Names: kana read as romaji, long vowels and accents dropped, and Station, eki and 駅 left out, so Hanno, Hannō, Hannou, はんのう, ハンノウ駅 and Hannō Station are one name; a name in kanji is compared with the place's Japanese name (飯能 and 飯能駅). A name one letter off (Takedera, Takadera) counts only when both have a position within 3 km.
- Position: where the spot's photos were taken, else its find's position, else its own (looked up by name, it can be another town). When both have one, more than 3 km apart is never the same place.
- Type: from the spot's photos: a stamp at a station is a station stamp, at a roadside station a roadside station's stamp, else any stamp; an Ekitag an Ekitag; a goshuin a goshuin; a card or cover a manhole or dam card. A spot with only Other or place photos can be any kind. Of several, the nearest, then a station's main stamp.
The question, "%1$s looks like your custom spot %2$s. Same place?" (on the custom spot's page "This looks like %1$s. Same place?"), with "Its finds, photos and notes move there." and "Skip" and "Merge", shows under that region's row on Regions, on the custom spot's page under its name, and in Unclassified finds. Merge moves each find (its day, photos and notes) to the catalogue's place, puts the spot's own notes on its first find so a catalogue update never writes over them, gives the place the spot's cover when it has none, puts an Ekitag photo on a station stamp onto the station's Ekitag as the repair does, and removes the spot; the page then shows the catalogue's place, with "Merged into %1$s". Skip keeps both and is remembered for that pair (`custom_merge_declined` in the photo passes' preferences), so it is not asked again; the custom spot's page still offers "Merge with %1$s" in its ⋮ menu, which shows the same question on the page. No schema change.

**No stamp here / None here.** You can mark an uncollected item as checked and empty (`noneHereAt`, `data/Entities.kt:99-100`). Such an item is left out of "uncollected" counts, alerts, map pins on Nearby and My book totals, and is shown faded and last on Nearby (`data/Entities.kt:196-197`). Stamps use "No stamp here", everything else "None here" (`ui/ItemScreen.kt:439-441`).

**Photo.** A picture attached to a find (`data/Entities.kt:145-159`). Meguri keeps its own copy of each photo (section 3.2). Each photo has a kind ("role"): the collectible itself (`stamp`), an Ekitag screenshot (`ekitag`), a manhole cover (`manhole`), where you got it (`place`), the old `proof` kind, or `other` (`data/Entities.kt:36-43`). Deleting a find deletes its photo rows (`ForeignKey.CASCADE`, `data/Entities.kt:141`).

**Cover photo.** The photo that stands for an item on tiles, lists, the item page and map pins. It is the photo you chose ("Set as cover photo"), else the newest photo of the newest find (`data/CollectionDao.kt:11-22`). For a manhole card with no photo, a downloaded card picture is used instead (section 3.14).

**Line.** A railway line with its stations in order (`data/Entities.kt:162-184`). A station on two lines is one item with two line rows. Lines drive the station stamp books and the Trip planner.

**Your own category.** A name, colour, icon and a "Note what I paid" switch (`data/Entities.kt:19-28`). Items in it have category `CUSTOM`.

### 1.5 How the app is laid out

- A bottom bar with three places: "Nearby" (pin icon), a gold + circle in the middle (read as "Scan or add"), and "My book" (list icon) (`ui/App.kt:212-263`). The bar shows only on Nearby and My book (`ui/App.kt:205`).
- The + circle opens the + card with "Scan", "Add" and "Trip", in a row above it, with a shadow and no grey over the screen; a tap outside closes it (section 2.5). Search is the bar at the top of Nearby.
- My book has a "Menu" (icon) at the top right with "Trip" and "Settings" (`ui/MenuButton.kt`). Nearby has no menu; its top is the search bar only (`ui/NearbyScreen.kt:454`).
- Every other page opens on top, with a "Back" (icon) arrow at the top left. Page changes have no animation (`ui/App.kt:270-276`).
- Phones in landscape: page content keeps a width of at most 640 dp, centred (`ui/App.kt`).
- Tablets (the screen's short side is 600 dp or more, `ui/WideLayout.kt`, `WideLayout.isWide`): the bottom bar becomes two corner islands, like the grips of a game controller. Bottom left: "Nearby" with the gold + above it. Bottom right: "My book" with "Settings" above it. They work like the bar's buttons, holds included, and stay on screen on every page ("Settings" lit while it is open); from any page, "Nearby" or "My book" closes the open pages and goes to that tab. On "New item", adding shared photos or notebook stamps with unsaved changes, any island ("Nearby", "My book", "Settings", +) first asks the page's own "Discard changes?"; "Keep editing" stays on the page (`ui/Discard.kt`, `LeaveGuard`). Nearby's list is a sheet beside the islands (section 2.3, Tablets). My book and Settings are sheets between the islands over a map of where you collected (`ui/WidePages.kt`, `WidePanes`): in landscape the sheet reaches nearly to the top, with the list on the left and the chosen page on the right, the same way round for either hand; in portrait the sheet is only as tall as its content (at most 90 % of the screen) and a chosen page opens in it with a "Back" (icon) arrow (sections 2.12 and 2.21). What's new after an update opens in a sheet where Nearby's sits (section 2.23); from Settings it is a Settings page (section 2.21.11). No page opens full screen or in the old 640 dp column (`WideRoutes.sheetOf` lists each page's sheet):
  - In the sheet where Nearby's sits (landscape: on your hand's side at full height, the map beside it; portrait: between the islands, at most 90 % of the screen): a place opened from anywhere but Nearby (My book's map, a tile, an alert), "New item", adding shared photos, matching notebook stamps, Timeline, "Already went", "Bulk add", a category, a collection page and a line stamp book (`WidePageSheet`).
  - In a sheet between the islands nearly to the top (landscape) or between them (portrait): reviewing a notebook page's stamps, and Logs.
  - A scan's result: in the sheet where Nearby's sits, over the dimmed page, instead of a pop-up (`ScanReviewSheet`).
  - "My Map" (section 2.20): the map fills the window under the islands.
  - Full screen by design: the camera and the card scanner, which need the whole screen, and the photo viewer and editor (full-screen media).

  Back steps out one page at a time, as on a phone.

  One-handed mode (Settings › Appearance, off by default) gathers the islands into one on the side Interface alignment picks and puts every sheet beside it (section 2.3, Tablets).
- Parts of a line are joined with commas since 0.8.2 ("Open now, until %1$s", string `sep` is ", "); 0.8.1 used " | " and earlier versions " · ". Japanese keeps its own "・". English dates read day first ("3 Apr 2026"). Quoted strings in sections not yet checked for 0.8.3 may still show " · ".
- The app icon (0.8.1): a stamp with the 駅 kanji. Test versions carry a band along the bottom of the icon, "DEV" (blue), "ALPHA" (green) or "BETA" (black); a stable release keeps the plain icon (`app/build.gradle.kts:23-25`, `mipmap-anydpi/ic_launcher_*.xml`). The status bar icon is the same 駅 stamp, tilted slightly (0.8.3, `drawable/ic_notification.xml`).

---

## 2. Pages

Pages are listed in the order a person meets them. Each page names its route (section 5.3). Settings sub-pages are not routes: they are states inside the Settings page (section 2.21).

### 2.1 First-open splash

**When it shows.** On the first open only, until a catalogue has been loaded once. A saved flag (`onboarding` preferences, key `has_catalogue`) decides this at once, so the splash also covers the moment before the database answers (`ui/NearbyScreen.kt:559-586`).

**What is on it.** The word "Meguri" in large gold type and "巡り" under it, on the page colour. Once the database has answered, it waits 0.4 s and fades out over 0.9 s, showing the map of Japan and the onboarding sheet under it.

There are no controls.

### 2.2 Onboarding

**How you get there.** It runs inside the Nearby sheet, over the map of Japan, while no catalogue is loaded (no item whose origin is not `USER`) (`ui/NearbyScreen.kt:169`, `ui/NearbyScreen.kt:241-257`). The search bar is hidden while it runs (`ui/NearbyScreen.kt:426`). The map stays on all of Japan, and the prefectures you choose are shaded in gold (`ui/NearbyScreen.kt:408-410`).

The sheet sits at the height of its content, capped per step (60% of the screen for the first step, 75% for permissions, 40% while asking or loading, 60% for regions) (`ui/Onboarding.kt`, `onboardingPeek`).

**Step 1, start** (Welcome screen, two choices since 0.8.3; `ui/Onboarding.kt:137-151`).
- Title "Welcome to Meguri".
- Text "Are you starting fresh, or do you already have cards, stamps or goshuin?".
- Choice card "I'm starting fresh", with "Start from zero, and collect it all". Tap: go to step 2; at the end you land on Nearby.
- Choice card "I already have a collection", with "Import your existing collection, either manually or via an existing Meguri backup". Tap: the "How do you want to bring it in?" step (below).
- Text button "Have a Meguri backup? Import it". Tap: opens the file picker at once, the same as "Import a Meguri backup" on the next step. While a restore runs, a progress line takes its place.

**Step 1b, "I already have a collection"** (`ui/Onboarding.kt:152-167`).
- "Back" (icon) and the title "I already have a collection", then "How do you want to bring it in?".
- Choice card "Add manually", with "Tick what you already have, group by group, with a search. You can add photos later.". Tap: go to step 2; after loading, Bulk add opens (section 2.17; 0.8.5, before it was a picker of places).
- Choice card "Import a Meguri backup", with "Bring your collection back from a Meguri backup file". Tap: pick a backup file; the same question as Settings' Restore shows what the backup holds against what is here, photo access is asked if the backup has photos, then the collection comes back with a progress line in the sheet and the app restarts on it, with the onboarding over (`ui/OnboardingRestore.kt`). Offline maps are not in a backup: Catalogue offers them again. A catalogue file still loads from Settings, "Data & Backup", "Catalogue", "More options" (icon), "Load catalogue (CSV)".
- Back, or the "Back" (icon), returns to step 1.

**Step 2, permissions.**
- Title "What Meguri needs", text "Android asks for each one next. You can change them any time in Settings."
- Four rows, each with an icon, a name and why:
  - "Location": "To show what is near you and how far. Precise or approximate both work; approximate shows the area around you."
  - "Notifications" (Android 13 and later only): "To tell you when you are near something you don't have yet."
  - "Location all the time (later)": "Only if you want alerts while Meguri is closed. Asked later, from Alerts."
  - "Photos & Camera": "Nothing to allow: you pick each photo or open the camera yourself, and Meguri keeps its own copy."
- Button "Next". Tap: asks Android for precise and approximate location, and notifications on Android 13 and later (`ui/Onboarding.kt:141-150`).

**Step 3, asking.** "Allow what you're comfortable with" and "Android's own questions appear on top of this." This shows only between Android's own prompts. Whatever you answer, even a refusal, the next step is regions (`ui/Onboarding.kt:112-116`).

**Step 4, regions.**
- Title "Where do you collect?", text "Meguri loads what's in each region: cards, stamps and where to get them. Chosen ones are shaded on the map."
- Group "Where you are": the bundled prefecture you are in, if your position is inside one. It is ticked to start with (`ui/Onboarding.kt:162-163`).
- Group "Popular choices": the other bundled prefectures, in a fixed order (`data/Prefectures.kt` `POPULAR`), then any others A to Z.
- Each row: a checkbox, the prefecture name, and a line of counts such as "86 Station stamps, 48 Manhole cards". Tap the row or the box to tick or untick.
- Text button "Select all of Japan": ticks every listed prefecture.
- Note "More prefectures are coming."
- Button "Load 1 region" / "Load %d regions", disabled while nothing is ticked. Tap: loads the chosen prefectures from the bundled catalogue and remembers the choice for later catalogue updates (`data/CatalogAndBackup.kt:57-76`).

**Loading.** A spinner and "Loading…". When done the onboarding ends and Nearby shows as normal; after "Add manually", Bulk add opens over it (section 2.17), and its Back returns to Nearby.

**Back during the onboarding** (`ui/NearbyScreen.kt:405-416`). On step 1b, Back returns to step 1. On permissions or regions, Back returns to step 1b after "Add manually", else to step 1. On asking and loading, Back stays. On step 1, Back leaves the app.

### 2.3 Nearby

**How you get there.** It is the start page (`ui/App.kt:277`), and "Nearby" in the bottom bar. Tapping "Nearby" or "My book" keeps each tab's state (`ui/App.kt:69-73`).

**Layout.** A map fills the screen (section 3.9). A sheet of round tiles sits over its lower part. A search bar floats at the top. Two small items float over the map: the "My location" (icon) button and the map's credit button. (Figure 1)

<p><img src="guide-media/shots/01-nearby.png" width="300" alt="Nearby"></p>

*Figure 1. Nearby. Zoomed out, the gold circles are groups with how many items each holds, and single items show their category icon (their picture from street level). In the sheet: the "Stamps" and "Cards" tabs with how many you have, the "All categories" menu, "Sort" and "Tile size", then the tiles, nearest first. Urasa's tile carries the Ekitag badge in its corner.*

**Search bar (top).**
- Search icon, then a text field with the hint "Search places, stamps and cards". Typing searches everything (section 2.4). The keyboard's search key closes the keyboard.
- After a place row is tapped (section 2.4), the bar shows a gold pin and the place's name in place of the hint.
- "Clear search" (icon, a cross), shown while there is text or a picked place. Tap: clears the text and the place, closes the result list and the keyboard; after a place, the map goes back to you when your position is known.
- Under the bar, when there is no live position, a line about your position and a button (`ui/NearbyScreen.kt:526-549`). It is not shown during the onboarding.

| Situation | Line | Button | What the button does (`ui/App.kt:153-162`) |
|---|---|---|---|
| Allowed, looking for a position | "Finding your position…" | none | |
| Location not allowed | "Location not allowed, A to Z" | "Allow location", or "Allow location in Settings" after Android has stopped asking | Asks Android, or opens the app's system settings page |
| Allowed, phone's location off | "Location is switched off, A to Z" | "Turn on location" | Opens the phone's location settings |
| Allowed and on, no position | "No position yet, A to Z" | "Try again" | Asks for a position again |
| An older position is known | "From your position at %1$s" (a time) | none | |

"Allow location in Settings" appears once Android refuses twice and stops showing its prompt; the app remembers this in the `location` preferences, key `blocked` (`ui/App.kt:142-151`).

Without a position, distances are unknown, so the grid falls back to name order, as the lines now say (`ui/NearbyScreen.kt:157-158`).

**Map.**
- Opens on all of Japan, then flies in to you a moment after your position arrives, framing you and the eight nearest pins (`ui/MeguriMap.kt:363-381`). The camera is remembered while the app runs, so coming back to Nearby keeps the view.
- Pins are the tiles now shown in the sheet (after tab, filter or search), except items marked "None here" (`ui/NearbyScreen.kt:161`). See section 3.9 for how pins look and group.
- Tap a pin: the pin card opens (below). Tap a group: the map zooms in on it; at close zoom, a group whose things all share one spot opens where it is instead (section 3.9, "Grouping"). Tap empty map: closes the pin card, the search list and the keyboard. (Figure 2)

<p><img src="guide-media/map-group.gif" width="300" alt="Tapping a group, then a pin"></p>

*Figure 2. Tapping a group. The gold "2" zooms in until it opens into Urasa's station stamp and its Ekitag, side by side. Tapping the stamp opens its pin card; Back closes the card.*

- "My location" (icon), bottom right just above the sheet, shown only when a position is known. Tap: the map moves to you at street level (zoom 15) (`ui/MeguriMap.kt:454-459`).
- The map credit button sits top left under the search bar (`ui/MeguriMap.kt:160-164`).

**Pin card** (`ui/MapScreen.kt:146-211`). It grows out of the tapped pin and stays on it while the map moves; above the pin, or below it when there is no room above. On one line:
- The item's category icon, its name and its distance with an arrow (section 3.10). Tap this part: opens the item page.
- "Directions" (icon). Tap: opens Google Maps directions (section 3.11).
- "Collect" (icon, a filled round button), only while the item is uncollected. Tap: logs a find now, closes the card and shows the "Collected" snackbar with "Undo" (section 3.1).

**Sheet.** Drag the handle to pull it up or down. At rest it shows its header and one whole row of tiles, measured, between 220 dp and 480 dp tall (`ui/NearbyScreen.kt:170-194`). It tucks away while the search bar is in use.
- Pull it down below its resting height and let go (or swipe the handle down) and it stows: only its handle stays at the bottom, about 56 dp (the handle's height plus 8 dp), so the map has the screen. "My location" and the map's framing move down with it, so pins and your position stay in view (`ui/PhoneSheet.kt`).
- To bring it back to its resting height: drag the handle up, tap it, tap "Nearby" in the bottom bar, or press Back. With the sheet showing, tapping "Nearby" again opens search as before. Holding "Nearby" opens it to full height.
- With TalkBack the stowed handle reads "Show list" (「一覧を表示」); a double tap brings the sheet back.
- It never stows during the onboarding or while search results are open.
- Back, one step at a time: closes a pin's card, then leaves the search, then lowers a full sheet to its resting height, then brings a stowed sheet back; after that it leaves the app.

Top to bottom:

1. **Tabs** (hidden while searching): "Stamps", "Cards", and "Other" when you have items in your own categories that are neither a card nor a stamp. Each tab shows a second line "collected / total" for the tab, blank until the list has loaded (`ui/NearbyScreen.kt:259-280`). Your own categories go under Stamps or Cards by their icon (section 3.15). Tap a tab: shows its items and resets the category filter to "All".
2. **Filter row.**
   - While searching: "%1$d found for “%2$s”" in place of the category pill.
   - Otherwise, when the tab holds more than one category: the category pill, the same one as on Alerts (`ui/CategoryPill.kt`). It shows "All categories" with a layers icon, or the chosen category with its colour dot, and a drop-down arrow. Tap: Android's menu with "All categories" and each category in the tab (plural label), the chosen line highlighted. Pick one to show only that category.
   - "Sort" (icon, right). The icon shows the order in use: an arrow for nearest, A over Z for name. Tap: a menu with "Nearest" and "A to Z", the current one ticked. Until you dismiss it, the menu also holds a tip under the two orders: "Nearest: how far each item is from you" and "A to Z: names in alphabetical order", with "Got it". "Got it" saves `tips` preferences key `sort`, and the tip never shows again. (Figure 3)
   - "Tile size", in the sort menu: − and +, with the size between them, 1 (smallest, six per row) to 4 (biggest, three per row). + makes the tiles bigger. The size is kept between opens (`ui/NearbyScreen.kt`, `ui/SheetLayout.kt`).
3. **Tiles**, in a grid that fills the width, in equal columns. Each circle is centred in its column and the name is centred under it, so the circles line up from row to row. Each tile shows the item's mark (section 3.3), its short name on two lines, and its distance, or "No stamp here" / "None here" for an item marked empty. Empty items are faded and always last. An Ekitag tile has a small Ekitag badge at its top right. Tap a tile: opens the item page. The grid holds collected and uncollected items alike.
   - Order "Nearest": by distance, then name. Order "A to Z": by name (`ui/NearbyScreen.kt:154-159`).
   - Changing the order, tab, filter or search scrolls back to the top.
   - Empty: "Nothing here yet."

<p><img src="guide-media/sort-menu.gif" width="300" alt="The Sort menu"></p>

*Figure 3. The Sort menu, opened from the arrow at the right of the filter row. "Nearest" is ticked; the lines under it say what each order means, and "Got it" hides them.*

**During a trip** (0.8.3; `ui/NearbyScreen.kt:476-487`, `ui/NearbyScreen.kt:569-576`). While Travelling Alerts run with a plan for today, and not while searching, two chips with a route icon sit at the top of the sheet: "Near your stops" (chosen to start with) and "Show everything". "Near your stops" keeps on the map only the things within the trip's "Distance from stops" of the stops you board at, get off at or stop at, draws the route and frames those stops; "Show everything" brings back the usual pins. The chips change the map's pins only; the tiles in the sheet stay as they are. The choice is not stored with the trip and starts again on "Near your stops" when the app starts.

**Back.** On Nearby, Back leaves the app, unless the + card, a pin card, a sort menu or the onboarding is open; then it closes that first.

#### Tablets

On a tablet Nearby's list is a sheet beside the corner islands, not under them (`ui/WideLayout.kt`, `WideNearbySheet`).
- Landscape: a 420 dp sheet next to the island on the side Settings › Appearance › Interface alignment picks (right by default). "My location" stays on the Settings island's side.
- Portrait: the sheet spans between the two islands and is only as tall as its content. "My location" sits above the Settings island.
- Drag the handle to move the sheet between its handle only, half, and full height. Tap "Nearby" to bring a stowed sheet back; hold "Nearby" to open it full.
- Back lowers a full sheet to half, after closing a pin's card and clearing the search.
- The sheet keeps its height when you turn the tablet.
- Opening a place (a tile, a search result or a pin's card) shows its page inside the sheet (at full height when the tablet is sideways, halfway when it is upright, so the map keeps the top half): the place page as on a phone, with its top bar (section 2.10). The map pans to the place, quickly but visibly, and puts it in the part of the map the sheet leaves uncovered. "Back" returns to the list at the same scroll position; tapping "Nearby" does the same. A collectible tile or search result opens that collectible's own page there; a Places tile the place page. A collectible opened from inside the page opens over it, and "Back" returns to the page.

**One-handed mode** (Settings › Appearance, tablets only, off by default; `ui/WideLayout.kt`, `OneHanded`). Everything moves to the side "Interface alignment" picks:
- The two corner islands become one tall island in that bottom corner. Top to bottom: +, "Search", "My book", "My location", "Nearby", "Settings". Each works as before (holds included); + opens its card just above the island. A tap lights the whole button as a rounded square. The separate "My location" button is gone; the island's "My location" goes to you, or asks for location when there is no position yet.
- The sheet sits right beside the island, 420 dp wide, never under it. Landscape: full height, no handle. Portrait: it opens at half height, drags up to full or down to its handle, and leaves the map in view above it and on the open side.
- "Search" on the island opens the search bar in the sheet and focuses it, raising a stowed sheet to half and closing a place open in it. In portrait the bar shows only after "Search" (or while something is typed), with a cross that closes it; Back closes it too. In landscape the bar stays at the top of the sheet.
- My book, Settings, Trip and Trip report show one pane at a time in the same sheet, in landscape too, with a "Back" (icon) arrow; every other page opens in the sheet beside the island.
- The map centres pins, your position and an opened place in the part it leaves uncovered: beside the sheet in landscape; in portrait above a half sheet and beside a full one.

### 2.4 Search (on Nearby)

**How you get there.** Tap the Nearby search bar, or tap + then "Search" (the app goes back to Nearby and focuses the bar after 0.25 s, so the keyboard comes up) (`ui/App.kt:360-364`, `ui/NearbyScreen.kt:128-131`).

<p><img src="guide-media/shots/04-search.png" width="300" alt="Search results for urasa"></p>

*Figure 4. Searching "urasa". The "All categories" menu narrows the results to one category. Each row gives the category, prefecture and whether you have it, so Urasa's Ekitag and its station stamp read apart. The keyboard is cut off the picture.*

**What it searches.** Every item in both tabs and every category, with the shared forgiving search (section 3.8): Japanese and romaji names, any part of a card code, the town and the place name (`ui/Search.kt:20-21`). Results are ordered by match score, then distance.

**What is shown.**
- The sheet tucks away while the bar has focus or results are open (`ui/NearbyScreen.kt:183`, `ui/NearbyScreen.kt:210`).
- A list drops down under the search bar. It stays open after the keyboard closes. A tap on the map, a result, the cross or "Show on map" closes it.
- The category pill, when the results hold more than one category: "All categories" or one category, picked from its menu, narrows the results (same pill as on the sheet). With one category picked, the place rows step aside.
- **"Places"** (0.8.4, owner 2026-12-22, mockup 08; `ui/PlaceSearch.kt`, `ui/PlaceRows.kt`): up to five place rows at the top, from what is on the phone, with no connection needed: every prefecture (from the app's prefecture outlines), every city, town, village and Tokyo ward in Japan (from the app's own list, `assets/places/municipalities.csv`, `data/Municipalities.kt`, about 1,700 places, merged with the catalogue's towns), and stations (a station's stamps and Ekitag are one place, from what is on the phone). A town with nothing collectible in it is found too ("Tokamachi", "Setagaya", 檜原村). Searched in both scripts with the shared search; an exact name comes first ("Niigata" and "新潟" are Niigata Prefecture, Niigata City and Niigata Station alike), then the best match, then prefecture before city before station. Each row: a gold pin, the name in the app's language with the typed text in bold, and a short second line: "新潟県, prefecture", "新潟市, Niigata Prefecture", "長岡駅, station in Nagaoka City" (in Japanese "都道府県", "新潟県", "長岡市の駅"). A city's English name comes from its manhole cards' romaji ("Niigata-shi A001", "Nagaoka · Kaen doki"); a town with no card keeps its Japanese name. A station names its town where the catalogue gives one and the town has an English name; otherwise its prefecture ("新潟駅, station in Niigata Prefecture").
- Tap a place row: the list closes, nothing opens, and the map moves there after the keyboard closes: a station close up (zoom 15), a city fitted to where its items are (a town from the list with no items: at town level on its middle), a prefecture fitted to its outline. The fit keeps clear of the search bar and the sheet but never asks for more room than the map has; a fit that still does not work centres the map on the place (`MapFit`, `ui/MeguriMap.kt`). Before 0.8.4 round 6 a fit asked for while the keyboard was closing could have no room and did nothing ("tokamachi", round 5). The bar then shows the place (section 2.3), and the sheet's tiles and Places are ordered nearest that place first, with no distances on them, until the cross, Back or a new search clears it.
- **"Collectibles"**: the title over the item rows when place rows show. Every match is listed, as before (`searchList`). Each row: the category icon; the name with the typed text in bold where it appears as written; a second line with the card code (for a manhole card whose name does not contain it), the Japanese name (English mode), the category (so a station's stamp and its Ekitag read apart), the prefecture, and "Collected" or "Not collected"; on the right the distance with an arrow. Tap a row: opens the item page. (Figure 4)
- "Nothing here yet." when no place and no collectible matches.
- Tablet held upright (bar at the bottom): the list runs upwards, so the place rows sit nearest the bar, each title above its rows.
- "Show on map", when any result has a position. Tap: closes the list and fits the map to every result, not only the eight listed (`ui/NearbyScreen.kt:514-524`).
- While searching, the sheet's grid and the map pins also show the results, and the filter row shows "%1$d found for “%2$s”".

### 2.5 The + card

**How you get there.** Tap the gold + circle in the bottom bar, on Nearby or My book (`ui/App.kt:225-246`). (Figure 5)

<p><img src="guide-media/shots/02-plus.png" width="300" alt="The + card"></p>

*Figure 5. The + card: "Scan", "Search" and "Add", just above the + button. The bottom bar stays usable.*

**What is on it.** A small card rises from just above the + circle, with three square buttons, and the page behind it dims (`ui/LogSheet.kt:44-68`). The bottom bar stays usable.

| Button | What it does |
|---|---|
| "Scan" | Closes the card and opens the card scanner (section 2.6) |
| "Search" | Closes the card, returns to Nearby and focuses the search bar (section 2.4) |
| "Add" | Closes the card and opens the "New item" page (section 2.9) |

Each tap gives a short vibration. A tap on the dimmed page, a second tap on +, Back, or switching tabs closes the card.

**On a tablet.** The card grows up from just above the + on the bottom-left island, its left edge in line with the island's, where the thumb is (`ui/LogSheet.kt`, `WideLayout.plusCardBottomDp`). Every page it opens sits in a sheet between the corner islands, the islands staying on screen: a scan's result in the sheet where Nearby's sits, then "New item", notebook stamps, adding shared photos and Trip each in their sheet (section 1.5). The scanner itself stays full screen.

### 2.6 Scanning a card or cover

**How you get there.** + then "Scan". "Scan" opens the phone's own camera, as every other photo in Meguri does (owner, 2026-12-16; it was Google's document scanner before). Meguri then finds the card in the photo, cuts it and turns it upright. If the camera cannot open, "Scan" says "The camera couldn't open. Add the photo from the collectible's page instead." (`ui/ScanCard.kt`). On first use of the screen, the app asks Play services to download the Japanese text reader in the background (`ui/ScanCard.kt:132-140`).

**If the scanner cannot start.** A dialog: "The scanner isn't available on this phone (it needs Google Play services). Add the photo from the item page instead." with "OK".

**While reading.** A dialog with a spinner and "Reading the card…". It cannot be dismissed.

**If the text reader is still downloading.** A dialog: "The card reader is still downloading (once, through Google Play services). Try again in a minute." with "OK" (`ui/ScanCard.kt:206-209`).

**What the app does with the page** (`ui/ScanCard.kt:146-258`):
1. Reads the text as the page came, then turned 180, 90 and 270 degrees, and looks for a card code (section 3.4). The turn that reads a code is upright, adjusted so the code sits top right where every manhole card prints it.
2. If nothing was read, it cuts the card out by its blue frame and reads that alone.
3. A card that was read is turned upright and trimmed to the top card by its blue frame. A page that cannot be trimmed is kept upright as it was.
4. If no code was read and the page does not look like a card, it checks whether the page is a notebook page (mostly plain paper). If so, it finds the stamps and opens "Stamps on this page" (section 2.7).
5. Otherwise, if a clear circle is found, the page is taken for a manhole cover.

**The result dialog.** It always shows the photo at card size; tap the photo or its "View full screen" (icon) button for the full-screen viewer (section 2.11). The rest depends on what was found:

| Found | Title | Text | Other buttons | Confirm button | Dismiss button |
|---|---|---|---|---|---|
| A code that matches a card | The card's design name, with place and code under it (section 3.5) | "Code %1$s" | "Or is it %1$s?" for each look-alike card (section 3.4) | "Collect with this photo" (uncollected) or "Add this photo" (collected) | "Open" |
| A code not in the catalogue | "Which card is this?" | "Code %1$s is not in your catalogue yet. Pick the card by hand, or load its region." | none | "Pick by hand" | "Cancel" |
| A manhole cover | "A manhole cover" | "Which card is this cover for? The nearest ones:" | The three nearest manhole cards, by short name | "Pick by hand" | "Cancel" |
| No code, not a cover | "Which card is this?" | "No card code could be read. Retake the photo, or type the code." | none | "Type code" | "Retake photo" |

What each button does:
- "Collect with this photo" / "Add this photo": puts the photo on the card as its "Card" photo and opens the item page. If the card is uncollected, a new find is made first, the way shared photos make one (section 2.8) (`ui/ScanCard.kt:332-336`, `ui/MainViewModel.kt:303-309`). Unlike "Collect", this find gets no position: the saved scan is a new picture with no position data in it, and the app does not ask for your position afterwards. No "Collected" snackbar or "Undo" shows (`data/CollectionRepository.kt:264-277`).
- "Open": opens the card's item page without adding the photo.
- "Or is it %1$s?": switches the dialog to that card; the first card is then offered as the look-alike.
- A nearest card's name (cover case): puts the photo on that card as a "Manhole cover" photo, cut out as a circle, and opens its item page (`ui/ScanCard.kt:323-328`). On a card not collected it is a cover find, "Manhole cover photographed", and the card stays to get (`CoverFind`).
- "Pick by hand": opens the share page with this one photo, to choose the item (section 2.8).
- "Type code": opens the Type code dialog; the first time, a short tutorial comes first.
- "Retake photo": opens the scanner again.
- "Cancel": closes the dialog.

**Tutorial "Where the code is"** (first "Type code" only; `tips` preferences key `code_tutorial_seen`). An animated drawing of a card zooms into its top right corner, where a pale box pulses round "15-202-A001". Text "Every manhole card prints its code in the top right corner, in small letters like 15-202-A001." Button "Got it" (`ui/ScanCard.kt:427-485`).

**Dialog "Type the card's code"** (`ui/ScanCard.kt:379-421`).
- A text field with the hint "15-202-A001" and the helper line "Like 15-202-A001. Dashes are optional." It takes capitals, up to 16 characters.
- As you type any part of a code ("A001", "202-A"), up to six matching cards are listed as "code · design · distance", best match first, then nearest. Tap one to pick it.
- "Find", enabled once the text is a whole code. Tap (or the keyboard's done key): if a card has that code, the result dialog returns for that card; else the helper line turns red: "No card with this code in Meguri."
- "Cancel" closes it.

Not confirmed from code: a cover scan with no known position lists no nearest cards, since the list is built from distances (`ui/ScanCard.kt:251`).

### 2.7 Notebook stamps

**How you get there.** Scan a notebook page (+ then "Scan"). When no card code is read, the page is not a card, and it is mostly plain paper, the app finds the stamps on it and opens this flow (`ui/ScanCard.kt:229-243`). Station, roadside station, museum and goshuin stamps and your own stamp categories can be matched (`ui/NotebookScreen.kt:76-82`).

**Page 1, "Stamps on this page"** (route `stamps`, `ui/NotebookScreen.kt:233-346`).
- "Back" (icon).
- Hint "Drag a box to move it or its corner to resize it. Tap a box, then its cross, to remove it."
- The page, as large as fits, with a box round each stamp found, in the gold accent with a dark edge and a dot at each corner.
  - Drag inside a box: moves it, kept inside the page.
  - Drag a corner: resizes it, to at least 5% of the page each way.
  - Tap a box: selects it (thicker outline) and shows a red cross at its top right corner. Tap the cross: removes the box.
- Outlined button "Add a box": adds a box in the middle of the page and selects it.
- Button "Next (1 stamp)" / "Next (%d stamps)", disabled with no boxes. Tap: opens page 2.

**Page 2, "Which station?"** (route `stamps-match`, `ui/NotebookScreen.kt:89-218`).
- While working: a spinner and "Reading the stamps…". Each box is cut from the full photo, cleaned (section 3.7), and read twice, as photographed and cleaned.
- One card per stamp:
  - The stamp's picture, cleaned to start with.
  - "Stamp %1$d".
  - "Show original" / "Show cleaned": switches the picture. The one shown is the one saved.
  - "Skip" / "Keep": leaves this stamp out, or brings it back. A skipped stamp shows nothing more.
  - When a station is chosen: its name and "Change" (clears the choice).
  - When none is chosen and the best match scores 0.60 or more: an outlined button "This seems to be %1$s". Tap to choose it.
  - When none is chosen: a field "Type the station or place". As you type, up to five matches show as "name · distance"; tap one to choose it. Then "Not in Meguri? Add it", which opens the "New item" page.
  - A match that scores 0.75 or more is chosen to start with (section 3.7).
- Button "Save 1 stamp" / "Save %d stamps" (stamps kept and chosen), disabled at 0. Tap: saves each stamp's picture on its item as the collectible's photo. A picture already at that thing's place (the same file, by its name and size) is not saved again (`addNotebookStamp`, adding matrix 2026-12-31). An uncollected item gets a find on the day under "Date" ("Today" unless another day is picked). Then the app returns to Nearby and shows "1 stamp saved" / "%d stamps saved" (`ui/App.kt:318-325`, `data/CollectionRepository.kt:284-291`).

**Back.** Page 2 goes back to page 1, with the boxes as you left them. Page 1 goes back to where the scan started.

Not confirmed from code: after "Not in Meguri? Add it" and saving, Back from the new item returns to page 2, but page 2 holds its readings in non-saved state (`ui/NotebookScreen.kt:97`), so it may read the stamps again and lose the choices made. "Add it" also saves the new item with a find dated now (section 2.9).

### 2.8 Adding photos: "From your photos", and shared photos

**"From your photos"** (0.8.2; route `add-photos`, `ui/AddPhotosScreen.kt`, reading in `data/AddPhotos.kt`). Meguri reads many photos at once on the phone and shows them in a review before anything is added.

**How you get there.**
- + then "Add": the first of two cards at the top of "New Collectible" reads "From your photos", "Add collectibles from your photos", with the button "Choose photos"; beside it, the same size, "Bulk add" (section 2.17). "Or type it in" leads to the form under them (`ui/AddPhotosScreen.kt:83-102`, `ui/NewItemScreen.kt:210-218`). "Choose photos" opens Android's photo picker for several photos.
- Share one or more pictures to Meguri from the gallery or any app. Meguri accepts `SEND` and `SEND_MULTIPLE` of `image/*`; since the 0.8.2 trial runs these open this review in place of the share page below (`ui/App.kt:276`).
- "Pick another" on a photo suggestion notification (section 3.12).

**The review, top to bottom** (reworked for 0.8.4, owner 2026-12-23, mockup round 2 option B). Rows are grouped by what will happen to them (`AddPhotos.plan`, the one place that says which group a photo is in and why).
- "Stop adding" (icon, a cross) and the title "Add %d photo" / "Add %d photos". While reading: "Reading %1$d of %2$d" and a progress bar.
- After Skip in a photo's sheet, a short green line with how many photos are skipped now: "Skipped %d photo." / "Skipped %d photos.". It goes after Done in a sheet or Put back.
- The groups, in this order, each name pinned at the top while its rows scroll under it, with how many photos it holds at the right:
  - "Needs you" (orange): photos Meguri is not sure of (`Section.CHECK`). They are left out until answered or skipped. The first three times a bubble says "Tap a photo to change it", closed with "Hide tip" (icon). The title is the best guess as a question ("Kurosu Ten Tokamachi?"), the name read, or "No name read". The line says why: "Read as %1$s" (a name read differently), "Same visit as %1$s?" (taken within 30 minutes of a find already on the phone or of a named photo of the batch, closest first; the title then reads "No name read" when nothing was read, else the photo's kind, such as "Manhole cover"), "Taken %1$d m away" (taken by the place guessed), "Close name", "Not in your regions yet" (with "Download %1$s" or "Update %1$s" when the region is known), "Hard to read" or "Not sure what it is"; for an Ekitag app screen also "Which railway's Ekitag?" and "No Ekitag here in the catalogue yet" (see below). When the best guess is something on the phone: "Yes" (takes it; the row moves to New or Adds photos) and "Change" (opens its sheet); otherwise "Name it" (opens its sheet). Any photo with no match in your regions, camera photos too, also offers "Add as a custom spot" (`AddPhotos.offersCustom`; 0.8.4 offered it for screenshots only); not where Yes is offered, and not for an Ekitag screen whose railway is to pick.
  - "New" (green): only something not collected yet, or a new custom spot. The line: "Stamp, 22 Dec 2026", "Stamp and 1 more photo, 22 Dec 2026", or "New custom spot". The word is the item's own kind: a roadside station's or museum's stamp is "Stamp", only a station's is "Station stamp".
  - "Adds photos" (gold): photos of something already collected, always (Poco check of the rework: a photo of a card collected the day before went under New). The line says which find: "To the %1$s find" when the photo is within the 30-minute rule of its latest find (`FindChoice.joins`), otherwise "New visit, %1$s", a find of its own on the photo's day. When the item already shows a picture, a second line with that picture: "Cover photo stays" (an added photo never replaces it, `AutoCover.sets`); never on New rows.
  - "Already added" (grey; owner 2026-12-26): photos already on something in Meguri. They are not added and the Add count leaves them out. Each is a plain row with no button: the picture, the name of the thing it is on, and "Already added". Meguri knows such a photo first by its source (the file's name and size as the gallery gives them, kept for every photo it adds), else by its look (`data/PictureLook.kt`: a 64-bit difference hash of the picture shrunk to 9 by 8 grey squares; at most 5 bits apart is the same picture), so a copy saved again, sent through a chat app or made smaller is still known. A different photo of the same stamp is not. Two copies of one picture in the same batch (by their look), picked for the same thing, are one photo: the later copy shows here as "Already added" on that thing, and "Add anyway" adds it all the same (`AddPhotos.copiesInBatch`). A stored photo is compared by its picture before any cut and by its cut copy, each read at a power-of-two step that keeps the long side at least 256 px (`PictureLook.sampleSize`), so a gallery JPEG and Meguri's own WebP are averaged alike. The looks of the pictures already in Meguri are kept by address in the cache folder (`picture_looks_v2.txt`, `data/LookCache.kt`; the first 0.8.4 build's `picture_looks.txt` is deleted) and worked out again after it is cleared or after a restore; a picture that could not be read is tried again next time. Nothing is added to the database or the backup. Dev logs write one "Look n/N" line per photo: the nearest stored look and how many bits apart.
  - "Skipped", each with "Put back". With every photo skipped: "Every photo is skipped." and "Put one back, or close to stop."
- Each row is plain: the picture, the name, the kind marks as on the item pages (the place as a rounded square, a thin divider, the collectible as a circle; small labels, never buttons), and one line. There are no ticks: every row in New and Adds photos is added; a photo is left out with "Skip" in its sheet. Tapping a row opens its sheet.
- The button pinned at the bottom counts the photos it adds (New and Adds photos, never Needs you or Already added): "Add %d photo" / "Add %d photos", or "Nothing to add"; a spinner while adding.
- The cross or Back, while reading or with anything to add, asks "Stop adding?", "Nothing has been added yet.", with "Stop" and "Keep going".

**Changing one photo: "This photo"** (round 1 "Add photos sheet"). Tap a row:
- The photo; "Read" with the name read or "No name found"; its date or "Date unavailable".
- A line on what will happen, following the answers, with the kind marks: "New find: %1$s" (not collected yet), "New custom spot: %1$s", or for something already collected "%1$s: To the %2$s find" or "%1$s: New visit, %2$s". An item picked by search is looked up at once, so the line is right before Done.
- "What is it?" (with "No match in your regions." when there is none), and a choice of candidates, the best guess first, each with why: "Name matches", "Card number matches", "Closest name", "%s in its name too", "Picked by you", "New custom spot", or for a photo without a name "Same visit as %1$s?", "Taken %1$d m away" or "Taken nearby". The field "Search your regions" (a search icon) looks only through what is on the phone and lists five results. The sheet sits above the keyboard and scrolls the results into view as you type.
- A name typed in "Search your regions" with no result: "No match for “%1$s”" and "Add as a custom spot" (tonal, with a pin icon), which picks the typed name as a new custom spot of the Type picked below; the line at the top then says "New custom spot: %1$s". "Done" with a typed name and no result does the same (`AddPhotos.done`), so Done never leaves a typed name unused (owner, 2027-01-02).
- Otherwise "Add as a custom spot" for any photo with no match (camera photos too); the custom spot sheet starts with the name typed.
- "Type", each with its icon: with nothing picked "Ekitag", "Stamp", "Card", "Manhole cover", "Goshuin" and "Other"; once something is picked, its own squares.
- "Collected": the date with "Add date" or "Change" (a date picker titled "Collected"; no day after today), and where the date came from: "From the tag.", "From the photo.", "Set by you." or "No date on the tag.".
- "Skip" and "Done". Leaving with changes asks "Discard changes?".
- A photo under Already added opens a shorter sheet: the photo and what was read, then "Already added to %1$s" with "It is left out of Add.", and "Add anyway". Add anyway makes it like any other photo: the row moves to the group its answers lead to and the full sheet shows.

**"Add as a custom spot"** (`ui/AddPhotosScreen.kt:564-605`). "It stays yours. If a later update adds it, Meguri asks before merging." "Name" (red "Needs a name" when empty; the name typed in the photo's sheet to start with), "Type" (Ekitag, Stamp, Card, Manhole cover, Goshuin, Other), "What is this place?" with the chips "Station" (chosen to start with for a stamp or an Ekitag; a goshuin starts on Shrine or temple, a card or cover on City or town, Other on Spot), "City or town", "Shrine or temple", "Roadside station", "Dam" and "Spot", the "Collected" date, and "Cancel" and "Save". The spot becomes a Spot of your own with that name, placed by an OpenStreetMap search for it (the first result, else no place) (`ui/MainViewModel.kt:612-630`).

**How a read name is matched** (0.8.4 round 6, owner 2026-12-22; `data/ReadName.kt`, `AddPhotos.build`). An Ekitag screenshot is printed text, so a station name read clearly off it is that station and no other: 十日町駅 is never offered as 六日町駅 (Muikamachi), though one character differs. Only kana slips are forgiven (a lost dakuten, a small kana, one kana misread, two from five letters), and a station found that way is offered under Needs you. A station stamp photo matched loosely (another name, not the one printed) is offered under Needs you too; look-alike letters of a worn stamp (格埼 for 柏崎, 大官 for 大宮) still count as the name. For "Not on this phone yet" the region comes from the app's own station list (`bundledStationPrefectures`) or a town of the same name in one prefecture (十日町駅, 十日町市); its button opens Catalogue, where the region shows its download or update with its size.

**The Ekitag app's "stamp acquired" screen** (owner, 2026-12-31: Higashi-Hanno's screen was taken for Minami-Senju; `data/EkitagScreen.kt`, `AddPhotos.build`). A picture whose text has スタンプ獲得 (spaced out or not) is that screen, an Ekitag screenshot whatever its file is called; so is one whose last line with 獲得 (スタンプ misread as ス夕ンプ) has a 駅 name up to three lines above it or a day below it. Its station is the line ending in 駅 just above スタンプ獲得; when that line was not read, the 駅 name read most often (the stamp and the line under it both print it), JR東日本 beside it left out. The name is matched exactly, never a close name, a letter-slip or a station near in place or time:
- One Ekitag of that name: taken, under New or Adds photos.
- An Ekitag per company there (Higashi-Hanno has JR East's and Seibu's): taken only when the stamp names the company (JR東日本, 西武, 東武…); otherwise Needs you with "Which railway's Ekitag?", no "Yes", and each choice in the sheet says its company ("Name matches, Seibu"). JR East's tag at a station of several companies keeps the station's key, and its line may name no company (the Iiyama Line at Tokamachi): a stamp naming JR東日本 takes the one tag of the name whose company is not known (adding matrix, 2026-12-31).
- No Ekitag of that name but the station's stamps: offered under Needs you with "No Ekitag here in the catalogue yet"; picking one makes the screenshot an Ekitag of your own at that station, never a photo on the stamp (owner, 2026-12-31; `KindRoute`).
- Nothing of that name on the phone: nothing guessed, and "Add as a custom spot". When the catalogue's own station list has it, "Not in your regions yet" with that region's download or update; otherwise "Not in the catalogue yet" (a town of the same name never picks the region here).
- The company counts only as the stamp prints it (JR東日本, not a JR line's name on the page behind the card).
The day printed under スタンプ獲得 is the day collected (the screenshot's own time is kept when it is that day). Every such screen is the same white card on a dimmed page, so one found in Meguri already by its look (not the same file) counts as already added only on an item of the station it names; otherwise the log says "Photo 3/5 looks like a photo on Minami-Senju Station, names another station" and the photo is reviewed as new.

**Which thing a photo goes on** (owner, 2026-12-31: Ekitags were recorded as the station's stamp, and covers as cards or stamps; `data/KindRoute.kt`, `data/CoverFind.kt`). A station's stamps and its Ekitags are things of their own, and a photo's kind decides which one it goes on, never the thing listed first:
- A screenshot's station name is matched to Ekitags (and your own spots) first. Several Ekitags of the name, one per company, ask "Which railway's Ekitag?" with each company named, and none is taken in passing. With no Ekitag of the name, the station's stamps are offered under Needs you with "No Ekitag here in the catalogue yet", never ticked. A screenshot never falls through to the station-stamp rule of the reader (`PhotoSuggest`).
- An Ekitag photo picked for a station's stamp, by Yes, the sheet, a share or the stamp's own tile, goes on the station's Ekitag: the only one there, else the one of the stamp's company, else, for the station's main stamp, its main Ekitag; with none, a new Ekitag of your own at the station. Add photos counts such a row as a new Ekitag under New. A stamp photo picked for an Ekitag goes on the station's stamp the same way. A stamp on paper shared to an Ekitag with no kind is not taken for its stamp (`PhotoSort`). Screenshots shared to a station's stamp with no kind, and a screenshot chosen on New collectible for a new station stamp, go on the station's Ekitag the same way (`addShared`, `addNewItemPhoto`); the new stamp keeps the find New collectible gives it.
- A cover photo (a manhole cover) is offered only manhole cards when it looks like a cover; one only taken by a card's cover keeps the stamps first and the card after them. On anything but a manhole card it is a photo (`Other`), never the thing's stamp (`kindFor`).
- A card photo is a card whatever its frame colour (Poco check of 0.8.5: cards with red and yellow frames were filed as covers). The card is cut by its white border and a frame of any strong colour, blue, red or yellow (`CardTrim`); a photo whose text has a card's code (NN-NNN-XNNN, or its town and card part, 298-A001), the cover's position printed as degrees, minutes and seconds (40°12'34.5"N) or マンホールカード is a card even when it is not cut, and is never a cover (`CardCode.looksLikeCard`, `PhotoSuggest.isCard`). A cover prints none of these, so a cover photo still never collects the card. A whole code read makes it a card, whatever the picture looks like. Part of a code (298-A001, 39-?98-A001) picks the card when the town printed on the card (高知県 見本市) and the digits read leave one card; with several it offers them under Needs you, "Card number matches", and with only the town read it offers that town's cards (`cardsByParts`, `cityOnCover`). A card the phone has no card for says what was read instead of "No name read": the code, or the town printed on it, with "Aomori card" and the region's Download (or Update) button when the published list of regions has it and it is not on the phone (no button while that list is not known), "Aomori card. Aomori isn't in Meguri yet" when the published list of regions lacks it, and "No card with this number in your regions" when its region is on the phone. The prefecture comes from the code's first two digits (JIS X 0401, 01 Hokkaido to 47 Okinawa; 00 is none), else the prefecture printed, else the town looked up by name (`CardCode.prefectureOf`, `placeOnCard`; `Line.CardOfRegion`, `CardNotInMeguri`, `CardNotInCatalogue`). The sheet shows the same under "Read" and "What is it?".
- A photo filed as a card's cover goes in the card's square only when a whole card is found in it (`CardTrim` OK); with only part of a card's frame showing it stays the cover, kept whole and not cut to a circle, so it never collects the card (owner, 2026-12-31: only a card photo collects the card; `PhotoSort.decide`). Photos shared with no type to a manhole card not collected are read as Add photos reads a cover (no card frame at all, and a cover's rim found, `looksLikeCover`): those are cover photos and make a cover find; the rest are added as before (`addShared`).
- A cover photo of a card you have not collected is a cover find: a find of its own with a quantity of 0, "Manhole cover photographed" on the card's sheet, its photo in the Manhole cover square. It collects nothing: the card's count, its day, My book, alerts, Trip report and the timeline go by finds with a quantity, so the card stays to get. The card's own photo landing on that find (the same visit, or the photo's Type changed to Card) makes it a find like any other; this includes the card's photo chosen on the card's page within the same visit, which joins the cover find instead of making a second find (`logFindFromPhoto`), and Undo is then not offered, so it never takes the cover with it; Collect makes a new find. No schema change: an older app reads such a find as collected. That includes a backup made by this version and restored in an older one: the older version restores the backup's database as it is and counts every find, so it shows the card as collected. This is a known limit, written down rather than fixed (CHANGELOG, Known limits): raising the backup's schema would stop older versions restoring any newer backup, and moving cover finds out of the backup's finds was not tried. Add photos shows a cover-only row under Adds photos as "Manhole cover photographed, 22 Dec 2026". When a town has several cover designs, a cover is still asked about unless a find of one card itself was made within 30 minutes of it (the C001 rule above); a cover find of another card is no such find, so a second cover is asked about, never ticked. Among several Ekitags at a station none of which is the stamp's company, the Ekitag photo goes on the first; a new Ekitag of your own is made only where the station has none.

**Photos without a name** (0.8.4 round 6; `AddPhotos.placeByPosition`). A stamp photo or a manhole cover with nothing read is matched by where and when it was taken, on the phone (positions go nowhere): the station stamps, roadside stations, museum stamps and manhole cards (by the cover's place or where the card is handed out, whichever is nearer) within 300 m, when one spot is clearly nearest (anything else at least twice as far and 50 m farther); places within 50 m of each other are one spot (a station's stamps and the card there), offered stamps first. A photo with no position is offered by its time: within 30 minutes of a find already on the phone or of a named photo of the batch, closest first. Offered under Needs you, with the reason ("Same visit as %1$s?" or "Taken %1$d m away"); "Yes" in the row takes it. Since round 9 each photo's offers are its own (`AddPhotos.rankNear`): a card only for a photo of a card or a cover; for a roadside stamp's text (道の駅, a misread of it, or 国道) the roadside stations first, then stamps before cards, then the nearest. Never by how much of a name the text shares (owner, 2026-12-23: by position and time only). A card's place is not borrowed (a card is photographed anywhere later), nor is the time of photos of the batch that share the very same second, unless they are copies of one picture (the same look): two copies of the C001 cover go to C001 by their time, as one does (Poco, 2026-12-27). A stamp found on paper by its shape, or one whose text is a stamp's, starts on Type "Stamp". A read of 道の駅 alone no longer stops the reader before the stamp's own name is read.

**Dates.** A find is dated from when the photo was taken and keeps that time (a timed find). An Ekitag screenshot taken on its tag's day keeps its own time; one taken on another day counts on the tag's day, at noon with no time. A screenshot with no time saved in it uses the time in its file name, else the clock at the top of its screen. A collectible you already have gains the photos on its newest find within the 30-minute rule, else a find of its own (`FindChoice.joins`). A photo with no date at all is added here with today's date (`addOldPhoto`, `data/CollectionRepository.kt:508-522`); "Date unavailable" on a find comes from a single gallery photo on the place page (section 2.10).

**The detailed log** (dev app always, or with Developer mode on). Each batch writes "Read N photos in … ms" and then two short lines per photo, tag AddPhotos, each under 100 characters: "Photo 2/6: adds photos, Tokamachi-shi A001, card no., 12-22 14:27, card" (its group, what it goes to or the best guess with "?", why, when it was taken, and the type its sheet shows), then "Photo 2/6 read" with the first 40 characters read (line breaks as " / "). Each log line is stamped at least a millisecond after the one before, so a photo's two lines keep their order even in a log read sorted by its text. These are the last lines of the batch, so More › Logs opens on them. Add photos writes no Share lines.

**After Add** (round 2 Flow). The screen does not close: it becomes "Added %d photo" / "Added %d photos" (the photos copied) with the same groups, "New" and "Adds photos", each row with an arrow. A row opens that item's page; Back from the page returns to this list at the same scroll place (the list is kept in the view model, `AddPhotosState`). "Done", the cross and Back close it and return to where Add photos was opened (from a share, only the list closes).

**The share page** (route `share`, `ui/ShareScreen.kt`). The older page that groups photos by where they were taken. Since the 0.8.2 trial runs it is reached only from:
- "Pick by hand" in the scan result (section 2.6).
- A photo file's review under Restore backup (`ui/App.kt:430`).

**What is on it, top to bottom.**
- "Cancel" (icon, a cross) at the top left. Tap: leaves without adding anything.
- Title "Add 1 photo" / "Add %d photos".
- A spinner while the photos are read for where and when they were taken (section 3.12).
- "Grouped by where they were taken".
- When the gallery hid some positions: a card "Your gallery hid where %d photo(s) was taken, so it can't be grouped by place. Meguri can read it if you allow photo access and photo locations." with "Allow". Tap: asks for photo access and photo locations, then reads the photos again (`ui/ShareScreen.kt:82-84`, `ui/ShareScreen.kt:114-123`).
- One card per group. Photos within 250 m of each other form one group; photos with no position form one group of their own, last (`data/ShareGrouping.kt:16-45`).
  - Title: "Near %s" (the chosen item's place, or in English mode its name), "No location", or "Where these were taken", then ", " and "%d photo(s)".
  - A row of thumbnails.
  - When no item is chosen: outlined button "Choose what this is".
  - When an item is chosen: its mark, name, category and distance from the group's centre, and "Change". Tap the row or "Change" to open the pick sheet.
  - A group with a position starts with the nearest item within 2 km chosen for it. A group with no position starts with none (`ui/ShareScreen.kt:89-94`).
- Button "Add %d item" / "Add all %d items" (groups with an item), disabled when none. Tap: "Adding the photos… %1$d of %2$d" while the photos are copied, then the page closes and the snackbar says "Added %1$d photo to %2$s" / "Added %1$d photos to %2$s", where %2$s is "%d item(s)".

**Pick sheet.**
- The group's thumbnails.
- Search field "Search stations, cards, places" (shared search, section 3.8).
- One chip per category (singular label). Tap to narrow; tap again to clear.
- A label: "Near where these were taken", "Near you" (group without a position) or "Results" (while searching).
- A grid of items: up to 12 suggestions within 2 km, or up to 24 search results, best match first and then nearest to the group. Empty: "Nothing here. Try a search."
- Tap an item: chooses it for the group. "Leave these out": removes the group's choice, so its photos are not added.

**What "Add all" does.** Each group's photos go on the chosen item's newest find. An item with no find gets a new find dated when its earliest photo was taken and placed at the group's centre, so the item becomes collected on that day. Every photo is copied into Meguri with the kind "Other photo" (`data/CollectionRepository.kt:264-277`). A picture already on that item, or on another thing at the same place (the same file name and size), is not added again; "Add from a backup" and photo files skip it the same way (`data/SamePhoto.kt`, #296). A group put on your own Place stays "Other photo" even when a stamp is on it, since a Place has no Stamp square; for the stamp itself, "Change" picks the stamp at that place.

### 2.9 Add ("New Collectible")

**How you get there.** + then "Add"; or "Not in Meguri? Add it" on the notebook stamp page (route `new`, `ui/NewItemScreen.kt`). Strings below are as of 0.8.3; the page was called "New item" in earlier versions of this guide.

**What is on it, top to bottom.**
- "Back" (icon), title "New Collectible".
- From + only (not from the notebook): two cards side by side, the same size (0.8.5): "From your photos", "Add collectibles from your photos", with "Choose photos" (section 2.8); and "Bulk add", "Add collectibles in bulk from Meguri's list", with "Choose from list" (section 2.17). Then "Or type it in".
- "Name": the item's name, up to 80 characters. When the name matches something already in Meguri: "Already in Meguri: %1$s" with "Open" (from the notebook, "Use it").
- "Name in another language (optional)": up to 80 characters.
- "Card, stamp or other", with chips "Card", "Stamp" and "Other". Tap a chip to choose it; tap it again to clear it.
- "Category", with a field "Pick one, or write a new one" (up to 40 characters).
- Category chips: the built-in categories you can add by hand ("Manhole card", "Dam card", "Goshuin", "Station stamp", "Museum stamp", "Roadside station", and "Spot" for a place of your own), then your own categories. A chosen kind narrows them. Typing ranks them with the shared search. Tap a chip: writes its name in the field, and sets "Card, stamp or other" if none was chosen.
- When the category is "Spot" (0.8.2, schema 10; `ui/NewItemScreen.kt:291-295`, `ui/SpotKindChips.kt`): "What is this place?", with chips "Station", "City or town", "Shrine or temple", "Roadside station", "Dam" and "Spot". The choice sets the Spot's icon on the map and in lists (a station, shrine, roadside station or dam icon; "City or town" and "Spot" keep the Spot pin) and the place's kind on its page and in Nearby's groups (`spotIcon` in `ui/Places.kt:17-25`). Picking "Spot", or the chosen chip again, leaves a plain Spot. The same chips are in Edit Details for a Spot. Spots made before 0.8.2 are plain Spots (column `place_kind`, migration 9 to 10 in `data/CollectiblesDb.kt:114-120`).
- When the text in the field matches no category exactly:
  - A label (not a button) "New Category: %1$s", with a card, stamp or general icon.
  - "Choose card, stamp or other for the new category." while no kind is chosen, else "It becomes a category of its own, with its own place in My Book.", and a "Note what I paid" switch.
- "Where".
  - With no place chosen: "Finding your position…", then "Your position is used, unless you search for the place.", or without a position "Your position isn't found yet. Without it, the collectible is saved with no place. You can add one later in Edit Details." A field "Search for the place" (its hint is the name you typed). The search icon or the keyboard's search key looks the text up on OpenStreetMap (or the name, if the field is empty) (section 4.6). "Finding…" while waiting. Results list name and address. With none: "No place found. OpenStreetMap often knows only the Japanese name: try that."; offline: "You're offline. Search again when you're online." Under results: "Places © OpenStreetMap contributors". Tap a result: chooses it, and fills an empty name with the place's name in the app's language.
  - With a place chosen: its name and address, and "Use my position" to drop it.
- "What you paid", with a "¥" prefix and digits only, shown when the category is "Goshuin" or one of your own with "Note what I paid" on.
- Outlined button "Photo" and button "Collect". Both are enabled when there is a name and either an existing category, or a new category name with a kind chosen. "Photo" asks "Take a photo" or "Choose from the gallery". Back with something typed asks "Discard changes?".

**What saving does** (`ui/NewItemScreen.kt`, `data/CollectionRepository.kt:101-157`).
- A name in Latin letters only is stored as the English name, and the other name as the Japanese one (or the same name if none). Any other name is stored as the Japanese name.
- A new category is made first, with the first colour not yet used and the card, stamp or general icon.
- The item is made, with a find dated now. Its position is the chosen place, else your position if it is at most 2 minutes old. A fresh position fills the find and any missing item position a moment later. A photo chosen from the gallery instead dates the find and places the item from the photo, or leaves the find without a date ("Date unavailable", section 2.10) (`addItemWithFind`, `data/CollectionRepository.kt:140-157`).
- The page is replaced by the new item's page, so Back goes to where + was pressed. From "Photo", the camera or the photo picker opens straight away.

### 2.10 Item page (the place page)

Rewritten for 0.8.5 (item pages, Phase 4; owner rounds 1 to 5, 2026-12-22 to 2026-12-30). One page for every place and every collectible (`ui/ItemPageScreen.kt`; its rules in `ui/ItemPage.kt` and `ui/ItemBox.kt`). Two routes open it (`ui/App.kt`): `place/{id}` opens the page of the place a thing is at, and `item/{id}` opens a collectible's own page. Both also open inside Nearby's sheet and My Book on a tablet.

**A place page, or a collectible's own page** (`pageOf`).
- Every place has a place page with three tabs, however many collectibles it holds: a station, a roadside station, a museum or a shrine with one stamp or goshuin. A Places tile on Nearby opens it.
- A collectible opened by itself (a tile, a list row, a search result, a pin's card, a Timeline row, an alert or its "Collect", the end of a scan or an add, an Add photos result) opens its own page, with two tabs (Info and Photos), when its place holds more than it. A station's stamp or Ekitag always has its own page. A roadside station or a Spot is the place itself, so it opens the place page, as does a collectible alone at its place.
- A manhole card alone at its spot has no place page: it opens its own page.
- The 0.8.3 sheet over the place page is gone: what it held is on the collectible's own page.

**Top bar.** "Back" (icon), the title, "Show on the map" (icon, a map; only when the thing has a position) and "More options" (icon, three dots).
- The title: the place's name; on a collectible's own page "%1$s stamp" for a station stamp (「%1$sのスタンプ」), "%1$s Ekitag" for an Ekitag, the code for a manhole card, else its name.
- "Show on the map" opens "Map: All" with the thing's pin picked and the map moved to it (`MapPick`). On a tablet the pin is picked but the map does not move to it yet.
- "More options": "Edit Details", "Report availability", "Suggest a correction", "Add something here", and "Remove collectible" or "Remove from my collection" for a thing you added or collected (the dialogs are described below). On a place page these act on the place's main thing: the roadside station or Spot that is the place, else the station's first stamp. There, Remove shows only when the place holds one thing; anything else is removed from its own page.

**Top picture and box** (`topLayout`, `TopPicture`, `ItemBox`).
- The picture: a place's picture (below); on a collectible's page your photo, else a manhole card's downloaded picture.
- A picture no wider than the room beside the box (half the page wide and the box tall), or square, sits on the left at its own shape with the box on the right: portrait cards, round stamps, Ekitags, goshuin pages. A wider picture, such as the Matsudai roadside oval, goes across the top at full width with the box under it. On a tablet's wider page, wider pictures still sit beside the box.
- No picture: an empty square with "Add photo" beside the box. Tap it to add one, as the bar's "Add photo" does.
- Tap the picture, or "Open cover photo" (icon, bottom right), for the full-screen viewer, with "Edit" (icon) when it is one of your photos.
- The box, top to bottom: the name with an arrow (TalkBack: "Open Info"), which opens the Info tab and scrolls to it; the day collected (the first find, only once collected); one tag line (a station's lines, a station stamp's line (more than 4 lines: the same first 4 as the Info tab, then "+%1$d more"), an Ekitag's line, a manhole card's series as a badge with its code, else the first line of the notes); the location (in Japanese the prefecture and city, the city read from the address when the catalogue has none; in English the prefecture); and for a goshuin its listed price, "¥500" (「500円」), only when known, never what you paid. A line with nothing to show is left out.
- Under them, the type marks as icons: the place's kind in a rounded square (station, roadside station, shrine or temple, dam, city or town, place), a short line, then a circle per kind of collectible there (station stamp, Ekitag, manhole card, goshuin, a category of your own). Where there is more than one of a kind, its circle carries two small numbers: collected in colour at the top right, still to collect in grey at the bottom right. They count what the collectibles tab shows. TalkBack reads, for example, "Station stamp: 2 collected, 0 to collect". A manhole card handed out at a roadside station shows the roadside square and the manhole circle; a lone manhole card shows only its circle.

**Tabs.** "Info", then on a place page its collectibles tab, then "Photos". Every page opens on Info, collected or not. Back on any other tab goes to Info first; on Info, Back leaves the page (0.8.5, owner 2026-12-31; `tabBack` in `ui/ItemPage.kt`). Anything open over the page (a sheet, a dialog, the full-screen photo, the tour, the Collect fan) closes first, and a page in a tablet's sheet works the same way; in Nearby's tablet sheet an open pin card closes before the tab goes back. The middle tab is "Stamps and Ekitags" on a station, "Stamps" or "Cards" where everything at the place is one or the other (a goshuin is not called a stamp), else "Collectibles".
- **Info on a place page** (0.8.5, item pages phase 5; Round 5): on a station "Lines", its lines as labels (below); the name in the other language; the kind, the distance and "%1$d of %2$d"; the note; then the blocks "Open", "Way there" and "Ask at" (below) for the place's main thing.
- **Info on a collectible's page:** the name lines and the missing-name line; a station stamp's or Ekitag's line as a label (an Ekitag line not in the station data, and the design, as plain chips); the line question on an Ekitag; "Collected %1$s" with "Change the date" (or "No stamp here?" / "None here?" while not collected); on a goshuin "Price"; the note; "Open"; "Way there" ("Hand-out place" on a card); "Ask at"; and "Finds" (all below).
- **The collectibles tab** (every place): the kinds there as filters above one grid of squares, one per collectible (below). Tapping a collected square opens that collectible's own page.
- **Photos:** a collectible's photo squares; on a place page each thing's squares under its kind, with a station's stamp and Ekitag as one group, "Station". Each photo carries its label (below). A station's photos ("Station photo") are here, not in the collectibles tab.

**Info blocks** (`ui/InfoBlocks.kt`, `ui/WayThere.kt`, `ui/AskAt.kt`, `ui/LineLabels.kt`). Each block has a heading and a card, and is left out when it has nothing to show.
- **Lines** (a station; `lineLabels`): each line through the station as a label in its own colour, side by side, with its marks (below; the station icon where a page has none), the line's name and an arrow; text black or white, whichever reads better on the colour. A tap opens the line's page ("Open %1$s"; in My Book on a tablet in the same sheet, so "Back" returns). The colour comes from the catalogue's `line_colour` column (the line's official colour from OpenStreetMap, or from Japanese Wikipedia where OpenStreetMap has none or several; `tools/trip-catalog/line_colours.py`), in the bundled catalogue and the region packs; a line with none is drawn in neutral grey. No label is greyed or does nothing (owner, 2026-12-30); on a station's own page a line with nothing to collect there moves to Hidden lines instead (below, owner 2027-01-02). The bundled catalogue has colours for 99 of its 107 lines (read 2026-12-30 and 2026-12-31); the other 8 are grey because no source states one colour (the Hokuhoku Line, the Hokuriku Shinkansen, the Oito Line in Niigata, the Keisei Oshiage Line, the Tobu Nikko Line, the Chichibu Main Line, the Takao and Mitake cable cars). The region packs published up to v2.3.1 have no colours, so a phone that uses packs shows grey labels until the packs are rebuilt.
  - **More than 4 lines** (0.8.5; owner, 2027-01-02, after Ueno on a phone: "max 4, the rest in a (+ more)"; `foldLines`, `stationLineOrder`): the first 4 show, then an outlined button "+%1$d more" (「ほか%1$d路線」) with a down arrow. A tap shows every line, and the button becomes "Show less" (「閉じる」) with an up arrow. Each page opens folded. Which 4 first: the station's main operator's lines (JR when JR is there, else the operator with the most lines there, as the catalogue import picks the main stamp), then lines with their own colour, then by Japanese name, so both languages show the same 4. Ueno (10 lines): Joetsu Shinkansen, Keihin-Tohoku, Utsunomiya and Yamanote, then "+6 more". A station with 4 lines or fewer shows them as before, in the same order and with no button. The same applies to a station stamp's own lines on its page (JR East's Ueno stamp: 4 and "+4 more").
  - **What each line offers** (0.8.5; owner, 2027-01-02; `data/LineAvailability.kt`, `ui/LineMarkSheets.kt`): on a station's own page each label starts with a stamp icon when a station stamp is there for that line and a phone icon (the Ekitag icon) when an Ekitag is; TalkBack reads "Stamp here" and "Ekitag here". From the catalogue: a stamp item of the station on that line (its line rows), unless it is marked "No stamp here" and not collected; an Ekitag whose line is that line (another operator's tag takes its line from the catalogue), or JR East's tag or one with no line for every line of its operator (the line picked for a collected tag does not narrow it). Every catalogue station line comes from a stamp row, so by the catalogue alone every line shows; Ueno's 10 all do, the 8 JR lines and the Ginza Line with both icons and the Hibiya Line with the stamp only.
  - **Hidden lines**: a line with neither leaves the labels, and the 4 and "+N more" count only the lines shown (the box's lines too). The page menu (⋮) then ends with "Hidden lines (%1$d)" (「非表示の路線（%1$d）」), only while one is hidden; it opens a sheet "Hidden lines", "No stamp or Ekitag here", with each line as a label that opens its line page and a settings icon ("Set what's here on %1$s") at its end.
  - **Set what's here**: hold a label (TalkBack: "Set what's here"), or the icon in Hidden lines, for a sheet with the line and the station, then "Station stamp" and "Ekitag", each with "Here" and "Not here" and under its name "From the catalogue" or "Your mark"; with a mark, "Use the catalogue" takes it away. "Open line" opens the line's page. "Not here" for both moves the line to Hidden lines, "Here" for either brings it back. Marks are kept per station and line in the `line_mark` table (schema 12: the station's main stamp's catalogue key, else its item id, and the line id, stamp and Ekitag 1, 0 or empty for the catalogue's), stay through catalogue reloads, and go in backups (`line_marks.csv` too). Add from a backup brings the marks this phone has none for. Stamp and Ekitag pages, and the Ekitag line question, still list every line.
- **Open** (`OpenSection`; not on an Ekitag or a category of your own collected on the phone, `CollectibleGroups.onPhone`): the status ("Open now, until 17:00", red when closed; ", dates may vary" when the text says so), the week row Monday to Sunday (`WeekRow`), the hours and closed days as written, and a full-width "Call" button with the number. Hours Meguri can't read show as written with no status or week; with a number the Call button stays. With neither hours nor number the block is left out.
- **Way there** (`WayThereSection`; "Hand-out place" on a card, built-in or your own): "Last confirmed" with "Card still handed out, Nov 2026" ("Stamp still there", or "Still there" for the rest) and "Your visit, 6 Nov 2026" under it, from your latest find (other sources come later); the place's name and address, which open Google Maps searching for that address (the place's name and town when there is no address), as does the round "Maps" button beside them ("Open the address in Google Maps"); "Directions" across the card (a name search, as before: stamps, Ekitags and a card's hand-out place route by the place's name, `directionsByName`; left out within 25 m); on a manhole or dam card "Cover"/"Dam" directions to the position printed on the card. The mapcode row comes later.
- **Ask at** (`AskAtSection`; not on an Ekitag or a Spot): "Where in the building" (Edit Details), or "(to add)" when empty, with a pencil (TalkBack "Edit where to ask") that opens Edit Details. Then "Show staff": one sentence in Japanese, its meaning under it, "Copy" (icon; to the clipboard) and "Show" (the sentence alone, full screen, in large type, to turn the phone to the staff; "Close"). Sentences: a manhole card マンホールカードをください ("A manhole card, please"); a station, museum or roadside stamp, or a Stamps category of your own, スタンプはどこですか？ ("Where is the stamp?"); a goshuin 御朱印をお願いします ("A goshuin, please"); a dam card, place card, ferry stamp, or a Cards category of your own, 窓口でお尋ねください ("Ask at the counter"; the Japanese is a proposal still to confirm). In Japanese the meaning line says when to use it (「カードをもらうときに」 and so on). On a place page it is the main thing's spot.
- **Price** (a goshuin; `priceRow`): "Price" with the listed price ("¥500"), or "Unknown" with "Add price" beside it, collected or not. "Add price" opens Edit Details, which on a goshuin has "Listed price" (digits, with ¥); the price is the item's, kept over a catalogue reload, never what a find cost.
- The note and "The map for this place is not saved on this phone, so it needs internet here." sit as plain lines (they were rows of the 0.8.4 facts card, which is gone).

**Bottom bar** (fixed under the page; `barActions`).
- Not collected (on a place page: nothing there collected yet): "Call" when there is a phone number, "Report" (icon, a flag), then "Collect" with "Collected on…" (icon, a calendar) beside it.
- Collected (on a place page: anything there collected): "Share", "Add photo", "Report" (icon, a flag).
- "Collect" collects it, dated now, with a firm vibration; hold it for the camera (an Ekitag: the photo picker for its screenshot); the calendar opens the "Collected" date picker and collects it on the day picked. On a place page it collects the first thing there still to collect.
- "Report" opens "Report availability" (the report form, below) for the page's main thing.
- "Share" sends the name, the code, the place and "Collected %1$s" as text through Android's share sheet. A picture to share comes later.
- "Add photo" offers "Take a photo" and "Choose from the gallery" (an Ekitag goes straight to the photo picker), for the collectible, or on a place page its main thing once collected.
- "Call" opens the phone's dialler with the number filled in.

**"Tidy this photo?"** (`TidyBubble`, `ui/PlaceScreen.kt`). Under the top picture when it is a stamp photo Meguri kept whole (not cut and not cleaned): "Tidy this photo?", "Crop", "Boost" (only for a stamp Meguri can clean) and "Not now" (icon, a cross). "Crop" opens the photo editor and runs Auto-crop; "Boost" opens it with "Boost image" on; you still save there (section 2.11). "Not now" is remembered for that photo. On a collectible's page it is for its own photo.

**The collectibles tab** (`ui/CollectiblesTab.kt`; Round 4 and Round 5). Above the grid, the filter row: each kind of collectible there as its type mark from the box, with the same counts (collected in colour top right, still to collect in grey bottom right), then "All 4 shown" (「全4件を表示」). Tap a kind (TalkBack "Show only %1$s"): that icon is ringed, the others go faint, the grid shows only that kind, the line reads "Ekitag: 2 shown" and a round cross ("Clear filter") shows all again; tapping the ringed icon does the same. A roadside station or Spot is the place itself: its square is in the grid with no filter of its own, so a filter hides it; with nothing else there, there is no filter row. The filter is kept per place while the page is open.

**The grid's squares** (since round 9; `stationSquares` and `StationTiles` in `ui/StationTiles.kt`, for every place since 0.8.5; the chips of other places are gone). One square per collectible (a station's stamps, its Ekitags, then a roadside station or card at the spot; elsewhere each thing there), so "%1$d of %2$d" counts exactly the squares and the ticked ones. A collected square is large with its picture, a check and the day; one to collect is small and light. Tap one to collect: "Take a photo" or "Choose from the gallery" (an Ekitag straight to the photo picker). Its menu: "Collect" (dated now) or the day collected, "Collected on…" (a date picker), and "Report availability" ("Tell the catalogue", the report form, or "None here"). At a station with an Ekitag collected, "+ Ekitag" adds another tag there through "Which tag?" (not while a filter is on). Second photos of a collectible and the station photos are on the Photos tab. On the Photos tab, a station's stamp and Ekitag are one group. At a station with a stamp and an Ekitag for each company (Tokamachi), each stamp is grouped with its own company's Ekitag, chosen as a photo is routed (`KindRoute.tagOf`), and a tag that is no stamp's is a group of its own; Nearby's stamp tiles carry their own company's tag the same way (`ekitagByStamp`).

**The place's picture** (#293; `Places.picture` in `ui/Places.kt:159-168`). The picture at the top of the place page, the place's tile on Nearby (and a station's stamp-and-Ekitag tile), and a Spot in My Book show the same picture, from what you collected there:
1. A cover you chose yourself ("Set as cover photo") on any of the place's things. With several, the one on the thing collected first. It is never replaced by the app.
2. Else an Ekitag's cover or first photo, including an Ekitag screenshot kept as the station stamp's cover (0.8.3).
3. Else the thing collected first (by its first find): its cover, else its first photo (a stamp, goshuin, Ekitag or card photo before any other photo). If that find has no photo, the next find in order gives the picture; removing the first find passes it to the next.
4. Nothing with a photo: a downloaded card picture, else the place's icon, as before.

A cover the app set by itself (a card, an Ekitag screenshot, a goshuin) counts as the thing's own picture, not as a chosen one; choosing by hand the very photo the app would have chosen looks the same to the app. The picture is worked out each time from the finds and photos, so nothing is written to the database. Ekitag pictures already in the app were made again on their ink wash in 0.8.3.

**Remove** ("More options" on the top bar). "Remove collectible" asks "Remove this collectible?", "It leaves Meguri with its finds and photos. Photos you took with the camera stay in your gallery."; "Remove from my collection" asks "Remove from your collection?", "Every find of it and their photos leave Meguri; it goes back to not collected. Photos you took with the camera stay in your gallery." Each has "Cancel" and "Remove".

**The report form.** The three reports in "More options", and "Report" in the bar (0.8.5, item pages phase 3; they were GitHub forms in the browser), open "the report form", a sheet in Meguri (`ui/ReportSheet.kt`): its title (the report's name), the item's name, romaji and code under it, then one list to pick from.
- "Report availability", "What is wrong?": "Out of stock or hand-out ended", "The hours are wrong", "Not handed out at this place", "The map position is wrong", "Something else". Then "When": "Now" (picked to start with), "Until a day" or "From one day to another"; the last two open a date picker (titled "Until" or "From", any day can be picked) and show the day on a button to change it.
- "Suggest a correction", "What needs correcting?": "Name", "Place or address", "Hours", "Code or series", "Something else".
- "Add something here", "What is new?": "A new collectible here", "A new place nearby".
- "Note (optional)", up to 300 characters with a count under it, and "Your mail app opens with this report ready. Nothing is sent until you press Send there."
- "Send by email" stays under the form and is on once something is picked (and, for a day, the day). It opens the phone's own mail app (a `mailto:` message, `Feedback.sendMail`) to the address Send feedback uses, with the subject and body filled in; Meguri sends nothing. With no mail app, "No mail app could open this. Install or set up a mail app and try again." shows and the form stays. Closing the form with something picked or typed asks "Discard changes?" first.
- The email (`data/CatalogueReport.kt`), in English whatever the app's language, one field per line: subject "[Meguri feedback] Availability: <code, or the name when there is no code> <place, or the town>, <issue>" ("[Meguri feedback] Correction: …", "[Meguri feedback] Add: …"), for example "[Meguri feedback] Availability: 15-100-A001 新潟古町まちみなと情報館, out of stock". The subject starts with the same tag as Send feedback, so both arrive together. Body: "Issue:", "When:" ("now", "until 2027-01-10", "2027-01-10 to 2027-01-20"; "-" for a correction or an addition), "Note:", "Item:" (name, romaji and code), "Code:", "Place:", "Address:", for "Add something here" "Position:" (the item's own map position), "App:" (Meguri and its version) and "Date:". A field with nothing in it reads "-", and line breaks in the note become spaces. Your own position is never in it.

**Missing name** (#297): a thing with only a Japanese name shows "Add the English name" (「英語の名前を追加」) under its names, and one with only an English name shows "Add the Japanese name" (「日本語の名前を追加」). Tap: the Edit Details sheet opens at "Search", filled with the name it has, and searches OpenStreetMap once; picking a result fills in only the missing name (an English name that sat in "Name in Japanese" moves to "Name in English"), and nothing else changes until "Save". A result with no name in that language says so. Without a connection the line reads "Finding the Japanese name needs the internet once." and does nothing. Hidden once both names exist (`ui/NameGap.kt`, `MissingNameLine` in `ui/ThingDetails.kt`).

**Photo squares** (`ui/FindPhotos.kt`):
- One square per photo kind for the category, filled with the first photo of that kind, or dotted with a camera and the kind's name. A second photo of a kind sits right after that kind's square, not after the empty squares (0.8.2).
- Then any other photos, then a dotted square for another photo.
- Each photo carries its label in white on a dark strip at its foot (0.8.5, item pages phase 5): the label you typed, else its kind's name. The cover photo's label ends with " ★".
- Tap a dotted square: the dialog "Add: %1$s" with "Take a photo", "Choose from the gallery" and "Cancel".
- Tap a photo: the full-screen viewer, with "Edit" for Meguri's own copy.
- Tap a photo's label strip (TalkBack "Change label: %1$s"): the "Label" sheet: (Figure 9, before 0.8.5)
  - The photo at card size, whole, with "Edit" (icon) under it. Tap it, or "View full screen" (icon), for the full-screen viewer.
  - The labels to pick, one row each (`labelChoices`, `ui/PhotoLabels.kt`): at a station "Station stamp", "Ekitag", "Station photo", "Sign"; on a card, built-in or your own, "Card", "Back", "Manhole cover", "Location"; any other kind its own photo kinds in order (table below). Then every label already typed on a photo of the same kind of place (station, card, or that category), once each, and the photo's own kind if it is none of these. Then "Add a label", to type a new one (up to 40 characters).
  - Picking a listed kind sets the photo's kind and clears its own label; a typed label keeps the photo's kind as it was (a Cover stays a Cover; the label is only the text shown) and joins the list for the same kind of place next time. Labels are kept in backups.
  - "Set as cover photo" or "Remove cover photo". Either closes the dialog. With no cover photo chosen, the photo shown by default says "The first photo is shown until you choose one." and its button reads "Keep as cover photo". Since 0.8.2 that is the first photo of the item's main kind (stamp, goshuin, Ekitag or card), by earliest find and then earliest photo, a find with no date last; before, it was the newest photo (`data/CollectionDao.kt:19-24`).
  - "Done": saves a changed label and closes.
  - "Remove photo" (red): asks first ("Remove this photo?"), then removes the photo and Meguri's copy. A long press shows "Removes Meguri's copy. A photo you took with the camera stays in your gallery."

<p><img src="guide-media/shots/07-photo.png" width="300" alt="The photo dialog"></p>

*Figure 9. Tapping the station stamp photo. The dialog is titled with the photo's kind and shows the whole photo, its "Type", the line saying it is the cover photo for now, "Keep as cover photo", "Remove photo" and "Done". The figure is from before 0.8.2, when the line spoke of the newest photo.*

Photo kinds by category (`photoKinds`, `ui/FindPhotos.kt:74-81`; labels at `ui/FindPhotos.kt:104-123`):

| Category | Kinds, in order |
|---|---|
| Station stamp, Ekitag | "Station stamp", "Ekitag", "Station photo" |
| Manhole card | "Card", "Back", "Manhole cover", "Location" |
| Goshuin | "Goshuin", "Shrine or temple" |
| Dam card, place card | "Card", "Back", "Location" |
| Museum stamp, roadside station, ferry stamp | "Stamp", "Location" |
| Your own | "The collectible", "Location"; a category of your own in the Cards group also has "Back" after the first |
| Spot | "Location" |

"Back" (0.8.5, owner 2026-12-21: every card can hold its back) is on every card, built-in or your own, right after the card's own square. A back is never the item's picture on its own. A station's "Sign" is a label for the Photos tab to come, never a square of its own.

Every category also has "Other": the dotted square after the others reads "Other", or "Another photo" once an Other photo exists (`ui/FindPhotos.kt:209`).

A Spot has no "Stamp" or "Goshuin" square (#296, owner 2026-12-01): a stamp or goshuin handed out there is a thing of its own at the place, with its own squares. Photos a Spot already kept as "Stamp" or "Goshuin" (from before 0.8.0, or from an older backup) are not moved or changed: they show after the "Location" square under their old name. A photo given no kind on a Spot is never sorted as a stamp by what is on it (`photo/PhotoSort.kt`).

**Adding a photo** (`ui/ItemPageScreen.kt`, `actionsFor`). A new photo goes on the thing's latest find; on a station, an "Ekitag screenshot" goes on the Ekitag. For a thing not yet collected:
- From the camera: a find is made and the camera opens. Backing out of the camera without a photo removes that find again, so the thing is not collected (0.8.2; `ui/App.kt:201-205`). Holding a chip is the exception (above).
- From the gallery ("Choose photo", or "Choose from the gallery" on a dotted square): a picture already on this thing or another one at the place (by the name and size the gallery gives, as a share checks) is not added again and no find is made; a message says "Already added to %1$s" (`pickedAlreadyHere`, adding matrix 2026-12-31). Otherwise the find is made on the day the photo was taken and at the place it was taken, never now or where you are (0.8.2). The day comes from the photo's own date taken, else the gallery's date taken; the place from the photo's location (`logFindFromPhoto`, `data/CollectionRepository.kt:68-79`; `data/SharedPhotoReader.kt:34-48`). A photo with no date makes a find with no date.

**"Finds"** (shown when the thing has finds; one row per find, newest first; `CollectionRow` in `ui/ThingDetails.kt:233-356`):
- The date and time of the find; for a find marked without a place (`BULK`: Already went, ticked off, a notebook page), the day only. A find with no date (0.8.2) reads "Date unavailable". Then "×%1$d" when more than one, and the price as "¥500" when noted.
- "Location saved" once a position is stored; "Finding location…" for up to 2 minutes after the find while none is stored yet.
- The find's notes, if any.
- "Add date" (text button), on a find with no date: a date picker that starts on today and allows no later day; the day is kept at noon (`ui/ThingDetails.kt:241-259`, `ui/ThingDetails.kt:343-345`).
- "Map" (text button), when the find has a position. Tap: opens the maps app at the find's position (`geo:`).
- "Remove the find from %1$s" (icon, a bin). Tap: the dialog "Remove this find?" with "This removes the find from %1$s. If it is the only one, the collectible goes back to Not collected. Its photos leave Meguri; ones you took with the camera stay in your gallery." (for a find with no date, "This removes this find (date unavailable). If it is the only one, the collectible goes back to Not collected. Its photos leave Meguri; ones you took with the camera stay in your gallery."), "Remove" (red) and "Cancel".
- Tap the row: the dialog "This find" with "How many" and the buttons "Decrease" and "Increase" (icons; 1 to 99), and, for goshuin and your own categories with "Note what I paid", "What you paid" in yen. "Done" saves; "Cancel" closes.

**Edit Details sheet** (`ui/ItemEdit.kt`; opened from "More options" on the top bar).
- Title "Edit Details".
- Fields "Name in Japanese", "Name in English", the place field labelled by kind ("Handed out at", "Shrine or temple office", "Station" or "Where"), "Address", "Where in the building" (0.8.5; up to two lines, 80 characters, with the hint "For example, at the ticket office by the north exit"; not on a Spot, whose collectibles each have their own), "Hours" (several lines), "Notes" (several lines). For your own things, "Type" chips; for a Spot, the "What is this place?" chips (section 2.9; `ui/ItemEdit.kt:149-153`). "Where in the building" is kept as `building_spot` (schema 12) and, like every field here, is not changed by a catalogue reload once saved. Since 0.8.5 it shows under "Ask at" on the item page's Info tab. On a goshuin, "Listed price" (digits, with ¥; 0.8.5) sets the price that the box and Info show.
- "Position on the map", shown as a small map, or "Not set". An error line shows in red under it when a lookup fails. Cards also have "Cover position" or "Dam position" ("Latitude, longitude", "As printed on the card").
- "Use where I am": takes your current position, or shows "No position yet."
- "Google Maps link" and "Read": reads a place from a pasted link, opening a short link online first, or shows "That link has no place Meguri can read (a short link needs the network once)."
- "Search" (the field) and "Search" (the button): looks the text up on OpenStreetMap, or shows "Nothing found.", or "You're offline. Search again when you're online." without a connection. Up to five results; tap one to take its position (and its name for an empty place field).
- Opened from "Add the Japanese name" or "Add the English name" (#297): the field starts filled with the name it has, the search runs once and the sheet scrolls to it. A line above it says "Pick a result to fill in the Japanese name." (or English), each result shows its name in that language, and a tap fills in only that name field; the position and the place field stay as they were.
- "Cancel" and "Save" ("Save" needs a Japanese or an English name).

Saving marks the item as edited. From then on a catalogue load leaves the whole item as it is, not only the fields you changed (`data/CatalogAndBackup.kt`).

**Back.** Goes to the page the item was opened from: a collectible's page opened from a place page goes back to the place page, on the tab it was on.

### 2.11 Photo viewer

Two views of one picture, used on the place page, in the photo dialog and in the scan result (`ui/PhotoViewer.kt`).
- **Card size.** The whole photo on black, up to 420 dp tall, read at 1200 px. A spinner while loading; a grey picture icon if it cannot be read. Tap the photo or "View full screen" (icon, bottom right) for full screen.
- **Full screen.** The photo on black over the whole screen, at the stored copy's full size (3000 px on the long side). Pinch to zoom from 1 to 6 times; drag to look around while zoomed; double-tap to zoom to 2.5 times, or back. "Close" (icon) at the top right, or Back, closes it.
- **Boost image mark** (since 2026-12-18; `BoostBadge` in `ui/PhotoViewer.kt`, `BoostMark` in `photo/PhotoRecut.kt`). A photo with "Boost image" on shows a small round mark (a half-filled circle) in a corner: top left on the card-size and full-screen views, bottom right on the photo squares and on the station page's tiles. A screen reader says "Boost image on". The mark follows the editor's switch: on for a stamp Meguri cut and cleaned, or a photo saved with "Boost image" on; never on a card, a goshuin page or an Ekitag picture unless you turned it on.

#### Photo editor

"Edit" (icon, a pencil since 0.8.1, in place of a crop mark) opens the editor (`ui/PhotoEdit.kt`, `photo/EditGeometry.kt`, `photo/EditQuad.kt`). It is on the full-screen view of one of your own photos, beside "Close" (`ui/PhotoViewer.kt:139-145`), under the photo in the photo dialog, and since 0.8.1 on the full-screen view of the item's own picture when that picture is one of your photos (a downloaded card picture has nothing to edit). "Crop" and "Boost" in "Tidy this photo?" open it too. It starts from the photo as taken when Meguri kept it, so a crop can be widened again; an older photo cut before originals were kept says "The full photo wasn't kept for this older photo."

Since 0.8.1 the editor opens where you left it: the turn, the straightening, the frame, the crop and Free's corners are kept with the photo and come back on the next edit (`photo/EditMemory.kt`), so switching on Boost image later no longer undoes the straightening. This needs the original to have been kept.

- **Crop frame.** Three buttons (since 0.8.4): "Circle" and "Square", one always on, and "Free", which puts handles on the shape chosen and keeps it when turned on or off (`photo/EditFrame.kt`). Square with Free is four corners. Circle with Free has the same four corners with the oval that touches their sides drawn inside, so the handles stretch the circle into an oval; outside the oval is dimmed. Place the corners so the oval sits on the rim. On a manhole cover Save stretches the corners to a square, so a cover seen at a slant comes out as a circle; on anything else Save cuts the oval as it is, for an oval stamp. Since round 9, Free off only hides the handles: an oval stays that oval, and Free on shows the handles on it again. Only switching between Circle and Square changes the shape (with the handles hidden, to the plain circle or square). Straighten keeps its angle through these taps, and works in Circle with Free while its corners are upright; Save turns the photo by it before cutting. A cover Meguri cut at a slant, or an oval stamp, opens in Circle with Free. A rare many-sided stamp is fitted inside a circle. The "Oval" button of round 5 is gone: an edit saved in it opens in Circle with Free, its oval kept. "Circle" and "Square" stay fixed in the middle while the photo moves under them: drag to move, pinch to zoom. Since 0.8.1 they reach the edge of a turned or straightened photo; before, they stopped short in a smaller centred box (`EditGeometry.panZoomTurned`). "Free" (on Square) has a round handle on each corner and a mark in the middle of each side. Drag a corner and it moves on its own, onto the card's or stamp's corner; drag a side and it moves with both its corners; drag inside to move the whole frame. While the corners still make an upright rectangle, Save cuts it as it is; once a corner is moved off it, Save straightens that shape into a rectangle, like a document scanner. Free starts on the card Meguri found when it cut the photo, or on the whole photo. While a corner is held, a magnifier above your finger shows it closer.
- **"Auto-crop"** (0.8.1; a wand icon). Looks again, on the full photo, for what Meguri finds when a photo comes in: a manhole cover becomes a circle, or its oval in Circle with Free when seen at a slant; a stamp or goshuin page that Meguri cleans becomes its circle, square, or oval in Circle with Free (a page flattened by its edges opens in Square with Free on the page's corners), else a card; anything else becomes a card's corners in Square with Free (in Square only when they make an upright square, since Square is always as wide as high). It sets the turn and the straightening back to none, and shows a spinner while it works (`ui/PhotoEdit.kt:379-392`, `AutoCut` at 114-122). When nothing is found, the line "Couldn't find a card, stamp or cover to crop." shows under the tools (phone only); "Reset" clears it.
- **"Rotate"** turns the photo a quarter turn. **"Straighten"** tilts it up to 15 degrees either way; it is off once Free's corners are moved off a rectangle, since Save straightens that shape itself (dragging a corner sets it back to 0).
- **"Reset"** goes back to Square with Free, unturned, on the corners it opened on: the card Meguri found, or the whole photo.
- **"Boost image"** (called "Filter" before 0.8.1) shows for every photo. On, the photo is cleaned as a stamp is when it comes in: the paper white, the ink strong. Off, the photo is kept as taken, only cut. The picture shows the choice at once, and the photo remembers it for the next edit. It starts on for a stamp Meguri cut and cleaned, or a photo saved with it on.
- **"Cancel"** and **"Save"** at the bottom. With a change, Cancel or Back asks first. Back and Cancel wait while Save runs (0.8.1, #282).

On a phone the tools sit in a row under the picture: "Rotate", "Circle", "Square", "Free", "Auto-crop", "Reset" (`ui/PhotoEdit.kt:573-592`), and the editor has no title.

**On a tablet** the editor takes the controller layout of the corner islands: the frames ("Circle", "Square", "Free") on the bottom-left island; "Boost image", "Rotate", "Auto-crop", "Reset" and "Save" on the bottom-right island; the "Straighten" slider along the bottom between them; "Cancel" (icon, a cross) and the title "Edit Photo" at the top left. The photo fills the space between, held upright or sideways.

### 2.12 My book

**How you get there.** "My book" in the bottom bar; "Go to My book" at the end of the onboarding (route `book`, `ui/BookScreen.kt`, `ui/ProfileScreen.kt`). (Figure 10)

<p><img src="guide-media/shots/10-book.png" width="300" alt="My book"></p>

*Figure 10. My book: the totals (finds, categories, collected today), the small map, and one tile per collection with how many you have of how many. The picture is older: since 0.8.4 there is one tile per group (since 0.8.5 Stamps, Cards and Your own), and since 0.8.5 the small map is two squares, My Map and Timeline.*

**Top row.**
- "My book" as the title.
- "Menu" (icon, three dots). Tap: a menu with "Trip" (Trip page) and "Settings" (Settings page) (`ui/MenuButton.kt`). (Figure 11)

<p><img src="guide-media/shots/17-menu.png" width="300" alt="The My book menu"></p>

*Figure 11. The menu under the three dots on My book. The picture is older: the menu now has only "Trip" and "Settings".*

**Totals card** (`ui/ProfileScreen.kt:41-100`), three numbers:
- "find" / "finds": the number of finds (each time you collected something; "How many" is not added in).
- "category" / "categories": collections started. Not confirmed from code that this is the intended meaning: it counts collection groups with at least one find (each prefecture of manhole cards, each railway line, other stations, goshuin, dam cards, museum stamps, roadside stations), not categories, and leaves out your own categories and Ekitag (`ui/ProfileScreen.kt:75`, `ui/MainViewModel.kt:366-393`).
- "today": items whose newest find is today.

**My Map and Timeline** (0.8.5, owner 2026-12-30; `ui/ProfileScreen.kt`, `BookSummary`). Two squares side by side under the totals, each with its name and an arrow; a tap anywhere on a square opens its page.
- "My Map": a small map of everything collected, with its pins, which cannot be moved. With nothing collected yet it shows the map without pins. Tap: "My Map" (section 2.20).
- "Timeline": the latest day with finds, its date (with a gold dot) and "%d finds", counted as the Timeline counts it; under that up to three of that day's finds as marks (a thing found twice that day shows once) and "+N" for the rest. With no finds: "No finds yet". Tap: the Timeline (section 2.16).

**"Your Categories"** (0.8.4, owner 2026-12-22, mockup 07; `ui/BookShelfScreen.kt`, `ShelfTiles`; counts in `ui/BookShelves.kt`). Shown once any region is loaded. One tile per group, two to a row (one with large text), always in the order Stamps, Cards, Your own (`CollectibleGroup.ORDER`). Ekitag is in Stamps since 0.8.5 (owner, 2027-01-02: Ekitag stamps are digital stamps); there was a Digital group before, and Stamps' count includes Ekitag's. Spots have no tile of their own: they are the first row of the Your own page, and count in the Your own tile. Each tile:
- The group's icon (top left, gold).
- A gold progress ring with the number collected inside. The ring fills against the group's total; a group with no fixed list (Your own, with Spots and your own categories) shows a full ring once you have one.
- The group's name ("Stamps", "Cards", "Your own").
- "9 of 375": what you collected in the group, of what its fixed lists hold. Goshuin, museum stamps and your own categories add to what you collected but not to the total. With no fixed list: "6 collected"; with nothing: "None yet".
- "%d category" / "%d categories": every category in the group, empty ones too.
- Items marked "None here" are left out of the counts.
- Tap: opens the group's page (section 2.12.1, below).

**"Unclassified finds"** (0.8.4 round 6, owner 2026-12-22; `ui/UnclassifiedScreen.kt`, `data/Unclassified.kt`). A row under the tiles with a count, shown only while finds wait for a choice; nothing pops up at start any more. Tap: the "Unclassified finds" page (route `unclassified`; in My book's sheet on a tablet), "Choose for each one. Nothing changes until you do.", then:
- A spot of your own that matches a catalogue station: "Merge “%1$s” with %2$s?", "Its finds and photos move to the catalogue’s station.", with "Skip" and "Merge" on the row.
- A custom spot whose place a region brought (first): "%1$s looks like your custom spot %2$s. Same place?", "Its finds, photos and notes move there.", with "Skip" and "Merge" (see Custom spots and region updates).
- One row per station whose old finds need a line: its name and "Pick the line for %d photo(s)". Tap: the "Which line is each?" sheet, with a line choice under each photo, "Leave as is" and "Save". A swipe closes it and the station stays on the list.
An answered row leaves the list; with nothing left the page says "All sorted." and the row on My book goes.

**Empty.** With no items at all: "Nothing logged yet. Tap + to log your first find."

**Back.** Goes to Nearby.

**On a tablet** (`ui/BookScreen.kt`, `WideBook`). The bottom bar's place is taken by the corner islands (section 1.5), and My book sits in a sheet over a map of everything you collected; tap a pin on that map to open its place.
- Landscape: My book (top row, totals, My Map and Timeline, "Your Categories") on the left, and a page on the right, side by side. At first the right side shows the Stamps group's page; tap another group's tile, or the Timeline square, to show it there instead. The tile or square shown is highlighted. That first page has its name at the top and no "Back" arrow.
- Portrait: My book in the sheet, only as tall as it needs. Tap a tile or the Timeline square: it opens in the same sheet, with a "Back" (icon) arrow and its name at the top.
- Everything opened from there stays in the sheet (#301): a group's page (section 2.12.1), its categories (section 2.13), a category's collection pages (section 2.14), line stamp books (section 2.15), and an item opened from a category, a collection page, a stamp book or the Timeline (its own page, section 2.10). Each has a "Back" arrow. The Trip report from a Timeline day, and "My Map" from its square or a category's map, still open as full pages.
- Back: one level at a time (item, then collection page, then category, then group). In portrait the last step goes back to My book, then to Nearby. In landscape it stops at the page beside My book; Back from there goes to Nearby.
- The open pages are kept when you turn the tablet; if none was chosen, portrait shows My book and landscape the Stamps group. A category of your own removed while open falls back the same way.

#### 2.12.1 Group page

**How you get there.** Tap a group's tile under "Your Categories" on My book (route `shelf/{key}`, key `stamps`, `cards` or `own`; a kept `digital` page opens Stamps; `ui/BookShelfScreen.kt`, `ShelfScreen`).

**What is on it.**
- "Back" (icon), the group's icon and its name.
- "9 collected, 375 in the catalogue", or "6 collected" / "None yet" for a group with no fixed list.
- One row per category in the group: built-in ones in My book's order (Stamps: station stamps, Ekitag, goshuin, roadside stations, museum stamps, ferry stamps; Cards: manhole cards, dam cards, place cards; Your own: Spots, always first, even with none yet), then your own, oldest first (two made at the same moment by id; a place list file makes its new categories a millisecond apart, in the file's order). Each row: the category's icon inside a ring in its colour, its name (Ekitag, and a category of your own collected on the phone, with a small phone mark after it, read out as "Collected on your phone"), "8 of 311", "1 collected" or "None yet", and an arrow. Tap: opens the category page (section 2.13), as My book's tiles did before.
- "Add category" (with a + icon): the same dialog as Settings › Your Categories, and the new category goes in this group.
- Back returns to My book.

### 2.13 Category page

**How you get there.** Tap a category on a group's page (section 2.12.1), or the Spots tile on My book (route `category/{key}`, `ui/BookKinds.kt`, `KindScreen`).

**What is on it.**
- "Back" (icon), and the category's plural name or your category's name as the title.
- With nothing in the category yet (a group's page lists empty ones too): "Nothing collected here yet" and nothing else.
- A small map of what you collected in this category, when anything. A tap opens "My Map", which shows every category, not only this one (`ui/BookKinds.kt:211`).
- The category's collections, two to a row: station stamps by line (a station on two lines counts on both; stations on no line last as "Other stations"); everything else by prefecture ("No prefecture" last); your own category as one group. Each tile has a 64 dp progress ring, the title, and "Next: %s" with the nearest uncollected one in it when your position is known. Tap: opens the line's stamp book (section 2.15) or the collection page (section 2.14).
- "Recently collected": up to 20 collected items, newest first, in a row you can scroll sideways. Tap one: its item page.

### 2.14 Collection page (one prefecture, or one of your categories)

**How you get there.** Tap a prefecture tile, or your own category's tile, on a category page (route `group/{kind}/{group}`, `ui/BookKinds.kt:270-317`).

**What is on it.**
- "Back" (icon), and the title "prefecture · category" (for example "Niigata · Manhole cards"), or your category's name.
- "Collected" and "All", one choice of two (a segmented button), "Collected" chosen to start with (#301). "All" adds what is still to get. With "Collected" and nothing collected here: "Nothing collected here yet".
- A grid of round tiles (64 dp), ordered by card code or name, with short names (a manhole card drops the part in brackets, section 3.5) and distances. Items marked "None here" are faded. Tap: item page.

### 2.15 Line stamp book

**How you get there.** Tap a line on the station stamps category page (route `line/{id}`; "Other stations" uses the id `_other`) (`ui/BookScreen.kt:286-357`).

**What is on it.**
- "Back" (icon) and the line's name (or "Other stations").
- "Station stamps · x / y".
- "Nearest uncollected: %2$s · %1$s" (distance, then the station), when your position is known.
- The stations in line order, three to a row (two with large text). Each shows its mark at 72 dp, the name without "駅" or " Station", and the date collected, or the distance. The nearest uncollected station has a solid dark ring and a bold name.
- "Other stations" lists station stamps on no line, by Japanese name.
- Tap a station: its item page.

### 2.16 Timeline

**How you get there.** The "Timeline" square on My book (route `timeline`, `ui/Timeline.kt`; it was a row before 0.8.5). On a tablet it opens in My book's sheet (section 2.12).

**What is on it.**
- "Back" (icon) and "Timeline".
- Empty: "Nothing collected yet. Each find keeps the day it was collected."
- A vertical line down the left of the page (the right in a right-to-left language) through the days, newest day first (#301). Each day is a dot on the line with the full date and "%d find(s)" (finds, not quantities) beside it, the same count as the Trip report and My book (section 1). Tap the day: opens the Trip report for that day.
- Beside the line under each day, that day's finds, newest first: the mark, the name, the category, and the time (HH:mm). Catch-ups (Bulk add, Already went, a notebook page) have no time shown; a find dated from its photo shows the photo's time (`TripReport.hasTime`). Tap: item page. The line ends at the last find.
- Everything sits on one side of the line: alternating sides leaves too little room for names on a phone.

### 2.17 Bulk add, and Already went

Two uses of one screen of tile pages (`ui/CollectionCheck.kt`, groups in `ui/CheckGroups.kt`): Bulk add (0.8.5, owner 2026-12-30) is for adding many things you already have at once; Already went ticks what you got along a trip's route. Rapid check, the card deck that was here before 0.8.5, is gone: Bulk add takes its place.

**How you get there.**
- "Bulk add": + then "Add", the "Bulk add" card beside "From your photos" ("Choose from list"); or "Add manually" on the welcome screen, after the regions load (section 2.2). Route `bulk-add`; on a tablet in the sheet where Nearby's sits.
- "Already went": the button on the Trip page (route `trip-check`). It shows only what today's route counts (`ui/App.kt`).

**Bulk add.**
- "Back" (icon) and the title "Bulk add".
- A search field "Search stations, cards, places", with "Clear search" (icon) while it holds text. It uses the shared search (section 3.8) over each thing's names, code, town and place, and a group whose name holds the words (a prefecture, a line) keeps all its tiles. Groups with nothing left go; with nothing at all: "Nothing found.". The pages go back to the first when the search changes; ticks stay.
- "Tick what you collected. Swipe for the next group."
- Pages, one per group, swiped left or right, with page dots under them: manhole cards by prefecture (in Japan's order), then each line's station stamps and Ekitag, other stations, goshuin, dam cards, museum stamps, roadside stations, then your own categories. Things you added yourself are left out, as they already have their find; your own categories' things are in. Each page has its name and "have / total" (ticked ones count).
- A grid of marks with short names. Tap an uncollected one to tick it (a check in its category colour); tap again to untick. What you already have shows its picture with a small gold check and a grey name, and cannot be ticked.
- At the bottom, "Collected: Today" (icon) and "Add %d" ("Add" and off while nothing is ticked). "Collected: Today" opens a date picker where future days cannot be chosen; after OK it reads the day, such as "Collected: 3 Mar 2024", and the whole batch gets that day.
- "Add %d": a find for each ticked thing on that day, at noon, with no place or photo (`markOn`, via `BULK`). The note "Added %d" offers "Undo", which takes the batch back off. The ticks clear, and the tiles show as collected.
- With no catalogue loaded: "Load a catalogue first; then you can tick what you already have."

**Already went** (unchanged).
- A date chip at the top right, today to start with. Tap: a date picker where future days cannot be chosen.
- Hint: "Tick what you got along this route. They are saved on the day at the top."
- Pages, one per group, swiped left or right; a grid of marks with short names (a manhole card reads "Saitama-ken A001"). Tap an uncollected item to tick it; tap again to untick.
- Button "Add %d to my collection": makes a find for each ticked item on the chosen day, at noon, with no place or photo. The snackbar "Added %1$d to your collection" offers "Undo".

### 2.18 Trip

**How you get there.** "Trip" in the My Book menu (route `trip`, `ui/TripScreen.kt`), or a Google Maps link shared to Meguri (below). A trip is one day. The plan is kept for today only and forgets itself after 23:59 (`data/TripStore.kt`). (Figure 12)

Changed in 0.8.1 to 0.8.3: a trip is made of parts, each by train or by car (#218); a Google Maps driving link becomes a car part; "Distance from stops" picks how far from a stop counts; only the last stop is ticked at first. "Proximity mode" is called "Travelling Alerts" in the app.

<p><img src="guide-media/shots/18-trip.png" width="300" alt="Trip"></p>

*Figure 12. Trip with no plan yet, as it was before 0.8.1: "From" and "To", the swap button, and Trip report, a Google Maps link and Share in the top bar. The link is now a button under the parts.*

**Top bar** (`ui/TripScreen.kt:265-284`).
- "Back" (icon), title "Trip".
- "Clear the trip" (icon, a cross), shown once the plan is more than one empty train part. Tap: clears the parts and today's saved plan, with the snackbar "Plan cleared" and "Undo". Travelling Alerts, if on, keep running.
- "Trip Report" (icon, a bar chart; a filled square with bars before 0.8.5, #324 T2). Tap: opens the Trip Report.
- "Share trip" (icon), enabled when there is a plan. Tap: shares the plan as text (below).

**Parts** (`ui/TripScreen.kt:290-348`, `data/TripParts.kt`). Each part is a block of its own, with a heading "By train" or "By car" (read as a heading by TalkBack). The first block carries the tip "Plan a route to get alerts for stations on the way."
- A train part: "From" and "To", each showing a station or "Choose a station". Tap: opens the station picker (TalkBack: "choose another station"). On the first part, "Swap start and end" (icon). When a route with a Shinkansen (Joetsu, Hokuriku, Tohoku or Tokaido) and one without it both exist and differ, the chips "Shinkansen" and "Local lines" (read "Route with the Shinkansen" and "Route on local lines only").
- A car part: its stops, numbered, one per line, or "Add a stop" while it has none. Tap: opens "Stops by car" (TalkBack reads the part as "Car" and its stops, "%1$d stop: %2$s" / "%1$d stops: %2$s", with the action "change the stops").
- Every part after the first has "Remove the train part" or "Remove the car part" (icon, a cross).

**Under the parts.**
- While a part is not finished: "Paste a Google Maps link" (a text button with a link icon, since 0.8.1 in place of an icon in the top bar). Tap: the link dialog (below).
- Once every part is finished: "Continue by train" and "Continue by car" (read "Continue by train from %1$s" and "Continue by car from %1$s"), which add the next part (`ui/TripScreen.kt:222-237`, `ui/TripScreen.kt:359-371`). By train, "From" starts at the last stop when it is a station; after a car part, at the nearest station within 2 km, else empty; the station picker then opens. By car, the new part starts at the last stop and "Stops by car" opens.
- "Distance from stops" (0.8.3; a heading, then chips "500 m", "1 km", "2 km", "3 km" and "5 km", one chosen; 2 km to start with), shown once every part is finished (`RadiusRow`, `ui/TripScreen.kt:569-590`; `TripRules.RADII`, `data/TripPlan.kt:62-69`). TalkBack reads the heading as "Distance from stops. What is within it counts for the trip and gets alerts." and each chip as "Within %1$s of each stop". It sets what is listed and counted, the summary, the map's pins and Nearby's trip pins. It is kept with today's plan (`trip` preferences, key `radius_m`). Once the trip is started with "Start trip", alerts use it too, for every category but station stamps and Ekitag, which keep their own distance since they alert at the stops themselves. Before "Start trip", and after "Stop trip", alerts use the usual distances even with a plan for today (`tripRadiusOf` in `alerts/AlertSettings.kt`). The shared text says "To collect within %1$s of the stops" with this distance.
- A progress bar while road routes are fetched.

**Choosing a route** (section 3.17).
- Without a finished part: "Shows what to collect near the stations on the line." For a car part with fewer than two stops: "Add at least two stops for the drive."
- No lines on the phone: "No railway lines on this phone yet. They come with a region." with "Download a region".
- With no route: "These two stations are not joined by the lines in the app."

**Station picker.** A dialog "Choose a station" with a field "Search stations" and "Clear search" (icon). It lists every station on the lines in the app: name, the name in the other script, and the distance from you. Exact names come first, then names that start with the text, then others, each by distance (`ui/TripScreen.kt:755-808`). Tap a station: sets that end. Choosing the station at the other end swaps the two. "Cancel" closes.

**"Stops by car"** (`RoadDialog`, `ui/TripScreen.kt:922-1041`).
- The stops in order, each with "Remove %1$s" (icon, a cross).
- A field "Add a stop" with "Search places" (icon); the keyboard's search key searches too. With the field empty and a position known, "Where you are" adds your position. Results: things and stations on the phone by name first (up to eight), then up to eight places from OpenStreetMap (section 4.6). "No place found by that name." when nothing matches.
- "Done" and "Cancel".
- The road route between the stops is fetched online once per changed part and kept with the plan, so the trip then works offline (`ui/TripScreen.kt:173-185`, `data/RoadRouter.kt`). Without a connection, the snackbar "No connection, so the stops are joined by straight lines. The road route comes when you change the stops online."; with no road between them, "No road route between these stops, so they are joined by straight lines."

**With a plan, top to bottom.**
- A 180 dp map with the route as a gold line (train lines and roads) and pins for what is near it. Tap a pin: item page. TalkBack: "Map of the trip route and stops".
- "%1$d stations, %2$d to collect", or "%1$d stops, %2$d to collect" when the trip has a car part, and the outlined button "Already went" (section 2.17).
- The stops in order, on a drawn line with a dot for each (larger and filled where you get off or stop):
  - The stop's name, bold for the two ends and where you get off. When a station's own stamp is listed, a line under it: its category, then "Collected" with a check, or "if you get off" while it would not count. Tap the name: opens the station's item page.
  - A chip "Get off" (walking icon) on a station, "Stop" on a road stop, read as "Get off at %1$s: what is near it counts" or "Stop at %1$s: what is near it counts". Tap to mark or clear. At first only the last stop and each stop where the trip changes between train and car are marked (0.8.3; `TripPlan.defaultOff`, `data/TripPlan.kt:42-43`). The station you board at counts without a mark (`data/TripPlan.kt:92`, `data/TripPlan.kt:154-157`).
  - "Change to %1$s" where you change lines; "Change to the car" or "Change to the train" where the trip changes (headings for TalkBack).
  - Each thing within the chosen distance of this stop (listed once, at its nearest stop): mark, name, then category, distance (from 25 m) and "if you get off" ("if you stop" on a road stop) when it does not count. Faded when it does not count. A check when collected. Tap: item page (TalkBack action "open its page").
  - Under a road stop, "Along the way" (a heading): things near the road before the next stop, each with "%1$s off the road". They never count. An uncollected one has "Stop here" (read "Stop at %1$s: adds it to the drive"), which adds it as a stop after this one, marks it and fetches the route again (`ui/TripScreen.kt:240-254`, `ui/TripScreen.kt:718-739`).
- When Travelling Alerts are on: "Travelling Alerts are on until %1$s: they tell you where to get off next and what is close."
- Button "Start trip" (read "Start trip: alerts at your stops and for what is near them") or "Stop trip" (read "Stop trip: the trip alerts turn off"). "Start trip" asks for location (and notifications) if needed and starts Travelling Alerts until 23:59 (section 4.1); from then on alerts use the trip's "Distance from stops" (above). "Stop trip" stops them and the usual distances come back; it also shows while a trip runs without a finished plan.

**Link dialog "Google Maps link"** (`ui/TripScreen.kt:810-860`; reading in `ui/MainViewModel.kt:670-702`).
- A field "Directions link", filled from the clipboard when it holds a web address, or with the shared link.
- "Read" (a spinner while reading) and "Cancel".
- Errors under the field: "That is not a Google Maps directions link.", "A short link needs the internet once. Try again online, or paste the long link from the address bar.", "The link has no start or end that matches a station on the lines in the app.", and for a driving link "The link needs at least two places Meguri can find.".
- A driving link (0.8.3, #218) becomes a car part: every place in the link becomes a stop, in order, found by its position or else by its name on OpenStreetMap, and the road route is drawn on the map. "Places in the link not found: %1$d" says how many could not be placed.
- Any other link becomes a train part. On success the ends are set, and a snackbar may say "%1$s is the nearest station on the lines in the app, %2$s from the place in the link." (an end more than 3 km from its station) and "The link is for %1$s; the app plans the train between the two stations." (a walking or cycling link).
- Where the link goes (`put()`, `ui/TripScreen.kt:520-545`): into the last unfinished part, if there is one; else a driving link goes on after the planned trip, and the same drive shared again (same first and last stop) replaces its part instead of coming twice; else the link becomes a new trip, and when it replaced a plan the snackbar says "The link replaced the trip" with "Undo".

**Shared links** (0.8.3). Sharing a train or driving route from Google Maps to Meguri (`SEND` of `text/plain`, `app/src/main/AndroidManifest.xml:70-74`) opens Trip with the link dialog filled in and read at once, when the shared text's first web address is a Google Maps link or a short `maps.app.goo.gl` / `goo.gl` link (`ui/AppRequest.kt:39-47`). A short link is opened online to see where it leads (`data/MapsLink.kt:129-144`).

**Shared text** (`ui/TripScreen.kt:864-901`), for example:

```
Trip: Urasa → Niigata
Lines: (line names, joined by " → ")
Get off at: Urasa, Niigata

To collect within 2 km of the stops:
· Urasa: (items, with distance from 25 m)

Directions: https://www.google.com/maps/dir/?api=1&origin=...&destination=...&travelmode=transit
```

With a car part, the directions link uses `travelmode=driving` with up to nine waypoints. With nothing left: "Nothing left to collect along the line." The text goes to Android's share chooser, titled "Share trip".

**Back.** Goes to My Book.

**On a tablet** (`ui/TripScreen.kt`, `ui/WidePages.kt`). The corner islands stay on screen, and Trip sits in a sheet between them.
- Landscape: a sheet that reaches nearly to the top. The plan is on the left, without the small map: the top bar, "From" and "To", the route chips, the stops, "Already went" and "Start trip". The right side has the route on a map, with pins for what is near it. Tap a pin to open its item page. A map of where you collected shows behind the sheet.
- Portrait: the plan sits in a sheet that is only as tall as it needs, up to 90 % of the screen. The route is drawn on the map behind it and framed in the part of the map above the sheet.
- Back: leaves Trip, as on a phone.
- The plan is kept when you turn the tablet.

### 2.19 Trip report

**How you get there.** "Trip Report" (icon) on the Trip page, or a day header on the Timeline (route `trip-report`, `ui/TripReportScreen.kt`). (Figure 13)

<p><img src="guide-media/shots/19-report.png" width="300" alt="Trip report"></p>

*Figure 13. Trip report: one chip per day with how many were collected; the day's card lists each item with its time; "Share CSV" and "Share image" at the bottom.*

**What is on it.**
- "Back" (icon) and "Trip Report".
- Empty: "Nothing collected yet. Each find keeps the day it was collected."
- A row of day chips, "date, n" (n finds, catch-ups too, as the Timeline counts them; `trip_report_day`), newest first. The newest day is chosen to start with. Tap a chip to choose that day.
- A preview of the report image, 9:16.
- "Share CSV" (outlined) and "Share image". Each opens Android's share chooser.

**The image** (1080 × 1920 px, in the current theme's colours, `ui/TripReportScreen.kt:200-271`): a gold band at the top; the date; the route ("From → To") when today's plan is for that day; "%1$d collected" (quantities added up) in large gold type; one coloured dot and "category ×n" per category; up to six photos in a 3 × 2 grid; up to ten finds with their times; "+%1$d more"; "Caught up: %1$d" for the day's catch-ups, which have no time to list them by (`trip_report_caught_up`); and "Meguri" at the bottom. The count, the photos and the CSV cover the same finds: every find of the day.

**The CSV** (`data/TripReport.kt:38-53`): a header row `date, time, type, collection, name_ja, name_romaji, code, prefecture, quantity, cost_yen, lat, lng`, then one row per find, in the phone's time zone. The file starts with a byte-order mark so spreadsheet apps read Japanese as UTF-8.

**Files.** `meguri-trip-YYYY-MM-DD.png` and `.csv`, written to the app's cache folder `shared/` and shared read-only through the app's file provider (`ui/TripReportScreen.kt:273-294`, `app/src/main/res/xml/shared_files.xml`).

**On a tablet** (`ui/TripReportScreen.kt`). The corner islands stay on screen, and Trip report sits in a sheet over a map of where you collected.
- Landscape: the left side has a "Back" (icon) arrow, "Trip Report" and one row per day ("date, n", newest first), with the day shown highlighted. The right side has the report image preview with "Share CSV" and "Share image" under it. Tap a day to show its report.
- Portrait: "Trip Report", the day chips, then the preview and the two buttons, in a sheet that is only as tall as they are.
- Back: leaves the Trip report, as on a phone.
- The chosen day is kept when you turn the tablet.

### 2.20 Map: "My Map"

**How you get there.** The "My Map" square on My book, or a tap on the small map on a category page (route `map/COLLECTED`, `ui/MapScreen.kt:91-139`).

**What is on it.**
- A full-screen map with a pin for everything you have collected, framed to fit.
- At the top left, a pill with "Back" (icon) and the title "My Map" (0.8.5; it was "Where you collected"; Japanese マイマップ).
- Tap a pin: the pin card (section 2.3). As everything here is collected, the card has no "Collect" button.

The route also accepts `ALL`, `STAMPS`, `CARDS` and `MINE`, titled "Map", "Stamps on the map", "Cards on the map" and "Categories". Nothing in the app opens them (section 3.21).

### 2.21 Settings

**How you get there.** "Settings" in the My Book menu (route `more`, `ui/MoreScreen.kt`). A catalogue file loads from here ("Data & Backup", then "Catalogue").

**Titles** (0.8.3). Titles of two words are capitalised and use "&" in place of "and": "Data & Backup", "Help & About", "Your Categories", "Fonts & Icons", "My Book", "My Map", "Trip Report", "Edit Details", "Edit Photo", "New Collectible" (`settings_data`, `settings_help`, `cat_yours`, `about_art`, `book_title`, `map_title_collected`, `trip_report`, `edit_title`, `photo_edit_title`, `new_title` in `strings.xml`). Some sections of this guide still use the older spellings in running text.

**Work started here.** Backups, restores, catalogue loads and card picture downloads started from Settings run in the Settings page's own scope (`ui/MoreScreen.kt:87`). Not confirmed from code, but likely: leaving Settings while one runs stops it, and its result message is not shown. Weekly backups and "Back up now" on the Weekly backup page run as background jobs and are not affected.

**How its pages work.** Settings is one route. Its sub-pages are states of that page, not routes of their own (`ui/MoreScreen.kt:288-289`). The title at the top changes to the sub-page's name. "Back" (icon, top left) and the system Back both go up one level, as below (`ui/MoreScreen.kt:637-644`); on the top list they leave Settings.

| Sub-page | Back goes to |
|---|---|
| "Appearance", "Alerts", "Notifications", "Data & Backup", "Help & About" | Settings list |
| "Alert categories" | "Alerts" |
| "Weekly backup", "Your Photos", "Your Categories", "Catalogue" | "Data & Backup" |
| "About", "Changelog", "Shortcuts", "Installing updates", "What's new" (tablets only) | "Help & About" |
| "Map and data sources", "Fonts & Icons", "Inspired by", "Third-party licences", "Privacy" | "About" |

The parents come from `SettingsPages.parentOf` (`ui/MoreScreen.kt:1213-1219`). "Catalogue" moved inside "Data & Backup" in 0.8.2 (#321), so Back from it returns to "Data & Backup". "Installing updates" goes back to "Help & About" also when it was opened from About.

**On a tablet** (`ui/MoreScreen.kt`, `ui/WidePages.kt`). The corner islands stay on screen, with "Settings" lit, and Settings sits in a sheet over a map of where you collected. Under "Catalogue" and its pages the map shows all of Japan instead, with the prefectures on this phone shaded; a prefecture being downloaded fills in on the map as the download goes (`CatalogueMap`, `ui/RegionsPage.kt`).
- Landscape: the Settings list on the left (titled "Settings", no "Back" arrow) and a page on the right, side by side, the same way round for either hand. At first the right side shows "Appearance"; tap a row to show its page instead. The row of the page shown is highlighted (for an inner page such as "Your Photos" or "Catalogue", its section, "Data & Backup"). A section's page has its name at the top and no arrow; an inner page has a "Back" (icon) arrow up to its section.
- Portrait: the list in the sheet, only as tall as it needs. Tap a row: its page opens in the same sheet, with a "Back" (icon) arrow and its name at the top.
- Back goes up one level as in the table above, but in landscape a section's page does not go back to the list (the list is already beside it): Back from "Appearance" or "Alerts" leaves Settings.
- The page shown is kept when you turn the tablet.

#### 2.21.1 Settings list

Title "Settings". Five rows since 0.8.2 (Catalogue is inside Data & Backup), each with a round icon badge, a bold name, a grey line saying what is inside the section (not what is set now, like Android's own Settings), and an arrow (`ui/MoreScreen.kt:776-801`, `SectionLine`). Above the rows, while a newer version is known, the update note (section 2.21.11). (Figure 14; the figure still shows the older lines)

<p><img src="guide-media/shots/23-settings.png" width="300" alt="Settings"></p>

*Figure 14. Settings: five rows, each with a grey line saying what is set now.*

| Row | Grey line |
|---|---|
| "Appearance" | "Theme, colours, Nearby, language" ("alignment" too on a tablet) |
| "Alerts" | "Type, distance, frequency, bedtime" |
| "Notifications" | "Alerts, suggestions, backups, updates" |
| "Data & Backup" | "Your Categories, Your Photos, Catalogue, backup, restore"; when the weekly backup failed, the failure instead, as it needs doing something |
| "Help & About" | "Feedback, what's new, tips, updates, about" |

Tap a row to open its page.

#### 2.21.2 Appearance

<p><img src="guide-media/shots/24-appearance.png" width="300" alt="Appearance"></p>

*Figure 15. Appearance: Theme, Colours and Language, each a one-tap choice with the current one ticked.*

- "Theme": "System", "Light", "Dark". "System" follows the phone's dark mode, and the map changes with it. The status bar and navigation bar icons follow the chosen theme (`ui/Theme.kt:192-216`). (Figure 15)
- "Colours" (Android 12 and later only): "Meguri", "Wallpaper". "Colours from your wallpaper; each category keeps its own" (shortened in 0.8.5, #324 A3).
- "Nearby": the switch "Label view buttons", with "Places and Collectibles, with counts" (called "Show names on the switch" before 0.8.5, #324 A1). On, Nearby's view buttons show their names and counts in place of two icons; off by default.
- "Language": "English", "日本語".
  - Android 13 and later: switches the app's language at once (`ui/AppLanguage.kt:22-26`).
  - Android 10 to 12: opens the phone's language settings, with the note "On this Android version the language is set in your phone's settings. Tapping opens them."

- "Interface alignment" (tablets only): two pictures, "Left" and "Right" (default), under the line "Which side the panel opens on. In one-handed mode, the side of the island and its buttons too." Puts the panel on that side; My location stays on the Settings island's side (`ui/WideLayout.kt`, `HandPicker.kt`).
- "One-handed Mode" (tablets only, under "Interface alignment"; added in 0.8.1, #306): a switch, off by default, with the line "Puts every control and the sheet on one side". The side is the one "Interface alignment" picks; see section 2.3, Tablets (`ui/WideLayout.kt`, `OneHanded`).

Each choice is one tap and is saved at once (section 5.1).

#### 2.21.3 Alerts

(`ui/AlertsSection.kt:98-251`)

<p><img src="guide-media/shots/26-alerts.png" width="300" alt="Alerts"></p>

*Figure 16. Alerts, top to bottom: "Alert type", then the distance with the "All categories" menu, the slider at 500 m and one custom distance (Station stamps, 200 m), then Alert categories, Bedtime mode and Allow background activity. The figure still shows the names before #300.*

Names since #300 (owner, 2026-12-01; Android's own names where it has them): "When to alert" is "Alert type", "Distance by category" is "Within distance", "Location updates" is "Update frequency", "Quiet at night" is "Bedtime mode", and "Keep alerts working in the background" is "Allow background activity". "Distance" and "Alert categories" stay. In 0.8.1 "Within distance" became "Set custom alert distance", and in 0.8.3 the titles "Bedtime Mode" and "Travelling Alerts" took capitals.

**"Alert type"**: "Off", "Travelling", "Always". (Figure 16) "Travelling" runs Travelling Alerts (called Proximity mode in older versions of this guide).
- "Off": stops Travelling Alerts and removes the background alerts. Since 0.8.1 (#324) everything under the status line is hidden while alerts are off, instead of faded but still working (`ui/AlertsSection.kt:239-240`).
- "Travelling": switches background alerts off if they were on, asks for location (and notifications on Android 13 and later), then starts Travelling Alerts until 23:59 (section 4.1).
- "Always": needs Google Play services. Without them nothing changes, and the line under says "Not available on this phone (no Google Play services). Use Travelling Alerts." Without location it asks for location first, then for "Allow all the time". With location but not all the time, it shows the dialog "Allow location all the time?", "Android asks on a separate page. Choose "Allow all the time" so alerts can come while the app is closed. Meguri never sends your location anywhere.", with "Continue" (opens Android's page) and "Cancel". Once allowed, background alerts (geofences) switch on. Running Travelling Alerts stay on, so a planned trip keeps its "get off next" line.

The mode shown is "Always" when background alerts are on, else "Travelling" while Travelling Alerts run, else "Off".

**Status line** under the choice (`ui/AlertsSection.kt:194-208`). A red line can be tapped to fix the problem.

| Situation | Line | Tap |
|---|---|---|
| Travelling Alerts refused for lack of location | "Travelling Alerts need location access." | Asks again |
| "Off" after location access was taken away | "Travelling Alerts turned off: Meguri no longer has location access." | Asks again |
| "Always", not ready | "Needs location set to "Allow all the time". Tap to allow it." | Opens the "Allow location all the time?" dialog |
| "Always", Google Location Accuracy off | "Not working: Google Location Accuracy is off. Tap to open Location settings, then turn on Location services › Location Accuracy." | Opens location settings |
| "Always", another registration error | "Not working right now. Tap to try again." | Registers again |
| "Always" and Travelling Alerts | "Tells you when you are near something you have not collected, even with Meguri closed." followed by "On until %1$s. Turn it off here or from its notification." | |
| "Always" | "Tells you when you are near something you have not collected, even with Meguri closed." | |
| "Travelling" | "On until %1$s. Turn it off here or from its notification." | |
| No Play services | "Not available on this phone (no Google Play services). Use Travelling Alerts." | |
| "Off" | "Travelling: until midnight, or during a trip. Always: also when Meguri is closed." | |

When alerts are on but notifications are off: a red line "Notifications are off for Meguri. Alerts need them: tap to turn them on." Tap: opens the app's notification settings.

**"Distance"** (changed in 0.8.1; `DistanceSlider`, `ui/AlertsSection.kt:353-430`). One distance for every category, with each category's own set from its row; the category menu above the control is gone.
- Three segmented buttons, "200 m", "500 m" and "1 km" (one tap each, in place of the slider in Figure 17), with the line "Alerts for every category, unless set below."
- "Set custom alert distance", with "Show distances" / "Hide distances" (icon, an arrow): opens a list of every alerting category that is switched on and has something on the phone. Each row has the category's dot, its name and its distance, grey while it follows the main distance, gold and bold when it has its own. Tap the distance ("Distance for %1$s", icon): a menu with "%1$s (default)" (follow the main distance) and "200 m", "500 m", "1 km", the one in use ticked.
- Station stamps start with their own 200 m (`alerts/AlertSettings.kt`).

<p><img src="guide-media/alerts-slider.gif" width="300" alt="Moving the distance slider"></p>

*Figure 17. The distance slider before 0.8.1, dragged from 500 m to 1 km and back. It is now three buttons.*

**"Update frequency"**: "Low power" ("Saves battery, but alerts may arrive late. Recommended for every day.") or "High priority" ("Battery life may be mildly affected, but your location updates every 5 s, so alerts arrive in time. Recommended only while on a trip.").

**"Alert categories"** row, with "%1$d of %2$d" and the names switched on. Tap: opens the Alert categories page.

**"Bedtime Mode"** switch, "No alerts from 22:00 to 07:00". On to start with.

**"Allow background activity"**, with "Set battery use for Meguri to Unrestricted, so the phone does not stop alerts." (on Samsung phones: "Set battery use for Meguri to Unrestricted and keep it out of Sleeping apps, so the phone does not stop alerts."). Tap: opens the app's page in Android settings.

Each change re-registers the background alerts (section 4.1).

#### 2.21.4 Alert categories

(`ui/AlertsSection.kt:279-311`)
- Six rows, each with the category's dot, its name and a switch: "Station stamps" (with "Only where you get off today"), "Manhole cards", "Goshuin", "Dam cards", "Museum stamps", "Roadside stations". All on to start with. Tap the row to switch.
- Note: "Station stamps alert only at stations you get off at in today's trip (menu, Trip). Riding through a station never alerts, and with no trip planned there are no station alerts."

Ekitag and your own categories are not listed and never alert (`ui/AlertsSection.kt:274-277`).

#### 2.21.5 Data & Backup

(`ui/MoreScreen.kt:948-1056`, `S_DATA`; called "Backup and data" before #300, "Data & backup" before 0.8.3)

<p><img src="guide-media/shots/28-data.png" width="300" alt="Data & backup"></p>

*Figure 18. Data & backup as it was before #300 (Backup first, then your categories and Photos); the page now starts with Data.*

Since 0.8.5 (#324 D4), a row here, in Help & About and in About that opens a page ends in a chevron, as the Settings list's rows do; a row that does something at once (Back up now, Take the tour again, Show tips again) has none.

**"Data"**
- "Your Categories", with their names, or "None yet". Tap: the Your Categories page (section 2.21.8). Called "Categories" › "Your categories" before #300, then "Custom types".
- "Your Photos", with "%1$d photo, %2$s" / "%1$d photos, %2$s" (count and size). Tap: the Your Photos page (section 2.21.7). Called "Photos kept in Meguri" before 0.8.1.
- "Catalogue", with "Regions, offline maps, card pictures, your lists". Tap: the Catalogue page (section 2.21.9). It sits here since 0.8.2 (#321), after Your Photos; before, it was a row of its own on the Settings list.

**"Backup"** (Figure 18)
- "Back up now", with "Saves a file with your finds, with or without photos". Tap: a dialog, "Include your photos? The file is larger with them.", with "Cancel", "Without photos" and "With photos". Either choice opens Android's save dialog, named `meguri-backup-photos-YYYYMMDD-HHMM.zip` or `meguri-backup-YYYYMMDD-HHMM.zip`. Then a snackbar "Saved %1$s: %2$s" (file name and counts, such as "21 finds, 119 collectibles"), "Backup saved: %1$s", or "Couldn't save the backup".
- "Weekly backup": the words, with the state line, open the Weekly backup page; the switch on the right, behind a thin line, turns it on or off. On opens Android's folder picker, starting in Documents; picking a folder turns it on and starts the first backup. Off stops it at once (`ui/MoreScreen.kt:474-476`, `data/AutoBackup.kt:68-90`).
- "Restore backup", with "Replace everything, add what's missing, or add photos from a file" (since 0.8.1; #300: one row in place of "Restore from a backup", "Add from a backup" and "Add photos from a file"). While one of the three runs, the row shows how far it is; after, how the last one went, with Try again (icon) on a failure. Tap: a dialog "Restore backup" with three choices and "Cancel":
  - "Replace everything" ("Replaces everything here with a backup file. Your current data is saved to Downloads first."): Android's file picker, then the restore dialog (below).
  - "Add only what's missing" ("Adds what a backup has and this phone doesn't. Where the two differ, you pick."): Android's file picker, then Add from a backup's own dialogs (#209).
  - "Add photos from a photo file" ("Adds the photos in a Meguri photo file to your collection. Nothing here is replaced or removed."): Android's file picker, then the photo file dialog (#188). In that dialog, photos the file files as a stamp or goshuin of one of your own Places get one line each (#296, `data/StampRoute.kt`):
    - When a thing at the place collects it (a station, museum or roadside stamp for a stamp, a goshuin for a goshuin; the first on the place page when there are several): "Stamp → Mt. Hakkai Ropeway stamp" ("スタンプ → …"). The photo goes to that thing as its main photo, and the thing is collected on the photo's day if it wasn't.
    - When nothing there collects it: "Stamp → Mt. Hakkai Ropeway" (the Place), with a tick box "Add as your own stamp here" ("自分のスタンプとしてここに追加"; for a goshuin "Add as your own goshuin here", "自分の御朱印としてここに追加"), off to start with. Ticked, the line names the new item ("Mt. Hakkai Ropeway stamp", "八海山ロープウェーのスタンプ"), and "Add" makes it at the Place's position, a museum stamp (or a goshuin) of your own, with the photo on it. Not ticked, the photo goes on the Place as an "Other photo".
    - A Place the file adds itself has nothing beside it yet, so its photos stay on it as filed.
- "Restore from server", with "The newest backup on your server", shown only while a backup server is set up (#268, `ui/MoreScreen.kt:981-982`). Tap: the newest backup on the server goes through the same restore dialog as a file. With none there yet, the snackbar "No backups on the server yet."
- "Find my photos again", with "Needs access to all photos, to match them to your finds.", shown only while photos from a restore still need finding. Tap: asks for photo access, then matches photos to gallery pictures (section 3.13).


**Restore dialog** (`ui/MoreScreen.kt:717-744`).
- Title "Restore this backup?".
- "Backup from %1$s: %2$s" (the date and the backup's counts, for example "21 finds, 119 collectibles, 4 photos"; "items" until 0.8.5, #324 X1).
- "On this phone now: %1$s".
- "Everything on this phone is replaced by the backup. A copy of the current data is saved to Downloads first."
- "Restore" (red) and "Cancel".
- When the backup has no finds but the phone has some: the title is first "This backup has no finds", with "Restoring it removes all of your finds. A copy of the current data is saved to Downloads first.", and the red button is "Continue". Only a second tap restores.
- When the backup holds photos and the app cannot see the gallery, "Restore" first asks for photo access; the restore goes ahead whatever the answer.
- Success: the toast "Restored: %1$s", and the app restarts from its first page.
- A file that cannot be restored leaves the data unchanged, with a snackbar: "That file isn't a backup from this app. Your data is unchanged.", "That backup is from a newer version of the app. Update the app first. Your data is unchanged.", "That backup is damaged. Your data is unchanged.", or "Couldn't restore. Your data is unchanged."

#### 2.21.6 Weekly backup

(`ui/MoreScreen.kt:500-525`)
Updated for the three places a weekly backup can go (#268; `ui/MoreScreen.kt:640-660`, `ui/MoreScreen.kt:990-1030`).
- "Weekly backup" switch, "Once a week Meguri saves a backup where you choose." Same as the switch on Data & backup. Turning it on first asks "Where?" (`ui/BackupPlaces.kt:38`):
  - "Folder", "On this phone": Android's folder picker, starting in Documents.
  - "One file", "Google Drive and other cloud apps. Replaced each week.": Android's save dialog, with the name `meguri-backup.zip` (dev: `meguri-dev-backup.zip`), where Drive or another cloud app can be picked.
  - "Server", "Nextcloud or any WebDAV": the Server page (below).
- When on:
  - "Backup location" (「バックアップの保存先」), with the kind and its name, for example "Folder, Backups", "One file, meguri-backup.zip" or "Server, cloud.example.com". A folder that can no longer be found (deleted, or its access gone) shows "Folder not found" (「フォルダが見つかりません」), and none chosen "No folder chosen" (「フォルダ未選択」); a file or server name that cannot be read shows "?" (`ui/BackupPlaces.kt`, `BackupLocation`). Tap: "Where?" again, to pick another.
  - "Include photos" switch, "Bigger files, and the photos come back on a new phone". On to start with.
  - For a folder or a server, "Keep": "Last 2", "Last 4", "Last 8" ("Last 4" to start with). "Older backups are removed, unless the newest has fewer finds than the one before." For one file, instead: "One copy, replaced each week."
  - "Run the weekly backup now", with the state line. Tap: starts a backup in the background, and the snackbar "Backing up…".

**Server page** (`data/BackupServer.kt`, `data/WebDav.kt`).
- "Address", with the hint `https://cloud.example.com/remote.php/dav/files/you/Meguri`; "User name"; "Password"; and "Use an app password if your account has two-step sign-in."
- "Connect" signs in and makes sure the folder is there before anything is saved (`ui/BackupPlaces.kt:86-100`). An address without `https://` gets it added; `http://` is refused ("Use an https:// address."). Other answers: "Check the address.", "Wrong user name or password.", "Folder not found. Check the address.", "Couldn't reach the server.", "The server said no (%1$d)."
- A server whose certificate the phone does not know (usual for a home server) shows "Trust this server?": "Its certificate isn't signed by anyone your phone knows, which is normal for a home server. Only trust it if this fingerprint matches your server's.", the fingerprint, and "Trust". That certificate is remembered, besides the ones the phone already trusts; if it changes, the weekly backup stops with "Last weekly backup failed: the server's certificate changed."
- The password is kept encrypted on the phone. "Remove" forgets the server, and turns the weekly backup off if it was going there.

#### 2.21.7 Your Photos

(`ui/MoreScreen.kt:526-547`)
- "…" while counting.
- "Meguri keeps its own copy of each photo you add, so it stays even if you delete it from the gallery. Backups with photos carry them to a new phone. %1$d photos, %2$s."
- "No photos yet. Photos you add to a find show here." when there are none.
- One heading per category (your own by name), and under it one line per photo kind: "%1$d photo(s), size".
- "%1$d more photo(s) is/are a link to your gallery, from before Meguri kept copies." and "%1$d photo(s) can no longer be found." when there are any.

Nothing on this page can be tapped.

#### 2.21.8 Your Categories

(`ui/MoreScreen.kt:802`, `S_COLLECTIONS`; `ui/CustomTypes.kt:164-244`; called "Custom types" before 0.8.3)
- With none: "No categories of your own yet."
- One row per category of your own: its icon in its colour, its name, "Card", "Stamp" or "Other" and "%d item(s)", and an arrow. Tap: the edit dialog.
- "New category" (text button). Tap: the new category dialog.

**Category dialog**, title "New Category" or "Edit Category":
- "Name" (up to 40 characters). A name you already use (case ignored) shows "You already have a category with this name." and blocks saving.
- "Colour": six swatches, read as "Colour 1" to "Colour 6".
- "Icon": nine icons in the chosen colour (general, card, stamp, museum, dam, station, goshuin, manhole, Ekitag). The icon also decides whether the category is a card, a stamp or other (`ui/CustomTypes.kt:71-75`).
- "Note what I paid" switch. On to start with in this dialog.
- Editing a category that has items: "It has %1$d collectible. To remove the category, remove the collectible first: open it, then More options, Remove collectible." / "It has %1$d collectibles. To remove the category, remove them first: open each, then More options, Remove collectible."
- "Remove" (red; editing only, and only when the category is empty), "Cancel", "Save".

#### 2.21.9 Catalogue

(`ui/RegionsPage.kt:100`, `CataloguePage`; queue in `ui/RegionDownloads.kt`, rules in `ui/CatalogueRegions.kt`)

**How you get there** (0.8.2, #321). Settings, "Data & Backup", then "Catalogue" (after "Your Photos"). Back returns to "Data & Backup" (`ui/MoreScreen.kt:963`, `ui/MoreScreen.kt:1217`).

<p><img src="guide-media/shots/30-catalogue.png" width="300" alt="Catalogue"></p>

*Figure 19. Catalogue before #321: the installed prefectures, card pictures (all 222 on this phone) and "Remove card pictures". The figure still shows the older page.*

One list of regions (#321). It replaces the three rows "Regions", "Installed catalogues" and "Card pictures": a region's cards and stamps, its offline map and its card pictures are parts of the one region.

**Top of the page**
- While card pictures are missing (0.8.5; it was on the Rapid check page): a banner "Card pictures aren't on this phone yet, so cards show as icons." (or "%d card pictures aren't on this phone" when some are) with "Download %1$d". It asks first, "Download card pictures?", with how many pictures and about how big, then downloads every missing one; while it runs the banner shows the progress. It goes once every picture is here (`ui/CardPicturesOffer.kt`).
- "On this phone: %1$s" (no full stop since 0.8.5, #324 Rg2). The space the region downloads and the card pictures take: every installed download at its size in the download list, and the card pictures. Since 0.8.4 round 7 it counts the cards and stamps too (a catalogue file goes once it is read in, so before it counted only the maps and said 20 kB after any update).
- "More options" (icon, three dots), with "Load catalogue (CSV)" (Android's file picker, then a snackbar, section 3.16; a prefecture the file brings gets its row straight away) and, when any card pictures are on the phone, "Remove all card pictures". That asks "Remove all card pictures?", "The card pictures on this phone are removed. You can download them again later." and removes every picture, also those of cards no longer in any region.
- "Download all (%1$s)" (filled) when a region in the list is not fully downloaded, and "Update all (%1$s)" when a region has a newer file on the server (outlined beside Download all, filled when only updates are left). Since 0.8.4 round 6 a region on the phone with no record of its download (it came with an earlier version or with the app) counts as an update, not a download: the owner's round 5 phone said "Download all (131 kB)" while every region said "On this phone"; it now says "Update all (131 kB)" and each such row "Update available". Both add regions to the download queue (below). An update also takes away what the new file no longer has (0.8.4): for that region's own prefecture and type, an item whose key is gone goes if you never touched it (no find, not edited, not marked "No stamp here", no display picture, the same rule as Remove), and places on lines the file no longer lists go. Nothing goes when the file was read only in part or is empty (`data/PackPrune.kt`). Download all covers the cards and stamps and, off mobile data, the offline map of each region not here yet; on a metered network the maps are left out (RG2). It never includes card pictures, which stay a download you ask for per region. A region that is already queued is not counted in the size or queued again.
- "%1$s didn't finish downloading. Nothing you collected was touched; try again." (red) after a failed download.
- "Can't reach the download server. Check your connection and open this page again." when the list of downloads has never been read. Prefectures already on the phone are still listed.

**The list.** Regions with something on this phone first, then the rest; within each group the order of the download list (north to south). A region keeps its place while it downloads. Each region is a row:
- Its name, its counts (such as "Manhole cards 48, Dam cards 32"), and its state:
  - "On this phone": cards and stamps, and the map when the region has one. One without its offline map adds "No offline map" on a line of its own (0.8.4 round 7; it used to say "Downloaded, no map").
  - "Update available" (in the accent colour). When the download list gives the region a version and the phone knows the one it has, the two versions instead, such as "2.1 → 2.2" (0.8.5, #394; read "Update available, version 2.1 to 2.2"). A version is MAJOR.MINOR.PATCH, shown without a last ".0": major means new kinds of place, minor new places, patch fixes (`tools/packs/README.md`). The phone records a region's version whenever every download of it on the phone is the list's current file (`RegionPacks.knownVersions`); a region downloaded before versions, or a list without them, keeps "Update available".
  - "Part of it is on this phone: %d download(s) missing" (red), after a download that stopped part way (#134).
  - "Not downloaded".
  - "On this phone": its cards and stamps came from a CSV file, with nothing to download for it. One that came with an earlier version or the app, with a pack on the server, says "Update available" (0.8.4 round 6): nothing records which version is on the phone, so the server's counts as newer.
  - "Waiting": in the queue behind another region.
  - "Downloading… %1$d%%", with a progress bar under the row.
  - "Couldn't download" (red), with "Retry", after its download failed (0.8.5). Every region that failed keeps it, not only the last one. Retry continues where the download stopped.
- A region with an update has "Update (%1$s)" under its state, the size being what the update downloads (0.8.4 round 6, owner 2026-12-22: "Should say updates available. On those that have one.").
- On the right, its size: what it takes on the phone (its downloaded files and card pictures), or for a region not here yet, what it downloads (cards and stamps and the map).
- While it is waiting or downloading, "Cancel" (icon, ×).
- An arrow. Tap the row to show or hide its parts.

**A region's parts** (in a rounded box under the row). Each says its state and size and has its own actions; they are disabled while the region is queued.
- "Cards and stamps":
  - Not here yet: "Not downloaded" and its size, joined by a comma (or "Update available" and its size, with the button "Update (%1$s)", for a prefecture that came with the app, with "Its cards and stamps come with the app. Downloading keeps your finds and adds updates and the map.", or, for a region with no offline map such as Gunma, "…adds updates." without the map, since 0.8.5, #324 Rg1). Button "Download (%1$s)", the size including the map when it is ticked (`ui/RegionsPage.kt:274-292`).
  - Part way: "Download the rest (%1$s)".
  - A newer file: "Update available" and its size, button "Update (%1$s)".
  - Downloaded: "On this phone" and its size.
  - "Remove" when downloaded. It asks "Remove %1$s?" (`ui/RegionsPage.kt:359-376`, wording changed in 0.8.3). Before the usual text, the dialog says in bold how many uncollected places go, "%d place you haven't collected goes from your totals." / "%d places you haven't collected go from your totals." (left out when there are none), and for a region that came with the app, "This region came with the app. Download it again any time to bring them back." Then "The map and anything you haven't collected, edited or marked go. Your finds, photos and edits stay.", with "Remove" and "Cancel". The count is of the region's items you have not collected, edited or marked, in the categories its downloads brought (`removeImpact`, `ui/MoreScreen.kt:142-146`). The card pictures of the cards that go are removed with them; those of cards you kept stay.
- "Offline map", when the region has one:
  - Before the region's first download: a tick box, the whole row tappable, ticked unless the phone is on mobile data (RG2); on mobile data its line adds "uses mobile data" (0.8.4), and it can still be ticked. It decides whether "Download" in Cards and stamps brings the map too.
  - After it: "Not downloaded" with "Download (%1$s)", or "On this phone" with "Remove", or "Update available" with "Update (%1$s)", each state followed by the map's size. Remove asks "Remove the offline map of %1$s?", "Its cards and stamps stay. Without the offline map, the map loads online for that area. You can download it again later." Only the map goes.
- "Card Pictures", when the region has manhole cards on the phone: "%1$d of %2$d on this phone" or "All %1$d on this phone", and their size; "Downloading %1$d of %2$d…" while this region's pictures download. While another region's pictures download, the greyed "Download" says "Another region's pictures are downloading" (0.8.4).
  - "Download" asks first (#300): "Download card pictures?", the region, the number to fetch and "about" their size, then "From the card site, Eki kara Manhole, one at a time. They stay on this phone for your own use and never go into backups. Pictures © GKP and each city." Buttons "Cancel" and "Download". One picture download runs at a time, for whichever region, so the other regions' Download waits until it ends.
  - "Remove" asks "Remove the card pictures of %1$s?", "The card pictures on this phone are removed. You can download them again later." Only that region's pictures go.
- A prefecture loaded from a file with no download for it shows "Its collectibles are on this phone, loaded from a file or from an earlier version. There is nothing to download for it yet." and its card pictures part.

Under the list: "Without the offline map, the map loads online for that area."

**"Your lists"** (0.8.2, #326; `ui/PlaceListsSection.kt`, `data/PlaceList.kt`, `importListText` in `data/CatalogAndBackup.kt:173-203`). A section under the regions for place lists of your own, filled in from a template file.
- The template: "List template" ("Fill it in a spreadsheet, then import it in Catalogue") under Help & About saves `meguri-list-template.csv` through Android's save dialog, then "Saved %s" or "Couldn't save the file" (`ui/MoreScreen.kt:1067`, `ui/MoreScreen.kt:403`). Its columns are `list`, `name`, `name_en`, `lat`, `lng`, `prefecture`, `town`, `notes` and `link`; `list` and `name` are required. A file that is not UTF-8 is read as Shift_JIS, as Japanese Excel saves CSV.
- One row per imported list: its name, "%d place" / "%d places", "Update" (picks the file again) and "More for %s" (icon, three dots) with "Save as a list" and "Remove".
- "Import a list" (outlined): Android's file picker. Each `list` value becomes one of your own categories, matched to an existing one by name (case ignored), else made with the first colour not yet used. Its places become items of that category and appear like any other place. Importing again recognises a place by its list, name, prefecture and town, and updates it.
- The result: "List imported" with "Added %1$d, updated %2$d, unchanged %3$d.", then "%d row left out" / "%d rows left out" and up to 30 lines "Row %1$d: %2$s", where the reason is "the list column is empty", "the name column is empty", "lat and lng must both be numbers on the map" or "the same place is already in the file" ("…and %d more" past 30). A file without a required column: "Couldn't read the file" with "This file has no %s column, so nothing was imported. Start from the list template in Help."
- "Save a category as a list" (outlined, when you have categories of your own): "Which category?", then Android's save dialog, to write that category as a list file to share.
- "Remove" asks "Remove %s?", "Places you haven't collected, edited or marked go. Your finds, photos and edits stay."

**The download queue** (`ui/RegionDownloads.kt`). Every region download goes into one queue, whether from a region's own buttons, Download all or Update all. Regions download one at a time, in the order added, through the same download as before (`RegionPacks.install`). The rows show "Waiting" and "Downloading… %"; the queue lives as long as the app, so leaving Settings does not stop it or lose what the rows show. Adding a region that is already waiting does nothing, except that asking for its map adds the map to it. "Cancel" on a waiting region takes it out of the queue. On the region downloading it stops the download within the file it is reading; what it already installed stays, and the row then says what is missing. A failed region does not stop the queue: the next one starts, and the red line names the failed region. Each failed region's row reads "Couldn't download" with "Retry" until it is queued again or removed (`RegionDownloads.failed`); a region still waiting reads "Waiting". Since 0.8.5 a file stopped part way (Cancel, a failure, a lost connection, Meguri closed) is kept as a part file named after its version (`data/PackDownload.kt`), and the next Download or Retry asks the server for the rest (HTTP range: 206 continues; 200 starts the file again; 416 or a range from elsewhere asks again for the whole file). The whole file is still checked against the list's size and SHA-256; one that doesn't match is deleted. Part files go when the region (or its map) is removed, and when the download list has a newer version of the file.

**Tablets.** The page shows in the Settings sheet as on a phone, over the map of Japan with the prefectures on the phone shaded (#300); a prefecture downloading fills in as it goes.

#### 2.21.10 Installed catalogues

Part of Catalogue since #321 (0.8.2): each prefecture's counts are on its row, and "Load catalogue (CSV)" is in Catalogue's "More options" menu.

#### 2.21.11 Help & About

<p><img src="guide-media/shots/32-help.png" width="300" alt="Help & About"></p>

*Figure 20. Help & About (then "Help and about"): What's new (with the version), Logs and About. The figure shows an older page.*

Top to bottom (`ui/MoreScreen.kt:1058-1082`, `S_HELP`):
- "Send feedback", with "A note and screenshots, by email". Tap: the feedback sheet.
- "What's new", with "Changes in %1$s" (the release, such as 0.8.5; before 0.8.5 the build name, "0.8.0-devrelease", #324 H1). Tap: on a phone, the What's new dialog. On a tablet (#300), the "What's new" page of Settings: beside the list when the tablet is sideways, in place of the list when upright, with the chips for the three latest versions and "More" (which opens "Changelog"), as in the dialog, and the picked version's notes; it used to open a separate sheet that hid Settings. (Figure 20)
- "Changelog", with "Every version and what changed" (in strings since 0.8.5, #324 H5). Tap: the Changelog page.
- "List template", with "Fill it in a spreadsheet, then import it in Catalogue" (0.8.2, #326). Tap: saves the template for your own place lists (section 2.21.9, "Your lists").
- "Shortcuts", with "Bottom bar and the Meguri icon". Tap (#300: the row couldn't be tapped before): the Shortcuts page, "Bottom bar" ("Tap Nearby again": "Expand list"; "Hold Nearby": "Search"; "Hold +": "Scan"; "Hold My book": "Settings") and "Hold the Meguri icon" ("Add": "Scan, search or add"; "My book"; "Trip": "Today's trip") (`ui/MoreScreen.kt:1127-1139`).
- "Take the tour again", with "%1$d short steps" (the number of tour steps). During the tour the system Back does what the tour's "Back" does, one step back; on the first step it ends the tour, as "Skip tour" does (0.8.5, #288: it used to close the page under the tour, or leave Meguri, while the tour kept running).
- "Show tips again", with "Each tip once more". Every tip already seen shows again wherever it appears: each first-time tip, the Nearby help bubble, and the walk-through before Scan's "Type code" (#300 added the last one).
- The update rows (below).
- "Logs", with "For bug reports". Tap: the Logs page.
- "About", with "Version, licences and credits". Tap: the About page.

**Update rows** (0.8.2; `UpdateRows` in `ui/MoreScreen.kt:1460-1539`, `data/UpdateCheck.kt`). The same rows sit in Help & About and, under the heading "Check for updates", in About. They replace the single "Check for updates" switch.
- "Check for updates", with "Version %1$s" (this version), or "Checking for updates…" with a spinner while it asks. Tap: asks GitHub at once, whatever the switch below. A newer version opens the new-version sheet; otherwise a snackbar says "No new updates available", "No internet connection" or "Failed to check for updates". A version you skipped is offered again here, since you asked.
- "Last checked", once any check has run: when, and what it found, for example "Today 8:46, No new updates available" (`ui/MoreScreen.kt:1498-1514`). Nothing on it can be tapped.
- "Automatically check for updates" switch, "Once a day". On by default for new installs since 0.7.2; an install from before keeps the choice it had. When on, Meguri asks GitHub at most once a day (`checkIfDue`, `data/UpdateCheck.kt:156-163`), and each newer release is told about once in a notification (section 4.2), unless skipped. The same switch runs the daily region pack check (0.8.5, #394, section 4.2).
- "Update channel": two segmented buttons, "Stable" and "Pre-release", with the line "Versions that are ready for everyone" or "Get pre-release versions before they're ready for everyone". Stable follows GitHub's latest release; Pre-release takes the newest release, pre-releases included. Changing the channel forgets the last answer, so the next check asks again at once (`data/UpdateCheck.kt:117-125`).
- "Background downloads" switch, "Keep downloading when you leave Meguri" (0.8.5, owner 2027-01-02; off to start with; `data/BackgroundDownloads.kt`). On: every Update or Download (the note, the new-version sheet, the notification's "Download") runs the download in a WorkManager job `update_download` with a progress notification (section 4.2), so it keeps going with Meguri closed; region downloads and card pictures keep a second job `downloads` alive while they run. Off: as before, the notification opens this page and the download runs while Meguri is open. Turning it on asks for the notification permission on Android 13 and up, with the line reading "Notifications show the download's progress" while Android asks; if refused, the switch stays on and the line reads "Progress shows only in Meguri".
- "Install automatically" switch, "Install updates as soon as they download" (0.8.5; off to start with; `data/AutoInstall.kt`), the last of the switches. On: a checked download goes straight to Android's package installer, with or without Background downloads. On Android 12 and up it asks for no confirm, whichever app first installed Meguri (a browser, Obtainium): Android lets an app update itself without a confirm (`isSelfUpdate` in PackageInstallerSession, Android 12 and 14). Android still shows its confirm on Android 10 and 11, when another app holds update ownership of Meguri (Android 14+), and for a second silent install soon after one; the confirm opens at once while Meguri is on screen, otherwise behind "Install" in the notification. If Meguri may not install apps yet (Android asks once), or the install fails, the notification says so and "Install" works as by hand. After an install that needed no tap, "Meguri updated to %1$s", "Tap to see what's new" (Updates channel) is posted when Android restarts Meguri (`BootReceiver`, MY_PACKAGE_REPLACED); the tap opens Meguri, which shows What's new. The first time an update download finishes with the switch off, a dialog asks once: "Install updates automatically?", "Meguri %1$s is downloaded. Install updates like this one without tapping Install?" (plus "Android asks once to allow Meguri to install apps." when Meguri may not yet), with "Not now" and "Install automatically" (turns the switch on).
- The update note, while a newer version is known (also at the top of the Settings list; `UpdateNote` in `ui/AboutPages.kt:217-270`): "Update available: %1$s" with "Update". Update downloads the release's app file with "Downloading… %1$d%%" and a bar, then "Checking the download…", then "%1$s is ready to install" with "Install", which hands it to Android's installer. Failures read "Couldn't download the update" or "The download didn't match the release, so it wasn't kept", with "Retry" (0.8.5), or "This update isn't signed like your app, so it can't install", with "Release page". While downloading, "Cancel" stops it (no Pause); the next Update or Retry continues from where it stopped (HTTP range; GitHub's release files answer 206), and the whole file is checked as before. "Checking the download…" has a moving bar. On mobile data, Update asks first: "Download on mobile data?", "This download is %1$s.", with "Wait for Wi-Fi" and "Download"; Wait for Wi-Fi reads "Waiting for Wi-Fi" with "Cancel" until a Wi-Fi connection starts it. A failure or a wait from the background job still shows here after Meguri was closed. A release with no app file offers its page instead. Under the line, the text button "Play Protect warning? Here's what to do" opens Installing updates.
- "Installing updates", with "What to do when Android or Play Protect warns you". Tap: the Installing updates page (below).

**New-version sheet** (`UpdateSheet`, `ui/MoreScreen.kt:1541-1600`). Opens from "Check for updates" when a newer version exists. Title "New version available", then "Version %1$s · %2$s" (the version and the download size in MB, or "Version %1$s" when the size is unknown); "What's new" and the release notes in plain text, scrolling, up to 280 dp tall; "View on GitHub" (opens the release page); outlined "Not now" and filled "Update" (starts the download, as on the note, or opens the release page when there is no app file); and "Skip this version". That asks "Skip %1$s?", "You won't be reminded about this version again, but you'll still be notified when a newer one is released.", with "Skip" and "Cancel". A skipped version gets no note and no notification; a newer one does.

**Installing updates** (0.8.1, owner 2026-12-04; `InstallHelpPage` in `ui/AboutPages.kt:276-300`). A page of Help & About, reached from the row above, the note's "Play Protect warning? Here's what to do" and the update rows in About. It explains the warnings Android and Play Protect show for an app installed from GitHub:
- "Meguri comes from GitHub, not the Play Store. Android checks apps from outside the store more carefully, so the first update can show a warning or two. They don't mean anything is wrong with Meguri."
- Four numbered steps, each with a screenshot of what Android shows: allowing Meguri to install apps ("Allow permission", on some phones "Allow from this source"); "Update this app?" and "Update"; Play Protect's "App scan recommended", "More details", then "Install without scanning" (or "Install anyway"); and "App updated", "Open" (strings `install_help_1` to `install_help_4` in `strings_update.xml`).
- "Meguri only installs a file whose signature matches the app you already have, and checks that it is the file on the release page before it opens the installer."

Tips (#300): in every tip bubble "Got it" sits on its own row under the text, on the right, so long Japanese or large text no longer crowds it.

#### 2.21.12 About

(`ui/MoreScreen.kt:1083-1120`, `ui/AboutPages.kt`)

<p><img src="guide-media/shots/33-about.png" width="300" alt="About"></p>

*Figure 21. About: the icon, name and version, then Credits, Legal and Developer. Since 0.8.2 a "Check for updates" section sits between Credits and Legal; the figure is older.*

- The app icon, "Meguri", and "Version %1$s" with the version and code, such as "Version 0.3.0-beta.9 (11)". Tap the version: copies it and shows "Version copied". (Figure 21)
- "Credits": "Map and data sources" (with "Map, cards, stations, dams"; before 0.8.5 every source's name, #324 Ab1), "Fonts & Icons" (with their names) and "Inspired by": apps whose ideas Meguri follows, no code taken, each with what came from it (#300): Immich (map pins that show your photo, and close pins merged with a count), Organic Maps (the arrow beside the distance, one-line rows for hours, address and phone, the About page), Image Toolbox (the photo editor's crop frames), AFinity (What's new in a box that scrolls), Fossify Gallery and Calendar and Breezy Weather (the About page), Cashew (changelog style), KashCal (the changelog's full list, as Added, Changed and Fixed).
- "Check for updates" (0.8.2): the same update rows as in Help & About (section 2.21.11).
- "Legal": "Third-party licences" ("%1$d libraries", 9) and "Privacy" ("Your finds stay on this phone").
- "Developer": "Developer mode" switch, "Logs every tap, page, import, backup and scan, so a problem can be traced. Open them in Help & About, then Logs." In the dev build the switch is on and cannot be changed, with "Always on in the dev build: every tap, page, import, backup and scan is logged."

#### 2.21.13 Map and data sources, Fonts and icons, Third-party licences

Each is a list of credits (`ui/AboutPages.kt:43-142`). "Map and data sources" starts with "Where the map, places and catalogue come from." (0.8.5, #324 So2); "Third-party licences" with "Tap a name to open the project, or its licence." Each row shows the name in gold and what it is used for; the site address shows only on Privacy since 0.8.5 (#324 So1). Tap the row: opens the site. Tap the licence button on the right: opens the licence. (Figure 22)

<p><img src="guide-media/shots/34-sources.png" width="300" alt="Map and data sources"></p>

*Figure 22. Map and data sources: each source with what it is used for and its licence; a name or a licence opens its page.*

| Page | Name | Used for | Licence button |
|---|---|---|---|
| Sources | OpenStreetMap | "Map data, station positions, line colours and places" | ODbL |
| Sources | OpenFreeMap | "Map tiles when online" | OpenMapTiles |
| Sources | Protomaps | "Offline map pack" | BSD-3-Clause |
| Sources | Nominatim | "Finding a place when you add an item" | ODbL |
| Sources | Eki kara Manhole | "Manhole card list and card pictures. Pictures © GKP and each city" | © GKP |
| Sources | 国土交通省 (MLIT) | "Dam card list. 出典：国土交通省ウェブサイト" | PDL 1.0 |
| Sources | 国土交通省 (MLIT) | "Roadside station list. 出典：国土交通省ウェブサイト" | PDL 1.0 |
| Sources | Wikidata | "Positions of some dams" | CC0 1.0 |
| Sources | 国土地理院 (GSI) | "Shrine and temple map symbols. 出典：国土地理院" | Terms |
| Fonts and icons | Noto Sans | "Map labels" | SIL OFL 1.1 |
| Fonts and icons | M PLUS Rounded 1c | "Names on Ekitag pictures" | SIL OFL 1.1 |
| Fonts and icons | Material Icons | "Icons across the app" | Apache 2.0 |
| Fonts and icons | Maki | "Map and category icons" | CC0 1.0 |
| Fonts and icons | Temaki | "Map and category icons" | CC0 1.0 |
| Licences | Jetpack Compose and Material 3 | "The app's screens" | Apache 2.0 |
| Licences | AndroidX (Activity, Lifecycle, Navigation) | "Screens, lifecycle and navigation" | Apache 2.0 |
| Licences | Room | "The database on this phone" | Apache 2.0 |
| Licences | WorkManager | "Weekly backups and photo checks" | Apache 2.0 |
| Licences | Hilt (Dagger) | "Wiring the app together" | Apache 2.0 |
| Licences | kotlinx.serialization | "Backups and catalogue files" | Apache 2.0 |
| Licences | MapLibre Native | "The map" | BSD-2-Clause |
| Licences | Google Play services location | "Your position and alerts" | Android SDK terms |
| Licences | ML Kit (Japanese text) | "Scanning cards and reading Japanese text, on the phone" | ML Kit terms |

#### 2.21.14 Privacy

(`PrivacyPage` in `ui/AboutPages.kt:170-209`; rows updated through 0.8.3)
- "Meguri has no account and no server of its own. Your finds, photos and settings stay on this phone, and in the backups you save. Nothing is collected about you."
- "Backups, the safety copies Meguri keeps before a restore or import, and the Trip Report CSV hold exact positions and times. Share them with care."
- "Online services", "Meguri connects to these services only when you use the feature listed. Tap a name to open the service, or the button for its privacy policy."
- One row per service, each opening the service, most with a button for its policy:
  - OpenFreeMap: "Map tiles when online: the area you look at" ("Privacy").
  - Nominatim: "Place search, when adding or editing a collectible and for places in a Google Maps link and stops for a car trip: the name, and the area around your position (about 50 km, from a position rounded to about 1 km) so nearby places come first" ("Privacy").
  - FOSSGIS routing (0.8.3): "Road routes for car trips, when you plan one: the positions of the stops" ("Privacy").
  - GitHub, two rows: region downloads (`privacy_regions`) and "Check for updates (on unless you turn it off): once a day, the latest version number. When you tap Update, that version's app file" ("Privacy").
  - Eki kara Manhole: "Card Pictures, when you tap Download: the card codes" ("Site").
  - Google Maps: "Directions open Google Maps with the place. A Google Maps link pasted or shared into Trip is opened once to see where it leads" ("Privacy").
  - Google Drive and WebDAV, for the weekly backup (`privacy_drive`, `privacy_webdav`; WebDAV has no button).
  - "Send feedback" (`privacy_feedback`, no button).
  - "Catalogue reports" (0.8.5, no button; it was a GitHub row): "Report availability, Suggest a correction and Add something here, when you use them: what you picked, your note, the collectible's name, code, place and address (and its map position for Add something here), the app version and the date, mailed to the developer from your mail app. Never your own position".
  - Google Play services: "Position for alerts and reading cards run through Google Play services on this phone" ("Privacy").

Section 4.6 lists every online call found in the code.

### 2.22 Logs

**How you get there.** "Logs" in the My book menu, or "Logs" under Help and about (route `logs`, `debug/LogsScreen.kt`).

**What is on it.**
- "Back" (icon) and "Logs".
- "Export logs": Android's save dialog, named `meguri-log-YYYYMMDD-HHMM.txt`. The file starts with the app id, version, phone model, Android version and whether the detailed log is on, then every kept log file (`debug/LogsViewModel.kt:39-65`). Then a snackbar "Logs saved" or "Couldn't save the logs" (English in both languages).
- "Refresh": reads the log again.
- "Crash test" (dev build only): crashes the app on purpose, to test crash logging.
- "What Meguri recorded: errors and crashes, and with Developer mode every page and action. Saved on this phone only. Export them to send with a bug report."
- The last 300 log lines in a small fixed-width font, scrolled to the newest.

### 2.23 What's new

A dialog on phones, a sheet on tablets; not a page (`ui/WhatsNew.kt`).

**When it shows.** On the first open after an app update, once a catalogue is loaded (`ui/App.kt`). Never on a fresh install: a fresh install marks the version as seen without showing it (`WhatsNew.shouldShow`). Any time from "What's new" under Help and about.

**What is on it (phone).** A "new releases" icon, the title "What's new" (Japanese "新しくなったこと"), and the version in a pill. Under them, the notes in a shaded box that scrolls: this version's sections in the app's language, each a title and a list of lines starting with "•". Today that is one section, "Fixed in 0.7.4" (Japanese "0.7.4の修正"), with one line: "An extra tap on My book while it's open no longer crashes Meguri". The text is written in `WhatsNew.current`, not in `strings.xml`, and holds this version only. The button at the bottom right is "Close" (Japanese "閉じる"). Closing it after an update marks the version as seen.

**On a tablet** (`ui/WidePages.kt`, `WideWhatsNewSheet`). The same notes open in a sheet where Nearby's list sits, as a place does, with the map still in view: in landscape on your hand's side at full height, in portrait between the islands and only as tall as the notes. At the top: a "Back" (icon) arrow and "What's new", then the version in a pill. There is no "Close" button: the arrow or Back closes it. From Help and about, Settings' sheet steps aside while it is open, so the map shows, and closing it comes back to Help and about. There are no version chips for older releases yet, since the app only carries this version's notes.

---

## 3. Features

### 3.1 Collecting, and Undo

**Where you can collect.** "Collect" on a pin card, "Collect" or "Collect again" on the item page, "Collect" on an alert, "Save and log" or "Save + photo" on the Add form, adding a photo to an uncollected item, a scan result, "Add all" for shared photos, and "Attach" on a photo suggestion.

**What a tap on Collect does** (`ui/MainViewModel.kt:124-135`, `data/CollectionRepository.kt:42-54`).
1. A second tap on the same item within 2 seconds is ignored, so a double tap never logs twice.
2. A find is saved at once with the time now and no position. Saving never waits for GPS.
3. In the background the app asks for a fresh position for up to 20 seconds, else uses a last-known position no more than 2 minutes old, and writes it into the find. The item page shows "finding position…" meanwhile and "location saved" once done.
4. The snackbar "Collected %1$s · %2$s" (name and time) shows for a long while, with "Undo". "Undo" deletes the find, and with it the find's photo rows.

**After the camera.** Android stops a "while using the app" location request while the camera is in front. When the camera closes, the app asks for the position again, and shows the "Collected" snackbar again so a cancelled photo still leaves a sign that the find was kept (`ui/App.kt:124-133`, `data/CollectionRepository.kt:74-88`).

**From an alert.** "Collect" on an alert uses the position that set the alert off when it is at most 10 minutes old; else it looks for a position as above (`data/CollectionRepository.kt:56-72`). The app then opens the item page.

**Collect again.** Each "Collect again" adds another find. Duplicates of one find are counted with "How many" on the find instead (section 2.10).

**Taking a find back.** "Undo" on the snackbar, "Undo" on a Bulk add snackbar, or "Remove" on the item page. An item you added yourself stays in the app as uncollected when its last find is removed. The app has no way to delete an item (section 3.21).

### 3.2 Photos and Meguri's own copies

**Taking a photo.** The phone's own camera app writes into a new gallery entry in `DCIM/CollectiblesTracker/`, named `CT_YYYYMMDD_HHMMSS_xxxxxx.jpg`. A cancelled photo's empty entry is deleted, and empty entries left by a crash are cleaned up at the next start (`photo/CameraCapture.kt:13-30`, `photo/CameraCapture.kt:73-83`, `ui/App.kt:163`). The camera's full-size original stays in the gallery as your own picture.

**Meguri's copy.** Every photo you add gets Meguri's own copy: at most 3000 px on the long side, WebP at quality 85, about 0.6 to 1 MB each, in the app's private `files/photos/` folder (`photo/PhotoStore.kt:12-31`). Copies made before 0.3.0-beta.9 are 1600 px. A photo picked from the gallery gets only this copy, with no second gallery entry (`data/CollectionRepository.kt:215-237`). The copy is written to a temporary file and renamed, so a crash never leaves half a picture.

**Special copies.**
- A photo of kind "Manhole cover" is cut out as a circle (section 3.6); a cover seen at a slant is made round first. With no clear circle, the whole photo is kept.
- A gallery picture of kind "Ekitag screenshot" becomes a titled stamp picture (section 3.6). With no stamp found, the screenshot is kept.

**Photos already in the book** (since 2026-12-18; `recutPhotos` in `data/CollectionRepository.kt`, the rules in `photo/PhotoRecut.kt`). Once after each update, again when the card, cover or stamp finder changes (`PhotoRecut.FINDER`, 3 since 2026-12-22 for covers at a slant and oval stamps; so a dev build with the same version name looks again at the photos it left; since 2026-12-20), and again at the first start after a restore, Meguri cuts the photos already in it the way it cuts a new one, with the same code (`PhotoStore.cut`): a card is found, cut flat, turned upright and made clear; a stamp is cut to its shape and boosted; a goshuin is cut to its page (not boosted, as on the way in); a cover is cut to its circle; an Ekitag screenshot is cut to its stamp. It runs in the background after the photo tidy, one photo at a time.
- Only when Meguri is sure, as for a new photo: a card only when its code reads and is this card's; a stamp, a page or a cover only when its shape is found. Otherwise the photo stays as it is.
- Never a photo you edited by hand: one saved in the editor (its crop, frame, turn or "Boost image" kept), or with an edit's file name from before edits were kept. A restore keeps an edit's file name, so it is still known after a restore.
- Never a photo that may be a cut already: a notebook page's stamp, or one added between the day Meguri began cutting its kind and the day it began keeping originals (2026-11-28). A photo kept as "Other" or "Place" stays whole; the photo tidy files "Other" photos first.
- The photo as it was is kept as its original (or the original kept already is used), so "Reset" in the editor brings it back. A cut photo gets a file name of its own (`<id>-a<time>.webp`) and is never cut twice; a photo left as it is is noted, so a pass stopped part-way carries on at the next start.

**If a copy fails.** The photo points at the gallery picture instead. At each start the app copies such photos into its own folder until none are left (`photo/PhotoCopier.kt:116-151`).

**Removing.** "Remove photo" deletes the photo and Meguri's copy. Removing a find deletes its photo rows; their copies are deleted at the next start, once they are more than 10 minutes old and nothing points at them (`photo/PhotoCopier.kt:141-147`). Camera originals in the gallery are never deleted by the app.

**The kind of a camera photo** is held in memory while the camera is open. If Android stops the app meanwhile, the photo is still attached, as "Other photo", and its kind can be changed later (`data/CollectionRepository.kt:205-213`).

**Automatic cover photo.** When an item has no cover photo yet, the first photo of its main kind becomes it (`data/Entities.kt:45-53`): a manhole card's "Manhole cover", a station's or Ekitag's "Ekitag screenshot", a goshuin's "Goshuin" photo. Changing a photo's kind applies the same rule (`data/CollectionRepository.kt:299-304`). Other categories get a cover photo only when you choose one.

### 3.3 Marks

A mark is the round or rounded-square picture that stands for an item on tiles, lists and the item page (`ui/Marks.kt:40-64`). In order:
1. The cover photo, in a rounded square. A picture that cannot be read falls back to the next step.
2. A manhole card whose card picture is downloaded: that picture, grey and faded until collected (section 3.14).
3. A collected manhole card with a code: a seal in the category colour with the code's last part, such as "A001".
4. Anything else collected: a seal in the category colour with the category icon.
5. Not collected: an empty dashed circle.

On a line's stamp book the nearest uncollected station shows a solid dark ring instead (`ui/Marks.kt:148-162`).

### 3.4 Card codes, scanning and Type code

**The code.** Every manhole card prints a code such as `15-202-A001` in its top right corner: two digits for the prefecture, three for the town, a letter and three digits for the card (`data/CardCode.kt:5-10`).

**Reading a code from text** (`data/CardCode.kt:29-41`, `data/CardCode.kt:64-68`).
- Full-width characters and every kind of dash are made plain first.
- Spaces around the dashes are allowed.
- In digit places, the letters O and o become 0, and I and l become 1. In the letter place, 0 becomes O, 1 becomes I, 8 becomes B and 5 becomes S.
- Of all codes found, the first one in the catalogue wins; else the first one found.

**Look-alikes.** The reader can take an L for an I, and mixes O, Q and D. When another catalogue card's code differs only by such a letter, the scan result offers "Or is it %1$s?" (`data/CardCode.kt:43-52`).

**Which way is up.** The scanner straightens a card but does not know which way is up. The app reads the page as it came and turned, and then turns the saved picture until the code sits top right (`data/CardCode.kt:11-27`, `ui/ScanCard.kt:153-188`).

**Trimming.** A read card is trimmed to the top card by its deep blue frame inside a thin white border, so cards under it or a box edge are cut away. The card's shape is 63 × 88 mm. Meguri looks four ways, in this order (`photo/CardTrim.kt`, `find`):
1. The card in the middle of the photo, where its white border ends (`findByBorder`): a card in a binder page among its neighbours.
2. The card anywhere in the photo by its printed area, the part inside the white border (`findByPrint`, since 2026-12-18): a card on a white desk, where the border runs into the desk; a small card, a card seen at a slant, or a card lying on its side. The printed area's four sides are found, the card's shape is checked as seen at a slant, and the white border is added by the card's own proportions. A card seen so steeply that its outline fits a standing card as well as one on its side is told by its wide blue banners, which run along its short sides (since 2026-12-20). A card lying on its side is cut standing, and then turned upright by where its code reads. A ring of ink round bare paper (a stamp's box) is not taken for a card (since 2026-12-20).
3. The largest blue patch, for a scanned page (`findByPatch`); not when it is mostly bare paper inside.
4. A card on its side in its translucent box, seen steeply or under the lid's glare (`findBySlant`, since 2026-12-20): the straight edges of the printed area, a glare hiding part of one side; the card's shape at a slant, both banners and a brighter border all round are checked, and the card is cut only when no quite different set of edges fits nearly as well.

Meguri looks for the card once per photo (up to about 0.4 s on a laptop): the corners found when the photo is sorted go with it, and the cut uses them (since 2026-12-18; before, it looked twice).

A page with a large blue patch is treated as a card even when no code was read, so it is never taken for a manhole cover. Of the owner's 27 card photos, 24 are cut; the 3 not cut lie on their side in the card box under its lid's glare, and open in the editor.

**Typing a code.** "Type code" accepts the code with or without dashes or spaces, in any case and in full-width digits; it must make two digits, three digits, a letter or digit, and three digits (`data/CardCode.kt:54-62`).

**Where it runs.** The Japanese text reader runs on the phone through Google Play services. The text reader downloads once in the background (section 4.5).

### 3.5 Manhole card names

(`ui/Format.kt:14-67`)
- **Title and subtitle.** A card's design is its title and the place and code its subtitle. In English the catalogue's romaji name "Tsubame · 20 years as one city" becomes the title "20 years as one city" and the subtitle "Tsubame · 15-213-E001". In Japanese a name that starts with the town and a space splits the same way. A card with no design name keeps its name, with the code under it.
- **Short names** in one collection's lists drop the part in brackets: "Saitama-ken (Ryuiki Gesuido) A001" reads "Saitama-ken A001".
- **Tile names** drop " Station" from stations in English and "Michi-no-Eki" or "道の駅" from roadside stations, since the icon already says what it is. Item pages keep the full name.
- **English and Japanese names.** English mode shows the romaji name, or the Japanese one when there is none. Prefectures show in romaji in English mode.

### 3.6 Manhole covers and Ekitag pictures

**Covers** (`photo/CoverCrop.kt:18-27`). The app looks for a circle on a small grey copy of the photo: every strong edge votes for centres along its slope, for radii from a fifth to a half of the picture, and the circle whose rim is most covered by edges wins, with at least 35% of the rim needed. A found cover is cut out as a circle.

**Covers seen at a slant** (since 2026-12-22; `CoverCrop.plan`). A cover is always round, so a cover that shows as an oval was photographed at a slant. Around the circle found above, the app follows the strongest closed rim ray by ray and fits an oval to it. When the oval is clear (at least 60% of the rim on it, 85% of it on a strong edge, all of it inside the photo) and flatter than 0.95, the cover is stretched along its short side until the oval is a circle, then cut out as a circle; a second look at the result takes out what is left of the slant. Otherwise the circle above is cut as before, unless the traced rim, though not clear, is flatter than 0.92 or does not match the circle (a circle on only part of the lid): then nothing is cut and the editor opens; there "Auto-crop" puts Circle with Free on the traced rim, for the corners to be set by hand. With neither, the photo is kept whole and opens in the editor.

**Stamp shapes** (`photo/StampShape.kt`). A stamp on a page is cut as a circle when it is round, as a square with a little white around it when it is square, and, since 2026-12-22, as an oval when it is an oval, such as the Matsudai Furusato Kaikan roadside station stamp. The oval is turned level and kept an oval, in a square cut with clear corners. When the whole page is in the photo and seen at a slant (a corner more than 4 degrees off square), the page is flattened by its edges first, so a round stamp on it comes out round. A page that fills the photo is not flattened. The rule for an oval: on white paper it is a stamp's own shape; on anything else (asphalt, paving, a wall) it is a round thing seen at a slant, and it is made round (`Backdrop`: paper is bright, of one colour and smooth; light concrete is grainy). Paper under a strong, even colour cast, such as a white page that came out sky blue, still counts as paper. A stamp of a shape Meguri isn't sure of is kept whole and opens in the editor.

**Ekitag screenshots** (`photo/EkitagArt.kt:18-26`, `photo/EkitagArt.kt:133-138`). The Ekitag app draws each stamp on a pure white outline. The app finds the largest pure white shape that does not touch the screen's sides (for collaboration stamps without an outline, the largest compact shape unlike the page), cuts the stamp out by that shape, and sets it on a rounded square tinted with its ink colour, with the station's name in two lines at the bottom: the app's language first, then the other. The font is M PLUS Rounded 1c.

**Taking a good Ekitag screenshot (how-to).**
1. In the Ekitag app, open the tag. Any of the app's three views works (tested on 68 screenshots).
2. Make sure the whole stamp is on screen, with its white outline clear of the screen's sides: a stamp cut off at the edge, or one touching the header bar, is not found.
3. Keep the station's details below the stamp in the shot. The date printed there dates the find (section 2.8, Dates).
4. Use the phone's own screenshot, not a camera photo of the screen, and do not crop it. Meguri knows a screenshot by its file name or by a tall picture with no camera details; a cropped or photographed one is filed as an ordinary photo.
5. Add it from the station page (the Ekitag square, or hold the Ekitag chip), or with "From your photos" for several at once.

### 3.7 Notebook stamps: finding and matching

**Is it a notebook page?** A page that is mostly plain paper is treated as one, after the card and code checks fail (`ui/ScanCard.kt:229-243`).

**Finding stamps** (`photo/StampFind.kt:10-15`). Ink is whatever is darker or more coloured than the paper around it; a stamp is a large compact patch of ink. Writing beside a stamp can join its box; the review page is where you fix that.

**Cleaning** (`photo/StampFind.kt:146-151`). The paper goes white; the ink goes to full strength in its own colour made vivid; grey or black ink goes black.

**Matching to a station** (`data/StationMatch.kt`).
1. The text is read twice, as photographed and cleaned, since faint ink may read only once cleaned.
2. Only station names printed on the stamp count. Japanese: up to eight kanji or kana before "駅", keeping what follows a line name ending in "線" (so "上越線浦佐駅" gives "浦佐"). English: three or more letters before "STATION" or "STA.". Line names, operator names and slogans are ignored.
3. Each candidate's names are compared after folding: in Japanese, "駅" is dropped and small ヶ and ヵ read as ケ; in English, accents, "station", "ou" and "uu" are folded. The score is 1 for an exact match, else the longest shared run of characters divided by the longer name's length.
4. The five best are kept.
5. **Bands:** 0.75 and up is chosen for you; 0.60 to 0.75 is offered as "This seems to be %1$s"; below 0.60 you type to find it.
6. **Near ties.** When the runner-up is within 0.10 of the best, or another station whose name holds this one scores 0.60 or more (三条 inside 東三条), the best is held just under 0.75, so it is offered, not chosen.
7. Distance never raises a score, since a notebook holds stamps from everywhere.

**Saving.** Each stamp is saved as the item's collectible photo. An item not yet collected gets a find on the day picked, or today, never at the photo's time and place, since the page is photographed long after (`data/CollectionRepository.kt:279-291`).

### 3.8 Search

One forgiving search is used in the Nearby search, the onboarding picker, the share pick sheet, the notebook station field, Type code (codes only) and the Add form's category chips (category names only) (`ui/Search.kt`).

**What it looks at.** An item's Japanese name, romaji name, code, town and place name (`ui/Search.kt:20-21`).

**Folding** (`ui/Search.kt:42-51`). Both the typed text and the names are:
- turned from full-width to plain (a Japanese keyboard's "Ａ００１" reads "a001"), and to lower case;
- stripped of accents and long-vowel marks (Ōkōchi = okochi);
- katakana read as hiragana (ウラサ finds うらさ);
- stripped of the word "station" and of "駅";
- "ou" read as "o" and "uu" as "u";
- stripped of everything but letters and digits (spaces and hyphens go).

So "minamiyoshida", "Minami Yoshida" and "南吉田" all find 南吉田駅.

**Scores** (`ui/Search.kt:56-68`).

| Score | When |
|---|---|
| 100 | The name starts with the text |
| 80 | The name contains the text |
| 50 | The text's letters appear in order in the name (Latin text of 3 or more letters only) |
| 30 | One typo (text of 4 to 6 Latin letters) or two (7 or more), compared with the start of the name |

No typo allowance is made for kanji or kana, where one wrong character is another place. Results are ordered by score, then by distance. In result rows, the typed text is shown in bold only where it appears exactly as typed (`ui/Search.kt:29-37`).

The Trip station picker uses a simpler match on station names (`ui/TripScreen.kt:377-390`).

### 3.9 The map

(`ui/MeguriMap.kt`, `ui/MapMarkers.kt`, `ui/OfflineMap.kt`)

**Tiles.**
- **Offline pack.** OpenStreetMap data for Niigata, Saitama and Tokyo, built by Protomaps (zoom 0 to 14), shipped in the app with its styles, Noto Sans glyphs and icons. It is copied once per app version into the app's files, because the map library reads it only from a file (`ui/OfflineMap.kt:6-55`).
- **Online.** Outside the pack's area, OpenFreeMap tiles ("liberty" in light, "dark" in dark) (`ui/MeguriMap.kt:482-483`).
- The choice is made once each time a map opens, from your position or the first pin (`ui/MeguriMap.kt:88-92`).

**Look.** Flat: hill shading, land cover, parks, woods and buildings are hidden; land and water are two flat colours worked out from the theme (land a shade apart from the page; water the land tinted with the gold accent). In dark mode roads are lifted so they show. Railways are a thin muted grey line a step from the land, in both themes, dashed only in tunnels; the style's own dashed overlays are hidden (look C, owner 2026-12-31; `flatten` and `railLine` in `ui/MeguriMap.kt`). Place names are in one language, the app's (`ui/MeguriMap.kt:102-179`, `ui/MeguriMap.kt:491-517`). Rotating and tilting are off.

**You.** A blue dot, 14 dp with a 3 dp white edge over a soft shadow, and a 44 dp halo with a fine blue edge (look C, owner 2026-12-31). The dot is drawn above every pin and group, so it is never hidden; the halo stays under the pins, so it does not cover them (`ui/MeguriMap.kt`, the last layers added).

**Pins as tiles** (look C, "Tile", owner's pick 2026-12-31; round markers before 0.8.5). Each item is a rounded square like My Book's tiles, 40 dp (26 dp on the small maps), corner 12 dp, in its category colour (your own category's colour). Collected: the tile filled in that colour, the icon in dark or light ink, whichever reads better on it. Not collected: a tile in the card colour with a 3 dp dashed edge and the icon in the category colour, as the book's empty squares, so collected and not collected differ by pattern and not by colour alone. From zoom 14 the tile shows your cover photo, else the downloaded card picture: collected with a solid edge and a check tag past its top right corner, not collected greyed under a dashed edge. Light theme: the not-collected tile is white (the card colour), the shadow lighter, and deeper category colours take light ink. Pins first show their icons, then switch to pictures once drawn. Pictures and collected items sit on top of the rest (`ui/MapMarkers.kt`, sizes and colour rules in `ui/MapTileLook.kt`).

**Grouping.** Items close together on screen merge into a group, up to zoom 15 (`MapGroups.CLUSTER_MAX_ZOOM`; 16 before 0.8.5, when a group still covered about 40 m and a "3" by Kawagoe Station stayed one circle at close zoom). A group is a 56 by 44 dp pill in the card colour with a thin gold edge, its count in gold, and up to three dots in the colours of the kinds it holds, in the order the kinds are listed in the app (not by how many of each); in the light theme the pill is white with the darker gold (`MapMarkers.drawGroup`, `MapTileLook.groupColours`; the map adds up each group's items per kind). Items within 25 m of each other (`MapGroups.SPOT_M`: a station's stamp and Ekitag, and Kawagoe's card 22 m away at the tourist office) share a spot: once their group opens they sit side by side on a ring around the spot's middle, 30 dp out, so three sit 52 dp apart; the ring widens for more items so neighbours are never closer than 48 dp (`MapGroups.ring`; 24 dp and 42 dp before 0.8.5). Tap a group: the map glides in to the zoom where it splits. At close zoom (15, the last level with groups) a group whose items all share one spot, or one already at that zoom, opens where it is instead, without moving the map: its items show on a ring around it and can be tapped. A tap on empty map, or zooming out a whole level, puts them back in their group (`MapGroups.tapAction`, `MapGroups.keepOpen`).

**Tapping.** A tap counts within a 56 dp square round the finger; when several pins fall inside, the one nearest the finger wins, measured to where each is drawn on its ring (`ui/MeguriMap.kt`, the map's click listener).

**Camera.** Nearby remembers its camera while the app runs. A map is placed once, round you and the eight nearest pins, and placed again when you have moved more than about 5 km. A trip map frames the whole route once.

**Credits.** The map's own attribution button sits at the top left (`ui/MeguriMap.kt:156-165`).

### 3.10 Distances and the direction arrow

**Wording** (`ui/Format.kt:104-107`, `ui/Format.kt:154-155`): under 25 m, "here"; under 1 km, rounded to 10 m ("%1$s m"); under 10 km, one decimal ("%1$s km"); else whole kilometres. Alerts and the Proximity mode notification use the same wording.

**When distances update.** From the position the app last had. It asks for a new position each time the app comes to the front and after a permission answer, and on "Try again" (`ui/App.kt:168-173`). Not confirmed from code: Nearby does not follow you continuously while it stays open.

**Arrow** (`ui/Compass.kt`). In search results and the pin card, an arrow beside the distance points at the place, turned by where the phone points (rotation-vector sensor, about 10 updates a second, changes under 2 degrees ignored). Without a compass or either position, only the distance shows.

### 3.11 Directions

(`ui/Directions.kt`)
- Opens Google Maps directions to the real place, not a pin at the item's position: a station by its Japanese name, anything else by the place that hands it out (else its name), with the town added when the name does not contain it.
- Walking under 2 km, public transport beyond (or when the distance is unknown).
- If nothing can open the link, it falls back to the maps app searching for that name near the item's position.

### 3.12 Shared photos and photo suggestions

**Where and when a photo was taken** (`data/SharedPhotoReader.kt`). Read from the photo's own data (EXIF): position, and the time taken with its time-zone offset. A gallery that shares a gallery address hides the position unless Meguri may see the original, which needs photo access and "photo locations" together. Positions of 0,0 or unreadable ones are dropped. Without a time in the file, the gallery's "date taken" is used.

**Photo suggestions** (`photo/NewPhotoWatcher.kt`), off until "Suggest new photos" is switched on:
- A background job wakes within about 5 to 30 seconds of a new picture in the gallery.
- It looks at up to five pictures added since its last look. Only the camera's own photos count: pictures in `DCIM/`, but not in Meguri's own `DCIM/CollectiblesTracker/` folder. Screenshots and downloads are not visits.
- Where it was taken: the photo's own position; else your position, if both the photo and your position are less than 10 minutes old.
- If an uncollected item lies within 300 m, a quiet notification "Photo near %1$s" says "%1$s · %2$s from where it was taken" (category and distance), with "Attach" and "Pick another".
- "Attach": puts the photo on that item as "Other photo" and opens its page. An uncollected item gets a find dated when the photo was taken, placed where it was taken. "Pick another", or a tap on the notification: opens the share page with that photo.
- The first run after switching on only notes the time; it suggests nothing for older photos.

### 3.13 Backups and restore

**What a backup file holds** (`data/CatalogAndBackup.kt:210-267`). A zip with:
- `collectibles.db`: a copy of the database, with every write included (taken in one transaction, then merged into one file). This is what a restore reads.
- `items.csv`, `finds.csv`, `photos.csv`, `lines.csv`, `categories.csv`, and since 0.8.5 `details.csv` (card details: one row per detail, from the catalogue or read off a card, with whether the read was sure) and `line_marks.csv` (your stamp and Ekitag marks per station and line): readable copies for a spreadsheet. A restore reads only the database. Since 0.8.5 `items.csv` also has `building_spot`, `handout_status`, `handout_since`, `official_text` and `price_yen`, `photos.csv` a photo's `label`, and `lines.csv` the line's `colour` (ARGB, as `categories.csv` writes a colour).
- `photos/<photo id>`: each photo's picture, in a backup with photos. A picture that cannot be read is left out; its row still travels.
- `backup.json`: the app id, version, database schema, when it was made, and counts.

App settings (alerts, theme, language, weekly backup) are not in backups.

**Restore** (`data/BackupRestore.kt:64-230`).
1. The file is checked without changing anything: it must be a zip with the database (at most 256 MB; each picture at most 64 MB); the database must open, pass SQLite's integrity and link checks, and have a schema from this version or older (`data/BackupRestore.kt:121-155`). Otherwise the restore is refused with one of the messages in section 2.21.5.
2. An older backup is opened as its own database, so it is brought up to date the way the app is. A backup from before 0.8.5 (schema 11 or older) reaches schema 12 with the new fields empty and no card details; a unit test checks that a schema 11 database after the migration has exactly the tables, columns, indices and links of a new one (`ItemPagesSchemaTest`). A database or backup at 12 from a 0.8.5 test build made before line marks joined 12 gets the `line_mark` table before it is opened, and Room checks its tables afresh (`CollectiblesDb.old12Repair`, `LineMarkSchemaTest`).
3. A safety copy of the current data, with photos, is saved to Downloads as `meguri-pre-restore-YYYYMMDD-HHMMSS.zip`. If it cannot be saved, nothing is replaced (`data/BackupRestore.kt:252-276`). With no data on the phone there is nothing to protect and no copy is made.
4. Everything is replaced in one transaction, so a failure leaves the old data.
5. Pictures carried in the backup are put back as Meguri's copies, for every photo whose picture this phone cannot open. A photo edited by hand keeps its edit's file name, so Meguri still knows it as edited (section 3.2).
6. Any photo still without a picture is searched for in the gallery (relinking), if the app may see all photos. A picture matches by its gallery id and name, else name, folder and size, else date taken and size; two equal matches count as none, so a photo is marked missing rather than showing the wrong picture (`data/PhotoMatcher.kt:12-31`). Without full access, "Find my photos again" shows on Backup and data until it is done; a restart part-way through carries on at the next start.
7. The app restarts from its first page. At that start the photos are tidied and cut as new ones are (section 3.2).

**Weekly backup** (`data/AutoBackup.kt`).
- Turning it on keeps access to the chosen folder or file (or saves the server), makes one backup at once, and schedules one every 7 days (first after 7 days). Backups to a server wait for a network connection (#268, `data/AutoBackup.kt:117-120`).
- One file is written over each week, so it is always the newest backup and nothing is pruned. A folder or a server keeps the last few.
- Each start of the app also makes one if the last success is more than 7 days old, since Android can stop scheduled work for an app left unused.
- Name: `meguri-auto-YYYYMMDD-HHMMSS` (the dev build uses `meguri-dev-auto-`, so it never prunes the real app's backups). Files from before 0.4.0, named `collectibles-auto-` (dev: `collectibles-dev-auto-`), count as the app's own too, and the newest are kept by the date in the name (`data/AutoBackup.kt`).
- Each backup is read back and checked like a restore before it counts.
- Then older backups of this app in the folder are deleted down to "Keep", unless the new one has fewer finds than the one before, in which case all are kept.
- A failed attempt is tried up to three times. Lost access to the folder, or a failure, shows "The last backup failed. Tap to pick the folder again."

### 3.14 Card pictures

(`photo/CardPictures.kt`)
- The manhole cards' official pictures belong to GKP and each city, so they never ship in the app or go into backups.
- On request ("Card pictures" in a region on Catalogue, for that prefecture's cards; or the banner at the top of Catalogue, section 2.21.9, for every card), the phone downloads each missing picture from Eki kara Manhole, one at a time, with a 0.4 s pause between them.
- Only cards with a well-formed code are asked for. Only a real JPEG picture is kept; anything else counts as "not found".
- They are stored in the app's `files/cards/` folder as `<code>.jpg`.
- They show as marks, map pins and on the item page (tap to see full screen), grey and faded until collected. Your own photo always comes first.

### 3.15 Categories of your own

- **Making one.** "New type" in Settings, "Data & backup", "Custom types"; or type a new category name on the Add form (section 2.9).
- **Look.** Six colours (#7A5AA8, #2F6F8F, #A8611F, #4F7A2E, #A83A6E, #5A6470) and nine icons (`ui/CustomTypes.kt:53-57`).
- **Card, stamp or other.** Taken from the icon: card, manhole and dam icons make a card category; stamp, museum, station, goshuin and Ekitag icons a stamp category; the general icon "other" (`ui/CustomTypes.kt:71-75`). Nearby lists card categories under "Cards", stamp categories under "Stamps", and others under "Other".
- **"Note what I paid".** Adds "What you paid" to the Add form and to each find's dialog. On by default in the category dialog; off for a category made from the Add form.
- **Where they show.** A tile on My book (always "your own", counted against the items in it), a page in Bulk add, a heading on Your Photos, the share pick sheet, and notebook stamp matching for stamp categories.
- **Limits.** Your own categories never alert. A category can be removed only when it holds no items.

### 3.16 Loading a catalogue (CSV)

(`data/CatalogAndBackup.kt:40-208`, `data/Csv.kt`)
- **Columns.** `type, catalog_key, code, name_ja, name_romaji, series, release_date, prefecture, municipality, place_name, address, place_phone, lat, lng, hours_text, closed_days, notes, source_url, line_id, line_name_ja, line_name_romaji, line_seq`, with a header row. `type` is one of the internal names in section 1.3.
- **Required.** `type` and `name_ja`; a manhole card also needs `code`. A row missing these is skipped.
- **Matching.** Each row is matched to an existing item by `catalog_key`, which defaults to `MANHOLE_CARD:<code>` for manhole cards and `<TYPE>:<name_ja>` for everything else (`data/Csv.kt:79-86`).
- **Adds and updates, never deletes.** An empty cell keeps what is stored. A region download is different: its update takes away untouched items the new file no longer has (section 3.16), and that includes rows you loaded yourself for the same prefecture and type. Your finds, cover photo, "None here" mark and category of your own are always kept. An item whose details you edited is left exactly as you made it.
- **Kinds you have found.** A row whose key is that of something with finds, but whose `type` is another kind, is left out, so the thing keeps its kind and its finds; the message after loading adds "%d row was left out: it would change the kind of something you have collected." (「%d行は読み込みませんでした：集めたものの種類が変わるためです。」), and the log names each row (`CatalogImportPlan.kindChanges`, adding matrix 2026-12-31).
- **Lines.** A row with `line_id` and `line_seq` puts the item on that line at that place. A station on two lines is two rows with the same key.
- **Messages.** "Catalogue loaded: %1$d new, %2$d updated, %3$d railway lines" (with the sentence about rows left out when there are any), "Catalogue already up to date: %1$d items, %2$d railway lines", "No catalogue rows found in that file. Is it the catalogue CSV?", or "Couldn't read the catalogue: %1$s".
- **The bundled catalogue.** The onboarding loads it for the chosen prefectures and remembers them. When an app update brings a changed file, or a line it brings is missing, the next start loads it again for the same prefectures (`data/CatalogAndBackup.kt:115-139`). A phone that never loaded it is left alone.

### 3.17 Trip planning

(`data/RailGraph.kt`, `data/TripPlan.kt`, `data/TripParts.kt`, `data/TripStore.kt`, `data/RoadRouter.kt`, `ui/TripScreen.kt`; car parts and the distance choice since 0.8.3, #218)
- **Parts.** A trip is one or more parts in order, each by train or by car (`data/TripParts.kt:10-22`). A train part has two stations; a car part has two or more stops, each a place with a position.
- **Train routes.** The lines in the catalogue form a graph; a change of train happens where two lines share a station. There is no timetable: the best route has the fewest stops, with each change of line costing four stops. "Local lines" leaves out the Joetsu, Hokuriku, Tohoku and Tokaido Shinkansen.
- **Road routes.** A car part's stops are joined by a road route from the FOSSGIS car router (`https://routing.openstreetmap.de/routed-car/`), asked once per changed part with the stops' positions, at most one request every 1.1 seconds; without a connection or a road, straight lines join the stops (`data/RoadRouter.kt:13-49`). The route is kept with the part.
- **What is listed.** Everything with a position within the chosen "Distance from stops" (500 m to 5 km, 2 km to start with) of any station the train passes or any road stop, each listed once at its nearest stop. A station on the route is listed at its own stop. A car part also lists things near the road between stops under "Along the way"; these never count (`data/TripPlan.kt:52-60`, `data/TripPlan.kt:142-151`).
- **What counts.** Only what is near a stop that counts: the station you board at, and each stop marked "Get off" or "Stop" (`data/TripPlan.kt:154-160`). At first only the last stop and each change between train and car are marked. Something near a station you only ride through does not count.
- **Today's plan.** The parts, their stops and road routes, the "Local lines" choice, the marked stops and the distance are saved as you change them, until 23:59 that day (`data/TripStore.kt`).
- **What uses the plan.**
  - Station stamp alerts happen at the boarding station and the marked stations, or near a road stop (section 3.18).
  - Travelling Alerts lead their notification with "Get off next: %1$s, %2$s" for a station, or "Next stop: %1$s, %2$s" for a road stop (0.8.3), the first marked stop from the nearest stop onwards, and title it "%1$s → %2$s until %3$s" (`getOffText`, `alerts/AlertNotifier.kt:232-235`).
  - As a marked stop comes near, a sounding alert says "Get off at %1$s" for a station or "Stop at %1$s" for a road stop (0.8.3), with "%1$s to go"; once per stop, never for the boarding station, not in quiet hours (`alerts/AlertNotifier.kt:241-259`, `alerts/TripModeService.kt:198`).
  - Nearby offers "Near your stops" and "Show everything" while a trip runs (section 2.3).
  - "Already went" lists what the plan counts.
  - The Trip Report names the route Travelling Alerts ran with that day (`TripStore.markRan`, `data/TripStore.kt:66-81`).
- **Reading a Google Maps link** (`data/MapsLink.kt`, `ui/MainViewModel.kt:670-702`). Directions links with `origin`, `destination` and `waypoints`, `/maps/dir/...` links, and short `maps.app.goo.gl` links (opened online once). A driving link becomes a car part: each place becomes a stop, by its position, else by its name looked up on OpenStreetMap. Any other link becomes a train part, and each end becomes a station:
  1. by name (the longest station name the link's name starts with, so "Nagaoka Station Niigata" is Nagaoka);
  2. else the nearest station to the link's position;
  3. else the nearest station to the name looked up on OpenStreetMap.

### 3.18 Alerts

**Modes.** "Off"; "Travelling" (Travelling Alerts, called Proximity mode in older versions of this guide: a foreground service until 23:59, section 4.1); "Always" (background geofences through Google Play services, as well as Travelling Alerts when they are on).

**What can alert** (`alerts/AlertHandler.kt:35-43`, `data/CollectionDao.kt:40-49`).
- An uncollected item with a position, not marked "None here". An Ekitag alerts only within 300 m of a stop of today's trip (`alerts/AlertHandler.kt:52-54`).
- Station stamps only at the boarding station and the stations marked "Get off" in today's trip, or within 300 m of a road stop on a drive (`alerts/AlertHandler.kt:41-51`); riding through a station never alerts, and with no trip planned, station stamps never alert.
- Only categories switched on in "Alert categories".

**When it alerts** (`alerts/AlertRules.kt:42-58`).
- Within the item's category distance: the default distance (500 m to start with), or the category's own. Station stamps start with their own 200 m.
- The choices are 200 m, 500 m and 1 km. A distance saved by an older version reads as the nearest choice (`alerts/AlertSettings.kt:104-120`).
- Not within 12 hours of the last alert for the same item.
- Not between 22:00 and 07:00 while "Bedtime mode" is on.
- At most three alerts per check, nearest first (`alerts/AlertHandler.kt:85-88`).

Geofences and Travelling Alerts both go through the same rules, so they never disagree (`alerts/AlertHandler.kt:15-18`).

**Geofences** ("Always", `alerts/Geofences.kt`).
- Up to 99 of the nearest candidates are registered, each with its category's distance, notified within about a minute. Once "Start trip" is tapped on today's plan (until "Stop trip"), the trip's "Distance from stops" is the distance for everything but station stamps and Ekitag, which alert at the stops themselves (0.8.4, `alerts/AlertSettings.kt:115-122`).
- One more, larger "refresh" area is centred on you, half the distance to the farthest registered item, between 1 km and 50 km. Leaving it registers the next nearest set.
- They are registered again whenever alert settings, the trip plan or the permissions change, after a reboot or app update, and at each start.
- An entry event with no position still alerts, keeping the cooldown and quiet hours.

**Travelling Alerts** (`alerts/TripModeService.kt`).
- Reads GPS and the network position directly from Android, without Play services. With approximate location only, it uses the blurred position.
- Checks again after about half the time it would take to reach the nearest alert edge at your speed (walking pace at least), between 20 seconds and 2 minutes.
- Shows an ongoing notification (section 4.2), and stops itself at 23:59.
- During quiet hours it keeps running and says why nothing alerts ("%1$s, quiet until %2$s").

**Ask to collect at a station** (0.8.4, #357; `alerts/DwellRules.kt`, `alerts/AlertHandler.kt`).
- The switch is "Ask to collect after 2 minutes at a station", "Once a day per station, never while moving fast", in Alerts; it is on unless switched off (`alerts/AlertSettings.kt:80-83`, `ui/AlertsSection.kt:285`).
- After two minutes at a station that still has an uncollected Ekitag or station stamp, Meguri asks once: "You are at %1$s", "Available to collect: %1$s" ("Ekitag", "Stamp" or "Ekitag & Stamp"), with "Collect" (opens the station's page, where you pick what you got) and "Dismiss" (`alerts/AlertNotifier.kt:180-201`).
- Any station counts, also one off today's trip; the trip's stops are watched first. Arrival alerts still come only at the trip's stops.
- Moving faster than 18 km/h between two positions (riding through) restarts the clock (`alerts/DwellRules.kt:55-56`). While the two minutes run, Travelling Alerts check every 30 seconds (`DwellRules.CHECK_MS`).
- Asked at most once a day per station.

### 3.19 Theme, colours, language and vibration

- **Theme** ("System", "Light", "Dark"). The map, the status bar and the navigation bar follow it. The palette is Meguri's "seal gold": a gold accent (#8A5A00 light, #E0B252 dark) on warm off-white (#FBF8F3) or dark violet-grey (#17151F) pages (`ui/Theme.kt:26-61`).
- **Colours.** "Wallpaper" (Android 12 and later) uses the phone's wallpaper colours; the category colours stay Meguri's own.
- **Language.** English or Japanese. On Android 13 and later the app starts in English unless a language was chosen for it (`ui/AppLanguage.kt:15-20`). Japanese text breaks lines between phrases (`ui/Theme.kt:178-190`).
- **Vibration.** A short tick on taps that do something (tiles, pins, + card buttons, place tiles, "None here"); a firmer buzz for "Collect" on the item page (`ui/Haptics.kt`). Both follow the phone's own touch-feedback switch.

### 3.20 Developer mode and the detailed log

- The log always records information, warnings, errors and crashes. The detailed lines (every page change with its item id, taps that change data, imports, backups, restores, scans, alert steps) are written only in the dev build, or in the release with "Developer mode" on (`debug/DevMode.kt`, `debug/FileLog.kt:15-18`).
- A change of "Developer mode" takes effect on the next line written.
- Each start writes a line with the app id, version, phone, Android version and whether the detailed log is on (`CollectiblesApp.kt:31-36`).

### 3.21 Parts of the code the screens never reach

These are in the code but no control leads to them, or they cannot do what their text says:
- The map sections "Map", "Stamps on the map", "Cards on the map" and the MINE map ("Categories"); only "My Map" is opened (`ui/App.kt:67`, `ui/ProfileScreen.kt:87-89`, `ui/BookKinds.kt:211`).
- The welcome card and its buttons "Load the Niigata catalogue" and "Load a CSV file" (`ui/WelcomeCard.kt`), replaced by the onboarding.
- The Nearby card tile with "Collect" and "Photo" buttons (`ui/NearbyScreen.kt:671-690`), the item page's `NameBlock` (`ui/ItemScreen.kt:217-220`) and the alert distance menu with "Default (%1$s)" (`ui/AlertsSection.kt:317-345`).
- The "Undo" notification after "Done" on an alert, reached only from alerts posted by builds before 0.3.0-beta.6 (`alerts/AlertNotifier.kt:128-144`).
- Removing a category that holds items: the dialog says to "move or delete" its items first, but the app has no way to move an item to another category or to delete an item.

---

## 4. Facilities

### 4.1 Background work

| Part | Kind | What it does | Started by | Source |
|---|---|---|---|---|
| Weekly backup | WorkManager periodic job `auto-backup-weekly`, every 7 days | Writes, checks and prunes a backup in the chosen folder | Turning "Weekly backup" on | `data/AutoBackup.kt:68-81` |
| Backup now | WorkManager one-off job `auto-backup-now` | One backup, as above | Turning weekly backup on, "Back up now" on the Weekly backup page, or an app start when the last backup is over 7 days old | `data/AutoBackup.kt:92-101` |
| Region pack check (0.8.5, #394) | WorkManager periodic job `pack_update_check`, once a day, with a connection | Reads the download list from the pack server and, when a region on the phone has a newer file, posts one notification naming the regions (section 4.2); the same list is told about once | "Automatically check for updates" on (scheduled at each app start while on, cancelled when turned off) | `data/PackUpdateCheck.kt` |
| Update download (0.8.5) | WorkManager one-off job `update_download`, expedited, foreground (data sync) | Downloads and checks the update with a progress notification, then installs it (Install automatically) or posts "ready to install" with Install | "Background downloads" on, and Download or Update | `data/DownloadWorkers.kt` |
| Downloads kept going (0.8.5) | WorkManager one-off job `downloads`, expedited, foreground (data sync) | Keeps Meguri running while region downloads or card pictures run, showing "Downloading Tokyo" and its progress; ends when they are done | "Background downloads" on, and a region or card picture download; regions that waited for Wi-Fi | `data/DownloadWorkers.kt` |
| Update waiting for Wi-Fi (0.8.5) | WorkManager one-off job `update_download`, unmetered network required | The update download above, once on Wi-Fi | "Wait for Wi-Fi" at the mobile data question | `data/DownloadWorkers.kt` |
| Regions waiting for Wi-Fi (0.8.5) | WorkManager one-off job `regions_wifi`, unmetered network required | Puts the regions that waited into the region queue | "Wait for Wi-Fi" at a region's mobile data question | `data/DownloadWorkers.kt` |
| Photo suggestions | WorkManager one-off job `new-photo-hint`, woken by a new gallery picture | Looks at new camera photos and may post a suggestion; re-arms itself each run | "Suggest new photos" on; re-armed at each app start while on | `photo/NewPhotoWatcher.kt:103-122`, `CollectiblesApp.kt:41-42` |
| Background alerts | Play services geofences, events to `GeofenceReceiver` | Alerts near items while the app is closed | "Always" | `alerts/Geofences.kt` |
| Proximity mode | Foreground service of type location (`TripModeService`) | Checks your position every 20 s to 2 min and alerts; ongoing notification | "Travelling", "Start trip", the quick settings tile | `alerts/TripModeService.kt` |
| Quick settings tile | Tile service "Proximity mode", "On" / "Off" | Off: opens the app and starts Proximity mode. On: stops it straight from the tile | You, from the phone's quick settings | `alerts/TripTileService.kt` |
| Boot and update | Broadcast receiver | Registers geofences again; after a reboot, Proximity mode is switched off (Android does not allow it to start from here); after an update it restarts the next time the app is opened | Android | `alerts/Geofences.kt:173-186`, `MainActivity.kt:30-33` |

**At every app start** (`CollectiblesApp.kt:27-48`), in order: install the crash logger; set English as the app language on Android 13+ if none is set; write the start line to the log; make a weekly backup if one is overdue; create the notification channels; register geofences again; schedule the daily region pack check if "Automatically check for updates" is on, or cancel it; read which card pictures are on the phone; re-arm photo suggestions if on. Then, in the background: carry on an unfinished photo relink, copy gallery-only photos into the app and remove unused copies, and refresh the bundled catalogue if it changed.

**Each time the app comes to the front:** Proximity mode is started again if it is on but its service is gone (`MainActivity.kt:30-33`), and the app asks for a fresh position (`ui/App.kt:168-173`).

### 4.2 Notifications

Channels (`alerts/AlertNotifier.kt:30-56`; names as in Settings › Notifications, #228; checked for 0.8.3):

| Channel name | Description | Importance |
|---|---|---|
| "Alerts" | "When you are near something you still need" (0.8.5: "close" before, unlike Settings) | High |
| "Suggestions" | "Photo suggestions after you collect or near something to get" | Default, no badge |
| "Updates" | "A new version of Meguri, and updates to your regions" | Low |
| "Travelling Alerts" | "Shown while Travelling Alerts are on" | Low, no badge |
| "Backups" | "Backups, restores, Add from a backup, and reminders" (0.8.5, #363; the same line as the "Backups" switch in Settings) | Low, no badge |
| "Failed backups" (0.8.5) | "When the weekly backup fails" (「バックアップの失敗」, 「毎週のバックアップに失敗したとき」) | Default: it sounds once |

**Update notification** (0.8.1; `notifyUpdate`, `alerts/AlertNotifier.kt:212-227`). When the daily check finds a newer release (section 2.21.11), it is told about once: "Meguri %1$s is available", with "Update" ("Download" since 0.8.5, see Download notifications below; 0.8.5, #363: the line "Tap to update." went, as the button says it). Tapping the notification opens Meguri on Settings, where the update note sits, in place of the release page in the browser; "Update" opens Meguri the same way and starts the download (`ui/App.kt:285-293`). A skipped version is not told about.

**Download notifications** (0.8.5, Background downloads; `alerts/DownloadNotifier.kt`). With "Background downloads" on, the update notification's button "Download" downloads with Meguri closed (off, it opens the update page and starts the download there; tapping the notification opens the page either way). Progress goes on a new quiet channel "Downloads" ("Update and region download progress"): "Downloading Meguri %1$s", "%1$s of %2$s MB" over a bar, with "Cancel", then "Checking the download…". When it is ready, the Updates notification comes back as "Meguri %1$s is ready to install", "Downloaded and checked", with "Install" (Android's installer). With Install automatically on: "Installing Meguri %1$s…", and on failure "Couldn't install the update" with "Install". Region downloads: "Downloading Tokyo", "45%, 2 more waiting", with "Cancel" (empties the queue); card pictures: "Downloading card pictures", "20 of 80". "Checking the download…" and "Installing Meguri %1$s…" have a moving bar. A failed update download: "Couldn't download Meguri %1$s", "Retry continues where it stopped" (or the check's sentence), with "Retry" (none for an update signed unlike the app), on the Downloads channel, id of its own. A failed region download in the background: "Couldn't download %1$s" (the region, or several as "Niigata, Aichi"), "Retry continues where it stopped", with "Retry", which queues those regions again; Downloads channel, id of its own; the tap opens Catalogue. "Download" tapped on mobile data with Meguri closed: "Download on mobile data?", "Meguri %1$s, %2$s MB", with "Download" and "Wait for Wi-Fi". After an automatic install with no tap: "Meguri updated to %1$s", "Tap to see what's new".


**Backup notices** (0.8.5, #363; rules in `alerts/BackupNotices.kt`, times kept by `data/BackupReminder.kt`). The reminder goes on the Backups channel, so it is quiet (low importance); the failure notice has its own channel, "Failed backups" (default importance), so it sounds once (Poco check, 2027-01-02). Both follow the "Backups" switch in Settings › Notifications and the phone's notification permission, and open Settings at Data & Backup on a tap (`MainActivity.pageIntent`, `AppRequest.OpenPage`).
- Weekly backup failed: after a run that lost its folder or file at once, or after the last of three tries that failed. Title "Weekly backup", text one sentence: for a folder, "Failed: choose a new folder." (「失敗：保存先を選び直してください。」), short enough for one line on a collapsed card; otherwise the Weekly backup row's own state line (the server's "Last weekly backup failed: wrong user name or password." and the others) (`BackupNotices.noticeText`). Once per failing spell: a backup that works clears it and takes the notification away, and so does turning the weekly backup off. A backup kept because the new one had far fewer finds is not a failure and posts nothing.
- Reminder: checked once a day by a background job, the weekly backup on or not. After `BackupNotices.REMIND_AFTER_DAYS` (14, an assumed value) days without a successful backup (the weekly backup, or "Back up now" in Data & Backup), counted from the first check on the phone when there has never been one: "No backup for %1$d days" (「%1$d日間バックアップしていません」), or "No backup yet" (「まだバックアップしていません」), then "Back up now, or turn on Weekly backup." (「今すぐバックアップするか、毎週のバックアップをオンにしてください。」); with the weekly backup on but failing, its state line instead. At most once every 14 days; never while the weekly backup is on and working; not before anything is collected.

**Stacked Nearby alerts** (0.8.5, #363, option B, owner 2026-12-31; `alerts/NearbyStack.kt`). Nearby alerts, and the "Collected" notification that takes an alert's place, stack under one summary on the Alerts channel: "%d places nearby" ("1 place nearby"; 「近くに%dか所」). One alert shows alone; the summary comes with the second. It stays while one alert is left, as a summary going takes its alerts with it, and goes with the last. The summary is silent, so each new alert sounds once, and a tap on it opens Nearby (`MainActivity.pageIntent`, `AppRequest.OpenPage`). Its count follows alerts posted, dismissed, collected, opened or swiped away. "Get off at …", "You are at …" after two minutes at a station (it takes the station's alert out of the stack), Travelling Alerts, photo suggestions, updates and the Backups notifications stay on their own.

**Region pack update notification** (0.8.5, #394; `notifyPackUpdates`, `data/PackUpdateCheck.kt`). Once a day while "Automatically check for updates" is on, Meguri reads the download list from the same server the region downloads come from. When a region with a download on the phone has a newer file (cards and stamps or its map), one notification names those regions in the list's order: "Catalogue updates: Saitama, Tokyo" (Japanese "カタログの更新：埼玉県、東京都"), "Tap to update them in Catalogue." Tapping it opens Settings › Catalogue, also when Settings is already open on another page; "Update all" is there. A region that came with the app and was never downloaded is not named. Each list is told about once (its date and every file's checksum), so a region left for later is not told about again until a newer list. With the switch off it never asks; with Updates notifications off (in Settings › Notifications or the phone) it does not ask either.

Each notification is in section 5.2. Nothing is posted while notifications are off for the app (`alerts/AlertNotifier.kt:46-47`).

### 4.3 Permissions

From `app/src/main/AndroidManifest.xml:7-27`.

| Permission | Asked when | Used for |
|---|---|---|
| Internet, network state | Never (granted at install) | Map tiles, place search, card pictures, short links |
| Precise and approximate location | "Next" in the onboarding; each app start while a catalogue is loaded and location is not yet allowed (`ui/App.kt:164-167`); "Allow location" on Nearby; "Travelling" and "Always"; "Start trip"; the quick settings tile | Distances, the position of each find, alerts. Approximate works too |
| Notifications (Android 13+) | "Next" in the onboarding; "Travelling", "Always", "Start trip"; "Suggest new photos" | Alerts, Proximity mode, photo suggestions |
| Location all the time | "Always", through the "Allow location all the time?" dialog and Android's own page | Geofence alerts while the app is closed |
| Foreground service (location) | Never (granted at install) | Proximity mode |
| Start at boot | Never (granted at install) | Registering geofences again |
| Photos (Android 13+) or storage (Android 10 to 12) | Restoring a backup with photos; "Find my photos again"; "Allow" on the share page; "Suggest new photos" | Finding photos again after a restore, reading where shared photos were taken, seeing new camera photos |
| Photo locations | "Allow" on the share page; "Suggest new photos" | Reading the position in gallery photos |

The app never asks for the camera or for phone calls: photos go through the phone's own camera app, and "Call" opens the dialler with the number filled in.

Not confirmed from code: the onboarding says of photos "Nothing to allow", which holds for taking and picking photos but not for the four photo uses above.

### 4.4 Data and storage

All of the following is on the phone. Android's cloud backup and device-to-device transfer exclude every part of it (`app/src/main/res/xml/data_extraction_rules.xml`).

| What | Where | Notes |
|---|---|---|
| Database | `collectibles.db` (app database folder) | Room, schema version 4; tables `item`, `acquisition` (finds), `photo`, `line`, `line_station`, `collection_type`. Schema changes always come with a migration; there is no destructive fallback (`data/CollectiblesDb.kt:15-64`) |
| Meguri's photo copies | `files/photos/<photo id>.webp` | Section 3.2 |
| Card pictures | `files/cards/<code>.jpg` | Never in backups |
| Offline map pack | `files/map/region.pmtiles` | Copied from the app once per version |
| Log | `files/logs/app.log`, `app.1.log`, `app.2.log` | Section 4.7 |
| Scan and stamp pictures | Cache folder `scans/` | Upright scans, trimmed cards and saved stamps before they are copied in. Not confirmed from code that these are ever cleaned up, other than by Android clearing the cache |
| Trip report files | Cache folder `shared/` | Shared through the app's file provider |
| Backup snapshot | `no_backup/export-<id>.db` | Temporary, deleted after each backup |
| Debug pictures (dev build only) | App's external files, `scan-debug/` and `stamp-debug/` | What the scanner returned and read, for tuning (`ui/ScanCard.kt:216-223`, `ui/NotebookScreen.kt:121-126`) |
| Camera originals | Gallery, `DCIM/CollectiblesTracker/` | Yours; never deleted by the app |
| Safety copies before a restore | Downloads, `meguri-pre-restore-*.zip` | |
| Backups, weekly backups, exported logs | Where you choose | |
| Settings | App preferences files `alerts`, `trip`, `backup`, `catalogue`, `look`, `dev_mode`, `whats_new`, `tips`, `onboarding`, `location` | Section 5.1 and 5.4 |
| App language | Android's per-app language setting | Android 13+ |

### 4.5 Google Play services

- **Japanese text reader** (ML Kit) for "Scan": runs on the phone through Play services; "Scan" itself uses the phone's own camera.
- **Japanese text reader** (ML Kit) for card codes and stamp names: downloaded once through Play services, asked for ahead of the first scan; until it is there, "The card reader is still downloading (once, through Google Play services). Try again in a minute."
- **Geofencing** for "Always". Needs Google Location Accuracy on; without it the status line says so (`alerts/Geofences.kt:112-116`, `ui/AlertsSection.kt:176`).
- Everything else, including Proximity mode and finding your position, uses Android's own location service and works without Play services (`location/LocationSource.kt:23-26`).

### 4.6 Online services

The app works offline inside the offline pack's area. It goes online only for the features below (requests from the app carry the User-Agent "Meguri/0.3 (personal collecting app for Android)").

| Service | When | What is sent | Source |
|---|---|---|---|
| OpenFreeMap | A map opened outside the offline pack's area | Map style and tile requests for the area you look at | `ui/MeguriMap.kt:482-483` |
| Nominatim (OpenStreetMap) | "Search for the place" on the Add form; "Search" in Edit Details; a link with a place name and no position ("Read" in Edit Details, "Read" on Trip); stops for a car part ("Stops by car") and the places of a driving link; a custom spot from "From your photos" | The text, the app's language, and, when your position is known, a box of half a degree round it so nearby places come first | `data/PlaceLookup.kt:30-45`, `ui/MainViewModel.kt:270-277`, `ui/MainViewModel.kt:344-346` |
| Eki kara Manhole | "Card pictures" on Catalogue | Each card code | `photo/CardPictures.kt:85`, `photo/CardPictures.kt:107-128` |
| Google short links (`maps.app.goo.gl`, `goo.gl`) | A short link in "Read" (Edit details) or "Read link" (Trip) | The link; the app follows its redirects (up to six) to read the long link | `data/MapsLink.kt:117-132` |
| FOSSGIS car router (`routing.openstreetmap.de`) | A car part on Trip, when its stops change (0.8.3) | The stops' positions | `data/RoadRouter.kt:13-49` |
| GitHub | "Check for updates", the daily check, and "Update" (0.8.2) | Asks for the latest release; "Update" downloads that release's app file | `data/UpdateCheck.kt` |
| Google Play services | Scanner, text reader download, geofencing | Handled by Play services on the phone | Section 4.5 |
| Google Maps | "Directions", "Map" on a find, the link in a shared trip | Opens the maps app or browser with the place name and town, or a position; the app itself sends nothing | `ui/Directions.kt:29-38` |

The Privacy page (section 2.21.14) now lists place search for adding and editing, Google Maps links and car trip stops, and the area round your position sent with a search (0.8.3).

### 4.7 Crash and log handling

(`debug/FileLog.kt`, `debug/LogModule.kt`, `debug/CrashLogger.kt`)
- One plain-text log in the app's private files: `app.log`, rotated at 512 KB to `app.1.log` and `app.2.log` (three files kept).
- Each line: date and time to the millisecond, a level letter (D detailed, I information, W warning, E error, F crash), a tag, the message, and a stack trace for errors.
- A crash is written as an F line with its stack trace before Android's own crash dialog shows and the app ends.
- A detailed line never crashes the app, even on a full disk.
- The log stays on the phone. It leaves only when you use "Export logs".

### 4.8 Languages

- English and Japanese (`app/src/main/res/xml/locales_config.xml`). Every English string has a Japanese one; only the app name "Meguri" is the same in both.
- Some text is written in code: What's new (both languages, `ui/WhatsNew.kt`), the station note (both languages, `ui/Format.kt:136-137`), and the Logs snackbars "Logs saved" and "Couldn't save the logs" (English only, `debug/LogsViewModel.kt:53`).
- What changes with the language: names (Japanese, or romaji with the Japanese name as a second line on the item page), prefecture names, map labels, the separator (", " since 0.8.2, "・" in Japanese; " · " and then " | " before), dates ("9 Nov 2026" in English whatever the phone's region, since 0.8.2, or the phone's own medium date such as "2026/11/09"; `Dates.day` in `ui/Dates.kt:38-40`), and alert and notification names.
- On Android 13 and later the language is set in the app; on Android 10 to 12 the app follows the phone.

### 4.9 Accessibility

From the code:
- Controls are at least 48 dp tall, including chips, text buttons and rows (for example `ui/Theme.kt:120-140`).
- Icon-only buttons have screen-reader labels ("Back", "Clear search", "Sort", "Tile size", "Menu", "Edit details", "Swap start and end", "View full screen", "Close", "Directions", "Collect").
- "Collect" and "Photo" buttons that sit beside a name are read with it: "Collect %1$s", "Photo of %1$s" (`ui/Format.kt:117-119`).
- Rows and stamp book slots announce their state, "Collected" or "Not collected" (`state_collected`, `state_to_get`; `ui/BookScreen.kt:374`).
- Whole rows act as one switch or checkbox and are read with their words (`ui/MoreScreen.kt:746-762`, `ui/AlertsSection.kt:498-516`).
- Colour swatches are read as "Colour 1" to "Colour 6" and act as radio buttons; icons are read by their meaning (`ui/CustomTypes.kt:191-218`).
- Photo squares are read as "Photo: %1$s. Tap to change or remove." or "Add: %1$s".
- Large text: tile cells and list columns widen or drop to two columns; seal text stays the seal's size; names break between words; numbers use tabular figures (`ui/NearbyScreen.kt:366-369`, `ui/BookScreen.kt:328-329`, `ui/Marks.kt:139-141`).
- Colours were picked for contrast; outlined buttons and chips use a stronger border than Material's default (`ui/Theme.kt:120-176`).
- The alert distance slider is kept out of the back-swipe edge (`ui/AlertsSection.kt:412-413`).

Not confirmed from code: map pins have no screen-reader access of their own; the same items are reachable through the Nearby grid and search.

---

## 5. Reference tables

### 5.1 Settings

| Setting | Where | Default | Stored as |
|---|---|---|---|
| Theme | Appearance | "Phone" | `look`: `theme` (`PHONE`, `LIGHT`, `DARK`) |
| Colours | Appearance (Android 12+) | "Meguri" | `look`: `device_colours` = false |
| Language | Appearance | English (Android 13+, first start) | Android per-app language |
| One-handed mode | Appearance (tablets) | Off | `look`: `one_handed` = false |
| Alert type: Always | Alerts | Off | `alerts`: `geofence_on` = false |
| Alert type: Travelling (Proximity mode) | Alerts, Trip, quick settings tile | Off | `alerts`: `trip_until` (end time; 0 = off) |
| Default alert distance | Alerts | 500 m | `alerts`: `radius_m` |
| A category's own distance | Alerts | Station stamps 200 m; others the default | `alerts`: `radius_<TYPE>` (-1 = use the default) |
| Alert categories | Alert categories | All six on | `alerts`: `types` (with the marker `_kinds_v2`) |
| Bedtime mode | Alerts | On (22:00 to 07:00, fixed) | `alerts`: `quiet_on` |
| Alert cooldown | Not changeable | 12 hours per item | `alerts`: `cool:<item id>` (time of last alert) |
| Suggest new photos | Data & backup | Off | `alerts`: `photo_hints`, with `photo_hints_seen` (seconds) |
| Weekly backup | Data & backup, Weekly backup | Off | `backup`: `auto_folder` (folder address) |
| Include photos | Weekly backup (also used by "Back up now") | On | `backup`: `auto_photos` |
| Keep | Weekly backup | "Last 4" | `backup`: `auto_keep` (2, 4 or 8) |
| Developer mode | About | Off (always on in the dev build) | `dev_mode`: `on` |
| Regions chosen | Onboarding | None until chosen | `catalogue`: `regions` |
| Today's trip | Trip | None | `trip`: `from`, `to`, `local_only`, `get_off`, `stations`, `until` |
| Nearby tab, filter, order | Nearby | "Stamps", "All", "Nearest" | Not saved: kept while the app runs (`ui/NearbyScreen.kt`) |
| Tile size | Nearby | Size 3 of 4 (four per row) | Saved (`ui/NearbyScreen.kt`, NearbyPrefs) |
| Category colours, icons, "Note what I paid" | Categories | Per category | Database table `collection_type` |

### 5.2 Notifications

| Notification | Channel | Title | Text | Buttons | Tap |
|---|---|---|---|---|---|
| Alert | "Alerts" | The item's name | "%1$s, %2$s away" (category, distance) or "%1$s, you are here"; expanded, also the place and hours | "Collect" (logs a find, opens the item page), "Dismiss" | Opens the item page |
| Photo suggestion | "Suggestions" | "Photo near %1$s" | "%1$s, %2$s from where it was taken" | "Attach", "Pick another" ("From your photos" with the photo, section 2.8) | |
| Travelling Alerts (ongoing) | "Travelling Alerts" (silent) | "Travelling Alerts on until %1$s", or "%1$s → %2$s until %3$s" with a route | "Looking for collectibles nearby", or lines "Get off next: %1$s, %2$s" (a station) or "Next stop: %1$s, %2$s" (a road stop on a drive, 0.8.3), then "Nearest: %1$s, %2$s", with "%1$s, quiet until %2$s" in quiet hours | "Stop" | Opens the app |
| Get off or stop (0.8.3 wording) | "Alerts" | "Get off at %1$s" (a station; 「%1$sで降りる」 since 0.8.5, 「%1$sで降車」 before) or "Stop at %1$s" (a road stop) | "%1$s to go" | none | Opens the station's page, or the app for a road stop |
| Ask to collect (0.8.4) | "Alerts" | "You are at %1$s" | "Available to collect: %1$s" ("Ekitag", "Stamp" or "Ekitag & Stamp") | "Collect" (opens the station's page), "Dismiss" | Opens the station's page |
| Update | "Updates" | "Meguri %1$s is available" | none (0.8.5) | "Update" (starts the download) | Opens Settings at the update note |
| Backup, restore, Add from a backup, photo file (while it runs past 3 s, then its result) | "Backups" | "Back up now", "Restore from a backup", "Add from a backup" or "Add photos from a file"; at the end "Backup finished" and the others | progress, then the counts | none | Opens Data & Backup (0.8.5; Nearby before) |
| Weekly backup failed (0.8.5) | "Failed backups" (sounds once) | "Weekly backup" | "Failed: choose a new folder.", or the server's state line | none | Opens Data & Backup |
| Backup reminder (0.8.5) | "Backups" | "No backup for %1$d days" or "No backup yet" | "Back up now, or turn on Weekly backup." | none | Opens Data & Backup |
| Region pack updates (0.8.5) | "Updates" | "Catalogue updates: %1$s" (the regions) | "Tap to update them in Catalogue." | none | Opens Settings › Catalogue |
| Collected (old alerts only) | "Alerts" (silent, 30 s) | "Collected %1$s" | none | "Undo" | none |
| Nearby alerts summary (0.8.5, #363) | "Alerts" (silent) | "%d places nearby" / 「近くに%dか所」, over two or more stacked alerts | none | none | Opens Nearby |

Sources: `alerts/AlertNotifier.kt:71-171`, `alerts/TripModeService.kt:102-137`. Opening the app for an item clears that item's alert (`ui/App.kt:180-192`).

The quick settings tile is labelled "Travelling Alerts", with "On" or "Off" under it on Android 10 and later (`alerts/TripTileService.kt:17-24`). Turning it on opens the app and starts Travelling Alerts, asking for location and notifications if needed; if they are refused, the app opens Settings (`ui/App.kt:177-187`).

### 5.3 Routes

From `ui/App.kt:62-78` and `ui/App.kt:276-353`.

| Route | Page | Opened from |
|---|---|---|
| `nearby` | Nearby (start page; onboarding inside) | Bottom bar; + then "Search" |
| `book` | My book | Bottom bar; "Go to My book" |
| `more` | Settings and all its sub-pages | My book menu "Settings"; a refused tile start |
| `item/{id}` | Item page | Tiles, lists, search, pins, alerts, scans, Add |
| `line/{id}` (`_other` for stations on no line) | Line stamp book | Category page for station stamps |
| `map/{section}` (`ALL`, `STAMPS`, `CARDS`, `MINE`, `COLLECTED`) | Map; only `COLLECTED` ("My Map") is opened | My book's My Map square and category page maps |
| `kind/{key}` (a category name, or `custom:<id>`) | Category page | My book tiles |
| `group/{kind}/{group}` (`p:<prefecture>`, or the category key) | Collection page | Category page tiles |
| `share` | Adding shared photos | Sharing to Meguri; "Pick by hand"; photo suggestions |
| `logs` | Logs | My book menu "Logs"; Help and about |
| `stamps` | "Stamps on this page" | A scanned notebook page |
| `stamps-match` | "Which station?" | "Next" on `stamps` |
| `new` | "New item" | + then "Add"; "Not in Meguri? Add it" |
| `bulk-add` | Bulk add | "Bulk add" on + then "Add"; "Add manually" on the welcome screen |
| `trip` | Trip | My book menu "Trip" |
| `trip-report` | Trip report | Trip; Timeline day headers |
| `timeline` | Timeline | The Timeline square on My book |
| `trip-check` | Already went | Trip |

Settings sub-pages (states of `more`, `ui/MoreScreen.kt:666-680`): `look`, `alerts`, `alert_categories`, `data`, `weekly`, `photos`, `collections`, `catalogue`, `installed`, `help`, `about`, `sources`, `art`, `licences`, `privacy`.

The app is also opened by intents carrying an item to open, an item to collect (with the alert's position), "start trip", a photo to attach to an item, or a photo to share (`MainActivity.kt:40-70`, `ui/AppRequest.kt`).

### 5.4 Other stored flags

| Preferences file: key | Meaning |
|---|---|
| `backup`: `auto_last_ms`, `auto_last_finds`, `auto_failed` | Last weekly backup time, its find count, whether the last one failed |
| `backup`: `relink_pending` | Restored photos still need finding in the gallery |
| `catalogue`: `bundled_sha`, `bundled_lines`, `region_counts`, `region_counts_sha` | Which bundled catalogue was loaded, its lines, and the onboarding's counts |
| `alerts`: `geofence_error` | Last geofence registration error (0 when it worked) |
| `whats_new`: `seen_version_code` | Last version whose notes were seen |
| `tips`: `sort`, `code_tutorial_seen` | The sort tip and the code tutorial have been seen |
| `onboarding`: `has_catalogue` | A catalogue has been loaded once (no first-open splash) |
| `location`: `blocked` | Android has stopped asking for location, so "Allow location in Settings" shows |

