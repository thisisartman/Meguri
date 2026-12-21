# Item Pages Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the one-size item sheet with a stamp family and a card family built from shared blocks, with the data, hours reading, in-app reports, card reading, Manhole GO items and picture sharing they need (target 0.8.5).

**Architecture:** Eight phases, one issue and one PR each, each shipping on its own. Data first (schema v12, two new kinds, Back photo slot), then the hours reader and the report form (both usable on today's sheet), then the families as pure `family()`/`blocks()` rules driving `ThingSheet` in `ui/PlaceScreen.kt`, then card reading into `item_detail`, the Manhole GO items, sharing, and the building-spot research. Each rule that decides something lives in a pure Kotlin function with a JVM unit test; Compose code only arranges what those functions return.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Room (schema export in `app/schemas`), Hilt, ML Kit Japanese text recognition, JUnit 4 unit tests under `app/src/test/java/io/github/thisisartman/collectibles/`, Python 3 pack tools under `tools/`.

**Spec:** `docs/superpowers/specs/2026-12-21-item-pages-design.md` (branch `experimental/docs/item_pages_design`). The code paths below were read on `experimental/feature/auto_crop` at 8be5af9; building starts after collectible groups and auto-crop merge into `testing`. Paths are relative to `app/src/main/java/io/github/thisisartman/collectibles/` unless they start with `app/`, `docs/` or `tools/`.

## Global Constraints

- Both locales for every string: `app/src/main/res/values/strings.xml` and `app/src/main/res/values-ja/strings.xml`, added in the same commit.
- Wording plain and short, in Meguri's own words; never "get", "got", "have", "things" or "chip" in UI text.
- Offline: nothing is fetched when a page is viewed. Everything shown comes from region packs, bundled data or the person's own data.
- Existing data is kept: migrations only add (no NOT NULL, no DEFAULT on added columns, nothing dropped); backup/restore, Add from a backup, and CSV export/import carry every new field.
- Phones and tablets: every block works in the phone sheet and in the wide layout (`ui/WideLayout.kt`, `ui/WidePages.kt`).
- Each PR adds its own lines under `CHANGELOG.md` `## [Unreleased]` (`### New` / `### Improved` / `### Fixed`) and updates `docs/APP_GUIDE.md`.
- Tests run inside the shared build lock, one Gradle run at a time. Command, written once here and called **RUN TESTS `<filter>`** in the tasks (run from the repo root):
  `python -c "import sys,subprocess;sys.path.insert(0,r'C:/Users/info_ithrue.com/.claude/jobs/61d24de6/tmp');from buildlock import BuildLock;l=BuildLock('item-pages');l.__enter__();r=subprocess.call(['gradlew.bat','-Dorg.gradle.jvmargs=-Xmx2g','--max-workers=1',':app:testDebugUnitTest','--tests',sys.argv[1]]);l.__exit__();sys.exit(r)" "<filter>"`
  Before each PR, run the same with filter `*` and `assembleDebug` added, and read the result.
- Commits: plain messages, no Claude attribution and no Co-Authored-By lines. Never force-push; never push to `testing` or `main`. One branch per phase from `testing` (`experimental/feature/item_pages_<n>_<name>`), one PR per phase, each linked to its issue.
- Mockup-gated tasks (marked **[MOCKUP]**) are built to the spec's proposals, with the choice kept in one named place so the mockup round can flip it.

## Review Focus

1. **An older backup restores.** A v11 backup (no `item_detail` table, no new item columns) restores and merges with every item, find and photo, and the new fields empty. Test in Task 1.3.
2. **A catalogue reload keeps what is the person's.** Reloading a pack keeps a `building_spot` the person typed and every `item_detail` row from a card read; a pack's hand-out status clears when the pack no longer says it. Test in Task 1.2.
3. **Hours that cannot be read.** Hours text the reader can't parse still shows as written, and the Call button shows whenever there is a phone number; with neither hours nor phone, the block hides. Test in Task 2.1 (pure `OpenBlock.of`).
4. **A report with gaps or odd text.** An item with no code, place or address, and a note with commas, quotes and line breaks, still gives one valid subject line (no line breaks) and a body with every field labelled. Test in Task 3.1.
5. **Noisy or repeated card reads.** An empty or noisy read writes no detail rows; reading the same card again replaces that card's earlier read rows (the latest `read_at` wins) and never touches catalogue rows. Test in Task 5.1 and Task 5.2.

---

## Phase 1: Data model and migration (schema v12)

Issue: "Item pages, part 1: new kinds, card backs and the fields the pages need".

### Task 1.1: Two new kinds and the Back photo slot

**Files:**
- Modify: `data/Entities.kt` (enum `ItemType`, `PhotoKind`, `AutoCover.makesCover`)
- Modify: `data/CollectibleGroups.kt` (`CollectibleGroups.of(type)`)
- Modify: `ui/FindPhotos.kt:74` (`photoKinds`)
- Modify: every exhaustive `when` over `ItemType` that the compiler flags. Known: `alerts/AlertNotifier.kt`, `alerts/AlertSettings.kt`, `data/PhotoBundle.kt`, `data/StampRoute.kt`, `ui/AlertsSection.kt`, `ui/BookKinds.kt`, `ui/BookScreen.kt`, `ui/CollectionCheck.kt`, `ui/CollectionDeck.kt`, `ui/CustomTypes.kt`, `ui/Format.kt`, `ui/ItemEdit.kt`, `ui/MainViewModel.kt`, `ui/MapScreen.kt`, `ui/Marks.kt`, `ui/NewItemScreen.kt`, `ui/NotebookScreen.kt`, `ui/Places.kt`, `ui/QuickCollect.kt`, `ui/Theme.kt`, `ui/ThingDetails.kt` (`placeLabel`), `ui/TripReportScreen.kt`
- Create: `app/src/main/res/drawable/ic_type_place_card.xml`, `app/src/main/res/drawable/ic_type_ferry.xml` (from `tools/icons`, same style as `ic_type_dam`)
- Modify: both `strings.xml` (kind names, Back slot name)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/ItemKindsTest.kt` (create), `app/src/test/java/io/github/thisisartman/collectibles/ui/PlacePhotoSlotsTest.kt` (extend)

**Interfaces:**
- Produces: `ItemType.PLACE_CARD`, `ItemType.FERRY_STAMP` (appended at the end, stored by name, so no SQL); `PhotoKind.BACK = "back"`; `fun photoKinds(type: ItemType, group: CollectibleGroup? = CollectibleGroups.of(type)): List<String>`; `fun isCardKind(type: ItemType, group: CollectibleGroup?): Boolean` in `data/CollectibleGroups.kt` (true when the effective group is CARDS).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun newKindsSitInTheirGroups() {
    assertEquals(CollectibleGroup.CARDS, CollectibleGroups.of(ItemType.PLACE_CARD))
    assertEquals(CollectibleGroup.STAMPS, CollectibleGroups.of(ItemType.FERRY_STAMP))
    assertEquals(ItemType.entries.size - 2, ItemType.entries.indexOf(ItemType.PLACE_CARD)) // appended, older names keep their place
}
@Test fun everyCardKindHasABackSlot() {
    listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD).forEach { assertTrue(PhotoKind.BACK in photoKinds(it)) }
    assertTrue(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.CARDS))   // a category of your own in Cards
    assertFalse(PhotoKind.BACK in photoKinds(ItemType.CUSTOM, CollectibleGroup.STAMPS))
    assertFalse(PhotoKind.BACK in photoKinds(ItemType.FERRY_STAMP))
    assertEquals(PhotoKind.STAMP, photoKinds(ItemType.PLACE_CARD).first())               // the front stays first
}
@Test fun aBackIsNeverTheDisplayPicture() {
    assertTrue(AutoCover.makesCover(ItemType.PLACE_CARD, PhotoKind.STAMP))
    assertFalse(AutoCover.makesCover(ItemType.PLACE_CARD, PhotoKind.BACK))
    assertTrue(AutoCover.makesCover(ItemType.FERRY_STAMP, PhotoKind.STAMP))
}
```

- [ ] **Step 2: RUN TESTS `*ItemKindsTest*`** — expected FAIL (unresolved `PLACE_CARD`).
- [ ] **Step 3: Add the kinds, `PhotoKind.BACK`, the new `photoKinds` signature and `isCardKind`; give every flagged `when` a branch** (PLACE_CARD behaves as DAM_CARD, FERRY_STAMP as MUSEUM_STAMP, unless the branch is about manhole codes). Call sites of `photoKinds` that know the item's category pass `CollectibleGroups.of(customType)` for CUSTOM items. Add colours in `ui/Theme.kt`, icons in `ui/Marks.kt`, My Book groups in `ui/BookKinds.kt`, both locales. The Back square shows on the item page through the existing `ItemPhotos` slots.
- [ ] **Step 4: RUN TESTS `*ItemKindsTest* *PlacePhotoSlotsTest* *BookKindsTest* *BookGroupsTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Place cards and ferry stamps as kinds; a Back photo on every card"`

### Task 1.2: Schema v12: item fields and the `item_detail` table

**Files:**
- Modify: `data/Entities.kt` (`Item`, new entity `ItemDetail`)
- Modify: `data/CollectiblesDb.kt` (`VERSION = 12`, `SQL_11_12`, `MIGRATION_11_12`, `MIGRATIONS`, `entities`)
- Modify: `data/CollectionDao.kt` (detail queries)
- Modify: `data/Csv.kt` (`CatalogRow`: new optional columns, `toItem` rules), `data/CatalogAndBackup.kt` (`catalogRowChanges`)
- Create: `app/schemas/io.github.thisisartman.collectibles.data.CollectiblesDb/12.json` (Room export from the build)
- Modify: `app/src/androidTest/java/io/github/thisisartman/collectibles/data/MigrationTest.kt` (v11 to v12 case)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/ItemPagesSchemaTest.kt` (create, style of `PhotoFilterSchemaTest`)

**Interfaces:**
- Produces, on `Item` (all nullable, after `lineName`): `buildingSpot: String?` (`building_spot`), `handoutStatus: String?` (`handout_status`: `"suspended"` or `"ended"`), `handoutSince: String?` (`handout_since`, ISO `yyyy-MM-dd`), `officialText: String?` (`official_text`), `coverSeenAt: Long?` (`cover_seen_at`).
- Produces: `@Entity(tableName = "item_detail") data class ItemDetail(id: String, itemId: String /* item_id, FK item CASCADE, indexed */, labelKey: String?, rawLabel: String?, value: String, source: String /* "catalogue" | "card" */, side: String? /* "front" | "back" */, seq: Int, readAt: Long?)`. Exactly one of `labelKey`, `rawLabel` is set.
- Produces in `CollectionDao`: `fun details(itemId: String): Flow<List<ItemDetail>>`, `suspend fun allDetails(): List<ItemDetail>`, `suspend fun insertDetails(rows: List<ItemDetail>)`, `suspend fun deleteDetails(itemId: String, source: String)`, `suspend fun deleteAllDetails()`, `@Transaction suspend fun replaceDetails(itemId: String, source: String, rows: List<ItemDetail>)`.
- Produces: pack/CSV columns `building_spot`, `handout_status`, `handout_since`, `official_text` (named apart from the existing `availability` column, which means confirmed/unconfirmed and stays as it is).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun v12AddsNullableColumnsAndOneTable() {
    assertEquals(11 to 12, CollectiblesDb.MIGRATION_11_12.startVersion to CollectiblesDb.MIGRATION_11_12.endVersion)
    val alters = CollectiblesDb.SQL_11_12.filter { it.startsWith("ALTER") }
    assertEquals(5, alters.size)
    assertTrue(alters.none { "NOT NULL" in it || "DEFAULT" in it })
    listOf("building_spot" to "TEXT", "handout_status" to "TEXT", "handout_since" to "TEXT", "official_text" to "TEXT", "cover_seen_at" to "INTEGER")
        .forEach { (c, t) -> assertTrue(c, alters.any { "`$c` $t" in it }) }
    assertTrue(CollectiblesDb.SQL_11_12.any { "CREATE TABLE IF NOT EXISTS `item_detail`" in it && "ON DELETE CASCADE" in it })
}
@Test fun theExportedV12SchemaMatchesTheMigration() { /* as PhotoFilterSchemaTest: 12.json has each column nullable and the item_detail CREATE text equals the one in SQL_11_12 */ }
@Test fun aReloadKeepsWhatIsYours() {
    val mine = item.copy(buildingSpot = "改札横", handoutStatus = "suspended", handoutSince = "2026-11-07")
    val row = catalogRow(buildingSpot = null, handoutStatus = null, availability = "confirmed")
    val after = row.toItem(mine, "x", 2)
    assertEquals("改札横", after.buildingSpot)          // the pack has none: yours stays
    assertNull(after.handoutStatus)                     // a sourceless pack speaks for the row: the old status clears
    assertEquals("ボックス内", catalogRow(buildingSpot = "ボックス内").toItem(mine.copy(editedAt = null), "x", 2).buildingSpot)
}
@Test fun aStatusChangeCountsAsAChange() { assertTrue(catalogRowChanges(item, item.copy(handoutStatus = "ended"))) }
```

- [ ] **Step 2: RUN TESTS `*ItemPagesSchemaTest*`** — expected FAIL.
- [ ] **Step 3: Add the columns, `ItemDetail`, `SQL_11_12` (a `List<String>` as `SQL_10_11`), the migration and the DAO queries; build once so Room writes `12.json`, and check the `CREATE TABLE` in it equals the one in `SQL_11_12`.** `toItem`: `buildingSpot = buildingSpot ?: existing?.buildingSpot`; `handoutStatus`/`handoutSince`/`officialText` follow `notes` (a row with `availability` replaces, else `?: existing`); `coverSeenAt = existing?.coverSeenAt`. Add the v11-to-v12 case to `MigrationTest` (an item row written at v11 reads back at v12 with the new fields null).
- [ ] **Step 4: RUN TESTS `*ItemPagesSchemaTest* *CatalogTest* *CoverColumnsTest* *CollectibleGroupsTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Schema 12: building spot, hand-out status, official text, cover seen, card details"`

### Task 1.3: Backup, restore, merge and CSV carry the new data; building spot editable

**Files:**
- Modify: `data/BackupRestore.kt` (`AllRows` gains `details: List<ItemDetail>`; `readBackup`, `replaceAll` (delete details before items, insert after items), `phoneRows`, `RestoreGuard.changed`)
- Modify: `data/BackupMerge.kt` (`Plan`/`MergeOps`: details of added items come along; details of an item on both sides are united by `id`)
- Modify: `data/CatalogAndBackup.kt` (`itemsCsv` gains the five columns; new `detailsCsv(details: List<ItemDetail>)` written into the backup zip next to the items list)
- Modify: `ui/ItemEdit.kt` (`ItemEditSheet`: a one-line "Where in the building" field, max two lines)
- Modify: `docs/CSV_FORMAT.md` (four catalogue columns; `item_detail` in the backup), `docs/APP_GUIDE.md`, `CHANGELOG.md`
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/BackupMergeTest.kt`, `BackupCsvTest.kt`, `RestoreGuardTest.kt` (extend); `app/src/androidTest/.../BackupRestoreTest.kt` (v11 backup case)

**Interfaces:**
- Consumes: `ItemDetail`, `CollectionDao.allDetails/insertDetails/deleteAllDetails` (Task 1.2).
- Produces: `AllRows(items, finds, photos, lines, lineStations, collectionTypes, details: List<ItemDetail> = emptyList())`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun theItemsListCarriesTheNewFields() { /* itemsCsv header contains building_spot, handout_status, handout_since, official_text, cover_seen_at; values round-trip through Csv.parse, null as "" */ }
@Test fun detailsListHasOneRowPerDetail() { /* detailsCsv: header id,item_id,label_key,raw_label,value,source,side,seq,read_at; a raw label with a comma and a newline parses back unchanged */ }
@Test fun aChangedDetailStopsARestore() { assertTrue(RestoreGuard.changed(rows, rows.copyWithDetails(listOf(d1.copy(value = "x"))))) }
@Test fun mergeBringsTheDetailsOfAnAddedItem() { /* backup has item B + 2 details; phone lacks B; plan adds B and both details */ }
@Test fun anOlderBackupMergesWithNoDetails() { /* backup AllRows with details = emptyList(): plan has no detail ops, phone details untouched */ }
```

In `BackupRestoreTest` (androidTest): restore a v11 database file; every item, find and photo comes back and `allDetails()` is empty.

- [ ] **Step 2: RUN TESTS `*BackupCsvTest* *BackupMergeTest* *RestoreGuardTest*`** — expected FAIL.
- [ ] **Step 3: Implement as listed under Files.** "Where in the building" in Edit saves through the existing edit path (sets `editedAt`), so a reload leaves it alone.
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; then `assembleDebug`.
- [ ] **Step 5: Commit** — `git commit -m "Backups, merges and CSV carry card details and the new item fields"`; open PR 1.

## Phase 2: Hours reader widening

Issue: "Hours that say to check with the place show as written, with Call".

### Task 2.1: Read 「営業日は施設に確認」 and fall back to raw text plus Call

**Files:**
- Modify: `data/OpeningHours.kt` (the `approximate = true` take-list near line 175)
- Create: `ui/OpenBlock.kt` (pure: what the Open now and call block shows)
- Modify: `ui/ThingDetails.kt` (`Facts` uses `OpenBlock.of`)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/OpeningHoursTest.kt` (extend), `app/src/test/java/io/github/thisisartman/collectibles/ui/OpenBlockTest.kt` (create)

**Interfaces:**
- Produces: `data class OpenBlock(val status: OpeningHours.Status?, val approximate: Boolean, val rawText: String?, val phone: String?)` with `companion fun of(item: Item, at: LocalDateTime): OpenBlock?` — null when there are no hours, no closed days and no phone. `phone` is the dialable digits (as `Facts` does today).

- [ ] **Step 1: Write the failing tests**

```kotlin
// OpeningHoursTest: 15-100-A001, as in the catalogue
private val a001 = "10:00～17:00（水曜、年末年始を除く。営業日は施設に確認）"
@Test fun checkWithThePlaceIsReadAsMayVary() {
    assertEquals(Status.ClosedToday, status(a001, time = "2026-12-23T10:00"))                 // Wednesday
    assertEquals(Status.OpenUntil(LocalTime.of(17, 0)), status(a001, time = "2026-12-24T10:00")) // Thursday
    assertTrue(OpeningHours.parse(a001, null)!!.approximate)
    assertEquals(Status.ClosedToday, status(a001, time = "2026-12-30T12:00"))                 // 年末年始
}
// OpenBlockTest
@Test fun unreadHoursShowAsWrittenWithCall() {
    val b = OpenBlock.of(item(hours = "要予約、詳しくはお問い合わせください", phone = "025-378-4101"), at)!!
    assertNull(b.status); assertEquals("要予約、詳しくはお問い合わせください", b.rawText); assertEquals("0253784101", b.phone)
}
@Test fun callShowsWithNoHours() { assertEquals("0253784101", OpenBlock.of(item(hours = null, phone = "025-378-4101"), at)!!.phone) }
@Test fun nothingToShowHidesTheBlock() { assertNull(OpenBlock.of(item(hours = null, closed = null, phone = null), at)) }
```

- [ ] **Step 2: RUN TESTS `*OpeningHoursTest* *OpenBlockTest*`** — expected FAIL (A001 parses to null).
- [ ] **Step 3: Add `営業日は施設に確認|営業日は要確認|施設に確認` to the approximate take-list; implement `OpenBlock.of`; `Facts` shows the status line when present, the hours text always, and a Call button with the number beside it** (the full block layout comes in Task 4.2; here only the fallback and Call).
- [ ] **Step 4: RUN TESTS `*OpeningHoursTest* *OpenBlockTest*`** — expected PASS; the existing catalogue sweep in `OpeningHoursTest` still passes.
- [ ] **Step 5: Commit** — `git commit -m "Hours that say to check with the place are read, and unread hours keep Call"`; CHANGELOG (Fixed), APP_GUIDE; open PR 2.

## Phase 3: Report form and email

Issue: "Report from the item page by email, in place of the GitHub forms".

### Task 3.1: Report content (pure) and a shared mail sender

**Files:**
- Modify: `data/CatalogueReport.kt` (drop `url`; keep `label`; add report kinds, issues and the mail text)
- Modify: `ui/Feedback.kt` (move the mail-app intent code out of `Feedback.send` into `fun sendMail(context: Context, subject: String, body: String, attachments: List<File> = emptyList()): Boolean`; `Feedback.send` calls it)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/CatalogueReportTest.kt` (rewrite), `app/src/test/java/io/github/thisisartman/collectibles/ui/FeedbackTest.kt` (still passes)

**Interfaces:**
- Produces:
  - `enum class ReportKind { AVAILABILITY, CORRECTION, ADD }`
  - `enum class ReportIssue(val kind: ReportKind)` — AVAILABILITY: `OUT_OF_STOCK` (out of stock or hand-out ended), `HOURS_WRONG`, `NOT_HERE` (not handed out at this place), `MAP_WRONG` (the map position is wrong), `OTHER`; CORRECTION: `NAME`, `PLACE`, `HOURS`, `CODE_OR_SERIES`, `OTHER_CORRECTION`; ADD: `NEW_ITEM`, `NEW_PLACE`. The availability list is the Manhole GO set the owner picked later in the spec (it replaces the earlier list with "closed when it should be open").
  - `sealed interface ReportWhen { object Now; data class Until(val date: LocalDate); data class Between(val from: LocalDate, val to: LocalDate) }`
  - `data class Report(val kind: ReportKind, val issue: ReportIssue, val whenAt: ReportWhen, val note: String, val item: Item, val appVersion: String, val today: LocalDate)`
  - `fun CatalogueReport.subject(r: Report): String` and `fun CatalogueReport.body(r: Report): String` (English field labels, fixed order, so the mailbox can be parsed)

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun subjectFollowsTheFixedFormat() {
    assertEquals("Availability: 15-100-A001 新潟古町まちみなと情報館, out of stock",
        CatalogueReport.subject(report(issue = ReportIssue.OUT_OF_STOCK)))
}
@Test fun bodyHasEveryFieldInOrder() {
    val lines = CatalogueReport.body(report(whenAt = ReportWhen.Until(LocalDate.of(2027, 1, 10)), note = "箱が空")).lines()
    assertEquals(listOf("Issue:", "When:", "Note:", "Item:", "Code:", "Place:", "Address:", "App:", "Date:"),
        lines.filter { it.contains(':') }.map { it.substringBefore(':') + ":" }.take(9))
    assertTrue("When: until 2027-01-10" in lines)
}
@Test fun gapsAndOddNotesStillGiveOneLineSubject() {
    val r = report(item = item.copy(code = null, placeName = null, address = null), note = "a, \"b\"\nc")
    assertFalse('\n' in CatalogueReport.subject(r))
    assertTrue(CatalogueReport.body(r).contains("Code: -"))
    assertTrue(CatalogueReport.body(r).contains("a, \"b\"\nc"))   // the note is kept as typed, under its label
}
@Test fun noPositionOfTheReporterIsSent() { assertFalse(Regex("""\d+\.\d{4,}""").containsMatchIn(CatalogueReport.body(report()).substringBefore("Item:"))) }
```

- [ ] **Step 2: RUN TESTS `*CatalogueReportTest*`** — expected FAIL.
- [ ] **Step 3: Implement the types, `subject`, `body` and `sendMail`.** `To` is `Feedback.TO`. Subject name part is `code ?: nameJa`, place part is `placeName ?: municipality ?: ""`, trimmed and line breaks replaced by spaces. The ADD body carries the item's map position, as the GitHub form did.
- [ ] **Step 4: RUN TESTS `*CatalogueReportTest* *FeedbackTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Reports as a ready email: fixed subject and body"`

### Task 3.2: The report sheet, in place of every GitHub link on item pages

**Files:**
- Create: `ui/ReportSheet.kt` (`ModalBottomSheet` with the guarded-discard pattern of `FeedbackSheet`)
- Modify: `ui/PlaceScreen.kt` (`ThingMenu` ~line 1005: the three items open the sheet; the tile path ~line 389: `onTellCatalogue` opens the sheet with `ReportKind.AVAILABILITY`)
- Modify: `ui/StationTiles.kt` (dialog text and button wording, `tile_tell_catalogue` reworded to report)
- Modify: both `strings.xml`, `ui/WhatsNew.kt` (the 0.6 line that points at the ⋮ menu stays; add nothing there), `CHANGELOG.md`, `docs/APP_GUIDE.md`

**Interfaces:**
- Consumes: `ReportKind`, `ReportIssue`, `ReportWhen`, `Report`, `CatalogueReport.subject/body`, `sendMail` (Task 3.1).
- Produces: `@Composable fun ReportSheet(item: Item, kind: ReportKind, onDismiss: () -> Unit)`.

- [ ] **Step 1: Write the failing test** — in `CatalogueReportTest`: `@Test fun eachKindListsOnlyItsIssues() { assertEquals(5, ReportIssue.entries.count { it.kind == ReportKind.AVAILABILITY }); ReportKind.entries.forEach { k -> assertTrue(ReportIssue.entries.any { it.kind == k }) } }` and a source check: `assertFalse(File("src/main/java/io/github/thisisartman/collectibles/ui/PlaceScreen.kt").readText().contains("github.com"))` (same for `StationTiles.kt`).
- [ ] **Step 2: RUN TESTS `*CatalogueReportTest*`** — expected FAIL (PlaceScreen still links to GitHub).
- [ ] **Step 3: Build the sheet** — issue as a radio list; When as Now (default) / Until a date / From–to dates via the existing `DateDialog`; an optional note (one field, 300 characters); Send calls `sendMail` and closes; when no mail app exists, a short line says so and the sheet stays. Log `vm.log.i("Report", "Sent the <kind> report")` only after `sendMail` returns true.
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; `assembleDebug`.
- [ ] **Step 5: Commit** — `git commit -m "Report availability, a correction or a new place from the item page by email"`; open PR 3.

## Phase 4: Page families and their blocks

Issue: "Item pages: a stamp page and a card page".

### Task 4.1: Families and block order (pure)

**Files:**
- Create: `ui/ItemPage.kt` (pure rules only)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/ItemPageTest.kt`

**Interfaces:**
- Consumes: `isCardKind(type, group)` (Task 1.1).
- Produces:
  - `enum class PageFamily { STAMP, CARD }`; `enum class Block { CARD, CARD_DETAILS, WHERE_IN_BUILDING, OPEN_AND_CALL, GETTING_THERE, PHOTOS_AND_FINDS, HAND_OUT_PLACE /* folded heading holding WHERE_IN_BUILDING, OPEN_AND_CALL, GETTING_THERE */, REPORT }`
  - `fun family(type: ItemType, group: CollectibleGroup?): PageFamily`
  - `fun blocks(family: PageFamily, collected: Boolean, digital: Boolean): List<Block>`

- [ ] **Step 1: Write the failing tests** (expected lists are the spec's Order section)

```kotlin
@Test fun stampOrder() = assertEquals(listOf(WHERE_IN_BUILDING, OPEN_AND_CALL, GETTING_THERE, PHOTOS_AND_FINDS, REPORT), blocks(STAMP, false, false))
@Test fun digitalHasNoOpenNow() = assertFalse(OPEN_AND_CALL in blocks(STAMP, false, digital = true))
@Test fun cardBeforeCollecting() = assertEquals(listOf(CARD, OPEN_AND_CALL, WHERE_IN_BUILDING, GETTING_THERE, CARD_DETAILS, REPORT), blocks(CARD, false, false))
@Test fun cardOnceCollected() = assertEquals(listOf(CARD, CARD_DETAILS, PHOTOS_AND_FINDS, HAND_OUT_PLACE, REPORT), blocks(CARD, true, false))
@Test fun familiesByKindAndGroup() {
    listOf(ItemType.EKI_STAMP, ItemType.MUSEUM_STAMP, ItemType.ROADSIDE_STATION, ItemType.GOSHUIN, ItemType.PLACE, ItemType.FERRY_STAMP, ItemType.EKITAG)
        .forEach { assertEquals(it.name, STAMP, family(it, CollectibleGroups.of(it))) }
    listOf(ItemType.MANHOLE_CARD, ItemType.DAM_CARD, ItemType.PLACE_CARD).forEach { assertEquals(CARD, family(it, CollectibleGroups.of(it))) }
    assertEquals(CARD, family(ItemType.CUSTOM, CollectibleGroup.CARDS)); assertEquals(STAMP, family(ItemType.CUSTOM, CollectibleGroup.OWN))
}
```

- [ ] **Step 2: RUN TESTS `*ItemPageTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** `digital` is true when the effective group is `DIGITAL`.
- [ ] **Step 4: RUN TESTS `*ItemPageTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Item page families and their block order"`

### Task 4.2: The blocks, and `ThingSheet` arranged by family **[MOCKUP: empty "Where in the building"; card block without a back]**

**Files:**
- Create: `ui/ItemBlocks.kt` (one `@Composable` per block; each returns without drawing when it has nothing)
- Modify: `ui/PlaceScreen.kt` (`ThingSheet` ~line 790: header and Collect row stay; the rest is `blocks(...)` mapped to composables)
- Modify: `ui/ThingDetails.kt` (`Facts` split into the Open now and call and Getting there blocks; `placeLines`, `FactRow` reused)
- Modify: `ui/StationTiles.kt` only if the stamp tile no longer opens `ThingSheet` (it should still: station page stays as built)
- Modify: `ui/WidePages.kt` (the wide sheet uses the same composables)
- Modify: both `strings.xml`, `CHANGELOG.md`, `docs/APP_GUIDE.md`
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/ItemPageTest.kt` (extend)

**Interfaces:**
- Consumes: `family`, `blocks`, `Block` (4.1); `OpenBlock.of` (2.1); `ReportSheet` (3.2); `PhotoKind.BACK`, `Item.buildingSpot` (Phase 1).
- Produces: `object ItemPageChoices { const val EMPTY_SPOT_ASKS = true; const val SINGLE_SIDED_CARD_FULL_WIDTH = true }` — the two mockup-round switches; `fun cardSides(photos: List<Photo>, catalogueUri: String?): CardSides` with `data class CardSides(val front: String?, val back: String?, val fromCatalogue: Boolean)`; `fun spotLine(item: Item): SpotLine?` with `sealed interface SpotLine { data class Text(val text: String); object AskToAdd }`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun cardUsesYourPhotosFrontAndBack() {
    val s = cardSides(listOf(photo("f", PhotoKind.STAMP), photo("b", PhotoKind.BACK)), catalogueUri = "file:c.jpg")
    assertEquals("f" to "b", s.front to s.back); assertFalse(s.fromCatalogue)
}
@Test fun beforeCollectingTheCatalogueCardShows() { assertEquals(CardSides("file:c.jpg", null, true), cardSides(emptyList(), "file:c.jpg")) }
@Test fun aBackAloneStillShows() { assertEquals("b", cardSides(listOf(photo("b", PhotoKind.BACK)), null).back) }
@Test fun emptySpotAsksToAddWhileTheProposalStands() { assertEquals(SpotLine.AskToAdd, spotLine(item.copy(buildingSpot = null))) }
@Test fun spotTextIsTrimmedToTwoLines() { assertEquals("改札横\n北口", (spotLine(item.copy(buildingSpot = "改札横\n北口\n三行目")) as SpotLine.Text).text) }
```

- [ ] **Step 2: RUN TESTS `*ItemPageTest*`** — expected FAIL.
- [ ] **Step 3: Build the blocks** to the spec's Blocks section: Where in the building (text, or "Not known yet, add it" opening Edit when `EMPTY_SPOT_ASKS`, else hidden); Open now and call (status line, hours and closed days under it, Call button with the number, side by side; raw text when unread); Getting there (place name for card hand-out places, address, Directions with distance, as today); The card (front large; back beside it on tablets and under it on phones; tap swaps, hold opens full screen; catalogue picture from `CardPictures` before collection, else the kind's icon; one side full width when `SINGLE_SIDED_CARD_FULL_WIDTH`); Card details (placeholder list of catalogue fields `code`, `series`, `release_date`, `cover` until Phase 5 fills `item_detail`); Your photos and finds (today's `ItemPhotos` and `CollectionRow` list); Hand-out place (one folded heading, closed by default, holding the three place blocks); Report (opens `ReportSheet`). Hours and Call are never placed below photos on a stamp page.
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; `assembleDebug`; check by hand on a phone and on a tablet emulator: a station stamp, a manhole card before and after collecting, an Ekitag, a custom card category.
- [ ] **Step 5: Commit** — `git commit -m "Stamp and card pages built from shared blocks"`; open PR 4.

## Phase 5: Card reading of printed fields and backs

Issue: "Keep and show what Meguri reads off a card, front and back".

### Task 5.1: Parse card text into detail pairs (pure)

**Files:**
- Create: `data/CardFields.kt`
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/CardFieldsTest.kt` (OCR text strings as input; reuse any real card text already in `CardCodeTest`/`PhotoRecutTest`)

**Interfaces:**
- Consumes: `CardCode.findAll`, `CoverCoords.parse`.
- Produces: `object CardFields { val MANHOLE_KEYS = listOf("code", "series", "lot", "cover_lat", "cover_lng", "release_date"); val DAM_KEYS = listOf("dam_name", "river", "dam_type", "height_m", "crest_length_m", "capacity", "completed", "purpose", "operator"); data class Field(val labelKey: String?, val rawLabel: String?, val value: String, val side: String); fun front(text: String, type: ItemType): List<Field>; fun back(text: String, type: ItemType): List<Field> }`. Dam keys map from printed labels (`河川名`→river, `型式`→dam_type, `堤高`→height_m, `堤頂長`→crest_length_m, `総貯水容量`→capacity, `竣工`/`完成`→completed, `目的`→purpose, `管理者`→operator); any other card's back gives `rawLabel` + value per `label：value` or `label value` line, as printed.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun manholeFrontGivesCodeAndCover() {
    val f = CardFields.front("15-100-A001\n37°54'49.2\"N 139°03'42.8\"E\n01 / 001", ItemType.MANHOLE_CARD)
    assertEquals("15-100-A001", f.single { it.labelKey == "code" }.value)
    assertEquals(37.913667, f.single { it.labelKey == "cover_lat" }.value.toDouble(), 1e-5)
}
@Test fun damBackUsesFixedKeys() {
    val f = CardFields.back("河川名：信濃川水系魚野川\n型式：重力式コンクリート\n堤高：48.0m\n堤頂長：200.0m", ItemType.DAM_CARD)
    assertEquals(listOf("river", "dam_type", "height_m", "crest_length_m"), f.map { it.labelKey })
}
@Test fun otherBacksKeepTheLabelAsPrinted() {
    val f = CardFields.back("標高　1,778m\n山頂駅：八海山ロープウェー", ItemType.PLACE_CARD)
    assertEquals(listOf("標高", "山頂駅"), f.map { it.rawLabel }); assertTrue(f.all { it.labelKey == null })
}
@Test fun noiseGivesNothing() { assertTrue(CardFields.back("", ItemType.DAM_CARD).isEmpty()); assertTrue(CardFields.back("@@ ~~ ||", ItemType.PLACE_CARD).isEmpty()) }
```

- [ ] **Step 2: RUN TESTS `*CardFieldsTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** A line counts only when both label and value hold a letter or digit; at most 30 fields per side.
- [ ] **Step 4: RUN TESTS `*CardFieldsTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Read the printed fields off a card, front and back"`

### Task 5.2: Store reads when a card photo is added; show read and catalogue values **[MOCKUP: read values vs catalogue]**

**Files:**
- Modify: `photo/CardUpright.kt` (keep the whole read text: `var text: String? = null; private set`, set beside `code`)
- Modify: `data/CollectionRepository.kt` (after `insertPhoto` in the gallery/tile/scan path ~line 375–410 and in `recutPhoto`: STAMP-role card photo → `CardFields.front(upright.text)`; BACK-role photo → read with `PhotoText.read` on the cut card at 0° and 180°, keeping the read with more fields → `CardFields.back`; then `dao.replaceDetails(itemId, "card", rows)` only when rows are not empty)
- Modify: `ui/ItemBlocks.kt` (Card details block reads `dao.details(itemId)`; labels from keys in both locales, raw labels as printed)
- Create: `ui/CardDetailsRows.kt` (pure merge)
- Modify: both `strings.xml` (one string per key in `MANHOLE_KEYS` and `DAM_KEYS`, plus "read from your card")
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/CardDetailsRowsTest.kt`

**Interfaces:**
- Consumes: `CardFields` (5.1), `ItemDetail`, `CollectionDao.replaceDetails` (1.2).
- Produces: `object CardDetailsChoices { const val SHOW_BOTH_WHEN_DIFFERENT = true }`; `data class DetailRow(val labelKey: String?, val rawLabel: String?, val value: String, val catalogueValue: String?, val fromCard: Boolean)`; `fun detailRows(item: Item, details: List<ItemDetail>): List<DetailRow>` — catalogue fields come from `Item` (`code`, `series`, `releaseDate`, `coverLat/coverLng`), card rows from `details`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aDifferentReadShowsBothAndKeepsTheCatalogue() {
    val r = detailRows(item.copy(code = "15-100-A001"), listOf(detail("code", "15-100-A007", readAt = 5))).single { it.labelKey == "code" }
    assertEquals("15-100-A007", r.value); assertEquals("15-100-A001", r.catalogueValue); assertTrue(r.fromCard)
}
@Test fun anEqualReadShowsOnce() { assertNull(detailRows(item.copy(code = "15-100-A001"), listOf(detail("code", "15-100-A001"))).single { it.labelKey == "code" }.catalogueValue) }
@Test fun theLatestReadWins() { assertEquals("B", detailRows(item, listOf(detail("river", "A", readAt = 1), detail("river", "B", readAt = 2))).single().value) }
@Test fun rawLabelsKeepTheirPrintedOrder() { /* seq 0,1,2 with rawLabel come out in seq order after the keyed rows */ }
```

- [ ] **Step 2: RUN TESTS `*CardDetailsRowsTest*`** — expected FAIL.
- [ ] **Step 3: Implement as listed under Files.** No catalogue field on `Item` is ever written from a read. The cover from a read is still only used where the item has none (today's Scan behaviour, `ui/ScanCard.kt:302`).
- [ ] **Step 4: RUN TESTS `*`** — expected PASS; `assembleDebug`; check on a phone with a manhole card front and a dam card back.
- [ ] **Step 5: Commit** — `git commit -m "Card details: what Meguri read off your card, beside the catalogue"`; open PR 5.

## Phase 6: Manhole GO items

Issue: "Card pages: hand-out status, the cover, mapcode, official text, series badge, nearby cards".

### Task 6.1: Status tag, series badge, official text, cover block with Seen on site

**Files:**
- Create: `ui/CardHeader.kt` (pure text helpers)
- Modify: `ui/ItemBlocks.kt` (status tag and series badge in the header; Official information folded under Hand-out place; cover row in Card details: your MANHOLE-role photo when there is one, coordinates, "Show the cover", a "Seen on site" switch)
- Modify: `ui/MainViewModel.kt` (`fun setCoverSeen(itemId: String, seen: Boolean)` → `coverSeenAt = now or null`)
- Modify: `ui/PlaceScreen.kt` / the nav that opens the map — "Show the cover" opens the map focused on `coverLat/coverLng` through `MeguriMap`'s `focusOn`; find how `ui/NearbyScreen.kt:871` sets `placeAt` and pass the cover there the same way
- Modify: both `strings.xml`
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/CardHeaderTest.kt`

**Interfaces:**
- Consumes: `Item.handoutStatus/handoutSince/officialText/coverSeenAt` (1.2).
- Produces: `fun statusTag(item: Item, ja: Boolean): String?`; `fun seriesBadge(series: String?, ja: Boolean): String?`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun suspendedWithItsDate() = assertEquals("Hand-out suspended since 7 Nov", statusTag(item.copy(handoutStatus = "suspended", handoutSince = "2026-11-07"), false))
@Test fun endedWithoutDate() = assertEquals("Hand-out ended", statusTag(item.copy(handoutStatus = "ended"), false))
@Test fun unknownStatusShowsNothing() = assertNull(statusTag(item.copy(handoutStatus = "maybe"), false))
@Test fun seriesBadge() { assertEquals("第1弾", seriesBadge("01", true)); assertEquals("Series 1", seriesBadge("01", false)); assertNull(seriesBadge("特別版", false)) }
```

- [ ] **Step 2: RUN TESTS `*CardHeaderTest*`** — expected FAIL.
- [ ] **Step 3: Implement.** The tag replaces today's Japanese status note where the pack gives `handout_status` (the note still shows when it does not). Official text shows exactly as stored, folded, only when present.
- [ ] **Step 4: RUN TESTS `*CardHeaderTest*`** — expected PASS.
- [ ] **Step 5: Commit** — `git commit -m "Card pages: hand-out status, series badge, official text and the cover"`

### Task 6.2: Mapcode in Getting there (research first)

**Files:**
- Create: `data/Mapcode.kt` (only if Step 1 finds an open algorithm)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/data/MapcodeTest.kt`

**Interfaces:**
- Produces: `object Mapcode { fun of(lat: Double, lng: Double): String? }` — null outside Japan.

- [ ] **Step 1: Research, offline-computable and licensed.** Japanese car navigation uses DENSO's Japan mapcode; the international Mapcode Foundation code (Apache 2.0) is a different system. Find which one Manhole GO shows, whether an open, licence-compatible algorithm or reference implementation exists for it, and its trademark terms. Record the answer in the PR. If there is none, stop this task, leave Getting there without mapcode, and report it to the owner.
- [ ] **Step 2: Write the failing test** with three reference points taken from the official converter (keep their source in a comment): `assertEquals("<reference>", Mapcode.of(37.922414, 139.045026))`; `assertNull(Mapcode.of(51.5, -0.1))`.
- [ ] **Step 3: RUN TESTS `*MapcodeTest*`** — expected FAIL; implement; RUN again — expected PASS.
- [ ] **Step 4: Show it in Getting there beside Directions (tap copies it, with a short "Copied" line).**
- [ ] **Step 5: Commit** — `git commit -m "Mapcode for car navigation beside Directions"`

### Task 6.3: Nearby cards

**Files:**
- Create: `ui/NearbyCards.kt` (pure pick + a small row of tiles)
- Modify: `ui/ItemBlocks.kt` (last block on card pages, above Report)
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/NearbyCardsTest.kt`

**Interfaces:**
- Consumes: `distanceM(aLat, aLng, bLat, bLng)` in `location/LocationSource.kt:129`.
- Produces: `fun nearbyCards(item: Item, all: List<ItemRow>, max: Int = 6, withinM: Double = 20_000.0): List<Pair<ItemRow, Double>>`.

- [ ] **Step 1: Write the failing tests** — measured from the card's place, not the phone; excludes itself; card family only; nearest first; an item with no position gives an empty list.
- [ ] **Step 2: RUN TESTS `*NearbyCardsTest*`** — expected FAIL; implement; RUN — expected PASS.
- [ ] **Step 3: Commit** — `git commit -m "Card pages: nearby cards from this card's place"`; CHANGELOG, APP_GUIDE; RUN TESTS `*`; open PR 6.

## Phase 7: Share as a picture

Issue: link to #212 ("Share a find as an image, with templates", 0.9); this is its single plain template.

### Task 7.1: Share button on a collected item's page

**Files:**
- Create: `ui/ShareFind.kt` (the picture and the share intent; not `ui/ShareScreen.kt`, which handles shares coming in)
- Modify: `ui/ItemBlocks.kt` / `ui/PlaceScreen.kt` (`ThingSheet` header: Share icon when collected and a photo exists)
- Modify: both `strings.xml`, `CHANGELOG.md`, `docs/APP_GUIDE.md`
- Test: `app/src/test/java/io/github/thisisartman/collectibles/ui/ShareFindTest.kt`

**Interfaces:**
- Produces: `data class ShareCaption(val title: String, val code: String?, val place: String?, val day: String)`; `fun shareCaption(item: Item, collectedAt: Long, ja: Boolean): ShareCaption`; `fun renderShare(context: Context, photoUri: String, caption: ShareCaption): File` (writes `cacheDir/shared/find/find.jpg`, as `Feedback.send` uses `cacheDir/shared`); `fun shareFind(context: Context, file: File)` (FileProvider authority `packageName + ".files"`, `ACTION_SEND`, `image/jpeg`).

- [ ] **Step 1: Write the failing tests** — `shareCaption` gives the display name in the app's language, the code only for cards, place `placeName ?: municipality`, day in the app's date format; nothing about the phone's position.
- [ ] **Step 2: RUN TESTS `*ShareFindTest*`** — expected FAIL; implement; RUN — expected PASS.
- [ ] **Step 3: Render** the photo (cover photo, else first card or stamp photo) with a plain band under it holding the caption; long side 1600 px; JPEG 90.
- [ ] **Step 4: RUN TESTS `*`**; `assembleDebug`; check the share sheet on a phone.
- [ ] **Step 5: Commit** — `git commit -m "Share a collected item as a picture"`; open PR 7.

## Phase 8: Building-spot sources and the pack column

Issue: "Where in the building: find sources and fill the packs".

### Task 8.1: Research sources and report coverage

**Files:**
- Modify: `tools/trip-catalog/README.md` (sources found, licence or terms of each, coverage by kind)

- [ ] **Step 1: Survey** the sources the catalogue already uses (stamp sites behind `niigata-stations.json`, `niigata-ekitag.json`, the manhole card hand-out pages, dam card pages) and the station and operator pages, for text that says where the stamp or card is inside the place. Note each source's terms; only sources whose terms allow reuse go further.
- [ ] **Step 2: Count coverage** per kind for Niigata and Tokyo: items with a spot / items in the pack. Write the table in the README and in the PR.
- [ ] **Step 3: Commit** — `git commit -m "Where in the building: sources and coverage"`

### Task 8.2: Pack column through the tools

**Files:**
- Modify: `tools/trip-catalog/make_catalog.py` (and the per-source scripts the survey picked) to write `building_spot`, `handout_status`, `handout_since`, `official_text`
- Modify: `tools/packs/make_packs.py` (keeps the four columns; an older catalogue without them still builds)
- Modify: `tools/trip-catalog/trip-niigata.csv`, `app/src/main/assets/catalogue/trip-niigata.csv` (regenerated)
- Test: a `python -m unittest` test beside `make_packs.py` (`tools/packs/test_make_packs.py`, create) and `app/src/test/java/io/github/thisisartman/collectibles/data/RegionPacksTest.kt` (extend)

- [ ] **Step 1: Write the failing tests** — Python: a catalogue CSV without the new columns builds the same packs as before (same checksums); one with them carries them through unchanged. Kotlin: a pack row with `building_spot` imports it; an older pack row without the column leaves an existing spot alone.
- [ ] **Step 2: Run** `python -m unittest tools/packs/test_make_packs.py` and RUN TESTS `*RegionPacksTest*` — expected FAIL; implement; run both — expected PASS.
- [ ] **Step 3: Regenerate** the catalogue and packs; read `git diff --stat` and spot-check five rows.
- [ ] **Step 4: Commit** — `git commit -m "Packs carry where in the building, hand-out status and official text"`; CHANGELOG, APP_GUIDE, `docs/CSV_FORMAT.md`; RUN TESTS `*`; open PR 8.

---

## Self-review notes

- **Spec coverage:** Families and Digital without open-now (4.1); every block (4.2, 2.1, 5.2, 6.x); the three orders (4.1); card details sources and read rules (5.1, 5.2); Report availability and the other two forms plus the station tile (3.1, 3.2); data changes, packs, backup and CSV (1.2, 1.3, 8.2); new kinds and Back on every card (1.1); building spot editable now and sourced later (1.3, 8.x); Manhole GO items (6.1–6.3, report reasons in 3.1); share (7.1).
- **Not mapped to code:** a catalogue *cover photo* source (no pack has cover photos and nothing may be fetched at view time, so the cover block uses your own MANHOLE-role photo until a pack column exists); mapcode depends on Task 6.2's research; "later by availability reports" fills the spot only once reports reach the catalogue by hand; map filters by status are left for later, as the spec says.
- **Mockup-gated:** Task 4.2 (empty spot; card block without a back) and Task 5.2 (read vs catalogue); each choice sits in `ItemPageChoices` or `CardDetailsChoices`.
