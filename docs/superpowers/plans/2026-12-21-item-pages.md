# Item Pages Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Owner's build method (spec, 2026-12-22): one agent per task, a reviewer after each.

## For the owner: what each part changes in the app

1. Data and hours (Phases 1 and 2): editing an item gains a "Where in the building" field; hours that say "check with the place" now show the week's open days and a Call button.
2. Reports (Phase 3): "Report" on a page opens a short form inside Meguri that ends in a ready email; no more GitHub pages in the browser.
3. One page for everything (Phase 4): every place and collectible opens the same page, with its picture and a box of key facts at the top, tabs (Info, then for a station "Stamps and Ekitags", then Photos), always opening on Info, and a fixed bar at the bottom (Call, Report, Collect; after collecting: Share, Add photo, Report).
4. The tabs (Phase 5): Info shows open now and the week, the way there with Directions, where to ask with a Japanese sentence to show the staff, and a station's lines as coloured labels; the middle tab is one grid with kind filters; every photo carries a label you can change.
5. Where the box leads (Phases 6 and 7): tapping the city, a line or a kind icon opens that list; roadside stations lose "Michi-no-Eki" in their names; card pages list the details read off your card, front and back.
6. Manhole cards and sharing (Phases 8 and 9): a cover strip under the top box (Seen once you add a Cover photo; a tap opens a short sheet with the cover and Directions), a hand-out status tag, nearby cards, and Share a collected item as a picture.

## Owner to confirm (open questions, each with the answer the plan builds until told otherwise)

1. Series badge on a manhole card's box: on the tag line, as Round 5 draws it? Default: yes. (Task 4.3)
2. Goshuin price: what you paid on your latest visit, or a listed price per goshuin (needs new data)? Default: what you paid. (Tasks 4.3, 5.4)
3. Directions: keep searching Google Maps by the place's name, or route to the stored map position? Default: by name, as today. (Task 5.2)
4. A sentence to show staff for dam, place and ferry cards: which words? Default: none until given (proposal: ダムカードをください; for place cards the card's name + をください). (Task 5.3)
5. "Where in the building" with nothing known: show "(to add)" with the pencil, or hide the line? Default: show "(to add)". (Task 5.3)
6. Line colours: take the official colours from OpenStreetMap's line data into the region packs? Default: yes, neutral where none is given. (Tasks 1.2, 5.5, 9.3)
7. "Nothing to collect on this line here": where should that knowledge come from? Default: no source, so no line is greyed. (Tasks 5.5, 6.3)
8. Default photo labels for places other than stations and card places? Default: that kind's own photo slots, in order. (Task 5.7)
9. A kind icon opens its list with the Collected / All choice My Book already uses (#301, "one choice of two"); is a third "Not collected" choice wanted there? Default: no, Collected / All only. (Task 6.2)
10. Manhole card "theme" (Round 5 drew "Bridges"): add it to the catalogue data? Default: the row is left out until there is data. (Task 7.2)
11. What do "card number" and "lot" mean? Default: no help text in the app until confirmed. (Task 7.2)
12. A value read off your card that differs from the catalogue: show both, or replace? Default: show both, your read on top. (Task 7.2)

**Goal:** One page layout for every collectible and every place (stations, roadside stations, stamps, Ekitags, goshuin, cards, Spots, the person's own categories): a top picture placed by its shape with a box of standard facts beside or under it, a slim cover strip on manhole cards, two or three tabs (Info / the place's collectibles / Photos), a fixed bottom bar, plus the data, hours reading, in-app reports, card reading, Manhole GO items and picture sharing they need (target 0.8.5). The Add photos rework this plan once carried shipped in 0.8.4 (#390).

**Architecture:** Nine live phases (Phase 10 shipped in 0.8.4), one issue and one PR each, each shipping on its own. Data first (schema v12), then the hours reader and the report form (both usable on today's page), then the new page frame as pure rules (`ui/ItemPage.kt`, `ui/ItemBox.kt`) driving one Compose page that replaces `PlaceScreen`'s hero, header, chips/tiles and the `ThingSheet` bottom sheet, then the tabs' contents, the links out of the box, card reading into `item_detail`, the Manhole GO items, sharing and the building-spot research. Every rule that decides something lives in a pure Kotlin function with a JVM unit test; Compose code only arranges what those functions return.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room (schema export in `app/schemas`), Hilt, ML Kit Japanese text recognition, JUnit 4 unit tests under `app/src/test/java/io/github/thisisartman/collectibles/`, Python 3 pack tools under `tools/`.

**Spec:** `docs/superpowers/specs/2026-12-21-item-pages-design.md` (branch `experimental/docs/item_pages_design`), all sections including "Owner's later decisions" (rounds 1 to 5, Add photos, photo editor). Mockups: `Documents/Claude/Projects/Personal/Side Quests/Collectibles Tracker/Design/Item pages rounds 2026-12-22/Round 1` … `Round 5` (Round 5 Pages.png and Round 5 Cover ABC.png are the latest drawings; their notes explain Directions, mapcode, Last confirmed, Ask at, card number and lot).

**Which spec lines win:** where the spec contradicts itself, the later decision wins. "Tabs" (rounds 2 and 2b: Info / collectibles / Photos) and "Visit part" (no numbering) supersede the Hand-out / Card / Yours tabs and the numbered visit plan in "Card page layout" and "One layout for every collectible". "One layout for every collectible" supersedes "Families", "Order" and the stamp family. The Round 5 cover decision (option C, a strip on every tab) supersedes "Move it up … designer to decide" and the Round 5 Pages drawing, which still shows option A. "Seen set by a Cover photo" supersedes the Manhole GO "Seen on site" mark.

**Code base:** paths, names and line numbers were re-read on `testing` after 0.8.4 (v0.8.4 = 3e7191dd, docs up to a33825a8): schema v11, collectible groups, a stamp per operator and an Ekitag per line on station pages (#387), auto-crop and recut (#385, #386), My Book group pages and place search (#388), Circle/Square/Free editor (#389) and the Add photos rework with Already added (#390) are all in. Building starts from `testing`. Paths are relative to `app/src/main/java/io/github/thisisartman/collectibles/` unless they start with `app/`, `docs/` or `tools/`.

## Changes from the previous version (2026-12-30, after 0.8.4)

- **Base moved** from `experimental/release/round5` at 692a59a5 to `testing` (0.8.4); phase branches come off `testing`. Schema confirmed: `testing` is v11 (`CollectiblesDb.VERSION = 11`, newest export `11.json`), so the plan's v12 stands.
- **Cut:** Phase 10 (Add photos and the photo editor): #390 shipped the groups by outcome (`AddPhotos.Outcome` NEEDS_YOU / NEW / ADDS / ALREADY), pinned group headers, no row ticks, the result list after Add (`AddedList`), "Already added" with "Add anyway", and stamp names only from a clear read; #389 shipped Circle, Square and Free, guarded by `EditFrameTest` / `EditShapeTest`. Its owner question (row wording) is gone.
- **Shrunk:** Task 5.5 (`ui/StationLineLabel.kt` and `hereLines` already name each station's lines and each Ekitag's line; left: colour and the three states); Task 5.6 (`stationSquares(...).collectibles` already holds one square per collectible, a stamp per operator and an Ekitag per line; left: the filter row and moving the tile actions); Task 6.2 (reuses My Book's Collected / All choice, `CollectedFilter`, instead of a new three-way filter); Task 4.4 (Add photos results and alerts already call `nav.openItem`, so re-pointing it gives them the new page and Back with no extra work).
- **Fixed stale references (13):** `AutoCover.makesCover` line 57; `WideRoutes` line 289 and `sheetOf` line 316; `setPhotoKind` line 494; `hereLines`/`lineLabel` lines 283–288; `DateDialog` `ui/AddPhotosScreen.kt:609`; `recutPhoto` line 1014 (beside `recutPhotos` at 974); lines through a station ordered as `hereLines` gives them (a `Line` has no `seq`; `seq` is a station's place on a line); Task 1.1's exhaustive-`when` list re-read on testing (adds `data/PhotoSuggest.kt` and `ui/AddPhotosScreen.kt`); `AutoCover` note (museum stamps take no display picture today, ferry stamps will); base branch and phase branches; the owner list (decided points removed); Task 6.5's search rows (place rows in search are prefectures, cities and stations, unaffected).
- **Owner answers kept** (spec, 2026-12-26): every page opens on Info; a station's middle tab is "Stamps and Ekitags"; official line colours where available, else neutral; the cover strip opens a short sheet about one square tall (cover photo or the generic cover icon, the cover's place, Directions), never the Photos tab; every place is `APlace` with three tabs; Sign is a label only; "Already added" (shipped).
- **Owner to confirm** points now sit in one list at the top.

## Changes from the version before (2026-12-21)

- **Base moved** from `experimental/feature/auto_crop` at 8be5af9 to `experimental/release/round5` at 692a59a5; every file reference and line number re-read there; phase branches come off round5.
- **Dropped:** the stamp family and card family (`PageFamily`, `blocks()`, the three block orders, old Task 4.1); the numbered visit plan; the Hand-out / Card / Yours tabs; "Seen on site" switch, the `cover_seen_at` column and `setCoverSeen` (Seen now comes from a photo labelled Cover); `ItemPageChoices.SINGLE_SIDED_CARD_FULL_WIDTH` (the top-by-shape rule replaces it); the Card details placeholder list.
- **Rewritten:** Task 1.1 (adds a Sign label role and the full exhaustive-`when` list on round5); Task 1.2 (four item columns instead of five, plus `photo.label` and `line.colour`); Task 1.3 (backup carries the new columns); Task 2.1 (the open block gains the week row); old Task 4.2 split into the new Phase 4 and Phase 5; Task 5.2 (Card details as one packed block, two to a row); Task 6.1 (cover strip in place of the cover row; series as icons in the box); Task 7.1 (Share sits in the bottom bar).
- **Added:** page frame and route (4.1 to 4.4: tabs, top by shape, box with fact lines and icon-only type marks with counts, cover strip slot, bottom bar, full page in place of the bottom sheet); Info tab blocks (5.1 Open with week row and Call, 5.2 Way there with Last confirmed, Maps, Directions, mapcode, 5.3 Ask at with a Japanese sentence and Show staff, 5.4 goshuin price wording); station Info (5.5 coloured line labels, three states); Collectibles tab (5.6 filters with counts above one grid); Photos tab (5.7 gradient label strip, Label sheet, per-place-kind defaults); links out of the box (Phase 6: address opens Google Maps, city page, type-mark lists, line page states, roadside names without Michi-no-Eki); Add photos rework (Phase 10, 0.8.4); a regression check for the photo editor (10.3).
- **Owner to confirm** points were collected at the end (now at the top); each is also marked where it bites.

## Global Constraints

- Both locales for every string: `app/src/main/res/values/strings.xml` and `app/src/main/res/values-ja/strings.xml`, added in the same commit; escape apostrophes in `strings.xml`.
- Wording plain and short, in Meguri's own words; never "chip", "get", "got", "have" or "things" in UI text. Type marks, filters and labels are called by what they are ("Station stamp", "filter", "label").
- Offline: nothing is fetched when a page is viewed. Everything shown comes from region packs, bundled data or the person's own data. Opening Google Maps (address, Directions) hands off to another app; nothing is read back.
- Back returns to where you came from, everywhere (spec, Add photos round 1): a page opened from a box fact, a type mark, a grid square, a line label or an Add photos result returns there on Back, with its scroll and tab kept.
- Existing data is kept: migrations only add (no NOT NULL, no DEFAULT on added columns, nothing dropped); backup/restore, Add from a backup, and CSV export/import carry every new field.
- Phones and tablets: every block works on the phone page and in the wide layout (`ui/WideLayout.kt`, `ui/WidePages.kt`; `PlaceScreen(inSheet = true)` today).
- Each PR adds its own lines under `CHANGELOG.md` `## [Unreleased]` (`### New` / `### Improved` / `### Fixed`) and updates `docs/APP_GUIDE.md`.
- Tests run inside the shared build lock, one Gradle run at a time. Command, written once here and called **RUN TESTS `<filter>`** in the tasks (run from the repo root):
  `python -c "import sys,subprocess;sys.path.insert(0,r'C:/Users/info_ithrue.com/.claude/jobs/61d24de6/tmp');from buildlock import BuildLock;l=BuildLock('item-pages');l.__enter__();r=subprocess.call(['gradlew.bat','-Dorg.gradle.jvmargs=-Xmx2g','--max-workers=1',':app:testDebugUnitTest','--tests',sys.argv[1]]);l.__exit__();sys.exit(r)" "<filter>"`
  Before each PR, run the same with filter `*` and `assembleDebug` added, and read the result.
- Commits: plain messages, no Claude attribution and no Co-Authored-By lines. Never force-push; never push to `testing` or `main`. One branch per phase from `testing` (`experimental/feature/item_pages_<n>_<name>`), one PR per phase, each linked to its issue; the owner's yes and every check passed before a merge.
- Points marked **Owner to confirm** (list at the top) are built to the default answer named there and in the task, with the choice kept in one named constant or function so a later answer flips it in one place.

## Review Focus

1. **An older backup restores.** A v11 backup (no `item_detail` table, no new item, photo or line columns) restores and merges with every item, find and photo, and the new fields empty. Test in Task 1.3.
2. **A catalogue reload keeps what is the person's.** Reloading a pack keeps a `building_spot` the person typed, every `item_detail` row from a card read and every photo label; a pack's hand-out status clears when the pack no longer says it. Test in Task 1.2.
3. **Hours that cannot be read.** Hours text the reader can't parse still shows as written with no week row, and Call shows whenever there is a phone number; with neither hours nor phone, the Open block hides. Test in Task 2.1.
4. **A report with gaps or odd text.** An item with no code, place or address, and a note with commas, quotes and line breaks, still gives one valid subject line and a body with every field labelled. Test in Task 3.1.
5. **The top and the box for every kind.** Each kind (station, roadside station, station stamp, Ekitag, goshuin, manhole card, dam card, place card, Spot, custom) gets the right tabs, top layout and box lines; a box line with nothing to show is left out; counts on the type marks match the Collectibles grid. Tests in Tasks 4.1 to 4.3 and 5.6.
6. **Noisy or repeated card reads.** An empty or noisy read writes no detail rows; reading the same card again replaces that card's earlier read rows and never touches catalogue rows. Tests in Tasks 7.1 and 7.2.

---

## Phase 1: Data model and migration (schema v12)

Issue: "Item pages, part 1: new kinds, card backs and the fields the pages need".

### Task 1.1: Two new kinds, the Back and Sign photo kinds

**Files:**
- Modify: `data/Entities.kt` (enum `ItemType` line 13, `object PhotoKind` line 40, `AutoCover.makesCover` line 57)
- Modify: `data/CollectibleGroups.kt` (`CollectibleGroups.of(type)` line 21)
- Modify: `ui/FindPhotos.kt` (`photoKinds` line 75, `kindLabel` line 105, `sameKind`)
- Modify: `ui/ThingDetails.kt` (`placeLabel` line 199, `Facts` hours label `when`)
- Modify: `ui/Places.kt` (`kindOf` line 170: PLACE_CARD alone is a place of kind OTHER, FERRY_STAMP is OTHER until a ferry place kind is asked for)
- Modify: every other exhaustive `when` over `ItemType` that the compiler flags (list re-read on testing; the compiler's list is final: `alerts/AlertNotifier.kt`, `alerts/AlertSettings.kt`, `data/PhotoBundle.kt`, `data/PhotoSuggest.kt`, `data/StampRoute.kt`, `ui/AddPhotosScreen.kt`, `ui/AlertsSection.kt`, `ui/BookKinds.kt`, `ui/BookScreen.kt`, `ui/CollectionCheck.kt`, `ui/CollectionDeck.kt`, `ui/CustomTypes.kt`, `ui/Format.kt`, `ui/ItemEdit.kt`, `ui/MainViewModel.kt`, `ui/MapScreen.kt`, `ui/Marks.kt`, `ui/NewItemScreen.kt`, `ui/NotebookScreen.kt`, `ui/QuickCollect.kt`, `ui/Theme.kt`, `ui/TripReportScreen.kt`, `ui/CategoryPill.kt` (`PickerMark`), `data/AddPhotos.kt`)
- Create: `app/src/main/res/drawable/ic_type_place_card.xml`, `app/src/main/res/drawable/ic_type_ferry.xml` (from `tools/icons`, same style as `ic_type_dam`)
- Modify: both `strings.xml` (kind names, "Back", "Sign")
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/ItemKindsTest.kt` (create), `ui/PlacePhotoSlotsTest.kt`, `data/AutoCoverTest.kt` (extend)

**Interfaces:**
- Produces: `ItemType.PLACE_CARD`, `ItemType.FERRY_STAMP` (appended, stored by name, no SQL); `PhotoKind.BACK = "back"`, `PhotoKind.SIGN = "sign"` (a station's sign: only a label role, one of the station default labels in Task 5.7, never an empty photo square of its own); `fun photoKinds(type: ItemType, group: CollectibleGroup? = CollectibleGroups.of(type)): List<String>`; `fun isCardKind(type: ItemType, group: CollectibleGroup?): Boolean` in `data/CollectibleGroups.kt`.
- Name: "Place card" for now (`PLACE_CARD`), or the cards' official or common name if one exists (spec, later decisions).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun newKindsSitInTheirGroups() {
    assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(ItemType.PLACE_CARD))
    assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(ItemType.FERRY_STAMP))
    assertEquals(ItemType.entries.size - 2, ItemType.entries.indexOf(ItemType.PLACE_CARD)) // appended
}
@Test fun everyCardKindHasABackSlot() {
    listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD).forEach { assertTrue(PhotoKind.BACK in photoKinds(it)) }
    assertTrue(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.CARDS))
    assertFalse(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.STAMPS))
    assertFalse(PhotoKind.BACK in photoKinds(ItemType.FERRY_STAMP))
    assertEquals(PhotoKind.STAMP, photoKinds(ItemType.PLACE_CARD).first())
}
@Test fun aSignIsALabelNotASquare() { assertFalse(PhotoKind.SIGN in photoKinds(ItemType.EKI_STAMP)) }
@Test fun aBackOrASignIsNeverTheDisplayPicture() {
    assertFalse(AutoCover.makesCover(ItemType.PLACE_CARD, PhotoKind.BACK))
    assertFalse(AutoCover.makesCover(ItemType.EKI_STAMP, PhotoKind.SIGN))
    assertTrue(AutoCover.makesCover(ItemType.FERRY_STAMP, PhotoKind.STAMP))
}
```

- [ ] **Step 2: RUN TESTS `*ItemKindsTest*`** — expected FAIL (unresolved `PLACE_CARD`).
- [ ] **Step 3: Add the kinds, the two photo kinds, the new `photoKinds` signature and `isCardKind`; give every flagged `when` a branch** (PLACE_CARD as DAM_CARD, FERRY_STAMP as MUSEUM_STAMP, unless the branch is about manhole codes). One exception: `AutoCover.makesCover` gives museum stamps no display picture today (they fall to `else -> false`); PLACE_CARD and FERRY_STAMP take theirs from the STAMP photo, as the test says. Callers that know a CUSTOM item's category pass `CollectibleGroups.of(customType)`. Colours in `ui/Theme.kt`, icons in `ui/Marks.kt`, My Book groups in `ui/BookKinds.kt`, both locales.
- [ ] **Step 4: RUN TESTS `*ItemKindsTest* *PlacePhotoSlotsTest* *AutoCoverTest* *BookKindsTest* *BookGroupsTest* *PlacesTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Place cards and ferry stamps as kinds; a Back photo on every card, a Sign label for stations"`

### Task 1.2: Schema v12: item, photo and line columns, and the `item_detail` table

**Files:**
- Modify: `data/Entities.kt` (`Item` line 93, `Photo` line 177, `Line`, new entity `ItemDetail`)
- Modify: `data/CollectiblesDb.kt` (`VERSION = 12` at line 29, `SQL_11_12`, `MIGRATION_11_12`, `MIGRATIONS`, `entities`)
- Modify: `data/CollectionDao.kt` (detail queries; `photoLabels(placeKinds)` query)
- Modify: `data/Csv.kt` (`CatalogRow`: new optional columns, `toItem` rules), `data/CatalogAndBackup.kt` (`catalogRowChanges`)
- Create: `app/schemas/io.github.thisisartman.collectibles.data.CollectiblesDb/12.json` (Room export)
- Modify: `app/src/androidTest/java/io/github/thisisartman/collectibles/data/MigrationTest.kt` (v11 to v12 case)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/ItemPagesSchemaTest.kt` (create, style of `PhotoFilterSchemaTest`)

**Interfaces:**
- Produces, on `Item` (nullable, after `lineName`): `buildingSpot: String?` (`building_spot`), `handoutStatus: String?` (`handout_status`: `"suspended"` | `"ended"`), `handoutSince: String?` (`handout_since`, ISO date), `officialText: String?` (`official_text`).
- Produces, on `Photo`: `label: String?` (`label`): a label the person typed on the Photos tab (Task 5.7); null means the label is the role's own name.
- Produces, on `Line`: `colour: Long?` (`colour`, ARGB) for the coloured line labels (Task 5.5). Source (owner, 2026-12-26): the official line colours where available, carried as a pack column; null draws the label in the neutral colour.
- Produces: `@Entity(tableName = "item_detail") data class ItemDetail(id: String, itemId: String /* FK item CASCADE, indexed */, labelKey: String?, rawLabel: String?, value: String, source: String /* "catalogue" | "card" */, side: String? /* "front" | "back" */, seq: Int, readAt: Long?)`. Exactly one of `labelKey`, `rawLabel` is set.
- Produces in `CollectionDao`: `details(itemId): Flow<List<ItemDetail>>`, `allDetails()`, `insertDetails(rows)`, `deleteDetails(itemId, source)`, `deleteAllDetails()`, `@Transaction replaceDetails(itemId, source, rows)`.
- Produces: pack/CSV columns `building_spot`, `handout_status`, `handout_since`, `official_text` (apart from the existing `availability` column); line CSV column `colour`.
- Not added: `cover_seen_at` (Seen comes from a photo with role `PhotoKind.MANHOLE`, Task 8.1); "Last confirmed" (comes from the latest find, Task 5.2).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun v12AddsNullableColumnsAndOneTable() {
    assertEquals(11 to 12, CollectiblesDb.MIGRATION_11_12.startVersion to CollectiblesDb.MIGRATION_11_12.endVersion)
    val alters = CollectiblesDb.SQL_11_12.filter { it.startsWith("ALTER") }
    assertEquals(6, alters.size)
    assertTrue(alters.none { "NOT NULL" in it || "DEFAULT" in it })
    listOf("building_spot", "handout_status", "handout_since", "official_text", "label").forEach { c -> assertTrue(c, alters.any { "`$c` TEXT" in it }) }
    assertTrue(alters.any { "ALTER TABLE `line` ADD COLUMN `colour` INTEGER" in it })
    assertTrue(CollectiblesDb.SQL_11_12.any { "CREATE TABLE IF NOT EXISTS `item_detail`" in it && "ON DELETE CASCADE" in it })
}
@Test fun theExportedV12SchemaMatchesTheMigration() { /* as PhotoFilterSchemaTest: 12.json has each column nullable and the item_detail CREATE equals SQL_11_12's */ }
@Test fun aReloadKeepsWhatIsYours() {
    val mine = item.copy(buildingSpot = "改札横", handoutStatus = "suspended", handoutSince = "2026-11-07")
    val after = catalogRow(buildingSpot = null, handoutStatus = null, availability = "confirmed").toItem(mine, "x", 2)
    assertEquals("改札横", after.buildingSpot)
    assertNull(after.handoutStatus)
    assertEquals("ボックス内", catalogRow(buildingSpot = "ボックス内").toItem(mine.copy(editedAt = null), "x", 2).buildingSpot)
}
@Test fun aStatusChangeCountsAsAChange() { assertTrue(catalogRowChanges(item, item.copy(handoutStatus = "ended"))) }
```

- [ ] **Step 2: RUN TESTS `*ItemPagesSchemaTest*`** — expected FAIL.
- [ ] **Step 3: Add the columns, `ItemDetail`, `SQL_11_12` (a `List<String>` as `SQL_10_11`), the migration and DAO queries; build once so Room writes `12.json`.** `toItem`: `buildingSpot = buildingSpot ?: existing?.buildingSpot`; `handoutStatus`/`handoutSince`/`officialText` follow `notes` (a row with `availability` replaces, else `?: existing`). A pack reload never writes `photo.label`. Add the v11-to-v12 case to `MigrationTest`.
- [ ] **Step 4: RUN TESTS `*ItemPagesSchemaTest* *CatalogTest* *CoverColumnsTest* *CollectibleGroupsTest* *SourcelessPackTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Schema 12: building spot, hand-out status, official text, photo labels, line colours, card details"`

### Task 1.3: Backup, restore, merge and CSV carry the new data; building spot editable

**Files:**
- Modify: `data/BackupRestore.kt` (`AllRows` gains `details`; `readBackup`, `replaceAll` (details deleted before items, inserted after), `phoneRows`, `RestoreGuard.changed`)
- Modify: `data/BackupMerge.kt` (details of added items come along; details on both sides united by `id`; a photo's `label` follows the photo)
- Modify: `data/CatalogAndBackup.kt` (`itemsCsv` gains four columns, photos list gains `label`, lines list gains `colour`; new `detailsCsv(details)` in the backup zip)
- Modify: `ui/ItemEdit.kt` (`ItemEditSheet`: a "Where in the building" field, max two lines; the cover field at line 72 stays and is what the cover strip's edit opens, Task 8.1)
- Modify: `docs/CSV_FORMAT.md`, `docs/APP_GUIDE.md`, `CHANGELOG.md`
- Test: `data/BackupMergeTest.kt`, `data/BackupCsvTest.kt`, `data/RestoreGuardTest.kt` (extend); `app/src/androidTest/.../data/BackupRestoreTest.kt` (v11 case)

**Interfaces:**
- Consumes: Task 1.2.
- Produces: `AllRows(items, finds, photos, lines, lineStations, collectionTypes, details: List<ItemDetail> = emptyList())`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun theItemsListCarriesTheNewFields() { /* header has building_spot, handout_status, handout_since, official_text; null as ""; round-trips through Csv.parse */ }
@Test fun photoLabelsAndLineColoursRoundTrip() { /* photos list label "看板" and lines list colour 0xFF00A0DE parse back unchanged */ }
@Test fun detailsListHasOneRowPerDetail() { /* header id,item_id,label_key,raw_label,value,source,side,seq,read_at; a raw label with a comma and a newline parses back */ }
@Test fun aChangedDetailStopsARestore() { assertTrue(RestoreGuard.changed(rows, rows.copyWithDetails(listOf(d1.copy(value = "x"))))) }
@Test fun mergeBringsTheDetailsOfAnAddedItem() { /* backup has item B + 2 details; phone lacks B; plan adds B and both */ }
@Test fun anOlderBackupMergesWithNoDetails() { /* details = emptyList(): no detail ops, phone details untouched */ }
```

In `BackupRestoreTest` (androidTest): restore a v11 database file; every item, find and photo comes back, `allDetails()` is empty, labels and colours null.

- [ ] **Step 2: RUN TESTS `*BackupCsvTest* *BackupMergeTest* *RestoreGuardTest*`** — expected FAIL.
- [ ] **Step 3: Implement as listed under Files.** "Where in the building" saves through the existing edit path (sets `editedAt`).
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; then `assembleDebug`.
- [ ] **Step 5: Commit** — `git commit -m "Backups, merges and CSV carry card details, photo labels and the new fields"`; open PR 1.

## Phase 2: Hours reader and the week row

Issue: "Hours that say to check with the place show as written, with Call and the week's open days".

### Task 2.1: Read 「営業日は施設に確認」, the week row, and raw text plus Call

**Files:**
- Modify: `data/OpeningHours.kt` (the `approximate = true` take-list at line 176; a `weekDays(schedule, weekOf)` helper)
- Create: `ui/OpenBlock.kt` (pure: what the Open block shows)
- Modify: `ui/OpenStatus.kt` (`openLine` line 22 reads `OpenBlock.of`)
- Modify: `ui/ThingDetails.kt` (`Facts` line 166 uses `OpenBlock.of` until Phase 5 replaces it)
- Test: `data/OpeningHoursTest.kt` (extend), `ui/OpenBlockTest.kt` (create)

**Interfaces:**
- Produces: `data class OpenBlock(val status: OpeningHours.Status?, val approximate: Boolean, val week: List<DayOpen>?, val rawText: String?, val phone: String?)` with `companion fun of(item: Item, at: LocalDateTime): OpenBlock?` (null with no hours, no closed days and no phone); `data class DayOpen(val day: DayOfWeek, val open: Boolean?, val today: Boolean)` (Mon to Sun as in the Round 5 drawing; `open = null` when that day can't be read).

- [ ] **Step 1: Write the failing tests**

```kotlin
private val a001 = "10:00～17:00（水曜、年末年始を除く。営業日は施設に確認）"
@Test fun checkWithThePlaceIsReadAsMayVary() {
    assertEquals(Status.ClosedToday, status(a001, time = "2026-12-23T10:00"))                 // Wednesday
    assertEquals(Status.OpenUntil(LocalTime.of(17, 0)), status(a001, time = "2026-12-24T10:00"))
    assertTrue(OpeningHours.parse(a001, null)!!.approximate)
}
@Test fun theWeekRowMarksWednesdayClosed() {
    val w = OpenBlock.of(item(hours = a001), at("2026-12-22T10:00"))!!.week!!
    assertEquals(listOf(true, true, false, true, true, true, true), w.map { it.open })
    assertTrue(w[1].today)                                                                    // Tuesday
}
@Test fun unreadHoursShowAsWrittenWithCallAndNoWeek() {
    val b = OpenBlock.of(item(hours = "要予約、詳しくはお問い合わせください", phone = "025-378-4101"), at)!!
    assertNull(b.status); assertNull(b.week); assertEquals("0253784101", b.phone)
}
@Test fun nothingToShowHidesTheBlock() { assertNull(OpenBlock.of(item(hours = null, closed = null, phone = null), at)) }
```

- [ ] **Step 2: RUN TESTS `*OpeningHoursTest* *OpenBlockTest*`** — expected FAIL.
- [ ] **Step 3: Add `営業日は施設に確認|営業日は要確認|施設に確認` to the take-list; implement `weekDays` and `OpenBlock.of`; `Facts` shows the status, hours text always, and Call with the number.**
- [ ] **Step 4: RUN TESTS `*OpeningHoursTest* *OpenBlockTest*`** — expected PASS; the catalogue sweep in `OpeningHoursTest` still passes.
- [ ] **Step 5: Commit** — `git commit -m "Hours that say to check with the place are read; the week row; unread hours keep Call"`; CHANGELOG (Fixed), APP_GUIDE; open PR 2.

## Phase 3: Report form and email

Issue: "Report from the item page by email, in place of the GitHub forms".

### Task 3.1: Report content (pure) and a shared mail sender

**Files:**
- Modify: `data/CatalogueReport.kt` (drop `url` and `Kind`'s GitHub templates; keep `label`; add report kinds, issues and the mail text)
- Modify: `ui/Feedback.kt` (the mail intent code in `Feedback.send` line 70 moves into `fun sendMail(context, subject, body, attachments = emptyList()): Boolean`; `send` calls it)
- Test: `data/CatalogueReportTest.kt` (rewrite), `ui/FeedbackTest.kt` (still passes)

**Interfaces:**
- Produces: `enum class ReportKind { AVAILABILITY, CORRECTION, ADD }`; `enum class ReportIssue(val kind: ReportKind)` (AVAILABILITY: `OUT_OF_STOCK`, `HOURS_WRONG`, `NOT_HERE`, `MAP_WRONG`, `OTHER`; CORRECTION: `NAME`, `PLACE`, `HOURS`, `CODE_OR_SERIES`, `OTHER_CORRECTION`; ADD: `NEW_ITEM`, `NEW_PLACE`); `sealed interface ReportWhen { object Now; data class Until(val date: LocalDate); data class Between(val from: LocalDate, val to: LocalDate) }`; `data class Report(kind, issue, whenAt, note, item, appVersion, today)`; `CatalogueReport.subject(r)`, `CatalogueReport.body(r)` (English labels, fixed order).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun subjectFollowsTheFixedFormat() =
    assertEquals("Availability: 15-100-A001 新潟古町まちみなと情報館, out of stock", CatalogueReport.subject(report(issue = ReportIssue.OUT_OF_STOCK)))
@Test fun bodyHasEveryFieldInOrder() {
    val lines = CatalogueReport.body(report(whenAt = ReportWhen.Until(LocalDate.of(2027, 1, 10)), note = "箱が空")).lines()
    assertEquals(listOf("Issue:", "When:", "Note:", "Item:", "Code:", "Place:", "Address:", "App:", "Date:"),
        lines.filter { it.contains(':') }.map { it.substringBefore(':') + ":" }.take(9))
    assertTrue("When: until 2027-01-10" in lines)
}
@Test fun gapsAndOddNotesStillGiveOneLineSubject() {
    val r = report(item = item.copy(code = null, placeName = null, address = null), note = "a, \"b\"\nc")
    assertFalse('\n' in CatalogueReport.subject(r)); assertTrue(CatalogueReport.body(r).contains("Code: -"))
}
@Test fun noPositionOfTheReporterIsSent() { assertFalse(Regex("""\d+\.\d{4,}""").containsMatchIn(CatalogueReport.body(report()).substringBefore("Item:"))) }
```

- [ ] **Step 2: RUN TESTS `*CatalogueReportTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** `To` is `Feedback.TO`; subject name part `code ?: nameJa`, place part `placeName ?: municipality ?: ""`, line breaks as spaces. The ADD body carries the item's map position, as the GitHub form did.
- [ ] **Step 4: RUN TESTS `*CatalogueReportTest* *FeedbackTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Reports as a ready email: fixed subject and body"`

### Task 3.2: The report sheet, in place of every GitHub link on item pages

**Files:**
- Create: `ui/ReportSheet.kt` (`ModalBottomSheet` with the guarded-discard pattern of `FeedbackSheet`)
- Modify: `ui/PlaceScreen.kt` (`ThingMenu` line 1017: the three report items open the sheet; the station tile's `onTellCatalogue` at lines 399–402 opens it with `ReportKind.AVAILABILITY`)
- Modify: `ui/StationTiles.kt` (the tile's report wording)
- Modify: both `strings.xml`, `CHANGELOG.md`, `docs/APP_GUIDE.md`

**Interfaces:**
- Consumes: Task 3.1. Produces: `@Composable fun ReportSheet(item: Item, kind: ReportKind, onDismiss: () -> Unit)`; the bottom bar's Report (flag icon, Task 4.4) opens it with `AVAILABILITY`.

- [ ] **Step 1: Write the failing test** — in `CatalogueReportTest`: five AVAILABILITY issues, every kind has an issue; a source check that `ui/PlaceScreen.kt` and `ui/StationTiles.kt` no longer contain `github.com` or `CatalogueReport.url`.
- [ ] **Step 2: RUN TESTS `*CatalogueReportTest*`** — expected FAIL.
- [ ] **Step 3: Build the sheet** — issue as a radio list; When: Now (default) / Until a date / From–to via `DateDialog` (`ui/AddPhotosScreen.kt:609`); an optional note (300 characters); Send calls `sendMail` and closes; no mail app: a short line says so and the sheet stays. Log `vm.log.i("Report", "Sent the <kind> report")` only after `sendMail` returns true.
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; `assembleDebug`.
- [ ] **Step 5: Commit** — `git commit -m "Report availability, a correction or a new place from the item page by email"`; open PR 3.

## Phase 4: The page frame (one layout for every collectible)

Issue: "Item pages: one page for every collectible and place, with tabs".

Today a place opens `PlaceScreen` (`ui/PlaceScreen.kt:122`: `FixedHeroPage` line 538 or `PlaceHero` line 641, `PlaceHeader` line 671, chips `ThingChip` line 738 or `StationTiles`), and a single thing opens over it as `ThingSheet` (line 802) in a `ModalBottomSheet` (line 485). The new frame replaces all of these. Kept as they are: `PhotoSection`/`photoSections`, the photo actions (`actionsFor`, `thingActions`, `pick`, `collect`, `collectOn`, `camera`), `TidyBubble`, `rememberTidyNotNow`, `WhichTagSheet` and `LineAsk`, `CoverPage`/`CoverImage` (the full-size viewer), `stationSquares` (`ui/StationTiles.kt:90`).

### Task 4.1: Page shape, tabs and opening tab (pure)

**Files:**
- Create: `ui/ItemPage.kt` (pure rules only)
- Test: `ui/ItemPageTest.kt` (create)

**Interfaces:**
- Consumes: `Places.placeOf`, `Places.kindOfRows`, `Places.stationThings`, `isCardKind` (1.1).
- Produces: `sealed interface PageOf { data class APlace(val place: Place) ; data class One(val row: ItemRow, val at: Place?) }`; `enum class Tab { INFO, COLLECTIBLES, PHOTOS }`; `fun pageOf(place: Place, openId: String?): PageOf` (every place is `APlace` with three tabs, however many collectibles it holds: a station, a roadside station, a museum or temple with one stamp; `One` is a page opened for one collectible from a grid, or a collectible with no place page of its own, such as a card whose hand-out spot is only an address); `fun tabs(p: PageOf): List<Tab>` (APlace: INFO, COLLECTIBLES, PHOTOS; One: INFO, PHOTOS); `fun collectiblesTabName(p: PageOf.APlace): CollectiblesName` naming the middle tab after what the place holds (station: "Stamps and Ekitags", owner 2026-12-26; other places name what they hold); `fun openingTab(p: PageOf, collected: Boolean): Tab` = INFO always (owner, 2026-12-26).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aStationIsAPlaceWithThreeTabs() = assertEquals(listOf(INFO, COLLECTIBLES, PHOTOS), tabs(pageOf(tokamachi, null)))
@Test fun aStampOpenedFromTheGridHasTwoTabs() = assertEquals(listOf(INFO, PHOTOS), tabs(pageOf(tokamachi, openId = "eki-hokuhoku")))
@Test fun aLoneCardIsOneCollectible() = assertTrue(pageOf(placeOf(a001), null) is PageOf.One)
@Test fun aRoadsideStationWithACardIsAPlace() = assertTrue(pageOf(placeOf(matsudaiRoadside, a001Card), null) is PageOf.APlace)
@Test fun aRoadsideStationWithOneStampStillHasThreeTabs() = assertEquals(listOf(INFO, COLLECTIBLES, PHOTOS), tabs(pageOf(placeOf(kurosuTenStamp), null)))
@Test fun noTabIsCalledVisitOrYours() = Tab.entries.forEach { assertFalse(it.name in setOf("VISIT", "YOURS", "HAND_OUT", "CARD")) }
@Test fun pagesOpenOnInfo() { assertEquals(INFO, openingTab(pageOf(tokamachi, null), false)); assertEquals(INFO, openingTab(pageOf(placeOf(a001), null), true)) }
```

- [ ] **Step 2: RUN TESTS `*ItemPageTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** Keep `openingTab` and `collectiblesTabName` as the one place a later owner answer changes.
- [ ] **Step 4: RUN TESTS `*ItemPageTest* *PlacesTest* *PlaceFocusTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Item pages: places and single collectibles, their tabs"`

### Task 4.2: Top picture by shape (pure)

**Files:**
- Modify: `ui/ItemPage.kt`
- Test: `ui/ItemPageTest.kt` (extend)

**Interfaces:**
- Produces: `enum class TopLayout { SIDE, WIDE, EMPTY }`; `fun topLayout(widthPx: Int?, heightPx: Int?): TopLayout`; `const val SIDE_MAX_FRACTION = 0.5f`. Rule (round 1, owner: "anything that goes beyond 50% of the width gets fit into the top as a wide image"): the picture is drawn at the box's height (the drawn top box is 200 dp tall); if its width at that height fits in half the screen it is SIDE (picture left, box right), else WIDE (picture across the top, full width, box below). No picture: EMPTY (an empty slot with "Add a photo").
- Produces: `fun topPicture(p: PageOf, rows: List<ItemRow>, cards: Set<String>, context): String?` reusing `Places.picture` (`ui/Places.kt:200`) for places and today's `ThingSheet` choice (`t.photoUri`, else the manhole card's catalogue picture from `CardPictures`) for one collectible.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun portraitCardRoundStampSquareTagAndTallPageSitBeside() {
    listOf(600 to 860, 800 to 800, 500 to 500, 600 to 900).forEach { (w, h) -> assertEquals("$w x $h", SIDE, topLayout(w, h, screenDp = 360, boxDp = 200)) }
}
@Test fun theMatsudaiOvalGoesWide() = assertEquals(WIDE, topLayout(1600, 700, screenDp = 360, boxDp = 200))
@Test fun noPictureIsAnEmptySlot() = assertEquals(EMPTY, topLayout(null, null, 360, 200))
```

- [ ] **Step 2: RUN TESTS `*ItemPageTest*`** — expected FAIL.
- [ ] **Step 3: Implement** (signature with `screenDp` and `boxDp` so the tablet's wider page reuses it). A cut-out wide picture shows on no background for now; a tap or the expand button opens it full size (`FullscreenPhoto`, as `ThingSheet` does today).
- [ ] **Step 4: RUN TESTS `*ItemPageTest* *PlacePictureTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Item pages: the top picture beside the box or across the top, by its shape"`

### Task 4.3: The box: fact lines and icon-only type marks with counts (pure)

**Files:**
- Create: `ui/ItemBox.kt` (pure)
- Test: `ui/ItemBoxTest.kt` (create)

**Interfaces:**
- Produces: `sealed interface BoxLine { data class Collected(val day: Long); data class Tag(val text: String, val icon: TagIcon); data class Location(val city: String?, val prefecture: String?); data class Price(val yen: Int); data class Series(val badge: String, val code: String) }`; `fun boxLines(p: PageOf, finds: List<FindWithPhotos>, lines: List<Line>, ja: Boolean): List<BoxLine>`. Lines, top to bottom under the name: when collected (only when collected); one tag or note line (station: its lines; a station stamp: its line; a manhole card: the series badge and code, `Series`; else the hand-out status tag from Task 8.1 or the first note); the location (city and prefecture only); goshuin: the price, only when there is one. A line with nothing to show is left out.
- Location fallback: hand-added and several Niigata stations have no `municipality` (Round 4 "Region and lists" note); the city is then read from the name or left out, never blank.
- Produces: `data class TypeMark(val key: String, val placeKind: Boolean, val icon: Int, val colour: Long, val collected: Int, val toCollect: Int)`; `fun typeMarks(p: PageOf, rows: List<ItemRow>): List<TypeMark>`: the place kind first (rounded square: station, roadside, museum, shrine, dam, city), then each kind of collectible there (circles: station stamp, Ekitag, manhole card, dam card, roadside stamp, goshuin …). A manhole card handed out at a roadside station gives roadside | manhole; a lone manhole card gives only the manhole circle (no "card" word); a goshuin gives what it has, nothing more. Counts: `collected` drawn in colour top right and `toCollect` in grey bottom right, only when there is more than one of that kind; they count the same things as the Collectibles grid (`Places.stationThings` on a station).
- Series icons: **Owner to confirm** how the series badge sits beside the box's fixed lines (Round 5 draws "第1弾" as a green badge on the tag line, built so).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aStationStampBox() {
    assertEquals(listOf(Collected::class, Tag::class, Location::class), boxLines(stampPage, finds, lines, false).map { it::class })
}
@Test fun aGoshuinWithoutPriceLeavesThePriceLineOut() = assertTrue(boxLines(goshuin(costYen = null), finds, lines, false).none { it is BoxLine.Price })
@Test fun aGoshuinWithPriceShowsIt() = assertEquals(500, (boxLines(goshuin(costYen = 500), finds, lines, false).single { it is BoxLine.Price } as BoxLine.Price).yen)
@Test fun noCityStillGivesALocation() = assertEquals("十日町", (boxLines(stationNoMunicipality, finds, lines, true).single { it is BoxLine.Location } as BoxLine.Location).city)
@Test fun tokamachiMarks() {
    val m = typeMarks(pageOf(tokamachi, null), rows)
    assertEquals(listOf("station", "EKI_STAMP", "EKITAG"), m.map { it.key }); assertTrue(m[0].placeKind)
    assertEquals(2 to 0, m[1].collected to m[1].toCollect)
}
@Test fun aCardAtARoadsideStation() = assertEquals(listOf("roadside", "MANHOLE_CARD"), typeMarks(pageOf(placeOf(matsudaiRoadside, a001Card), "a001"), rows).map { it.key })
@Test fun aLoneManholeCardHasOnlyItsCircle() = assertEquals(listOf("MANHOLE_CARD"), typeMarks(pageOf(placeOf(a001), null), rows).map { it.key })
@Test fun marksCountWhatTheGridShows() { /* sum of counts on Tokamachi's circles == collectibleGrid(tokamachi).size (Task 5.6) */ }
```

- [ ] **Step 2: RUN TESTS `*ItemBoxTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** Icons and colours from `ui/Marks.kt`, `ui/Theme.kt`, `spotIcon` (`ui/Places.kt:19`). Price comes from the latest find's `costYen` (**Owner to confirm**: the price as what you paid per find, or a new listed price on the item, which would need a pack column).
- [ ] **Step 4: RUN TESTS `*ItemBoxTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Item pages: the box's fact lines and type marks with counts"`

### Task 4.4: The page in Compose, its route, and the bottom bar

**Files:**
- Create: `ui/ItemPageScreen.kt` (top bar, top picture and box, cover strip slot, tabs, bottom bar; tab bodies come in Phase 5)
- Modify: `ui/PlaceScreen.kt` (`PlaceScreen` becomes a thin wrapper that calls `ItemPageScreen`; `FixedHeroPage`, `PlaceHero`, `PlaceHeader`, `ThingChip`, `ThingSheet`'s layout and the `ModalBottomSheet` at line 485 go; `ThingMenu` (line 1017) moves into the top bar's ⋮ with Edit and Remove)
- Modify: `ui/WideLayout.kt` (`WideRoutes`, line 289: add `ITEM = "item/{id}"`; `sheetOf` line 316), `ui/App.kt` (composable for `ITEM` beside `PLACE` at line 455; the existing `NavHostController.openItem(id)` at line 82, today `openPlace(id, open = id)`, navigates to `item/{id}` instead; check each caller still wants the collectible's own page: alerts (lines 286, 289, 295), new item and existing item (505, 507), and Add photos results (`onOpenItem`, line 520). Add photos' result list (`AddedList`, shipped in 0.8.4) already opens results through `openItem` and stays on the back stack, so re-pointing `openItem` gives "a result opens its page, Back returns to the list" with no change there), `ui/WidePages.kt` (the wide sheet hosts the same page)
- Modify: `ui/PlaceScreen.kt` lines 139–144: `Places.FindFocus.takeAsk(openArg)` now navigates to `item/{id}` for that collectible instead of opening `sheetFor`; Back returns to the place page
- Modify: both `strings.xml`, `CHANGELOG.md`, `docs/APP_GUIDE.md`
- Test: `ui/WideRoutesTest.kt`, `ui/PlaceFocusTest.kt` (extend), `ui/ItemPageTest.kt` (extend)

**Interfaces:**
- Consumes: 4.1 to 4.3; `ReportSheet` (3.2).
- Produces: `@Composable fun ItemPageScreen(vm, id, openArg, onBack, inSheet)`; `enum class BarAction { COLLECT, CALL, SHARE, ADD_PHOTO, REPORT }`; `fun barActions(p: PageOf, collected: Boolean, hasPhone: Boolean): List<BarAction>`: not collected: Call (when there is a number), Report, Collect; collected: Share, Add photo, Report (spec layout 2; Round 5 draws Share, Add photo and the flag). On a place page "collected" means any of its collectibles is.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun barBeforeAndAfterCollecting() {
    assertEquals(listOf(CALL, REPORT, COLLECT), barActions(one(a001), collected = false, hasPhone = true))
    assertEquals(listOf(SHARE, ADD_PHOTO, REPORT), barActions(one(a001), collected = true, hasPhone = true))
    assertEquals(listOf(REPORT, COLLECT), barActions(one(ekitag), false, hasPhone = false))
}
@Test fun itemRouteIsAWidePageSheet() = assertEquals(RouteSheet.SIDE, WideRoutes.sheetOf(WideRoutes.ITEM))   // as PLACE (ui/WideLayout.kt:316)
@Test fun aFindRowOpensTheCollectiblesOwnPage() { /* Places.FindFocus.ask("a001"); the place page navigates to item/a001 once, not again on return */ }
```

- [ ] **Step 2: RUN TESTS `*ItemPageTest* *WideRoutesTest* *PlaceFocusTest*`** — expected FAIL.
- [ ] **Step 3: Build the frame** to Round 5: top bar with Back, the title (place name, or "<station> stamp" / card code for one collectible), the map icon (shows the item on the map, `nav.openMap` as today) and ⋮; the top picture by `topLayout` with the expand button; the box (name with a ">" that opens Info and scrolls to it; fact lines; type marks); the cover strip slot (filled in Task 8.1); tabs (Info, the collectibles tab, Photos); a fixed bottom bar from `barActions`. Collect keeps today's paths (`collect`, `collectOn` with the calendar, `camera` on hold). Hours and Call never sit below photos: Photos is its own tab. Keep `TipHost(TipId.PLACE …)` and `tourTarget(TourStep.PLACE/PHOTO)` on the new places so the tour still finds them (`ui/Tour.kt`).
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; `assembleDebug`. A phone and tablet pass by hand is an open gap for the owner (no phone in this plan's runs): Tokamachi Station, its Hokuhoku stamp, an Ekitag, A001 before and after collecting, Hakusan Shrine goshuin, a custom card category.
- [ ] **Step 5: Commit** — `git commit -m "Item pages: one page with the top box, tabs and the bottom bar"`; open PR 4.

## Phase 5: The tabs

Issue: "Item pages: Info, collectibles and Photos tabs".

### Task 5.1: Info: Open (week row and Call)

**Files:**
- Create: `ui/InfoBlocks.kt` (one `@Composable` per Info block; each returns without drawing when it has nothing)
- Modify: `ui/ThingDetails.kt` (`Facts` retired from the item page; `FactRow` and `placeLines` reused)
- Test: `ui/OpenBlockTest.kt` (extend)

**Interfaces:**
- Consumes: `OpenBlock.of` (2.1). Produces: `@Composable fun OpenSection(block: OpenBlock)`: "Open now, until 17:00" (or closed), the week row Mon to Sun with today marked, the hours text under it, and a full-width Call button with the number. An Ekitag (digital group) has no Open block.

- [ ] **Step 1: Write the failing test** — `@Test fun anEkitagHasNoOpenBlock() { assertNull(OpenBlock.forPage(one(ekitag), at)) }`.
- [ ] **Step 2: RUN TESTS `*OpenBlockTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Info: open now, the week and Call"`

### Task 5.2: Info: Way there (Last confirmed, address to Maps, Directions, mapcode)

**Files:**
- Create: `ui/WayThere.kt` (pure `lastConfirmed` + the block)
- Modify: `ui/Directions.kt` (add `fun openAddress(context, item)`: Google Maps search for `item.address` with `placeQuery` as the fallback query, `https://www.google.com/maps/search/?api=1&query=…`)
- Test: `ui/WayThereTest.kt` (create), `ui/DirectionsTest.kt` (extend)

**Interfaces:**
- Produces: `data class LastConfirmed(val what: Int /* string res: stamp/card still handed out */, val day: Long, val source: Source)` with `enum class Source { YOUR_VISIT }`; `fun lastConfirmed(row: ItemRow, finds: List<FindWithPhotos>): LastConfirmed?` (the latest find's day: "Card still handed out, Nov 2026 / Your visit, 6 Nov 2026"). Other sources are research (Task 9.1); when one is used, the second line names it.
- Produces: `fun addressUrl(item: Item): String?`.
- The block: Last confirmed on top; the hand-out place name and address with a round Maps button (address and button both open Google Maps at the place); Directions (today's `openDirections`, line 30); "Mapcode for car navigation" with Copy (Task 8.2; the row hides until it exists). On cards the whole Info part about the place sits under one "Hand-out place" heading.
- Directions as explained to the owner (Round 5 note): it routes to the exact hand-out spot. Today `openDirections` sends a name search (`placeQuery`) and falls back to the stored position only when that fails. Kept as is; **Owner to confirm** whether Directions should route to the stored position instead.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun lastConfirmedIsYourLatestVisit() = assertEquals(day("2026-11-06"), lastConfirmed(a001Row, listOf(find("2026-11-06"), find("2026-04-01")))!!.day)
@Test fun nothingCollectedNothingConfirmed() = assertNull(lastConfirmed(a001Row, emptyList()))
@Test fun theAddressOpensMapsAtTheAddress() = assertEquals("https://www.google.com/maps/search/?api=1&query=" + Uri.encode("新潟県新潟市中央区古町通七番町995-7"), addressUrl(a001))
@Test fun noAddressFallsBackToThePlace() = assertTrue(addressUrl(a001.copy(address = null))!!.contains(Uri.encode(placeQuery(a001))))
```

- [ ] **Step 2: RUN TESTS `*WayThereTest* *DirectionsTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Check every address against the data** (spec, round 3 part 2): a JVM test over the bundled catalogue (`app/src/main/assets/catalogue/trip-niigata.csv`) that every item with an address gives a URL holding that address. Separately, a one-off script in `tools/` (online, run once by hand, not part of the unit suite) looks up each address and lists items whose address and stored position disagree by more than 1 km. The list goes in the PR for the owner; nothing is changed by hand.
- [ ] **Step 4: Commit** — `git commit -m "Info: way there, last confirmed, the address opens Google Maps"`

### Task 5.3: Info: Ask at, with a Japanese sentence and Show staff

**Files:**
- Create: `ui/AskAt.kt` (pure sentence pick + the block + the full-screen Show view)
- Test: `ui/AskAtTest.kt` (create)

**Interfaces:**
- Produces: `data class StaffLine(val ja: String, val meaning: Int /* string res */)`; `fun staffLine(type: ItemType, group: CollectibleGroup?): StaffLine?`: manhole card マンホールカードをください ("A manhole card, please"); stamps スタンプはどこですか？ ("Where is the stamp?"); goshuin 御朱印をお願いします ("A goshuin, please"). Dam, place and ferry cards: **Owner to confirm** the sentence (proposal: ダムカードをください, and for place cards the card's name + をください); until answered they get no sentence.
- The block: where to ask (`Item.buildingSpot`, with the edit pencil opening `ItemEditSheet`); "Show staff" with the sentence, its meaning under it, Copy (clipboard) and Show (the sentence full screen in large type to turn the phone to the staff). Empty spot: Round 5 draws "(to add)" with the pencil; **Owner to confirm** (spec's open point: hide, or "Not known yet, add it"); kept in `AskAtChoices.EMPTY_SPOT_ASKS = true`.

- [ ] **Step 1: Write the failing tests** — the three given sentences by kind; `staffLine(DAM_CARD, CARDS)` null while unconfirmed; an Ekitag gets none.
- [ ] **Step 2: RUN TESTS `*AskAtTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Info: ask at, with a sentence to show the staff"`

### Task 5.4: Info: goshuin price and the kind's own facts

**Files:**
- Modify: `ui/InfoBlocks.kt`
- Test: `ui/ItemBoxTest.kt` (extend)

**Interfaces:**
- Produces: `fun priceRow(row: ItemRow, finds: List<FindWithPhotos>): PriceRow` with `sealed interface PriceRow { data class Known(val yen: Int); object Unknown }`. Missing price wording (Round 5, picked over leaving the row out): the Price row reads "Unknown" with "Add price" beside it, as "Date unavailable" with "Add date" elsewhere; the box leaves the price line out. Add price sets the latest find's cost (today's `CollectionRow` `onCost`, `ui/ThingDetails.kt:234`). EN "Unknown" / "Add price"; JA 「不明」/「金額を追加」.
- The Info tab also holds, per kind: a goshuin's office (`item_office`) and when written; a station stamp's line and station; the full official name once for a roadside station (Task 6.5); "Official hand-out text" folded (Task 8.1).

- [ ] **Step 1: Write the failing tests** — `priceRow` Known(500) / Unknown; a goshuin with no finds is Unknown and offers no Add price until collected.
- [ ] **Step 2: RUN TESTS `*ItemBoxTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Info: a missing goshuin price reads Unknown, with Add price"`

### Task 5.5: Station Info: line labels in colour, three states

Shrunk after 0.8.4: which lines pass a station, and which line each stamp and Ekitag belongs to, are already worked out (`hereLines`/`lineLabel`/`linesOf`/`tagLine` in `ui/PlaceScreen.kt`, and `StationLineLabel.labels` in `ui/StationLineLabel.kt`, #387). This task adds only the colour and the three states, and moves the station's line list into one pure function.

**Files:**
- Create: `ui/LineLabels.kt` (pure states + the row of labels)
- Modify: `ui/PlaceScreen.kt` logic moved from lines 283–288 (`hereLines`, `lineLabel`, `linesOf`, `tagLine`, `lineNames`) into `LineLabels`; `StationLineLabel` stays as the name source for squares and lists
- Test: `ui/LineLabelsTest.kt` (create)

**Interfaces:**
- Produces: `enum class LineState { OPENS, NOTHING_HERE, NOT_KNOWN }`; `data class LineLabel(val line: Line, val state: LineState, val colour: Long?)`; `fun lineLabels(placeIds: Set<String>, lines: List<Line>, stations: List<LineStation>, confirmedEmpty: Set<String>): List<LineLabel>`. Option A (round 4): each line through the station as a label in its colour, side by side. OPENS (colour, arrow): opens the line page (`nav.openLine`, `LineScreen` in `ui/BookScreen.kt:427`). NOTHING_HERE (grey, no arrow): confirmed nothing collectible on that line at this station; does nothing on tap. NOT_KNOWN: stays in colour and opens the line page, where the station reads "Not known yet".
- No per-line sections ("stamps 2, 1 per line" is gone). The collectibles are one grid on the Collectibles tab (5.6).
- Colour: `Line.colour` (Task 1.2); owner decided official colours where available, neutral otherwise. `tools/trip-catalog/fetch_osm_lines.py` does not fetch a colour yet (owner question 6 at the top).
- `confirmedEmpty`: **Owner to confirm / research** the source; testing has no data for "this line holds nothing here" (Round 5's Omiya Kawagoe and Saikyo lines were made up). Until a source exists the set is empty, so no line is muted.

- [ ] **Step 1: Write the failing tests** — Tokamachi gives JR Iiyama and Hokuhoku, both OPENS, in the order `hereLines` gives today (a `Line` has no `seq`; `LineStation.seq` is the station's place on that line); a line in `confirmedEmpty` is NOTHING_HERE; null colour draws neutral.
- [ ] **Step 2: RUN TESTS `*LineLabelsTest* *StationPairTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Station Info: line labels in colour; a line with nothing here does nothing"`

### Task 5.6: Collectibles tab: filters with counts above one grid

Shrunk after 0.8.4: `stationSquares(...).collectibles` already holds one square per collectible and nothing else (#389: photos that are no collectible sit in `.photos`), with a stamp per operator and an Ekitag per line as separate items (#387). The grid is that list; this task adds the filter row and moves the tile actions.

**Files:**
- Create: `ui/CollectiblesTab.kt` (pure filter + grid)
- Modify: `ui/StationTiles.kt` (`stationSquares` line 90 feeds the grid with its `.collectibles`; `.photos` go to the Photos tab; `StationTiles` line 122 retired from the page, its tile actions (take, choose, collect, collect on, none here, add tag) moved onto grid squares and the collectible's own page)
- Test: `ui/CollectiblesTabTest.kt` (create), `ui/StationSquaresTest.kt` (still passes)

**Interfaces:**
- Produces: `fun collectibleGrid(place: Place): List<ItemRow>` (everything collectable at the place, as `Places.stationThings` orders it); `fun filtered(grid: List<ItemRow>, kind: String?): List<ItemRow>`; `data class FilterLine(val text: FilterText, val clearable: Boolean)`. No filter: every kind icon in colour with its counts and "All 4 shown"; one filter on: that icon ringed, the others grey, the line says what is shown ("2 Ekitags") and a round cross clears it (Round 4 and Round 5 drawings). A square opens the collectible's own page (`item/{id}`, Task 4.4); Back returns to the tab.

- [ ] **Step 1: Write the failing tests** — Tokamachi grid has its 2 stamps and 2 Ekitags; filter EKITAG gives 2; clearing gives all; the filter icons are the circles of `typeMarks` (4.3) with the same counts.
- [ ] **Step 2: RUN TESTS `*CollectiblesTabTest* *StationSquaresTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Collectibles tab: filters with counts above one grid"`

### Task 5.7: Photos tab: label strip, Label sheet, per-place defaults

**Files:**
- Create: `ui/PhotoLabels.kt` (pure defaults and label text + the Label sheet)
- Modify: `ui/FindPhotos.kt` (`ItemPhotos` line 144 draws a dark gradient strip at the foot of each photo with its label in white; tapping the label opens the Label sheet, tapping the photo opens it full size)
- Modify: `ui/MainViewModel.kt` (`setPhotoLabel(photoId, role, label)`; `setPhotoKind` line 494 stays for built-in labels)
- Test: `ui/PhotoLabelsTest.kt` (create)

**Interfaces:**
- Produces: `fun defaultLabels(kind: PlaceKind, card: Boolean): List<String /* role */>`: station: STAMP, EKITAG, PLACE (Station), SIGN; card place: STAMP (Card), BACK, MANHOLE (Cover), PLACE (Hand-out place). Other place kinds: **Owner to confirm** (proposal: the kind's `photoKinds` order). `fun labelText(photo: Photo, type: ItemType): LabelText` (the typed `photo.label` when set, else `kindLabel(type, role)`); `fun labelChoices(kind: PlaceKind, card: Boolean, used: List<String>): List<String>`: the defaults, then labels already typed on photos at places of that kind (from `photo.label`, so a new label joins the list for next time with no extra table).
- A typed label sets `photo.label` and leaves the photo's role as it was (a Cover stays a Cover, so Seen, slots and the display picture are untouched); only the shown text changes; picking a default sets the role and clears `label`. Picking Cover on a manhole card marks the cover Seen (Task 8.1).

- [ ] **Step 1: Write the failing tests** — station defaults in order; card place defaults; a typed "Platform sign" joins `labelChoices` for stations only; `labelText` prefers `photo.label`; typing a label on a Cover photo keeps its role COVER and the item Seen.
- [ ] **Step 2: RUN TESTS `*PhotoLabelsTest* *PlacePhotoSlotsTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: RUN TESTS `*`**; `assembleDebug`. **Commit** — `git commit -m "Photos tab: a label on each photo, defaults per place, your own labels"`; open PR 5.

## Phase 6: Where the box leads

Issue: "Item pages: the box's facts lead somewhere; roadside names".

### Task 6.1: The location opens a city page

**Files:**
- Create: `ui/CityScreen.kt` (pure `cityRows` + the page), route `CITY = "city/{prefecture}/{city}"` in `WideRoutes` (`RouteSheet.SIDE` in `sheetOf`) and `ui/App.kt`
- Test: `ui/CityScreenTest.kt` (create), `ui/WideRoutesTest.kt`

**Interfaces:**
- Produces: `fun cityRows(rows: List<ItemRow>, prefecture: String, city: String): List<Place>` (everything collected and collectible in that city, grouped by `Places.group`, with the kind marks of 4.3 as filters on top and "8 of 12 collected", as Round 4 "Region and lists" draws). Items with no `municipality` count by the city read from the name (Round 4 note); a dam card counts by the dam's city, not where it is handed out.

- [ ] **Step 1: Write the failing tests** — Tokamachi: 8 of 12; Tokamachi Station (no municipality, added by hand) is in it; Back returns to the item (nav test).
- [ ] **Step 2: RUN TESTS `*CityScreenTest* *WideRoutesTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "The city in the box opens everything in that city"`

### Task 6.2: A type mark opens the list of that kind

Shrunk after 0.8.4: My Book already has a Collected / All choice (`CollectedFilter`, `ui/BookKinds.kt:404`, used by `GroupScreen` at 371–374), which records the owner's #301 decision ("one choice of two, Collected or All, Collected first"). The kind list reuses it instead of a new three-way filter.

**Files:**
- Modify: `ui/BookKinds.kt` (`KindScreen` line 244 gains `CollectedFilter`, opening on Collected; today it lists only what is collected, `mine` at line 256)
- Test: `ui/BookKindsTest.kt` (extend)

**Interfaces:**
- Produces: `fun kindList(key: String, rows: List<ItemRow>, collectedOnly: Boolean): List<ItemRow>` (on `BookKinds.rowsOf`), newest first; each row's circle counts the stamps at that station.
- **Owner to confirm** (question 9 at the top): a third "Not collected" choice; built without it. The spec still says this flow is "to be worked out"; built to the Round 4 "Region and lists" drawing (tap the stamp circle: "Station stamps", Collected first). The place-kind square opens the list of that place kind (stations, roadside stations).

- [ ] **Step 1: Write the failing tests** — 31 stamps at 27 stations from the fixture, newest first; Collected excludes what is still to collect; All holds both.
- [ ] **Step 2: RUN TESTS `*BookKindsTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "A type mark opens every collectible of that kind"`

### Task 6.3: The line page shows what each station has

**Files:**
- Modify: `ui/BookScreen.kt` (`LineScreen` line 427)
- Test: `ui/BookPagesTest.kt` (extend) or `ui/LineLabelsTest.kt`

**Interfaces:**
- Produces: `fun stationState(station: ItemRow?, kinds: List<TypeMark>, confirmedEmpty: Boolean): StationState` with `sealed interface StationState { data class Has(val marks: List<TypeMark>); object NotKnown; object NothingToCollect }`. Line page (Round 5): stations in line order with a dot each; under each name the kind icons (colour when collected, grey when not), or "Not known yet", or "Nothing to collect"; the station the page was opened from reads "This station"; a station with collectibles opens it; stations in another prefecture stay folded at the foot. Stations not in the app's line data (Round 5 used ja.wikipedia's 飯山線 list) are research for the pack, not this task.

- [ ] **Step 1: Write the failing tests** — the three states; "This station" mark by id.
- [ ] **Step 2: RUN TESTS** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Line page: what each station has, or not known yet"`

### Task 6.4: Every other fact leads somewhere

**Files:**
- Modify: `ui/ItemPageScreen.kt`, `ui/ItemBox.kt`
- Test: `ui/ItemBoxTest.kt` (extend)

**Interfaces:**
- Produces: `fun factTarget(line: BoxLine): FactTarget?` with `sealed interface FactTarget { object InfoTab; data class City(...); data class Line(val id: String); data class Kind(val key: String); object Finds }`: the collected day opens the finds on Info; a line tag opens the line page; the location opens the city page; the box's ">" opens Info and scrolls to it; the address (Info) opens Google Maps (5.2).

- [ ] **Step 1: Write the failing tests** — each line maps to its target; a line with no target is not drawn as tappable.
- [ ] **Step 2: RUN TESTS `*ItemBoxTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Each fact in the box leads somewhere useful"`

### Task 6.5: Roadside station names without Michi-no-Eki

**Files:**
- Modify: `ui/Format.kt` (`displayName` line 15 / `tileLabel` line 22: titles, boxes and lists go through `TileName.short` line 25 for ROADSIDE_STATION; `Places.name` line 185 already uses `tileLabel`)
- Modify: every list or title that calls `displayName` for a roadside station (search `displayName(` in `ui/BookScreen.kt`, `ui/BookKinds.kt`, `ui/NearbyViews.kt`, `ui/Timeline.kt`, `ui/Search.kt` result rows; the place rows in search added in 0.8.4, `ui/PlaceRows.kt`, list prefectures, cities and stations only and need no change)
- Test: `ui/TileNameTest.kt`, `ui/SearchTest.kt` (extend)

**Interfaces:**
- Produces: `fun Item.shownName(japanese: Boolean): String` (roadside: without 道の駅 / Michi-no-Eki; others as `displayName`); `fun Item.officialName(): String?` (the full name, 道の駅まつだいふるさと会館, shown once on Info).

- [ ] **Step 1: Write the failing tests** — "Matsudai Furusato Kaikan" in EN and まつだいふるさと会館 in JA; search for "michi-no-eki matsudai" and for "まつだいふるさと会館" both find it; no other kind changes.
- [ ] **Step 2: RUN TESTS `*TileNameTest* *SearchTest* *FormatTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: RUN TESTS `*`**; `assembleDebug`. **Commit** — `git commit -m "Roadside stations named without Michi-no-Eki; the full name once on Info"`; open PR 6.

## Phase 7: Card reading and Card details

Issue: "Keep and show what Meguri reads off a card, front and back".

### Task 7.1: Parse card text into detail pairs (pure)

**Files:**
- Create: `data/CardFields.kt`
- Test: `data/CardFieldsTest.kt` (reuse real card text from `CardCodeTest` and `PhotoRecutTest`)

**Interfaces:**
- Consumes: `CardCode.findAll`, `CoverCoords.parse`.
- Produces: `object CardFields { val MANHOLE_KEYS = listOf("code", "series", "lot", "cover_lat", "cover_lng", "release_date"); val DAM_KEYS = listOf("dam_name", "river", "dam_type", "height_m", "crest_length_m", "capacity", "completed", "purpose", "operator"); data class Field(val labelKey: String?, val rawLabel: String?, val value: String, val side: String); fun front(text: String, type: ItemType): List<Field>; fun back(text: String, type: ItemType): List<Field> }`. Dam keys from printed labels (河川名, 型式, 堤高, 堤頂長, 総貯水容量, 竣工/完成, 目的, 管理者); other backs keep the printed label.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun manholeFrontGivesCodeCoverAndLot() {
    val f = CardFields.front("15-100-A001\n37°54'49.2\"N 139°03'42.8\"E\n11-1-1-1", ItemType.MANHOLE_CARD)
    assertEquals("15-100-A001", f.single { it.labelKey == "code" }.value)
    assertEquals(37.913667, f.single { it.labelKey == "cover_lat" }.value.toDouble(), 1e-5)
    assertEquals("11-1-1-1", f.single { it.labelKey == "lot" }.value)
}
@Test fun damBackUsesFixedKeys() = assertEquals(listOf("river", "dam_type", "height_m", "crest_length_m"),
    CardFields.back("河川名：信濃川水系魚野川\n型式：重力式コンクリート\n堤高：48.0m\n堤頂長：200.0m", ItemType.DAM_CARD).map { it.labelKey })
@Test fun otherBacksKeepTheLabelAsPrinted() = assertEquals(listOf("標高", "山頂駅"), CardFields.back("標高　1,778m\n山頂駅：八海山ロープウェー", ItemType.PLACE_CARD).map { it.rawLabel })
@Test fun noiseGivesNothing() { assertTrue(CardFields.back("", ItemType.DAM_CARD).isEmpty()); assertTrue(CardFields.back("@@ ~~ ||", ItemType.PLACE_CARD).isEmpty()) }
```

- [ ] **Step 2: RUN TESTS `*CardFieldsTest*`** — FAIL; implement (a line counts only when label and value hold a letter or digit; at most 30 fields a side); RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Read the printed fields off a card, front and back"`

### Task 7.2: Store reads; Card details as one packed block

**Files:**
- Modify: `photo/CardUpright.kt` (keep the whole read text beside `code`: `var text: String? = null; private set`)
- Modify: `data/CollectionRepository.kt` (after `insertPhoto` in the add path at lines 393–409 and in the single-photo `recutPhoto` line 1014, which `recutPhotos` (line 974) calls: a STAMP-role card photo → `CardFields.front`; a BACK-role photo → `PhotoText.read` at 0° and 180°, the read with more fields → `CardFields.back`; `dao.replaceDetails(itemId, "card", rows)` only when rows are not empty)
- Create: `ui/CardDetailsRows.kt` (pure merge) and the Card details block in `ui/InfoBlocks.kt`
- Modify: both `strings.xml` (one string per key; "Card number", "Lot", "Theme", "Released", "City", "Read from your card")
- Test: `ui/CardDetailsRowsTest.kt` (create)

**Interfaces:**
- Produces: `data class DetailRow(val labelKey: String?, val rawLabel: String?, val value: String, val catalogueValue: String?, val fromCard: Boolean)`; `fun detailRows(item: Item, details: List<ItemDetail>): List<DetailRow>`; `fun packed(rows: List<DetailRow>): List<List<DetailRow>>` (two to a row).
- Card details (round 4/5): one block under one title, packed two to a row: series (with its badge) and released; theme and city; card number and lot (the lot with the small "read from your card" mark). Not one row each. On Info first for manhole cards, before the hand-out place.
- **Owner to confirm**: "theme" has no column (Round 5 drew "Bridges"); proposal: a pack column `theme`, row left out until then. **Owner to confirm**: what card number and lot mean. Round 5 explains card number as "the code printed at the top right of the card, 15-100-A001 (our reading, not yet confirmed: 15 Niigata Prefecture, 100 Niigata City, A001 the city's first design)" and lot as "the number read from your card; printed in lots of 2,000, what the marks mean still to confirm". The help text stays out of the app until confirmed.
- **Owner to confirm** (spec's open point): a read value that differs from the catalogue shows both (proposal, built: the read value with the catalogue value under it) or replaces; kept in `CardDetailsChoices.SHOW_BOTH_WHEN_DIFFERENT = true`.

- [ ] **Step 1: Write the failing tests** — a different read shows both and keeps the catalogue; an equal read shows once; the latest read wins; raw labels in printed order after keyed rows; `packed` of 6 rows gives 3 rows of 2, a 7th sits alone.
- [ ] **Step 2: RUN TESTS `*CardDetailsRowsTest*`** — FAIL; implement (no catalogue field on `Item` is ever written from a read; the cover from a read is still used only where the item has none, `ui/ScanCard.kt:302`); RUN — PASS.
- [ ] **Step 3: RUN TESTS `*`**; `assembleDebug`. **Commit** — `git commit -m "Card details in one block: what Meguri read off your card, beside the catalogue"`; open PR 7.

## Phase 8: Manhole GO items

Issue: "Card pages: the cover strip, hand-out status, mapcode, official text, nearby cards".

### Task 8.1: Cover strip, Seen from a Cover photo, status tag, official text

**Files:**
- Create: `ui/CoverStrip.kt` (pure state + the strip), `ui/CardHeader.kt` (pure text helpers)
- Modify: `ui/ItemPageScreen.kt` (the strip between the top box and the tabs, on every tab, manhole cards only)
- Modify: `ui/InfoBlocks.kt` ("Official hand-out text" folded at the end of Hand-out place, only when present)
- Test: `ui/CoverStripTest.kt`, `ui/CardHeaderTest.kt` (create)

**Interfaces:**
- Produces: `data class CoverStrip(val photoUri: String?, val lat: Double?, val lng: Double?, val seen: Boolean)`; `fun coverStrip(item: Item, photos: List<Photo>): CoverStrip?` (manhole cards only; `seen` when any photo has role `PhotoKind.MANHOLE`, the Cover label; `photoUri` that photo). The strip (Round 5 option C): cover photo, "Cover", a green "Seen", the position in degrees, and Show (opens the map at the cover: `MeguriMap`'s `focusOn` as `ui/NearbyScreen.kt:892` sets `placeAt`). Unknown position: one line "Cover position unknown" with Add. No "Seen on site" switch anywhere.
- Where the strip leads (owner, 2026-12-26): a tap opens a short Cover sheet, about one square picture tall, never the Photos tab: on the left the cover photo if there is one, else the generic cover icon; beside it a few lines: where the cover is, and Directions to the cover (`openCoverDirections`, `ui/Directions.kt:43`). Nothing more (no map, no long sheet); a wrong position is still fixed from `ItemEditSheet`'s cover field (`ui/ItemEdit.kt:72`).
- Produces: `fun statusTag(item: Item, ja: Boolean): String?`; `fun seriesBadge(series: String?, ja: Boolean): String?`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aCoverPhotoMarksItSeen() = assertTrue(coverStrip(a001, listOf(photo("c", PhotoKind.MANHOLE)))!!.seen)
@Test fun noCoverPhotoNotSeen() = assertFalse(coverStrip(a001, listOf(photo("f", PhotoKind.STAMP)))!!.seen)
@Test fun onlyManholeCardsHaveAStrip() = assertNull(coverStrip(damCard, emptyList()))
@Test fun unknownPositionStillShowsTheStrip() = assertNull(coverStrip(a001.copy(coverLat = null, coverLng = null), emptyList())!!.lat)
@Test fun suspendedWithItsDate() = assertEquals("Hand-out suspended since 7 Nov", statusTag(item.copy(handoutStatus = "suspended", handoutSince = "2026-11-07"), false))
@Test fun seriesBadge() { assertEquals("第1弾", seriesBadge("01", true)); assertEquals("Series 1", seriesBadge("01", false)); assertNull(seriesBadge("特別版", false)) }
```

- [ ] **Step 2: RUN TESTS `*CoverStripTest* *CardHeaderTest*`** — FAIL; implement; RUN — PASS. The status tag replaces today's Japanese note where the pack gives `handout_status`.
- [ ] **Step 3: Commit** — `git commit -m "Manhole cards: the cover strip on every tab, Seen from a Cover photo"`

### Task 8.2: Mapcode in Way there (research first)

**Files:**
- Create: `data/Mapcode.kt` (only if Step 1 finds an open algorithm)
- Test: `data/MapcodeTest.kt`

**Interfaces:**
- Produces: `object Mapcode { fun of(lat: Double, lng: Double): String? }` (null outside Japan). What it is (Round 5 note, for the APP_GUIDE): a short number code Japanese car navigation accepts in place of an address ("15 123 456*78"), worked out on the phone from the item's position; Copy puts it on the clipboard.

- [ ] **Step 1: Research, offline-computable and licensed.** Japanese car navigation uses DENSO's Japan mapcode; the Mapcode Foundation code (Apache 2.0) is a different system. Find which one Manhole GO shows, whether a licence-compatible algorithm exists, and its trademark terms. Record it in the PR. If none, stop: the mapcode row stays hidden; report to the owner.
- [ ] **Step 2: Write the failing test** with three reference points from the official converter (source in a comment); `assertNull(Mapcode.of(51.5, -0.1))`.
- [ ] **Step 3: RUN TESTS `*MapcodeTest*`** — FAIL; implement; RUN — PASS. Show it in Way there with Copy and a short "Copied" line.
- [ ] **Step 4: Commit** — `git commit -m "Mapcode for car navigation in Way there"`

### Task 8.3: Nearby cards

**Files:**
- Create: `ui/NearbyCards.kt` (pure pick + a small row of tiles), shown last on a card's Info tab
- Test: `ui/NearbyCardsTest.kt`

**Interfaces:**
- Consumes: `distanceM` (`location/LocationSource.kt:129`). Produces: `fun nearbyCards(item: Item, all: List<ItemRow>, max: Int = 6, withinM: Double = 20_000.0): List<Pair<ItemRow, Double>>`. A tile opens that card's page; Back returns.

- [ ] **Step 1: Write the failing tests** — measured from the card's place, not the phone; excludes itself; card kinds only; nearest first; no position gives an empty list.
- [ ] **Step 2: RUN TESTS `*NearbyCardsTest*`** — FAIL; implement; RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Card pages: nearby cards from this card's place"`; CHANGELOG, APP_GUIDE; RUN TESTS `*`; open PR 8.

## Phase 9: Share as a picture, and sources

Issue: link to #212 ("Share a find as an image, with templates", 0.9) for 9.2; "Where in the building and Last confirmed: sources" for 9.1 and 9.3.

### Task 9.1: Research sources for Where in the building and Last confirmed

**Files:**
- Modify: `tools/trip-catalog/README.md` (sources, terms, coverage by kind)

- [ ] **Step 1: Survey** the sources the catalogue already uses (behind `niigata-stations.json`, `niigata-ekitag.json`, manhole card hand-out pages, dam card pages) and station and operator pages, for where the stamp or card is inside the place, and for a dated "still handed out" note (Last confirmed beyond your own visits, spec round 4). Only sources whose terms allow reuse go further.
- [ ] **Step 2: Count coverage** per kind for Niigata and Tokyo; write the table in the README and the PR.
- [ ] **Step 3: Commit** — `git commit -m "Where in the building and last confirmed: sources and coverage"`

### Task 9.2: Share from the bottom bar

**Files:**
- Create: `ui/ShareFind.kt` (not `ui/ShareScreen.kt`, which handles shares coming in)
- Modify: `ui/ItemPageScreen.kt` (`BarAction.SHARE`)
- Test: `ui/ShareFindTest.kt`

**Interfaces:**
- Produces: `data class ShareCaption(val title: String, val code: String?, val place: String?, val day: String)`; `fun shareCaption(item, collectedAt, ja)` (uses `shownName`, 6.5); `fun renderShare(context, photoUri, caption): File` (`cacheDir/shared/find/find.jpg`); `fun shareFind(context, file)` (FileProvider `packageName + ".files"`, `ACTION_SEND`, `image/jpeg`). On a place page Share uses the place's picture and name.

- [ ] **Step 1: Write the failing tests** — caption in the app's language, code only for cards, place `placeName ?: municipality`, nothing about the phone's position.
- [ ] **Step 2: RUN TESTS `*ShareFindTest*`** — FAIL; implement (cover photo, else first card or stamp photo; a plain band under it; long side 1600 px; JPEG 90); RUN — PASS.
- [ ] **Step 3: Commit** — `git commit -m "Share a collected item as a picture"`

### Task 9.3: Pack columns through the tools

**Files:**
- Modify: `tools/trip-catalog/make_catalog.py` (and the scripts 9.1 picked) to write `building_spot`, `handout_status`, `handout_since`, `official_text`; line `colour` from the official colours (owner question 6 at the top: OpenStreetMap's line `colour` tag through `tools/trip-catalog/fetch_osm_lines.py`, which does not read it yet; 1.2)
- Modify: `tools/packs/make_packs.py` (keeps the columns; an older catalogue still builds)
- Modify: `tools/trip-catalog/trip-niigata.csv`, `app/src/main/assets/catalogue/trip-niigata.csv` (regenerated)
- Test: `tools/packs/test_make_packs.py` (create), `data/RegionPacksTest.kt` (extend)

- [ ] **Step 1: Write the failing tests** — a catalogue without the new columns builds the same packs (same checksums); one with them carries them; a pack row with `building_spot` imports it; an older row leaves an existing spot alone.
- [ ] **Step 2: Run** `python -m unittest tools/packs/test_make_packs.py` and RUN TESTS `*RegionPacksTest*` — FAIL; implement; both PASS.
- [ ] **Step 3: Regenerate**; read `git diff --stat`; spot-check five rows.
- [ ] **Step 4: Commit** — `git commit -m "Packs carry where in the building, hand-out status and official text"`; CHANGELOG, APP_GUIDE, `docs/CSV_FORMAT.md`; RUN TESTS `*`; open PR 9.

## Phase 10: Add photos screen and the photo editor (shipped in 0.8.4: cut)

Nothing left to build. Kept as a heading so the other phases keep their numbers.

- Old Task 10.1 (groups by what will happen, plain rows): shipped in #390. `AddPhotos.Outcome` is NEEDS_YOU / NEW / ADDS / ALREADY (`data/AddPhotos.kt`), group headers are pinned (`stickyHeader` in `ui/AddPhotosScreen.kt`), row ticks are gone and Skip sits in the photo's sheet (`OnePhotoSheet`). "Already added" (owner, 2026-12-26) and "Add anyway" are in. Tests: `AddPhotosReworkTest`, `AlreadyAddedTest`, `AlreadyAddedPocoTest`.
- Old Task 10.2 (stamp names only from a clear read; results stay): shipped in #390 (`StampClearReadTest`, `AddPhotosSameVisitTest`). After Add the list stays as "Added N photos" (`AddedList`); a result opens through `nav.openItem`, so Task 4.4 carries it to the new page.
- Old Task 10.3 (Circle, Square and Free only): shipped in #389 (`photo/EditFrame.kt:17`), guarded by `EditFrameTest` and `EditShapeTest`.

---

## Self-review notes

- **Spec coverage:** one layout for every collectible, tabs, top by shape, box and type marks (4.1–4.4); visit part without numbering (5.1–5.3); wide pictures full width, cut-out on no background (4.2); round 3 box facts, links and filters (4.3, 5.6, 6.1–6.4); stations' lines and one grid (5.5, 5.6); addresses to Google Maps with a data check (5.2); naming (6.5); round 4 lines, filters, photo labels, Directions/mapcode explained, goshuin price, card details packed, cover editable, Seen from a Cover photo, Last confirmed and Ask at (5.2–5.7, 7.2, 8.1, 8.2); round 5 cover strip (8.1); data, backup, CSV (Phase 1, 9.3); hours (2.1); reports (Phase 3); card reading (Phase 7); Manhole GO items (Phase 8, report reasons in 3.1); share (9.2); building spot and Last confirmed sources (9.1); Add photos and the photo editor shipped in 0.8.4 (Phase 10, cut).
- **Not mapped to code:** a catalogue cover photo source (none in any pack; the strip uses your Cover photo); mapcode depends on 8.2's research; map filters by status are later, as the spec says; looks (colour, polish) come later (spec).
- **Order:** Phases 1–3 can land before the page frame; Phases 5–8 need Phase 4; Phase 9 needs 6.5 (names) and 4.4 (the bar).
