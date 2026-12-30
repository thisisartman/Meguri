# Item pages: two families built from shared blocks

Design, 2026-12-21. Status: approved by the owner on 2026-12-21 ("this is good for me"). Target: 0.8.5, before 0.9 (owner: "8.5 before 9"). Mockups are deferred by the owner ("no mockups rn"); the points under "Open for the mockup round" are settled when mockups are made, before the matching blocks are built.

## Why

Every collectible in Meguri opens the same page today: a header photo, the place sheet, photo squares, "Collected on…", directions and finds. Only the photo slots differ by kind. The owner's verdict: stamps, manhole cards, dam cards and station pages "are not the same at all", so one layout for everything doesn't work.

People open these pages for two different reasons, in the owner's words:

- **A stamp page** (station, dam, museum, roadside station): "I'm usually there to see where I can get the stamp. I need information about where exactly in this building it might be, how long it's open, etc."
- **A card page** (manhole cards, dam cards, cards from places like the Hakkaisan Ropeway): "I want information about it. All of the technical details that are available on the card, once I scan it, need to be available inside that page as well."

## Goals

1. A stamp page answers, in this order: where exactly the stamp is inside the building; whether it is open now, with hours and closed days; a way to call the place to confirm it is open; how to get there.
2. A card page, before the card is collected, answers where and when to get it (as a stamp page does). Once collected, it leads with the card itself: its front and back, and every detail printed on it.
3. Everything Meguri reads off a scanned card is kept and shown on the card's page: for manhole cards the code, series, edition and the cover's coordinates; for dam, mountain and other place cards the technical details from the back.
4. Cards with a meaningful back (dam, place cards (mountain, ropeway and similar cards)) hold both sides on one item.
5. Every page has "Report availability": a short form inside the app that ends in a ready email with a fixed format, so the person only presses send.

## Non-goals

- Crowd stock reports, sync or anything needing a server.
- Changing how collecting itself works (finds, "Collected on…", photo slots, auto-cut). The pages show them; this work does not change them.
- Trip, Timeline, Nearby and region downloads. They are separate items on the rework list.
- Growing the catalogue (series 30, more prefectures). Separate item.

## Anti-goals (a failure even if it works)

- Eight near-copies of one page, one per kind, that drift apart.
- A card page that looks like a filled-in form. The card and its details should read like the card, not a database row.
- A report that still lands as free text the receiver has to decode.
- Hiding the hours or the call button below photos on a page you open to go somewhere.

## Constraints

- Offline first: everything shown must come from the phone (region packs and the person's own data). No lookups at view time.
- Both locales (English, Japanese) for every label. Wording follows Meguri's locked wording rules: plain, short, the app's own words.
- Phones and tablets (the tablet layout puts the sheet beside the map).
- The work builds on top of the two branches in flight: collectible groups (station tiles, Ekitag designs, groups) and auto-crop (cut card photos, card reading). It starts after both merge.
- Existing data stays valid: a database migration adds fields, nothing is dropped.

## Approaches considered

- **A. Two page families built from shared blocks.** A stamp family and a card family, each arranging the same small set of blocks in its own order; the card family reorders once collected. Chosen by the owner (2026-12-21).
- **B. One page with sections shown or hidden by kind.** Cheapest (today's page plus additions), but keeps "the same layout for everything", which the owner rejected.
- **C. A separate page for every kind.** Most tailored, but eight or more near-duplicates to keep in step.

## The design (owner's decisions are marked; the rest are proposals for the mockups)

### Families

- **Stamp family**: station stamp, dam stamp, museum stamp, roadside station, goshuin, Spot/Place kinds, and custom categories that are stamps (owner: stamp pages are about getting the stamp).
- **Card family**: manhole card, dam card, and other cards (place cards, custom categories that are cards).
- A custom category takes the family of its group (stamps or cards); the "Digital" group (Ekitag) uses the stamp family without the open-now block, since there is nothing to get in person.
- Station pages from collectible groups (one page per station with tiles for its stamp, Ekitags and station photo) stay the station's page; their stamp tile opens the stamp family's blocks.

### Blocks

Each block hides itself when it has nothing to show.

1. **Where in the building**: one or two short lines ("At the ticket office beside the north exit", "Dam information centre, ground floor"). New field per item. Filled from region packs where the source has it; editable by the person ("Edit Details" already exists).
2. **Open now and call** (owner: confirming by calling must be easy): "Open now, until 17:00" or "Closed today, opens Thu 9:00", the hours and closed days under it, and a Call button with the number shown, side by side. Uses the existing hours reader, which must be widened first: today it gives up on any text with words it doesn't know (15-100-A001's 「営業日は施設に確認」 shows nothing). When the hours can't be read, show the raw text and keep the Call button.
3. **Getting there**: address, Directions, and for card hand-out places the place name. Distance stays as today.
4. **The card**: front photo large; for two-sided cards the back beside or under it (tap to swap or open full screen). Before collection, the catalogue's card picture if a region's card pictures are downloaded, else the kind's icon.
5. **Card details**: a list of label and value pairs. Manhole cards: code, series, edition (lot), cover coordinates (with "Show the cover" on the map), release date. Dam and place cards: the back's details (for dams: river, type, height, crest length, capacity, completion year and so on, as printed). Each value says where it came from only when it matters: catalogue, or "read from your card".
6. **Your photos and finds**: today's photo squares, "Collected on…", finds list.
7. **Report availability** (owner): see below.

### Order

- **Stamp family**: Where in the building, Open now and call, Getting there, Your photos and finds, Report availability.
- **Card family, not collected** (owner: yes, it switches): The card (catalogue picture), Open now and call (for the hand-out place), Where in the building, Getting there, Card details (catalogue only), Report availability.
- **Card family, collected** (owner: yes): The card (your photo, both sides), Card details (read and catalogue), Your photos and finds, then the hand-out place blocks folded under one heading, Report availability.

### Card details: where they come from

- **Catalogue** (region packs): code, series, release date, place; cover coordinates where the pack has them.
- **Read from the card**: when a card photo is added (scan, tile, gallery), the auto-crop work already finds, cuts and reads the card. Extend the reading to the printed fields: code (already read), coordinates (printed as 37°54'49.2"N 139°03'42.8"E on the front), series and lot marks; for two-sided cards, the back's lines as label and value pairs.
- Read values are stored on the item and shown, and nothing in the catalogue is overwritten. Where a read differs from the catalogue (owner, 2026-12-30): a sure read shows both, the read value beside the catalogue value; an unsure read shows the catalogue value only. Unsure reads are still kept, so a later look can use them.
- A card photo marked as the back goes in a new "Back" photo slot for card kinds.

### Report availability (owner)

1. "Report availability" on the page opens a short form inside Meguri.
2. Pick what's wrong: out of stock or hand-out ended; closed when it should be open; the hours are wrong; moved or not at this spot; something else.
3. When: now (default) or a time or date range ("until 10 Jan").
4. An optional short note.
5. Send opens the email app with a fixed subject and body: subject "Availability: <code or name> <place>, <issue>"; body with the issue, when, the note, the item's name, code, place and address, the app version, and the date. It goes to the address "Send feedback" uses.

This replaces today's GitHub issue form in the browser.

### Data changes

- Item: `building_spot` (text), `price_yen` (the listed price, owner 2026-12-30), card detail pairs (a new table `item_detail`: item, label key, value, source catalogue or card, read at, and whether the read is sure), back photo role for card kinds.
- Packs: optional columns for building spot and detail pairs; older packs still load.
- Backup and restore carry the new fields; CSV export and import gain columns (docs/CSV_FORMAT.md).

## Owner's answers after the builder check (2026-12-21)

- **New kinds**: place cards (mountain, ropeway and similar cards) (such as the Hakkaisan Ropeway card) become a built-in card kind with a front and a back. Ferry stamps become a built-in stamp kind ("ferry stamps exist"). Both need the enum, a migration, icons, colours, both locales, and their place in My Book groups.
- **Backs for every card**: every card category, built-in or the person's own, can hold a back ("all should be able to"). The Back photo slot is on every card kind, not only dam and place cards.
- **Where in the building**: starts empty and is filled by the person (Edit Details) and later by availability reports; finding a data source for it is part of this work too (owner: "yes to both"). The builder researches sources (station and operator pages, the stamp sites the catalogue already uses) and adds the pack column plus whatever the sources support, reporting what coverage they give.

## Taken from Manhole GO (owner picked, 2026-12-21)

From the review in the project's Research folder (Manhole GO 1.14.1), the owner chose these for the item pages:

- **Suspended or finished as a status**: a tag on the page ("Hand-out suspended since 7 Nov", "Hand-out ended") from a status field with a date, replacing today's Japanese note. Usable later by map filters.
- **The cover in Card details**: the cover's photo when known, its coordinates, "Show the cover" on the map, and a "Seen on site" mark for covers the person has found. Uses the existing `cover_lat`/`cover_lng`; adds a cover photo source and the seen mark.
- **Mapcode in Getting there**: a short code for car navigation beside Directions, worked out on the phone from the place's position.
- **Report reasons matched**: the availability form's issue list follows Manhole GO's set in Meguri's wording: out of stock or hand-out ended; the hours are wrong; not handed out at this place; the map position is wrong; something else.
- **Official information, folded**: the hand-out text exactly as published, kept under one heading, for when the summary is not enough.
- **Series and edition at the top**: a series badge and the release date next to the card's name (Manhole GO shows "第1弾").
- **Nearby cards at the bottom**: other cards close to this one, measured from this card's own place, not from the phone.

Not taken: the month calendar of open days, copying text, crowd stock reports, sync, the rating prompt.

- **Share as a picture** (owner: "share as in the digital image shared as collected wouldn't be bad"): a collected item's page has a Share button that makes a picture of the person's photo with the item's name, code, place and the day collected, and opens Android's share sheet. This is the item-page entry point for issue #212 ("Share a find as an image, with templates", 0.9); a single plain template is enough here, and #212's templates replace it later.

## Owner's later decisions (2026-12-22)

- **Name**: the new card kind is "Place card" for now (`PLACE_CARD`), or the cards' official or common name if one exists.
- **Build method**: one agent per task with a reviewer after each; mockups first.
- **Card page layout** (after three layouts were drawn, 2026-12-22; boards "Card layout 1/2/3" in Meguri.free, pictures in the project's Design/Card page layouts 2026-12-22): keep the fixed two-column top (card left, series, date, prefecture and city in both scripts, name right; the one part kept from Manhole GO). Below it, layout 1's tabs (Hand-out, Card, Yours), opening on Hand-out before the card is collected and on Card after (the two modes); layout 2's bar fixed at the bottom (Call, Report, Collect before; Share, Add photo, Report after); and inside the Hand-out tab, layout 3's numbered visit plan (1 check it is open, with the week's open days and Call; 2 go to the hand-out place, directions and mapcode; 3 ask at, where in the building; 4 collect, then scan the card). Owner: "Layout 1 with the bottom bar of layout 2. 2 modes is accurate. Layout 3 is also kinda nice." then "Layout 3" for the Hand-out tab. Stamp pages keep the stamp family order. This replaces the card family order in "Order" above; the plan's Phase 4 follows it.
- **One layout for every collectible** (owner, 2026-12-22: "all collectibles get the same layout as the Cards now. They just look better IMO."): stamps, roadside stations, museum stamps, goshuin, Ekitags, Spots and the person's own categories all use the card page layout: the fixed two-column top (the item's picture left; its name, kind, place and key facts right), the three tabs, the bottom bar, and the two modes (Hand-out tab with the numbered visit plan before collecting; the item's own tab after). Tab contents follow what each kind has (a station's tab shows its stamps and Ekitags per line; an Ekitag has no opening hours, so its visit plan skips step 1). This replaces the stamp family and the "Info / Photos" station tabs; Phase 4 of the plan builds one page family, not two.
- **Top per picture shape** (mockup round 1, owner 2026-12-22: "A combo of B and C … everything that has an aspect ratio that can fit within half of the screen is fine, but anything that goes beyond 50% of the width gets fit into the top as a wide image."): a picture whose shape fits a slot no wider than half the screen keeps its own shape on the left (portrait card, round stamp, square Ekitag, tall goshuin page) with the facts beside it; a wider picture (e.g. the Matsudai roadside oval) spans the top with the facts below. A kind with no picture uses an empty slot with "Add a photo".
- **Tabs** (mockup rounds 2 and 2b, owner 2026-12-22): places (stations, roadside stations, anything holding several collectibles) have three tabs: Info, the place's collectibles (e.g. Stamps and Ekitags), Photos. A single collectible (a stamp, an Ekitag, a card) has two tabs: Info and Photos; no middle tab, since the page already says what it is. "Visit" and "Yours" are retired.
- **Visit part**: no 1, 2, 3 numbering; to be reworked in a later round.
- **Wide pictures** fill the full width. A cut-out wide picture shows on no background (for now); tapping it or the expand button opens it full size.
- **Box beside the picture**, read top to bottom: name at the top; key facts below (place/address and what matters for the kind; for manhole cards the series etc. as icons); type at the bottom as chips in the category colour with its icon (e.g. "Station" + "Stamp", or one "Station stamp"). Tapping the box opens the Info tab, which shows the same facts and more, comfortably spaced.
- **Looks** (colour, styling, polish) come later.

### Round 3 feedback (owner, 2026-12-22, part 1; more coming, not yet drawn)

Type labels in the box beside the picture:
- Two labels, as icons only: the place kind first (rounded square: train icon for a station, roadside icon, etc.), a vertical separator, then everything collectible there (circles: stamp icon, Ekitag icon, manhole card icon). A manhole card handed out at a roadside station shows the roadside icon, the separator, then the manhole icon.
- Manhole cards need only the manhole icon; no "card" word (unless simpler to build).
- Goshuin needs nothing more.
- Shapes: circles for the kind of collectible, rounded squares for the kind of place.
- They act as filters: tapping one opens a list of all of that kind (e.g. all station stamps collected). Flow to be worked out.
- Several of one kind at a place (e.g. 2 Ekitags, 2 stamps): a small number on the icon. Collected count in colour at the top right, not-collected count in grey at the bottom right.

The box's facts, standardised per kind to a few lines: when collected, one tag or note line, the location (city and prefecture only). Goshuin: the price, if there is one.
- Tapping the location opens a page of everything collected and collectible in that city/region; Back returns. Extend the same logic to the other facts (each fact leads somewhere useful).
- The arrow on the box leads down to the Info section (as understood).

Info tab:
- Manhole cards: the lot/series details may stay as a list, one after the other, in a better order; the series and its icons matter most; draw from Manhole GO here.
- Stations: no per-line sections ("stamps 2, 1 per line; Ekitags 2, 1 per line" is pointless). Info shows the lines together as labels side by side (or drop-downs), each leading to its line page or similar. The collectibles show as one grid of everything available, using the count marks above.

### Round 3 feedback, part 2 (owner, 2026-12-22)
- Overall flow of round 3 is good.
- Map icon in the top bar: shows the item on the map (owner checked it is that; fine).
- Addresses: tapping the address in the box (and in Info) opens Google Maps at that place. Every address shown must open at the right place (check all of them against the data).
- Naming: all collectible names must be proper and consistent. "Michi-no-Eki Matsudai Furusato Kaikan" is too long. Rule needed: either "Michi-no-Eki" never appears in the name, or it appears consistently on every roadside station (like "Station" on every station). Owner is fine with it if consistent. Decided: drop "Michi-no-Eki" from roadside station names in titles, boxes and lists ("Matsudai Furusato Kaikan"); the roadside icon covers it. The full official name (道の駅まつだいふるさと会館) shows once on the Info tab, and search still finds either form.

### Round 4 feedback (owner, 2026-12-23)
- Station lines: A (line labels), for simplicity (owner also liked C's strips). A line label where we confirm nothing is collectible on that line at this station does nothing when tapped; otherwise it opens the line with all its stations and what each has.
- Collectibles tab: draw the kind icons above the grid as filters, with no filter applied (owner wants to see that state).
- Photos grid: a gradient label strip at the bottom of each photo saying what it is (Stamp, Ekitag, Station…). Editable; each place kind starts with a set of default labels that can be changed and added to later.
- Liked: availability (open now / days) with Call, and Directions. Owner wants the Directions flow explained: its goal, how it is prepared, what the mapcode is.
- Goshuin: layout liked; "Price: to add" wording is poor, find better wording for a missing price.
- Manhole card: cover position and the layout liked (exact form to be confirmed). Questions: where the cover position shows on the page; what "card number" and "lot" are. Cover position is read from the card; must be editable in case it is wrong. "Seen on site" is unclear and needs explaining or rewording.
- Way there: add basic info on where it was last seen/confirmed (e.g. the card still handed out there); source unclear beyond manual collection, to research. "Ask at" belongs with it: for a stamp, where to ask; for a card, where to ask; maybe one sentence to say in Japanese for those who want it.
- Manhole card, cover position: too low on the page; it is an important part of the experience. Move it up: at the top, or at the top of the Info tab (second block on screen), or a button near the top that goes to it. Designer to decide.
- Card number, lot, series details: grouped in one "Card details" block under one title, packed together, not one row each.
- "Seen on site" switch dropped: adding a photo classed as Cover marks the cover as seen automatically (a small "Seen" label or similar).
- Round 5 decision (owner, 2026-12-23): the cover block is a slim strip between the top box and the tabs, visible on every tab (option C: cover photo, position, Seen, Show). Edit and map pin live where the strip leads.

Add photos screen (not item pages; owner, same evening): "the import screen needs to be reworked". The lines under each photo make no sense to a user: "Taken 0 min from your … photo" (addp_why_near_time), "Already collected. The photos are added to it." (addp_already) and the like ("It means nothing"). "Done" is a good word. Rework the screen and its wording so each row says plainly what will happen. Owner: goes in 0.8.4 ("it deserves being reworked properly"); mockup round first.
- Round 1 (owner, 2026-12-23): leaning B (grouped by what will happen). The icon next to "New" rows looks tappable; remove that confusion (no button-looking icon where nothing happens on tap).
- After Add, the screen must not close by itself: it stays as the result list. Tapping a result opens that item's page, where everything can be done; Back returns to the result list. This "Back returns to where you came from" applies everywhere in the app.
- Round 2 decision (owner, 2026-12-23): option B: group names only (Needs you / New / Adds photos), pinned while scrolling; rows plain; no button-looking status icons. Stamp names (owner, 2026-12-23): stop guessing from unclear reads. A stamp is offered a name only when the text read is clear; otherwise match by the photo's own position and time or the same visit as other photos; if nothing fits, it goes under Needs you with a quick search. No wrong offers from garbled text.
- Already added (owner, 2026-12-26): a photo that is already in Meguri shows as "Already added" and is skipped; its sheet offers "Add anyway".
- Item pages answers (owner, 2026-12-26): every page opens on Info; a station's middle tab is "Stamps and Ekitags"; line colours are the official line colours where available (neutral otherwise).
- Cover strip tap (owner, 2026-12-26): opens a small, short sheet, about the height of one square picture: the cover photo if you have one (else the generic cover icon) beside a few lines with the cover's place and Directions to it. Opening the Photos tab instead is not wanted.
- The proposal to drop the row ticks (Skip moves into the sheet) was approved: row ticks go; skipping a photo is done with Skip in its sheet.

Photo editor (not item pages; owner, same evening): an ellipse is an editable circle, so "Free" could become a switch that turns on edit handles for the current shape, not a shape of its own. Pick Circle, then Free: it stays a circle and its handles stretch it into an ellipse. Square already works that way (Free on a square gives a free four-corner shape). Owner was unsure ("maybe a better way, perhaps"). Then, firmly: the aim is a simpler editor. Two base shapes (Circle, Square) plus Free editing is "more than enough"; no separate Oval or other shapes. Rare many-sided stamps (hexagon, octagon) are fitted inside a circle.

## Owner's answers to the plan's questions (2026-12-30)

1. **Series**: shown on the box's tag line, as a chip.
2. **Goshuin price**: one price field, the listed price (what you pay is the listed price). It is a field on the item, filled from the catalogue where it has one and editable by the person; a find's own "cost" is not what the page shows.
3. **Directions**: a manhole **cover** routes to its exact coordinates (the cover sheet's Directions). The **card** (its hand-out place), stamps and Ekitags route by the place's name (a name search), because coordinates can snap to a random nearby place.
4. **Staff sentence for dam, place and ferry cards**: "Ask at the counter". (The Japanese wording of the line is still to confirm.)
5. **Empty "Where in the building"**: shows "(to add)".
6. **Line colours**: from OpenStreetMap, neutral where none is given.
7. **Lines with nothing to collect**: no greying.
8. **Photo labels for other kinds of place**: that kind's own photo slots, in order.
9. **Kind lists**: a third choice "Not collected" next to Collected and All.
10. **Card theme row**: left out for now; kept as a later item.
11. **Help text**: card number = "Prefecture, town, then the design's letter and count." Lot = "Print batch. 001 is the first." The lot is the last 3 digits of the line printed bottom left on the card's back, ××××-△△-〇〇〇 (GKP's lot rule); per Waraku, ×××× is the issue year and month and △△ the reprint revision. Sources: GKP, https://www.gk-p.jp/wp-content/uploads/2024/04/MClotrule2404.pdf ; Waraku, https://intojapanwaraku.com/rock/travel-rock/30769/
12. **A card read that differs from the catalogue**: depends on confidence. A sure read that differs shows both (the read value beside the catalogue's); an unsure read shows the catalogue only.

## Calls made after the builder check (proposals; the owner can override)

- **Detail labels**: manhole cards and dam cards use a fixed set of label keys (translated in both locales). Backs of any other card store each line as read: the printed label as raw text and its value, shown as printed, with no translation. The `item_detail` table therefore holds either a key or a raw label.
- **Dam cards**: like every card, every dam card gets a Back photo slot. The catalogue holds no dam technical details (tools/trip-catalog/data/niigata-dams.json only records gaps), so all of them come from reading the back.
- **Reporting**: the same in-app form and ready email replace all three GitHub forms on item pages: Availability, Correction ("Suggest a correction") and Add a place, and the station tile's "tell the catalogue" link. Each form has its own short list of issue types. No browser path is left on item pages.
- **Station pages** (from collectible groups): the station page stays as built; tapping its stamp tile opens the stamp family page, as the tile does today. Inline blocks can be tried in the mockup round if the owner wants.

## Left to the builder

- Exact block styling within Meguri's existing components; tablet arrangement of the blocks.
- The label keys for detail pairs and their translations.
- How the hours reader is widened, as long as 15-100-A001-style texts are read or fall back to raw text plus Call.
- How back-side reading is done on the phone (ML Kit text recognition is already in the app for Japanese).

## Open for the mockup round

- The look of the card block for cards without a back.
- Decided 2026-12-30 (see "Owner's answers to the plan's questions"): a differing read shows both when sure, the catalogue only when unsure; an empty "Where in the building" shows "(to add)".
