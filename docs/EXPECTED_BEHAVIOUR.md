# Meguri: expected behaviour (draft, 2026-12-02, updated to c514d4d)

What every button, control and surface is expected to do: its main action, its secondary actions (second tap, press and hold, swipe), how it reacts to other events, and its haptic. Read from the 0.8.1 source (`wt-rel081`, HEAD 36a13c7). Haptics, the bar and islands, the Nearby sheet and Search are updated to c514d4d (owner feedback of 2026-12-02: Nearby again, holds from any page, tap ticks); line numbers in those sections may be a few lines off. Source paths are relative to `app/src/main/java/io/github/thisisartman/collectibles/`.

Status key:
- **Owner rule (2026-12-02)**: stated by the owner on 2026-12-02. Where the code does something else, a "Differs today" line gives the evidence.
- **As built, to confirm**: what the code does today. The owner has not yet confirmed it as the expected behaviour.

Labels are quoted as shown on screen. Icon-only controls are quoted by their TalkBack label, marked "(TalkBack)".

Contents, in the owner's order:
1. Map and islands / bottom bar (with the + card)
2. Nearby sheet
3. Search
4. Place page (the item page is part of it)
5. Item photos, Photo viewer, Edit photo
6. Scan
7. Notebook import
8. Trip
9. Trip report
10. My book
11. Bulk add
12. Timeline
13. Settings and subpages (Backup / restore and Regions are covered here)
14. Alerts and notifications
15. Tips, tour, What's new and onboarding
16. One-handed mode
17. Also covered: New item, Share, Add from a backup, Tablet page sheets, App-wide reactions
18. Open questions, at the end

"Phone" is the bottom bar with a sheet over the map. "Tablet" is the wide layout (smallest width 600 dp and over, window 600 dp and over; `WideLayout.kt:97`), with corner islands and sheets over one shared map.

---

## Haptics

**Owner rule (2026-12-02):**
- Every tap gives the same light tick: opening a page, starting a search, any button.
- Press and hold is a deliberate action, so it gives a sharper, more distinct response than a tap.

The app has two helpers (`ui/Haptics.kt`):
- `rememberTick()` (`Haptics.kt:15-18`): `VIRTUAL_KEY`, the light tick. It follows the system "touch feedback" switch.
- `rememberConfirm()` (`Haptics.kt:22-31`): `CONFIRM` on Android 11 (API 30) and later, `LONG_PRESS` below that. Used for collecting.

Every haptic call in the code today:

| Where | Trigger | Type |
|---|---|---|
| `ui/BottomBar.kt:66` | Hold on "Nearby" or "My book" in the bottom bar | Compose `LongPress` |
| `ui/BottomBar.kt:97` | Hold on + in the bottom bar | Compose `LongPress` |
| `ui/WideLayout.kt:486` | Hold on an island button (Nearby, My book) | Compose `LongPress` |
| `ui/WideLayout.kt:516` | Hold on + on the island | Compose `LongPress` |
| `ui/BottomBar.kt:65`, `:96` (c514d4d) | Tap on "Nearby", "My book" or + in the bottom bar | tick |
| `ui/WideLayout.kt:485`, `:515` (c514d4d) | Tap on an island button (Nearby, My book, Settings, Search) or + | tick |
| `ui/QuickCollect.kt:267` | Hold on a tile opens the Collect fan | Compose `LongPress` |
| `ui/QuickCollect.kt:333` | Finger moves onto a fan button | Compose `TextHandleMove` |
| `ui/QuickCollect.kt:104` | Collect chosen from the fan (or its TalkBack action) | tick (`VIRTUAL_KEY`) |
| `ui/LogSheet.kt:141` | Any button on the + card ("Scan", "Add", "Trip") | tick |
| `ui/MapScreen.kt:117`, `:123` | Pin tap on the full map | tick |
| `ui/NearbyScreen.kt:784`, `:1020` | Pin tap on Nearby's map (phone, tablet) | tick |
| `ui/NearbyScreen.kt:700`, `:732`, `:747` | Tile tap in Nearby (collectible, place, search tile) | tick |
| `ui/NearbyScreen.kt:738` | "N more" tile | tick |
| `ui/PlaceScreen.kt:450` | "No stamp here?" / "None here?" and "There is one" | tick |
| `ui/PlaceScreen.kt:307` | "Collect" in the place page's bottom bar | confirm |

The Compose `LongPress` type maps to the platform's `LONG_PRESS`. `TextHandleMove` maps to `TEXT_HANDLE_MOVE`.

**Differs today:**
- **Taps on the bar and islands tick since c514d4d.** Still no tick: the round My location button (`WideLayout.kt:639`), the sort menu, the view switch, the tabs, the search field, the search result rows, "Show on map", the pin card, the place page's tiles, My book's rows, or any Settings control.
- **Collect feels different on each surface:**
  - "Collect" on the place page: confirm (`PlaceScreen.kt:307`).
  - Collect from a tile's hold fan: tick (`QuickCollect.kt:104`).
  - Collect on a map pin's card: no haptic (`MapScreen.kt:221`).
  - My book's mark button: no haptic (`BookScreen.kt:289`). That button is unreachable today; see My book.
- **Below Android 11, confirm and hold feel the same.** `rememberConfirm` falls back to `LONG_PRESS`, the same as a hold (`Haptics.kt:27`).
- **Holds may buzz twice.** The code uses Compose foundation 1.12.1 (BOM 2026.09.00). Its `combinedClickable` has a `hapticFeedbackEnabled` parameter, and the long-press node calls `performHapticFeedback(LongPress)` itself (checked in the cached `foundation.aar`). The app does not turn that off, and it also calls `LongPress` explicitly in the same handler (`BottomBar.kt:66`, `:97`; `WideLayout.kt:486`, `:516`). The parameter's default was not read from source; the API docs give it as true. To confirm on a device.

---

## Map and islands / bottom bar

### Bottom bar (phone)
Shown only on Nearby and My book (`App.kt:290`, `:294`). Hidden on every other page, and while My book is marking (`App.kt:294`).

- **"Nearby"** (bottom bar) / tablet: the same button on the left island
  - Does: from another page, opens Nearby with the sheet over the map (`App.kt:310`). Closes the + card if it is open.
  - Also:
    - Second tap while on Nearby (c514d4d, `App.kt` `nearbyTick`, `NearbyAgain.kt`, `NearbyScreen.kt` "Nearby tapped again"), in this order:
      - a stowed sheet comes back (phone: resting height; tablet: half);
      - on a tablet, a place open in the sheet closes back to the list;
      - a search that has the sheet (field focused, results list open, or the one-handed bar open) closes, as Back does, and the list comes back;
      - otherwise the sheet goes to full height (phone: expanded; tablet: full). Already full: nothing.
    - Hold on Nearby, from any page: opens Nearby with the sheet at full (`App.kt` `onNearbyHold = expand`).
    - Searching from here: + › Search, the hold menu's "Search" (TalkBack) and the search bar itself.
    - TalkBack actions: "Search" and "Expand list" (`App.kt:312`).
  - Reacts to: the + card being open. A tap closes the card and opens Nearby; it does not search (`App.kt:310`).
  - Haptic: tick on a tap. Hold: `LongPress` (`BottomBar.kt:66`).
  - Source: `ui/App.kt:310-314`, `ui/NearbyAgain.kt`, `ui/BottomBar.kt:63-67`
  - Status: **Owner rule (2026-12-02)**: "Nearby" shows the Nearby page, with the sheet over the map. A second tap on the Nearby page pulls the sheet all the way up to fill the screen. Tap: the same light tick as any tap. Hold: a sharper, distinct response.
  - **Differs today:** a hold may buzz twice (see Haptics). To check on a device: a hold from My book reaches the Nearby page that is just opening (the tick is read when Nearby first draws).

- **+ "Scan or add"** (TalkBack; bottom bar, middle) / tablet: top of the left island
  - Does: a tap opens the + card. A second tap closes it (`App.kt:345`).
  - Also: hold opens Scan straight away (`App.kt:305`, `BottomBar.kt:97`). TalkBack action "Scan".
  - Reacts to:
    - Tablet: opening the card asks "Discard changes?" first when the current page has unsaved changes. Closing it never asks (`App.kt:540`).
    - Tablet: a hold also asks first (`App.kt:540`, `guarded(scan)`).
  - Haptic: tick on a tap. Hold: `LongPress` (`BottomBar.kt:97`, `WideLayout.kt:516`).
  - Source: `ui/App.kt:343-346`, `:540`; `ui/BottomBar.kt:92-100`; `ui/WideLayout.kt:509-522`
  - Status: As built, to confirm. Haptics follow the owner's rule. Hold works from any page (it already did).

- **"My book"** (bottom bar, right) / tablet: bottom of the right island
  - Does: opens My book (`App.kt:313`). On a tablet, a tap while already on My book brings its stowed sheet back up (`wideSheet.raise`, `App.kt:313`).
  - Also:
    - Hold, from any page, opens Settings (c514d4d, `App.kt` `onBookHold = settings`). **Owner rule (2026-12-02):** "pressing and holding on any button should execute the associated action no matter where the user is".
    - TalkBack action "Settings" (`App.kt:315`).
    - Tip "Hold My book to open Settings." points at it once (`TipId.BOOK_HOLD`).
  - Reacts to: tablet, a page with unsaved changes asks "Discard changes?" first. Pages stacked over Nearby or My book (Settings, Trip, Trip report) are closed first, so the tab does not bring them back (`App.kt:528-535`).
  - Haptic: tick on a tap. Hold: `LongPress` (`BottomBar.kt:66`, `WideLayout.kt:486`).
  - Source: `ui/App.kt:313-315`, `:347-354`, `:542`
  - Status: hold from any page is an **Owner rule (2026-12-02)**; the rest as built, to confirm.

### Corner islands (tablet)
Shown on Nearby, My book, and every page that sits in a sheet (`App.kt:296`).
- Left island: + above Nearby. Right island: Settings above My book (`WideLayout.kt:442-452`).
- The islands sit over the + card's area, so + closes the card again.

- **"Settings"** (right island, top)
  - Does: opens Settings. A tap while already on Settings brings its stowed sheet back up (`App.kt:309`).
  - Also: none (no hold).
  - Reacts to: a page with unsaved changes asks "Discard changes?" first (`App.kt:541`).
  - Haptic: tick on a tap (c514d4d).
  - Source: `ui/App.kt:309`, `ui/WideLayout.kt:450`
  - Status: As built, to confirm.

- **"My location"** (TalkBack, round button; tablet, not one-handed)
  - Does: moves the map to your position at street zoom, centred in the part of the map the sheet leaves free (`NearbyScreen.kt:1070`, `MeguriMap.kt:579-585`).
  - Also: none.
  - Reacts to: hidden while there is no position (`NearbyScreen.kt:1070`). Always on the right; the hand setting does not move it (`WideLayout.kt:108`).
  - Haptic: none.
  - Source: `ui/WideLayout.kt:626-644`, `ui/NearbyScreen.kt:1070`
  - Status: As built, to confirm.

### Phone map controls (Nearby)
- **"My location"** (TalkBack, round button above the sheet, right)
  - Does: the same as the tablet's My location (`NearbyScreen.kt:1000-1001`).
  - Reacts to:
    - Hidden while there is no position (`:999`).
    - Rides on the sheet's top edge (`padding(bottom = peek + 12.dp)`, `:1002`), so it moves when the sheet stows or tucks away for search.
  - Haptic: none.
  - Source: `ui/NearbyScreen.kt:999-1006`
  - Status: As built, to confirm.

### The map itself (Nearby, full map, tablet backdrop)
- **Pin tap**: opens the pin card (see below) (`NearbyScreen.kt:784`, `MapScreen.kt:123`). Haptic: tick.
- **Cluster tap**: glides in to the cluster's expansion zoom over 650 ms. At close zoom (15), a cluster whose items all share one spot (within 25 m), or one already at its expansion zoom, opens in place instead: its items on a ring around it, back in their group after a tap on empty map or zooming out a level (owner, 2026-12-31; `MapGroups.tapAction`). On a non-interactive map it counts as a map tap. Haptic: none.
- **Your dot**: drawn above every pin and cluster; its halo stays under the pins (owner, 2026-12-31).
- **Map tap (empty spot)**:
  - closes the pin card, the search results list and the keyboard (`NearbyScreen.kt:784-788`);
  - during onboarding, closes "N added to My book".
- **Pan / zoom**: standard map gestures. Turned off when the map is not interactive: the small maps on cards, and the tablet's shared map behind Settings (`MeguriMap.kt:193`, `:328-330`; `App.kt:367`).
- **Map credits button**: on interactive full-size maps only (`MeguriMap.kt:599`).
- Reacts to: returning from background. The map view follows the lifecycle (start, resume, pause, stop; `MeguriMap.kt:164-169`). The camera is kept per map name while the app runs, so leaving a page and coming back does not move the map (`MeguriMap.kt:603-604`).
- Status: As built, to confirm. **Differs today:** a cluster tap gives no tick.

### Pin card (tapped pin; Nearby and full map)
A one-line card that grows out of the pin and stays on it as the map moves (`MapScreen.kt:162-228`).
- **Name row** (type icon, name, distance): opens the thing's place page with its card open (`MapScreen.kt:205`). On a tablet's Nearby, the place opens inside the sheet (`NearbyScreen.kt:959`). Haptic: none.
- **"Directions"** (TalkBack): opens directions in a maps app (`MapScreen.kt:216`). Haptic: none.
- **"Collect"** (TalkBack, filled; only while nothing is collected): collects the thing, shows "Collected … · Undo", and closes the card (`MapScreen.kt:221`). Haptic: none.
- Reacts to:
  - Back closes the card before anything else (`NearbyScreen.kt:358`, `MapScreen.kt:108`).
  - A map tap closes it.
  - Rotation keeps it open (`picked` is saveable, `NearbyScreen.kt:166`, `MapScreen.kt:106`).
- Status: As built, to confirm. **Differs today:** no haptic on any of its buttons. Collect here has no confirm, unlike the place page.

### Full map page ("Map", "My Map")
Opened from My book's "My Map" square, a category's small map, and similar.
- **Back arrow "Back"** (TalkBack): closes the page (`MapScreen.kt:132`).
- The pins are fitted to show them all for "My Map" and Other (`MapScreen.kt:119`).
- Back closes a pin card first (`MapScreen.kt:108`).
- Tablet: drawn on the shared map; no sheet. The islands stay (`App.kt:371`).
- Status: As built, to confirm.

---

## + card
A small card that rises from just above + (`ui/LogSheet.kt`).
- Phone: a row of Scan, Add, Trip.
- Tablet: a column of Trip, Add, Scan, the same width as the island. Scan is nearest +.
- One-handed: a column beside the island, with "Add" level with + (`LogSheet.kt:103-124`).

- **"Scan"**: closes the card and opens the scanner (`App.kt:505`). Haptic: tick (`LogSheet.kt:141`).
- **"Add"**: closes the card and opens New item (`App.kt:507`). Haptic: tick.
- **"Trip"**: closes the card and opens Trip, on top of Nearby (`App.kt:508`, `popUpTo(NEARBY)`). Haptic: tick.
- Reacts to:
  - Back closes it (`LogSheet.kt:61`).
  - A tap anywhere outside closes it. There is no dim (`LogSheet.kt:62-68`).
  - A tap on Nearby or My book closes it (`App.kt:310`, `:313`).
  - Rotation keeps it open (`showLog` is saveable, `App.kt:142`).
  - First open: a tip lists Scan, Add, Trip and "Hold + to scan right away." (`LogSheet.kt:95-101`).
- Status: As built, to confirm.

---

## Nearby sheet

### Sheet behaviour
**Phone** (`NearbyScreen.kt:963-1009`): a bottom sheet over the map.
- Resting height: the header plus one whole row of tiles, measured, kept between 220 and 480 dp (`:265-267`, `:305`).
- Drag up opens it to full. Drag below the resting height stows it to just its handle (`:313-321`, `PhoneSheet.kt:22`). The sheet never hides fully.
- The stowed handle reads "Show list". A tap on it, or a drag up of 16 dp or more, brings the sheet back to resting (`:973-983`, `PhoneSheet.kt:16`, `:28`).
- The sheet cannot stow during onboarding or while search results own the screen (`PhoneSheet.kt:25`).

**Tablet** (`WideLayout.kt:530-619`):
- Sideways: a panel on the hand's side. Upright: between the islands.
- Three stops: stowed (handle, 36 dp), half (45 %), full (90 % upright; up to 72 dp from the top sideways) (`WideLayout.kt:205-213`).
- Drag the handle and let go: it settles at the nearest stop (`:585-590`). A tap on a stowed handle brings it to half (`:608`).
- Its stop is saved, so a turn of the tablet keeps it (`NearbyScreen.kt:135`).
- It cannot stow while a place is open in it, or during onboarding (`:1035`).

Shared behaviour:
- Reacts to Back, one step at a time:
  - Phone (`PhoneSheet.kt:34-41`, `NearbyScreen.kt:351-364`): pin card → search → full sheet down to resting → stowed sheet back up → leave the app.
  - Tablet (`WideLayout.kt:123-130`, `NearbyScreen.kt:367-380`): pin card → place open in the sheet → search → full sheet down to half → leave. One-handed sideways never lowers.
- Reacts to search: see Search below.
- Reacts to the onboarding:
  - The onboarding runs inside this sheet and sizes it step by step (`:291-294`).
  - The picker step opens the sheet to full (`:398`).
  - When onboarding ends, the sheet settles to resting (phone) or half (tablet), and the tour is offered (`:419-427`).
- Reacts to the app returning from background: the position is refreshed (`App.kt:239-244`), and distances follow you while Nearby is on screen (`NearbyScreen.kt:149-151`). The sheet's state is kept.
- Reacts to the tour: its Nearby and hold steps switch to "Places" and bring a stowed sheet up (`:237`, `:345`).
- Empty data:
  - No catalogue yet: the onboarding replaces the list (`:482-509`).
  - A list with nothing in it: "Nothing here yet." (`EmptyNote`, `:692`, `:709`). The tab counts stay blank until the rows load, never a false 0 / 0 (`:643`).
- Status: **Owner rule (2026-12-02)**: when a search starts, the sheet stows itself away neatly. It comes back when called by the Nearby button, or when you back out of the search screen.
- **Differs today (after c514d4d):** the Nearby button and Back both bring the list back. What "stow" looks like is still open: see Search.

### Controls in the sheet
- **View switch "Places" / "Collectibles"** (two icon segments; with Settings › Appearance names on, full width with counts)
  - Does: switches the list between one tile per place and one tile per collectible. The choice is remembered between opens (`NearbyScreen.kt:234-235`).
  - Also: none.
  - Reacts to:
    - Hidden while searching (`:511`, `:527`).
    - The help bubble points at it once after the update; it waits until nothing else is open (`:444-448`).
  - Haptic: none.
  - Source: `ui/NearbyViews.kt:155-179`, `ui/NearbyScreen.kt:513-519`, `:533-536`
  - Status: As built, to confirm.

- **"Sort"** (TalkBack, icon) → menu
  - "Nearest" / "A to Z": sets the order and closes the menu (`:551-558`). Places with nothing found stay last either way.
  - "Group by type" (switch, Places view only): a heading per type; closes the menu (`:560-570`).
  - "Tile size" − and +: + makes the tiles bigger (fewer per row), − smaller. 3 to 6 per row. The menu stays open (`:574-595`).
  - Reacts to: rotation closes the menu (`sortOpen` is not saveable, `:164`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Help"** (TalkBack, ? icon)
  - Does: shows the help bubble about Places and Collectibles again (`:599`). "Got it" or a tap outside closes it.
  - Reacts to: hidden while searching.
  - Haptic: none.
  - Status: As built, to confirm.

- **Tabs "Stamps" / "Cards" / "Other"** (Collectibles view; "Other" only when such types exist)
  - Does: a tap slides to that tab's page (`:635`).
  - Also: swipe sideways between pages. A swipe also picks the tab and clears the type filter (`:616-620`).
  - Reacts to: hidden while searching and in the Places view. The sheet's resting height eases to the new size (`:622`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Type pill** (Collectibles view, when a tab has more than one type)
  - Does: filters the tab to one type, or "All" (`:654-658`). The filter belongs to the tab it was set on.
  - Haptic: none.
  - Status: As built, to confirm.

- **Group heading** (Group by type on)
  - Does: a tap folds or unfolds the section. The fold is remembered (`NearbyPrefs.toggleFolded`, `:720`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Tile** (collectible or place)
  - Does:
    - Phone: a tap opens the place page, with that thing's card open (`:700`, `:732`, `:747`).
    - Tablet: the place opens inside the sheet, which rises to at least half upright and full sideways (`openHere`, `:383-388`, `WideLayout.kt:136-137`).
  - Also:
    - Press and hold opens the Collect fan around the tile's ring and dims the rest of the screen. Keep the finger down and drag onto a button; the button under the finger grows and shows its name. Lift on a button to collect, or lift anywhere else to cancel (`QuickCollect.kt:250-344`).
    - If everything at the place is already collected, the hold shows "Collected" with no buttons (`QuickCollect.kt:178-186`).
    - A drag that starts before the hold scrolls the list.
    - TalkBack: "Collect <name>" actions.
  - Reacts to:
    - Faded when "None here" is marked.
    - If the tile leaves the list mid-hold (re-sorted on a new position), the fan closes and nothing is chosen (`QuickCollect.kt:319-338`).
    - Back while the fan is open closes it before anything else, and nothing is collected (#288, `QuickFanState.cancel`).
  - Haptic: tick on tap. Hold: `LongPress`. Moving onto a fan button: `TextHandleMove`. Collect from the fan: tick.
  - Source: `ui/NearbyScreen.kt:697-703`, `:728-734`; `ui/QuickCollect.kt:98-106`, `:250-344`
  - Status: As built, to confirm. **Differs today:** a collect from the fan ticks, while "Collect" on the place page confirms.

- **"N more" tile** (Group by type, after a section's nearest few)
  - Does: shows the whole section. It stays open while Nearby is up (`:738`, `:605`).
  - Haptic: tick.
  - Status: As built, to confirm.

- **Location line and its button** ("Allow location" / "Allow location in Settings" / "Turn on location" / "Try again")
  - Does: shown when there is no live position. The button asks for permission, opens app settings after two refusals, opens location settings when location is off, or asks for a fix again (`App.kt:214-223`, `NearbyScreen.kt:937-945`).
  - Reacts to:
    - Returning from Settings with location allowed clears the blocked state (`App.kt:239-242`).
    - Hidden during the onboarding (`:926`).
  - Haptic: none.
  - Status: As built, to confirm.

- **First-open splash**: "Meguri" fades into the map of Japan on the very first open only (`NearbyScreen.kt:1077-1090`). Status: As built, to confirm.

---

## Search

- **Search field "Search stamps and cards"**
  - Phone: at the top of the screen, over the map (`NearbyScreen.kt:1007`).
  - Tablet sideways: at the top of the sheet.
  - Tablet upright: at the bottom of the sheet, within thumb reach, with the results above it (`:1041-1050`).
  - One-handed upright: shown only after the island's "Search" opens it (`:807-808`).
  - Does:
    - Typing searches everything (both tabs, every type) by name, code, town and place (`:213-217`).
    - The results drop down under the field: up to 8 rows, best match first, then nearest (`:219-224`, `:868`).
    - A type pill appears when the results span more than one type (`:856-861`).
    - The keyboard's Search key closes the keyboard and keeps the results open (`:832`).
  - Reacts to:
    - Focus, phone: the sheet tucks away completely (peek 0) while the field has focus or the results list is open (`:271`, `:308`, `:434`).
    - Focus, tablet upright: the sheet rises to full. Leaving an empty search returns it to where it was (`:399-406`).
    - Focus, tablet sideways: the sheet stays where it is.
    - Keyboard: on a tablet the sheet sits on the keyboard (`WideLayout.kt:549-552`). On a phone the results stay open after the keyboard closes (`listOpen`, `:851`).
    - Rotation: the typed text and type filter are kept (saveable `query`, `searchKind`). Focus is not (`searchFocused`, `:209`).
    - While searching: the view switch, tabs and Help hide, and the header shows "N found for …" (`:527-531`). The sheet's tiles list the matches.
    - Empty results: "Nothing here yet." (`:862-864`).
    - Onboarding: the field is hidden (`:816`).
  - Haptic: none.
  - Source: `ui/NearbyScreen.kt:812-952`
  - Status: **Owner rule (2026-12-02)** for how the sheet reacts: it stows when a search starts. It comes back on the Nearby button, or when you back out of search.
  - Since c514d4d:
    - **Nearby during a search** closes the search (as Back does: text cleared) and the list comes back (`NearbyAgain.Step.CLOSE_SEARCH`). Owner, 2026-12-02: Nearby as a switch between search and the sheet.
    - **Closing the keyboard on an empty search** leaves the search, so the list is back on the first Back (`WindowInsets.isImeVisible` effect).
    - **Tablet upright:** the tiles slide down into the search bar when results show, and slide back out when the search closes (`AnimatedVisibility`, shrink and expand towards the bar).
    - **Back** clears the search and the sheet returns (`clearSearch`), as before.
  - **Still differs from "stows itself away":**
    1. Phone: search drops the sheet to nothing (peek 0), not to its handle.
    2. Tablet upright: the sheet rises to full for the results (owner, 2026-12-01, so the field is above the keyboard); the tiles step aside inside it. Sideways the sheet neither stows nor moves.
    3. Open: keep the typed text when Nearby closes the search (switch back to the same results), or clear it as Back does (built: clear).

- **"Clear search"** (TalkBack, ✕; shown once something is typed, or always in one-handed upright)
  - Does: empties the field, closes the results and the keyboard. One-handed upright, it also closes the bar (`:842`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Result row**
  - Does:
    - Closes the keyboard and the list.
    - Phone: opens the place page with that thing's card open.
    - Tablet: opens the place in the sheet (`:871`).
  - Haptic: none.
  - Status: As built, to confirm. **Differs today:** a tile tap ticks, but a result row does not.

- **"Show on map"** (shown when any result has a position)
  - Does: closes the keyboard and the list, and fits the map to every result (`:912`). On a phone the sheet comes back, listing the results as tiles.
  - Haptic: none.
  - Status: As built, to confirm.

- **"Search"** (one-handed island)
  - Does:
    - Opens Nearby if needed.
    - Closes a place open in the sheet.
    - Raises a stowed sheet to half.
    - Upright, opens the search bar.
    - Focuses the field (`NearbyScreen.kt:193-201`, `WideLayout.kt:252`).
  - Haptic: tick on a tap (island button, c514d4d).
  - Status: As built, to confirm.

---

## Place page (and the item page)

There is no separate item page. Opening a thing anywhere (a tile, a pin, a search result, My book, an alert) opens the page of the place it is at, with that thing's card open (`App.kt:74`).
- Phone: a full page.
- Tablet: from Nearby, inside Nearby's sheet. From elsewhere, in a page sheet where Nearby's sits (`App.kt:406-408`).

- **Back arrow "Back"** (TalkBack)
  - Does: closes the page. In Nearby's tablet sheet it returns to the list and restores the sheet's earlier height (`PlaceScreen.kt:124`, `:131`; `NearbyScreen.kt:144`).
  - Reacts to: system Back does the same, except on a tab other than Info: there system Back selects Info first, and only on Info does it leave the page (owner, 2026-12-31; `tabBack` in `ItemPage.kt`, the BackHandler under `tab` in `ItemPageScreen.kt`). The back arrow always leaves. Sheets, dialogs and the full-screen photo over the page close first (they are composed after the handler or have their own window); so do the tour and the Collect fan (overlay priority). In a tablet sheet the same rule holds inside the sheet, after a stowed sheet comes back up; in Nearby's sheet a pin card closes first (`backToInfo = picked == null`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Thing tile** (the row of rings, one per thing at the place)
  - Does: a tap opens that thing's card under the row, with a caret pointing at the tile. A second tap on the same tile closes the card (`PlaceScreen.kt:223`, `:343`).
  - Also: press and hold opens the Collect fan, as on Nearby (`:343`).
  - Reacts to: rotation keeps the open card (`open` is saveable, `:102`). Switching cards stays on the same page, so Back leaves the place in one step.
  - Haptic: none on a tap. Hold: as Nearby's tile.
  - Status: As built, to confirm. **Differs today:** no tick on a tap.

- **Station squares** (a station page; `StationSquares`/`stationSquares` in `ui/StationTiles.kt`, `Places.stationThings`)
  - Rule (round 9 on the phone: Matsudai Station said "2 of 3" beside five squares, four ticked): only collectibles have squares in the top group, one square each, and the header's "N of M" counts exactly these squares (M squares, N of them ticked).
    - The collectibles: the station's stamps, its Ekitags (those you have or added, one per line where the catalogue has a tag for each line, and one without a line, JR East's, unless one you have or added already has no line), then everything else at the spot (a roadside station, a card handed out there).
    - Each square shows the collectible's first photo, large with a check and the day, or is small, dashed and empty. A card with only its cover photographed stays empty and unticked, its cover under "Your photos" (owner, 2026-12-31).
  - Photos that are no collectible of their own sit apart, under "Your photos", in a row of small squares with no check and no day: a second photo of a collectible (a card's "Manhole cover" photo, a second stamp photo) and the station photos, then "+ Station photo". With no station photo yet, an empty dashed "Station photo" square is there instead.
  - A photo square opens its thing's sheet; its menu has "Details" and no "Report availability".
  - Status: As built, to confirm on the phone.

- **"Add photo"** (pinned bottom bar, outlined)
  - Does: opens the open card's thing; with no card open, the first thing still to get. Then it shows the photo kinds menu, followed by a choice of camera or gallery (`PlaceScreen.kt:261`, `:184-193`).
  - Also: if the thing has no find yet, adding a photo collects it first (`:155-163`).
  - Reacts to:
    - Rotation closes the kinds menu (`kindMenu` is not saveable, `:175`). The chosen kind survives (`menuKind` is saveable).
    - The camera's result arrives after process death (`App.kt:182`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Collect"** (pinned bottom bar, filled; hidden once collected)
  - Does: collects the open card's thing, or the first thing still to get, opens its card, and shows "Collected … · Undo" (`PlaceScreen.kt:305-310`).
  - Reacts to:
    - With no card open and nothing left to get, the whole bar disappears (`:258-259`).
    - Once collected, "Add photo" fills the row.
  - Haptic: confirm (`:307`).
  - Status: As built, to confirm.

- **Thing card: picture** (tap target "Open cover photo")
  - Does: opens the picture full screen (`PlaceScreen.kt:430-433`). It has a tap target only when there is a photo or a downloaded card picture.
  - Reacts to: rotation closes the full-screen picture (`big` is not saveable, `:422`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Add the Japanese name" / English name line** (only when one name is missing)
  - Does: opens "Edit details" at its place search, already run for that name (`ThingDetails.kt:103-108`, `PlaceScreen.kt:439`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"More options"** (TalkBack, ⋮ on the card) → menu
  - "Edit details": opens the edit sheet (`PlaceScreen.kt:518`).
  - "Report availability" / "Suggest a correction" / "Add something here": open the report form in Meguri (`ui/ReportSheet.kt`); "Send by email" opens the mail app with a ready email (0.8.5; was the GitHub form in a browser).
  - "Remove collectible" (your own thing) or "Remove from my collection" (a collected catalogue thing): asks first, then removes (`:535-538`, `:404-417`). Removing the only thing at a place closes the page (`:225`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"No stamp here?" / "None here?"** (while not collected)
  - Does: marks that nothing was found here, so it stops counting as "to get". The row then says so with the date, and "There is one" undoes it (`ThingDetails.kt:329-348`).
  - Haptic: tick (`PlaceScreen.kt:450`).
  - Status: As built, to confirm.

- **Facts box**: hours (with "open now" or "closed" when the text can be read), place, and notes.
  - "Call" row (when a phone number exists) opens the dialler with the number filled in (`ThingDetails.kt:175-178`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Directions" / "Directions · 1.2 km"** (tonal; hidden when you are already at the place)
  - Does: opens directions in a maps app (`PlaceScreen.kt:464-471`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Cover"** (manhole and dam cards with a cover position; hidden when you are at the cover)
  - Does: opens directions to the cover (`PlaceScreen.kt:472`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Find row** (under "Your record", one per time collected)
  - Tap the row: opens "This find", with a quantity − and + (1 to 99) and, where cost applies, "¥" paid. "Done" saves and "Cancel" closes (`ThingDetails.kt:231-268`, `:298`).
  - "Map" (when the find has a position): opens it in a maps app (`:313-315`).
  - Delete (TalkBack "Remove …"): asks, then removes that find (`:273-285`, `:317`).
  - Reacts to:
    - Rotation closes the find dialog and its typed values (plain `remember`, `:230-233`).
    - The position shows "Finding position…" for up to 2 minutes after collecting (`:287-297`).
  - Haptic: none.
  - Status: As built, to confirm.

- **Photo sections** (under "Photos"): see Photo viewer and Edit photo.

- Page-level reactions:
  - First open: a tip about tiles, Collect and Cover points at the first tile (`PlaceScreen.kt:112-120`).
  - The page finds its place from the thing, so it still shows the rest of the place after the opened thing is removed (`:103-108`).

### Edit details (sheet)
- Opened from ⋮ › "Edit details", or from the missing-name line.
- Fields:
  - Type chips (your own things only).
  - Japanese name, English name, place, address, hours, notes.
  - Position: a small map, "Use where I am", a link with "Read", and a place search with "Search".
  - Cards only: cover, with "Use where I am" and "Clear" (`ItemEdit.kt:121-236`).
- **"Save"** (enabled while the Japanese name is not blank): saves and closes. A cover that cannot be read shows an error and stays open (`ItemEdit.kt:239-257`).
- **"Cancel"**: closes at once (`ItemEdit.kt:238`).
- Reacts to:
  - Swipe down, a tap outside or Back with changes asks "Discard changes?" (`ItemEdit.kt:113-121`).
  - The keyboard pushes the buttons up, and they stay on screen (`imePadding`, `:124`).
  - Rotation keeps the typed fields (saveable). Search results and messages are lost.
  - Offline, the search says so (`:93-101`).
- Haptic: none.
- Status: As built, to confirm. **Differs today:** "Cancel" drops changes without asking, while swipe and Back ask first (`ItemEdit.kt:238` vs `:121`).

---

## My book

### My book home
- Phone: a page. Tablet: a sheet over the map of where you collected, with My book's pins tappable (`App.kt:367`).
  - Sideways, the chosen category shows beside the list, the first one until you pick.
  - Upright and in one-handed mode, one pane at a time (`BookScreen.kt:86-128`).

- **"More options"** (TalkBack, ⋮ top right) → menu
  - "Trip": opens Trip (`MenuButton.kt:43`).
  - "Settings": opens Settings (`MenuButton.kt:48`).
  - Haptic: none.
  - Status: As built, to confirm. **Note:** this "Trip" uses a plain navigate. The + card's "Trip" first returns to Nearby (`App.kt:508`), so Back from Trip goes to different places depending on the entry.

- **Totals** (finds, collections started, today): display only (`ProfileScreen.kt:70-79`).

- **"My Map" square** (0.8.5)
  - Tap anywhere on it: opens "My Map" full screen (`ProfileScreen.kt`, `BookSummary`).
  - The small map does not pan or zoom; a pin tap also opens "My Map". With nothing collected it shows the map without pins.
  - Haptic: none.
  - Status: owner's design, 2026-12-30.

- **"Timeline" square** (0.8.5)
  - Shows the latest day with finds, its count, up to three of its finds and "+N"; "No finds yet" with none.
  - Tap: opens the Timeline. On a tablet it opens beside My book or in its sheet, highlighted while shown.
  - Haptic: none.
  - Status: owner's design, 2026-12-30.

- **Category tiles** ("Your collections")
  - Does: opens that category. On a tablet it opens beside the list, or in the sheet (`BookKinds.kt:186`).
  - Haptic: none.
  - Status: As built, to confirm.

- **"Open Nearby"** (shown when regions are loaded and nothing is collected): opens Nearby (`BookScreen.kt:192`).
- **"Download a region"** (shown when nothing is loaded): opens Settings at Regions (`BookScreen.kt:284`).

- **Marking mode** ("Cancel", the long list, "Choose what you have" / "Mark N as collected")
  - Present in the code (`BookScreen.kt:143`, `:172`, `:219-302`), but nothing sets `marking = true`, so it cannot be reached.
  - Status: As built, to confirm (dead code?).

- Reacts to:
  - Back on a tablet steps back one level inside My book first (`BookScreen.kt:102`, `WideLayout.kt:151`).
  - Folded sections are plain `remember` and reopen after rotation or leaving the page (`BookScreen.kt:180`).
  - First open: the tip about the rings shows, then "Hold My book to open Settings." (`BookScreen.kt:153-157`).
- Haptic: none on any My book control.

### Category page (`KindScreen`)
- **Small map**: tap opens the full map of this category's finds. A pin tap opens the place (`BookKinds.kt:255-258`).
- **Group tiles** (by prefecture or line, with a progress ring and "Next: …"): open the group, or the line's stamp book (`BookKinds.kt:267-269`).
- **Recent row**: a tap opens the place (`BookKinds.kt:291`).
- **Back arrow**: phone always. Tablet only upright (sideways My book sits beside it) (`BookKinds.kt:246-251`).
- Haptic: none.
- Status: As built, to confirm.

### Group page (`GroupScreen`)
- **"Collected" / "All"** segmented choice. "Collected" is chosen at the start and kept on rotation (`BookKinds.kt:344-345`, `:375-387`).
- **Tiles**: a tap opens the place. A hold opens the Collect fan (`BookKinds.kt:366`).
- Empty: "Collected" with nothing collected shows a note (`BookKinds.kt:351-355`).
- Haptic: hold as Nearby. **Differs today:** a tile tap has no tick here, while Nearby's tiles tick (`BookKinds.kt:366` vs `NearbyScreen.kt:700`).
- Status: As built, to confirm.

### Line stamp book (`LineScreen`)
- The line's stations in order, with a count and the nearest station still to get, which is ringed (`BookScreen.kt:411-429`, `:458-463`).
- **Station**: a tap opens its place (`BookScreen.kt:457`).
- Haptic: none.
- Status: As built, to confirm.

---

## Tablet page sheets (every page other than Nearby)
- Every page sheet opens at full, except one-handed sideways, where it opens at half (`WideLayout.kt:185`).
- **Handle**: drag between stowed, half and full. A tap on a stowed handle brings it to half ("Show page") (`WideLayout.kt:594-609`).
- Reacts to:
  - Back on a stowed sheet brings it back to full first. Only after that does the page get Back (`WidePages.kt:96`).
  - A tap on the island for the page you are on brings a stowed sheet back (`WidePages.kt:97-107`, `App.kt:309`, `:313`).
  - Coming back to the page, whether from another page or from the background, finds a stowed sheet at full again. The observer fires on any ON_STOP followed by ON_START (`WidePages.kt:109-118`).
  - Switching one-handed mode, or turning the tablet, reopens the sheet where it now should be (`WidePages.kt:93-94`).
  - Content stays composed while stowed, so a draft and its "Discard changes?" guard survive (`keepContent`, `WideLayout.kt:540`).
- Haptic: none.
- Status: As built, to confirm. Open question: is returning from the background meant to un-stow?

---

## One-handed mode (tablet)
Switched on in Settings (see Settings). The two islands become one tall island in the bottom corner on the hand's side (`WideLayout.kt:417-440`). Top to bottom: +, "Search", "My book", "My location", "Nearby", "Settings". The order is the same for either hand (`WideLayout.kt:236-238`).

- **+**: the same as + elsewhere. The + card opens as a column beside the island, with "Add" level with + (`LogSheet.kt:83-89`, `:103-110`).
- **"Search"**: see Search.
- **"My book"**, **"Nearby"**, **"Settings"**: the same as on the two islands, holds included.
- **"My location"**:
  - Does: opens Nearby if needed and moves to your position.
  - With no position yet, it does what the list's location button would do (allow, turn on, or try again), so it never does nothing (`NearbyScreen.kt:757-766`).
  - Haptic: none.
- The sheet sits beside the island at panel width. The map stays in view on the open side, and above the sheet when upright (`OneHanded.sheetWidthDp`, `WideLayout.kt:241-249`).
- Sideways, Nearby's sheet is always full height, so Back never lowers it (`NearbyScreen.kt:370`). Pages open at half (`WideLayout.kt:185`).
- Upright, the search bar shows only once opened from the island, and its ✕ closes it (`NearbyScreen.kt:805-808`, `:841-842`).
- Haptic: holds as the islands. No tick on taps.
- Status: As built, to confirm. **Differs today:** no tick on any island tap.

---

## App-wide reactions
- **"Collected … · Undo" snackbar**: shows after any collect, for the long duration. "Undo" removes that find (`App.kt:276-283`).
- **Work messages** (backup, restore, CSV, card pictures): shown as snackbars, even after their page has closed (`App.kt:286`).
- **App returning from background**:
  - The position is refreshed.
  - A blocked-location note clears if location is now allowed (`App.kt:239-244`).
  - Tablet page sheets un-stow (above).
- **Location asked at start**: once per run, only after a catalogue exists, and not again after a "no" (`App.kt:227-238`).
- **App shortcuts** (Add, My book, Trip): each opens on top of Nearby, so Back returns to Nearby (`App.kt:267-271`).
- **Notification taps** (open item, Collect, start Trip, place photo, shared photos): handled in `App.kt:251-274`. See Alerts.
- **Page transitions**:
  - Phone: pages slide in, opaque.
  - Tablet: the map and the sheet stay, and only the sheet's content crossfades (`App.kt:372-382`).

---

Unless a block says otherwise, every control in the sections below has no haptic in the code and is "As built, to confirm". **Differs today (owner haptics rule, 2026-12-02):** none of these taps gives the light tick, so every tap in these sections differs from the rule. The manifest sets no `configChanges`, so turning the phone rebuilds the screen: state held in `remember` is lost, and state in `rememberSaveable` is kept.

## Photo viewer (`ui/PhotoViewer.kt`)
- **Inline photo** (TalkBack "View full screen")
  - Does: a tap opens the full-screen viewer (`:86`).
  - Reacts to: while loading, shows a spinner. A photo that cannot be read shows a grey icon and no buttons.
- **"Edit"** (pencil) and **"View full screen"** (inline)
  - Does: "Edit" opens Edit photo; "View full screen" opens the viewer (`:95`, `:98`).
  - Reacts to: both show only once the picture has loaded. "Edit" also needs the caller to offer it: the scan result never does, and on the item page it shows only for photos the app keeps its own copy of (`FindPhotos.kt:149`).
- **Full-screen photo**
  - Does: pinch zooms from 1x to 6x. While zoomed, a drag pans (`:116-128`).
  - Also: a double tap switches between 2.5x and 1x.
  - Reacts to: rotation closes the viewer, because its host's state is plain `remember` (`FindPhotos.kt:143`, `ScanCard.kt:130`). Zoom resets as well.
- **"Edit"** (full screen): opens Edit photo (`:137`). A first-time tip is anchored here.
- **"Close"** (✕, full screen): closes the viewer (`:142`). Back closes it too.

## Edit photo (`ui/PhotoEdit.kt`; Free frame logic in `photo/EditQuad.kt`)
Layout:
- Phone: the tool row under the picture, then Straighten, "Boost image", "Cancel" and "Save".
- Tablet: Close and the title at the top left. The frames sit on the bottom-left island. Boost, Rotate, Reset and Save sit on the bottom-right island, with Straighten between the two.

Leaving (Back, "Cancel", Close; `:225`):
- While a save is running: nothing happens.
- With changes: asks "Discard changes?" with "Discard" or "Keep editing".
- Otherwise: closes.

- **"Rotate"**
  - Does: a quarter turn clockwise. The crop and the Free corners turn with the picture; Straighten is kept (`:340`, phone `:497`, tablet `:462`).
  - Reacts to: disabled while loading or saving.
- **"Circle" / "Square" / "Free"** (0.8.4; `photo/EditFrame.kt`)
  - Does: Circle or Square picks the shape, one always on; Free turns handles on or off for that shape and keeps it (owner, round 9: "Free only turns the handles on or off; the shape stays as it is"; `EditFrame.tapFree`, `EditFrame.tapShape`).
    - Free on starts from the current box's four corners. On Circle the oval touching the corners is the cut; on Square the corners are.
    - Free off hides the handles and keeps the shape: an oval stays that oval, four moved corners stay where they are. Free on again shows the handles on that same shape.
    - Tapping the shape already chosen does nothing. Switching between Circle and Square is the only tap that changes the shape: with the handles showing, the other shape on the same corners; with them hidden, the plain circle or square around them.
    - Straighten keeps its angle through all of these (round 9: it went from −1.0° to 0.0°). Save turns the picture by it before cutting the corners, as the screen shows.
  - Also: the starting frame follows how the photo was cut. A cover opens as Circle, or Circle with Free at a slant; a stamp or goshuin opens as Circle, Square, or Circle with Free for an oval; a card as Square with Free.
  - Also: an edit saved in the old "Oval" frame reopens as Circle with Free, its corners kept.
- **"Reset"**
  - Does: turn and straighten go to 0, the crop to the whole photo, and the corners to the found card or the whole photo. The frame becomes Square with Free (`:331`).
  - Reacts to: "Boost image" is left as it is.
- **"Straighten"** slider (readout such as "+1.5°")
  - Does: tilts up to ±15° in steps of 0.1° (`:367`).
  - Reacts to: disabled while Free's corners are not a rectangle (an oval on upright corners can be straightened). Dragging a Free corner off a rectangle resets it to 0° (`:380`).
- **"Boost image"**
  - Does: a live cleaned preview, saved with the photo (phone `:529`, tablet `:459`).
  - Reacts to: starts on for a stamp the app cleaned on import, or for a photo last saved with it on.
- **"Cancel"** (tablet: Close ✕)
  - Does: runs the leave rule above (`:549`, `:439`).
- **"Save"**
  - Does: shows a spinner while it writes, then closes. On failure it says "Couldn't save the photo" and stays open (`:384`, `:550`).
  - Also: a Free frame that is not a rectangle is straightened out on save.
- **Crop canvas, Circle or Square**
  - Does: drag moves the photo under the frame; pinch zooms. It never goes past the photo's edge (`:142-148`).
  - Also: TalkBack has move and zoom actions.
- **Crop canvas, Free**
  - Does: within 24 dp of a corner, a drag moves that corner, with a 2.5x magnifier. Near a side, it moves both corners of that side. Inside, it moves the whole shape (`:614-628`, `EditQuad.handleAt`).
  - Reacts to: a move that would fold the shape is refused.
- Rotation: the edit values are saveable (`:202-217`). The host's `cropping` is plain `remember` (`FindPhotos.kt:145`), so turning the phone closes the editor and the edit is lost.
- Status: As built, to confirm. **Differs today:** no tick on any of these taps.

## Scan (`ui/ScanCard.kt`)
How a scan starts:
- Triggered by the + card's "Scan" or a hold on +. It opens Google's document scanner: one page, with gallery import (`:299-316`).
- If the scanner cannot start: "The card reader is still downloading…" when Play services is present, or "The scanner isn't available on this phone…" otherwise. "OK" closes either message.

While reading:
- "Reading the card…" cannot be dismissed (`:318`).
- A notebook page goes on to Notebook import (`:257-268`).

The result:
- Phone: a dialog. Tablet: a sheet where Nearby's sits, over a dim, which cannot be stowed (`WidePages.kt:248-272`).

Controls:
- **Back, or a tap outside or on the dim**
  - Does: asks "Discard this scan?" with "Discard" or "Keep" (`:333-344`, `:427`).
- **Photo / "View full screen"**: opens the viewer, with no Edit (`:361`, `:449`).
- **"Or is it …?"** rows (look-alike codes)
  - Does: switches to that card; the card shown before becomes the look-alike (`:373-376`).
- **Nearest-card rows** (cover photo, up to 3, by distance)
  - Does: attaches the photo as that card's cover photo and opens the card (`:378-382`). On a card not collected it is saved as "Manhole cover photographed" and the card stays not collected (owner, 2026-12-31; `CoverFind`).
- **"Collect with this photo" / "Add this photo"** (matched card)
  - Does: collects with the photo, or adds it to the latest find, then opens the card. It also saves the cover position read from the card (`:387-394`).
  - Haptic: none. **Differs today:** no confirm, unlike the place page's "Collect".
- **"Open"** (matched card)
  - Does: saves the cover position and opens the card without collecting (`:412-416`).
- **"Type code"**
  - Does: opens "Type the card's code". The first time, "Where the code is" shows first (`:398-401`).
  - Reacts to: the scan is cleared here, so cancelling the code dialog loses it without asking.
- **"Pick by hand"**
  - Does: opens Share with the photo (`:403-409`, `:419-423`).
- **"Retake photo"**
  - Does: clears the result and opens the scanner again (`:417`).
- **"Cancel"** (cover case)
  - Does: drops the scan without asking (`:424`).
- **Type code field** (placeholder "15-202-A001")
  - Does: takes up to 16 characters, all caps, and focuses itself. Up to 6 matches show as rows. The keyboard's Done runs "Find" (`:468-480`).
  - Reacts to: a code with no card shows "No card with this code in Meguri.".
- **Match row / "Find"**
  - Does: shows the result for that card (`:485`, `:495`).
  - Reacts to: "Find" stays disabled until the text reads as a code.
- **"Cancel"** (code dialog): closes it, and the scan is gone (`:496`).
- **"Got it"** (tutorial): marks it seen and goes on to Type code (`:560`).
- Rotation: the scan result and the code dialog are plain `remember` (`:128`, `:133`), so turning the phone loses the scan without asking.
- Status: As built, to confirm.

## Notebook import (`ui/NotebookScreen.kt`)
The session (page, boxes, choices, date) lives in the `NotebookSession` singleton:
- It survives rotation.
- After Android closes the app it is gone, and the screen says so.

### "Stamps on this page"
- **Back arrow / system Back**
  - Does: with boxes on the page, asks "Discard changes?" ("The stamp boxes on this page will be lost."). Otherwise it leaves (`:402-411`, `:417`).
  - Reacts to: on a tablet, an island tap asks the same.
- **Page canvas**
  - Does: a tap selects a box. The selected box's red ✕ removes it, with no confirm and no undo (`:438-448`).
  - Also: a drag inside a box moves it. A drag at a corner (within 28 dp) resizes it, down to 5 % at least (`:450-479`).
  - Reacts to: rotation clears the selection.
- **"Add a box"**: adds a box in the middle and selects it (`:506-509`).
- **"Next (N stamps)"**: opens "Which stamp is this?". Disabled with no boxes (`:510`).
- **"Scan again" / "Try again"**
  - Shown when the page is no longer open, or the photo failed to open (`:366-372`).

### "Which stamp is this?"
- **Back arrow / system Back**
  - Does: returns to the boxes without asking, and keeps the choices (`:211`).
  - Reacts to: on a tablet, an island tap asks "Discard changes?" (`:201-206`).
- Per stamp:
  - **"Show original" / "Show cleaned"** (`:302`): switches the preview, and which file "Save" uses.
  - **"Skip" / "Keep"** (`:305`): leaves the stamp out of the save, or brings it back.
  - **"Change"** (`:316`): clears the choice and shows the search again.
  - **"This seems to be …"** (`:319`): chooses that station.
  - **Search and its rows** (`:326`, `:334`): up to 5 matches, nearest first. A tap chooses one.
  - **"Not in Meguri? Add it"** (`:339`): opens New collectible; the item made there becomes this stamp's choice.
- **Date chip** ("Today")
  - Does: opens a date picker with no future days (`:255-286`).
  - Also: the chip's ✕ goes back to Today.
- **"Save N stamps"**
  - Does: saves the finds on the chosen date, returns to Nearby and shows a snackbar (`:229-243`, `App.kt:441-445`).
  - Reacts to: disabled until at least one stamp is chosen, and while saving.
  - Haptic: none.
- Status: As built, to confirm.

## Trip (`ui/TripScreen.kt`; notification in `alerts/`)
State:
- From, To, "Local lines" and Get off are saveable, and are kept as today's plan.
- On a tablet the plan sits in a sheet. Upright, the route is drawn on the map behind; sideways, it sits in the right pane.
- No BackHandler: Back leaves the page.

Controls:
- **Back arrow**: leaves the page (`:174`).
- **"Clear"** (✕, shown while an end is set)
  - Does: clears the plan and shows "Plan cleared" with "Undo" (`:177-186`).
- **"Trip report"** (icon): opens the report on the newest day (`:187`).
- **"Share trip"** (icon)
  - Does: shares the plan as text through the system share sheet (`:190-194`).
  - Reacts to: disabled with no plan.
- **"From" / "To"**
  - Does: opens the station picker (`:203-204`). Picking the other end's station swaps the two ends.
  - Reacts to: with no railway lines, the picker offers "Download a region" instead.
- **"Swap start and end"**: swaps the ends and keeps Get off (`:206`).
- **"Paste a Google Maps link"** (while an end is empty)
  - Does: opens a dialog, prefilled from the clipboard when it holds a link. "Read", or the keyboard's Go, fills both ends (`:211`, `:537-569`).
  - Reacts to: errors show inline. Snackbars warn when a link's end is over 3 km from a station.
- **"Shinkansen" / "Local lines"** chips (only when the two routes differ): choose the route (`:220-223`).
- **"Already went"**: opens the tick page for this route (`:236`). See Bulk add.
- **Stop name, item rows**: open the item's page (`:405`, `:438`).
- **"Get off"** chip: toggles getting off at that stop. Stamps count only where you get off (`:426`).
- **"Start trip" / "Stop trip"**
  - Does: Start turns on Travelling alerts until the end of the day, asking for location (and notifications on Android 13 and later) first (`:256-267`).
  - Reacts to: a refused permission gives no message (`:150-152`).
- **Station picker**
  - Does: "Search stations", a ✕ to clear it, rows, "Cancel". Exact matches come first, then nearest (`:491-518`).
- **Notification "Stop"** (the ongoing, silent trip notification): stops the trip (`AlertNotifier.kt:251-260`, `AlertReceiver.kt:66`). Tapping the body opens the app.
- **"Get off at …" alert** (sounds once per stop): a tap opens that station's page (`AlertNotifier.kt:232-246`).

Reacts to:
- The running state is read once (`remember(tick)`, `:118-120`), with no listener and no resume hook.
- So after the notification's Stop, or the end-of-day stop, the button can still say "Stop trip".
- Status: As built, to confirm.

## Trip report (`ui/TripReportScreen.kt`)
The chosen day is saveable. Finds made without a place (Bulk add, "Already went", notebook pages, photo files) are left out (`:124`, `CollectionDao.kt:123`).
- **Back arrow**: leaves the page (`:246`, `:260`). There is no BackHandler.
- **Day chips** ("date · N finds")
  - Phone and tablet upright: chips. Tablet sideways: a list on the left.
  - Does: shows that day's report (`:189`, `:275`).
  - Reacts to: with no days, "Nothing collected yet. …".
- **"Share CSV"**
  - Does: writes the CSV and opens the share sheet (`:209-211`).
  - Reacts to: disabled with no rows. The file is written on the main thread.
- **"Share image"**
  - Does: makes the PNG in the background with a spinner, then opens the share sheet (`:218-230`).
- Status: As built, to confirm.

## Timeline (`ui/Timeline.kt`)
Lists every find, including Bulk add and "Already went" finds.
- **Back arrow**
  - Phone: only when there is somewhere to go back to. Tablet: in My book's sheet (`:83`, `:87`).
- **Day node** ("date", "N finds")
  - Does: opens Trip report on that day (`:109`).
  - Reacts to: a day with only placeless finds opens the report on its newest day instead.
- **Find row**
  - Does: opens the thing's place page. On a tablet it opens in My book's sheet (`:120-121`, `:147`).
- Empty: "Nothing collected yet…".
- Status: As built, to confirm.

## Bulk add and "Already went" (`ui/CollectionCheck.kt`, groups in `ui/CheckGroups.kt`)
Rapid check (the card deck) is gone since 0.8.5. Bulk add opens from + › Add › "Bulk add" and from the welcome screen's "Add manually" (route `bulk-add`).

### Bulk add (0.8.5, owner 2026-12-30)
- **Back arrow**: leaves the page without asking, even with tiles ticked.
- **Search** ("Search stations, cards, places"): filters the tiles; a group whose name matches keeps all its tiles. The pager goes back to the first page; ticks stay.
- **Tiles** (checkbox): tick or untick a thing. Collected things show a small check and cannot be ticked. Swipe the pager for the next group.
- **"Collected: Today"**: opens a date picker with no future days; after OK it reads the day ("Collected: 3 Mar 2024"). The whole batch gets that day.
- **"Add N"**: saves the ticked things on that day and shows "Added N" with "Undo".
- Haptic: none.
- Status: owner's design, 2026-12-30.

### "Already went" (from Trip; `tripDay = true`, `App.kt:494`)
- **Back arrow**: leaves the page without asking, even with tiles ticked (`:144`).
- **Date chip**: opens a date picker with no future days (`:146-170`). The date is saveable.
- **Tiles** (checkbox)
  - Does: tick or untick a thing. Collected things cannot be ticked (`:201-203`).
  - Also: swipe the pager to the next group.
  - Reacts to: the ticks are saveable.
- **"Add N"**
  - Does: saves the ticked things on the chosen day and shows "Added N to your collection" with "Undo" (`:228-240`).
  - Haptic: none.
- Status: As built, to confirm.

## New item (`ui/NewItemScreen.kt`, "New collectible")
Leaving:
- Once anything is filled in, Back, the back arrow and a tablet island tap all ask "Discard changes?" (`:154`, `:157`, `:168`).

Keyboard and rotation:
- The keyboard keeps the buttons in view (`imePadding`).
- Rotation keeps the text and the category. The chosen place and the search hits are lost (`:92-93`).

Controls:
- **"Name"** and **"Name in another language (optional)"** (`:174-183`): up to 80 characters, words capitalised.
- **"Card" / "Stamp" / "Other"** chips (`:187-193`): set the category; tapping the selected one clears it.
- **"Category"** field and kind chips (`:198`, `:207`): pick a kind, or type a new one ("New category: …").
- **"Note what I paid"** (`:238`): shown only for a new kind.
- **"Already in Meguri: …"**
  - Does: "Open" opens the existing thing. From a notebook page, "Use it" chooses it for the stamp (`:254`).
- **"Search for the place"** (`:292-319`)
  - Does: searches OpenStreetMap; with the field empty, it searches by the name. A result sets the place.
  - Reacts to: shows "Finding…", "You're offline…" or "No place found…".
- **"Use my position"** (`:281`): clears the chosen place, so your position is used instead.
- **"What you paid"** (`:325`): shown only for kinds that note a cost.
- **"Photo"**
  - Does: saves the thing as collected, opens it and starts the camera (`:335`).
  - Reacts to: disabled until a name and a kind are set. Hidden from a notebook page.
- **"Collect"** ("Save" from a notebook page)
  - Does: saves the thing as collected and opens it (`:340`).
  - Haptic: none. **Differs today:** no confirm, unlike the place page's "Collect".
- Status: As built, to confirm.

## Add photos (`ui/AddPhotosScreen.kt`, "Add N photos")
Photos picked with "From your photos" in New collectible, or shared into Meguri. Reworked for 0.8.4 (owner, 2026-12-23, mockup round 2 option B and Flow). Rows are grouped by what will happen (`data/AddPhotos.kt`, `plan`).
- **"Stop adding"** (✕, TalkBack) and Back
  - Does: closes. While reading, or with anything to add, it asks "Stop adding?" first.
- **Group names** ("Needs you", "New", "Adds photos", "Already added", "Skipped")
  - Does: nothing on tap; each stays pinned at the top while its rows scroll.
  - A cover photo of a card not collected is under Adds photos, "Manhole cover photographed, 22 Dec 2026": the card stays not collected (owner, 2026-12-31). An Ekitag picked for a station's stamp is a new Ekitag under New, on the station's Ekitag or a new one of your own there, never photos added to the stamp.
  - New holds only things not collected yet and new custom spots. A photo of something already collected is always under Adds photos: "To the 22 Dec 2026 find" within the 30-minute rule, else "New visit, 23 Dec 2026". "Cover photo stays" shows only on Adds photos rows whose item already has a picture.
- **A row**
  - Does: opens its sheet ("This photo"). There is no tick: every row in New and Adds photos is added.
  - Kind marks (rounded square, circle) are labels: nothing on tap.
- **Already added** (owner rule, 2026-12-26; `AddPhotos.alreadyIn`, `CollectionRepository.alreadyAdded`, `data/PictureLook.kt`)
  - A photo already on something in Meguri is shown in its own group, after Adds photos, and is not added. Each is a plain row: the picture, the name of the thing it is on and "Already added", with no button. The Add count leaves these out.
  - Known first by its source: the file's name and size as the gallery gives them, which Meguri keeps for every photo it adds. Else by its look: a 64-bit difference hash of the picture shrunk to 9 by 8 grey squares, the same picture when at most 5 bits differ, so a copy saved again, sent through a chat app or made smaller is still known. A stored photo is compared by its picture before any cut and by its cut copy, so a copy of either is known (Poco, 2026-12-27: Meguri's own cut copies were not); a picture too flat to tell has no look. Every picture is read at a power-of-two step keeping its long side at least 256 px, so a gallery JPEG and Meguri's WebP of one picture give the same look. The looks of stored pictures are kept by address in the cache folder (`picture_looks_v2.txt`; the first build's file is deleted, with its failed looks) and worked out again when it is cleared or after a restore; one that could not be read is tried again next time. Nothing new is stored in the database or the backup.
  - A row opens its sheet: "Already added to Tokamachi-shi A001", "It is left out of Add." and **"Add anyway"**. Add anyway makes it like any other photo: the row moves to the group its answers lead to, and the full sheet shows. Skip still wins, and Put back brings it back as Already added.
- **"Yes"** (rows in Needs you whose best guess is on the phone)
  - Does: takes the best guess; the row moves to New or Adds photos and the Add button counts it.
- **"Change"** / **"Name it"** (rows in Needs you)
  - Does: opens the row's sheet.
- **"Download …"** / **"Update …"** (a name in a region not on the phone): opens Catalogue.
- **How a stamp photo gets a name** (owner rule, 2026-12-23; `AddPhotos.build`, `ReadName.clear`, `AddPhotos.placeByPosition`)
  - From its text only on a clear read: a name on the phone printed in full on it. Full and half width, katakana and hiragana, spaces and line breaks are evened out, and 10 reads as テン (クロス10 and クロステン; クロステン十日町 alone is Kurosu Ten). A station's name needs 駅 after it, except a station's name of two kanji or more on a photo with a stamp's shape (十日町 on Tokamachi Station's stamp).
  - Stamp names are only for stamps. A cover or a card is never offered a station or stamp from its text. A photo of many colours (two hue families or more in its middle) is never taken for a stamp, whatever its shape, since a stamp is one ink (`StampInk`).
  - Never from part of a name, a close name, a kana slip or a look-alike letter. 道の駅スチン, "Kurosu 10", るるさとるの駅 and no text at all offer nothing from the text.
  - Otherwise by where and when it was taken: the places of its kind by its own position ("Taken 30 m away"). Else by time, within the 30-minute rule: a find already on the phone, or a named photo of the batch, closest in time first ("Same visit as Kurosu Ten Tokamachi?"). The time is the photo's EXIF DateTimeOriginal, else the gallery's date taken. A stamp or other photo goes only by stamps and places, a cover or card only by cards. These are asked under Needs you, never added without a Yes, with one exception: a manhole cover taken within the 30-minute rule of a find of one card on the phone, and of nothing else of its kind, is that card's, as sure as its number would be. It goes straight to Adds photos ("To the 22 Dec 2026 find"), and its sheet says "Same visit" under the card. A screenshot's time is its EXIF time, else the gallery's date taken, else a time in its file name (Screenshot_20261222-094412; a Pixel's PXL_ name is UTC), else the clock at the top of its screen on the tag's day. A screenshot taken on its tag's day counts at that time; taken on another day, it counts on the tag's day. Order: roadside stations first when the text looks like a roadside stamp (道の駅 or a national road), then stamps before cards, then the nearest.
  - Photos of the batch that share the very same second tell nothing by their time (copied or saved together), unless they are copies of one picture (the same look): two copies of the C001 cover go to C001 by their time, as one does (Poco, 2026-12-27).
  - A cover with its city printed on it (十日町 on the C001 cover) is also offered that city's manhole cards ("City on the cover matches"), after any card found within 30 minutes of it.
  - Nothing fits: "No name read" under Needs you, with Name it. Nothing unrelated is offered. A row asking "Same visit as …?" is titled "No name read" only when nothing was read that the sheet shows; when text was read but gave no name (十日町 on a cover), the row is titled by the photo's kind ("Manhole cover") and the sheet keeps "Read 十日町".
  - Dev builds (and Developer mode) write two short lines per photo in Logs, each under 100 characters: the group it shows in, what it goes to (or the best guess with "?"), why ("card no.", "name", "visit 26 min", "30 m away", "no name read", "same file", "same look"), when it was taken and its type as its sheet shows it (a stamp photo on a manhole card is "card"); then the first 40 characters read. The two lines of a photo are always in that order, also in a log read sorted by its text: each log line is stamped at least a millisecond after the one before. The minutes from a find are counted from the find's own time, not from the same picture already on it. Add photos writes no Share line, neither per photo nor the summary.
  - Cards by their number and Ekitag screenshots are named as before.
- **"Put back"** (Skipped): the photo returns to its group. The note at the top keeps counting the photos still skipped ("Skipped 4 photos.") and goes only when none is.
- **Sheet: "Skip"**: leaves the photo out; it moves to Skipped, and the note at the top counts the photos skipped now ("Skipped 3 photos."). **"Done"**: keeps the answers; the row moves to the group they lead to. Back with changes asks "Discard changes?".
- **Sheet: "Search your regions"**: the sheet moves above the keyboard and the results scroll into view, so they can be tapped with the keyboard open.
- **"Add N photos"** (pinned)
  - Does: adds every photo in New and Adds photos; Needs you rows not answered and Already added rows are left out. Disabled with nothing to add ("Nothing to add").
  - Then: the screen stays as "Added N photos", with the same groups.
- **After Add: a row** (with an arrow)
  - Does: opens that item's page. Back from the page returns to this list at the same scroll place.
- **After Add: "Done"**, the cross and Back
  - Do: close the list and return to where Add photos was opened. There is no "Open My Book".
- Haptic: none.
- Status: Owner rule (2026-12-23) for the grouping, the rows without ticks and the list after Add; owner rule (2026-12-26) for Already added; the rest as built, to confirm.

## Share (`ui/ShareScreen.kt`, "Add N photos")
Photos shared into Meguri from another app, or from Settings' review.
- **"Cancel"** (✕) and Back
  - Does: closes. Once anything is picked, it asks "Discard changes?" first (`:121-129`, `:142`).
  - Reacts to: rotation loses the picks, and with them the question (`:101-119`).
- **"Allow"**: asks for access to photo locations, then reads the photos again (`:157`).
- **Suggestion check** ("Use for …"): confirms the suggestion (`:382-385`).
- **"Change"** / **"Choose what this is"**
  - Does: opens a pick sheet with a search, type chips and a grid. A tap picks a thing (`:247-330`, `:381`).
  - Also: **"Leave these out"** in the sheet unpicks the group (`:330`).
- **"Add · 1 item" / "Add all · N items"**
  - Does: adds the photos, collecting where needed, closes, and shows a snackbar (`:196-213`).
  - Haptic: none.
- Status: As built, to confirm.

## Item photos (`ui/FindPhotos.kt`, on the place page)
- **Photo square** (★ marks the cover): opens the photo full screen (0.8.5).
- **Label strip** at the foot of a photo square: opens the Label sheet (0.8.5, `ui/PhotoLabels.kt`).
- **Empty square** ("Add: …"), or "Another photo"
  - Does: offers "Take a photo", "Choose from the gallery" or "Cancel" (`:188`, `:198-206`).
- In the Label sheet:
  - **A label row** or **"Add a label"**: applies only on "Done"; a listed kind sets the photo's kind, a typed label keeps it.
  - **"Set as cover photo" / "Remove cover photo"**: change the cover and close (`:257`, `:261`).
  - **"Done"**: saves and closes (`:268`).
  - **"Remove photo"**: asks "Remove this photo?" (`:273-279`).
    - Also: a long press shows a tooltip.
- **Kinds sheet "Add a photo"**: a row opens the camera-or-gallery choice; its camera icon opens the camera directly (`:334`, `:345`).
- Reacts to:
  - A tap outside the photo dialog closes it and drops a changed kind without asking (`:230`).
  - Rotation closes all its dialogs (`:141-145`).
  - The kind chosen for a gallery photo is plain `remember` (`:163`). If the screen is rebuilt while the picker is open, the photo is filed as a stamp.
- Status: As built, to confirm.

## Add from a backup (`ui/MergeScreen.kt`; started in Settings)
- **"Add from this backup?"**
  - Does: "Next" opens "Pick what to keep". "Add" adds at once. "OK" closes when there is nothing new. "Cancel", Back or a tap outside cancels (`:98-104`).
- **"Cancel"** (✕) / Back on "Pick what to keep"
  - Does: cancels the whole merge, without asking, even after picks (`:122`, `:126`).
- **"Keep all from this phone" / "Keep all from the backup"** (`:133`, `:136`).
- **"This phone" / "Backup"** cards: keep that side for one thing. "This phone" is the default (`:176-194`).
- **"Add"**: runs the merge and closes (`:147`).
- Reacts to: rotation loses the whole merge (`MoreScreen.kt:424-425`, `MergeScreen.kt:121`).
- Status: As built, to confirm.

## Settings and subpages (`ui/MoreScreen.kt`, `ui/AboutPages.kt`, `ui/Feedback.kt`, `ui/CustomTypes.kt`)
No Settings control has a haptic. **Differs today:** no tick on any tap.

How Settings opens:
- From My book's ⋮ › "Settings", a hold on My book, or the tablet's Settings island.
- On a phone it is a page. On a tablet it is a sheet with the list and a page. Sideways it opens on Appearance until another section is picked (`MoreScreen.kt:663`).

Standard Settings Back (`MoreScreen.kt:666`):
- **Phone:** one level up: an inner page to its section, a section to the list. On the list, Back closes Settings. The top-bar arrow does the same (`:1189`).
- **Tablet upright:** one level up from any page.
- **Tablet sideways:** one level up only from an inner page. From a section page, Back leaves Settings (`WideLayout.kt:151`).

Parent of each inner page (`:1240`):
- Catalogue: Regions, Installed catalogues.
- Help and about: About, Changelog, Shortcuts, What's new (tablet).
- Alerts: Alert categories.
- About: Sources, Fonts and icons, Inspired by, Licences, Privacy.
- Data & backup: Weekly backup, Your Photos, Custom types.

The open section is saveable, so it survives rotation.

### Settings list
- **"Update available: vX" note**
  - Shown at the top of the list and under "Check for updates".
  - Does, by state (`AboutPages.kt:245-251`, `UpdateCheck.kt:190`, `:268`):
    - "Update" downloads the APK, with a progress bar.
    - "Install" opens Android's installer. If Meguri may not install apps yet, it opens that permission page first, and Install must be tapped again.
    - "Release page", after a failure, opens the release page in the browser.
  - Reacts to: the download keeps going across rotation and after leaving Settings. A second "Update" tap is ignored (`UpdateCheck.kt:193`).
  - With "Background downloads" on (0.8.5): "Update" downloads in a background job with a progress notification ("Cancel" stops it), also with Meguri closed; an update downloaded while Meguri was closed shows "Install" here without downloading again. With "Install automatically" on: "Installing %1$s…" while Android installs it; Android's confirm opens at once while Meguri is on screen.
- **"Background downloads"** and **"Install automatically"** switches (0.8.5, under "Update channel")
  - Does: turn each on or off, kept. Neither changes a download already running.
  - The first time an update download finishes with Install automatically off, a one-time dialog offers that switch: "Install automatically" turns it on, "Not now" (or tapping outside) leaves it off; it never shows again.
  - Turning Background downloads on asks for notifications (Android 13+); a refusal keeps the switch on and its line reads "Progress shows only in Meguri".
  - Install automatically needs no confirm on Android 12+ whoever installed Meguri; Android 10 and 11, another update owner, or a second install soon after one show Android's confirm. After an install with no tap, "Meguri updated to X" is posted.
- **Update and region downloads on mobile data** (0.8.5)
  - Does: each tap of Update, Download, Download all or Update all on a metered network asks "Download on mobile data?" with the size; "Download" goes ahead, "Wait for Wi-Fi" starts it by itself on Wi-Fi (the note or the row reads "Waiting for Wi-Fi", with Cancel).
  - Reacts to: Cancel keeps what was downloaded of the update or the region; the next Update, Download or Retry continues from there. A failed download shows "Retry" (the note, the notification, the region's row); a failed region download in the background also posts "Couldn't download <region>" with Retry. With one region downloading and others waiting, every region that fails shows "Couldn't download" with Retry, and the ones still waiting read "Waiting".
- **Section rows** "Appearance", "Alerts", "Notifications", "Data & backup", "Catalogue", "Help and about"
  - Does: open that section. On a tablet sideways, the row is highlighted and the page shows beside the list (`:728-749`).
  - Reacts to: while weekly backup is on and its last run failed, the "Data & backup" subtitle shows the failure in the error colour (`:1297`).

### Appearance
- **"Theme"**: "System" / "Light" / "Dark" (`:843-846`). Applies at once.
- **"Colours"**: "Meguri" / "Wallpaper" (Android 12 and later) (`:850-852`).
- **"Show names on the switch"**: Nearby's view switch shows names and counts (`:857-860`).
- **"Interface alignment"**: "Left" / "Right" (tablet only) (`:869-872`). Sets the side of the panel, and of the one-handed island.
- **"One-handed mode"** (tablet only; "Puts every control and the sheet on one side")
  - Does: switches one-handed mode (`:878-886`).
  - Reacts to: if Appearance was showing only as the default sideways page, it stays open after the switch. Open page sheets re-open where they now should (`WidePages.kt:93-94`).
- **"Language"**: "English" / "日本語"
  - Does: on Android 13 and later, sets the app's own language. Below that, it opens the phone's language settings (`:890-895`).

### Notifications
- **"Open phone settings"** (shown when the phone blocks Meguri's notifications)
  - Does: opens Android's notification page for Meguri (`:811-819`).
  - Reacts to: the page has no resume check, so it is unclear whether the note clears on return.
- **"Alerts" / "Suggestions" / "Backups" / "Updates"** switches (all on by default)
  - Does: each allows or blocks that kind of notification (`:821-836`).
  - Also: turning "Suggestions" on asks for gallery access and starts the new-photo watcher. Turning it off stops the watcher (`:803-808`).
  - "Backups" also covers the weekly backup's failure notice and the reminder after 14 days without a backup (0.8.5, #363; `alerts/BackupNotices.kt`, `data/BackupReminder.kt`). A tap on any Backups notification opens Data & Backup. Nearby alerts stack under one summary, "3 places nearby", from the second alert; its tap opens Nearby. Get off, the two-minute station alert, Travelling Alerts and job notifications stay on their own (owner, 2026-12-31, option B, #363; `alerts/NearbyStack.kt`).

### Alerts (`ui/AlertsSection.kt`)
Reacts to: returning to the page re-checks permissions and refreshes geofences (`:125-130`). The page redraws when alert settings change (`:120`).
- **"Alert type"**: "Off" / "Travelling" / "Always" (`:166-192`)
  - Off: stops Trip mode and geofences.
  - Travelling: asks for location (and notifications on Android 13 and later), then starts Trip until the end of the day.
  - Always: checks, in order: Play services, then location, then "Allow location all the time?" ("Continue" / "Cancel"). Then it turns geofences on.
- **Status line** (error colour, tappable only when it shows a problem)
  - Does: the fix for each message: ask for location again, open the all-the-time dialog, open Location settings, or try again (`:194-213`).
- **"Notifications are off for Meguri…"**: opens the phone's notification settings (`:217`).
- **"Alerts are off in Notifications…" › "Turn on"**: turns the Alerts notification switch back on (`:230`).

Hidden while Alert type is Off (`:239`):
- **"Distance" category pill**
  - Does: chooses what the slider sets: every category, or one category (`:381-387`).
  - Reacts to: rotation resets it to every category (plain `remember`, `:243`).
- **Distance slider**: 200 m / 500 m / 1 km
  - Does: saves on release (`:391-397`).
  - Reacts to: the slider is kept clear of the system's back-swipe edge.
- **"Revert to default"**: the category goes back to the default distance (`:413`).
- **"Within distance"** fold, and its rows
  - Does: the header folds or unfolds; it is saveable. A row picks that category for the slider (`:418-437`).
- **"Update frequency"**: "Low power" / "High priority" (`:273-276`).
- **"Alert categories"**: opens a page with one switch per category, each refreshing geofences (`:286-291`, `:337-339`).
- **"Bedtime mode"**: no alerts from 22:00 to 07:00. On by default (`:294`).
- **"Allow background activity"**: opens App info (`:297-300`).

### Data & backup (`ui/MoreScreen.kt`, `ui/DataJobs.kt`, `ui/BackupPlaces.kt`)
- **"Custom types"** / **"Your Photos"**: open their pages (`:901-910`). The photos page is read-only.
- **"Back up now"**
  - Does: opens a dialog with "Include photos", "Save" and "Cancel". "Save" opens the system create-file picker and writes the backup (`:299-343`, `:916-918`).
  - Also:
    - Progress and the last result show on the row.
    - After a failure, a "Try again" icon opens the dialog again; it does not retry the same file (`:1469-1511`).
    - A first-time tip, and the tour's backup step, point at this row.
  - Reacts to:
    - Disabled while any other job runs.
    - Rotation closes the dialog (plain `remember`).
    - The job keeps running after Settings closes. It posts a notification if it takes more than 3 seconds (`DataJobs.kt:54-61`).
- **"Weekly backup"** (the text and the switch are separate targets)
  - Text: opens the Weekly backup page. Switch on: opens "Where?". Switch off: stops weekly backups (`:919-921`, `:1422-1435`).
  - Reacts to: a prefs listener updates it after background runs (`:635`).
- **"Restore backup"**
  - Does: offers "Replace everything", "Add only what's missing" or "Add photos from a photo file". Each opens the file picker (`:567-578`, `:1376-1400`).
  - Then, by choice:
    - "Restore this backup?" with "Restore" (error colour) / "Cancel". The app restarts after a restore (`:640-653`, `:1343-1369`). A backup with no finds asks a second time.
    - "Add from this backup?": see Add from a backup above.
    - "Add these photos?" with "Add" or "Next" (`:520-563`).
  - Reacts to: rotation loses every pending dialog.
- **"Restore from server"** (shown when a server is saved)
  - Does: fetches the newest backup and confirms first (`:609-632`).
- **"Find my photos again"** (shown when photos need relinking)
  - Does: asks for photo access, then relinks (`:931-934`).
  - Reacts to: stays enabled while a job runs, unlike the rows above.

Weekly backup page:
- **Switch** (`:938-940`).
- **"Where?"**: "Folder", "One file" or "Server" (`BackupPlaces.kt:38-59`). Each schedules the weekly job and runs one backup straight away (`AutoBackup.kt:92-127`).
- **"Backup location"** row ("Folder not found" when the chosen folder is gone): changes the destination (`:955-957`).
- **"Include photos"** (`:959-961`).
- **"Keep"**: "Last 2" / "Last 4" / "Last 8". Hidden for One file (`:966-970`).
- **"Run the weekly backup now"**: queues a backup and shows "Backing up…" (`:973-977`).
- **Server dialog**: "Address", "User name", "Password", "Connect", "Remove", "Cancel" (`BackupPlaces.kt:86-161`)
  - Does: "Connect" checks the folder. An untrusted certificate opens "Trust this server?". "Remove" forgets the server.
  - Reacts to:
    - A tap outside with changes asks "Discard changes?". "Cancel" closes without asking (`:128` vs `:158`).
    - The whole dialog is lost on rotation (`editServer` is plain `remember`, `MoreScreen.kt:587`).

Custom types page:
- **Type row**: opens "Edit category" (`:760`).
- **"New type"**: opens "New category" (`:783`).
- In the dialog:
  - Fields: "Name", "Colour", "Icon", "Note what I paid".
  - "Save" is disabled while the name is blank or already used.
  - "Remove" shows only for a type with nothing in it (`CustomTypes.kt:167-243`).
  - Reacts to: "Cancel" or a tap outside drops changes without asking. Rotation closes the dialog.

### Catalogue, Regions, Installed (`ui/RegionsPage.kt`)
- **"Regions"** / **"Installed catalogues"**: open their pages (`MoreScreen.kt:1007-1008`).
- **"Card pictures"**
  - Does: opens "Download card pictures?" with "Download", "Remove" (error colour, then asks again) and "Cancel" (`:1021-1078`).
  - Reacts to: while downloading, or with no cards, a tap does nothing.
- On the Regions page:
  - Opening it refreshes the pack index (`:84`). Offline with no index, it says so; there is no retry button.
  - **"Update all (size)"**: downloads every changed pack (`:106-109`).
  - A region with an update says "2.1 → 2.2" when the pack list gives its version and the phone knows its own, else "Update available" (0.8.5, #394, `CatalogueRegions.versionChange`).
  - **"Offline map (size)"** checkbox: starts unticked on a metered network (`:121`, `:143`).
  - **"Download (size)"**: downloads at once, with no confirm (`:146-152`).
  - **"Download the rest"** / **"Add map"**: download what is missing (`:164-181`).
  - **"Remove"**: asks "Remove <prefecture>?"; finds, photos and edits stay. Its buttons are not in the error colour (`:182`, `:194-202`).
  - Every download button is disabled while any download runs.
  - Tablet: behind the page, a map of Japan with the downloaded prefectures shaded. It is not interactive (`:41-67`).
- **"Load catalogue (CSV)"** (Installed page): file picker, then a snackbar with the result (`MoreScreen.kt:1091-1093`).

### Help and about
- **"Send feedback"**: opens a sheet (`Feedback.kt:107-160`)
  - Contents: a text field, "Add screenshots" (tap a thumbnail to remove it), "Include the app log" and "Send by email".
  - Reacts to:
    - Swipe, a tap outside or Back with changes asks "Discard changes?".
    - The keyboard keeps "Send by email" in view.
    - Rotation loses the sheet, and its text (`MoreScreen.kt:710`).
- **"What's new"**: phone, a dialog; tablet, a page inside Settings (`:1099-1101`).
- **"Changelog"**: opens the page (`:1102`).
  - "Open GitHub" fails silently if no app can open it (`ChangelogPage.kt:74`).
  - Each release header folds or unfolds; the newest three start open (`:96`).
- **"Shortcuts"**: a read-only list of the bar's holds and the launcher shortcuts (`:1105`, `:1163-1174`).
- **"Take the tour again"**: starts the tour and closes Settings (`:1107`).
- **"Show tips again"**: resets the tips and shows "Tips will show again." (`:1110-1112`).
- **"Check for updates"**: once a day, from GitHub. On for a fresh install, off after an update from an older version (`:1115-1118`, `UpdateCheck.kt:80-90`). The same switch runs the daily region pack check (0.8.5, #394, `data/PackUpdateCheck.kt`); off, it never asks.
- **"Logs"** (`:1120`) / **"About"** (`:1121`): open their pages.
- About page:
  - **Version line**: copies the version and shows "Version copied" (`AboutPages.kt:131`).
  - **Credit rows**: open links. If no app can open a link, it is copied and a toast says so (`:104-113`, `:145`, `:153`).
  - **"Developer mode"**: switches the detailed log in release builds (`MoreScreen.kt:1136-1154`).
- Status: As built, to confirm.

---

## Backup / restore
Covered under Data & backup above.
- Manual jobs run app-wide. Their results arrive as snackbars even after Settings has closed (`App.kt:286`).
- Weekly backup posts no notification at all; its result shows only on the Settings rows (`AutoBackup.kt:429-440`).

## Regions
Covered under Catalogue above. During onboarding, region choice happens in Nearby's sheet (see Tips, tour, What's new and onboarding).

## Alerts and notifications (`alerts/AlertNotifier.kt`, `alerts/AlertReceiver.kt`, `App.kt:251-274`)
- **Alert** (item name, "type · distance")
  - A tap opens the item.
  - **"Collect"** logs the find from the notification, even on the lock screen. It is replaced by "Collected <name>" with "Undo" for 30 seconds (`:87-120`, `:151-171`).
  - **"Dismiss"** clears it.
- **New-photo hint**: "Attach" adds the photo to the item. "Pick another", or a tap on the body, opens Share with the photo (`:126-148`).
- **After-collect suggestion**: "Take photo" (or a tap) opens the camera for a place photo. "Not now" closes it. It goes by itself after an hour (`:180-202`).
- **Trip notification**: a tap opens the app; "Stop" ends Trip.
- **"Get off at …"**: a tap opens the station (`:232-263`).
- **Update notification** "Meguri X is available" / "Tap to update.": opens the release page in the browser (`:207-221`).
- **Region pack update notification** (0.8.5, #394) "Catalogue updates: Saitama, Tokyo" / "Tap to update them in Catalogue.": opens Settings › Catalogue, also when Settings is already open. Told once per pack list (`notifyPackUpdates`, `data/PackUpdateCheck.kt`).
- **Job notification**: progress after 3 seconds, then the result. A tap opens the app (`DataJobs.kt:91-134`).
- Haptic: the system's own notification sound and vibration; the app adds nothing.
- Status: As built, to confirm.

## Tips, tour, What's new and onboarding
- **Tip bubble "Got it"**
  - Does: closes the tip and marks it seen for good. A tap outside, Back, or leaving the page does the same (`Tips.kt:352-366`).
  - Reacts to: shows only after its control has been still on screen for 350 ms. It waits while another tip, What's new, the + card, the tour, a dialog or a menu is up (`:292-344`, `App.kt:179`).
- **"Take a quick tour?"**: "Start tour" or "Skip tour". Back or a tap outside counts as Skip (`Tour.kt:217-228`). Not offered while What's new is up (`App.kt:554`).
- **Tour step**: dots, "Skip tour", "Back", "Next" / "Done"
  - Does: each step opens its own screen (`App.kt:555-569`, `Tour.kt:297-386`).
  - Reacts to:
    - The dim takes every other touch.
    - System Back does the tour's "Back"; on the first step it ends the tour as "Skip tour" does (#288, `TourFlow.onBack`). It is registered at the overlay priority (`OverlayBack.kt`), so it comes before the page underneath, which used to get Back while the tour kept running.
    - The tour survives rotation.
- **What's new** (after an update, never on a fresh install)
  - Phone: a dialog with the three latest version chips, "More" and "Close". Back or a tap outside closes it (`WhatsNew.kt:335-380`, `App.kt:176`).
  - Tablet: a draggable sheet where Nearby's sits. The back arrow, Back, or going to any other page closes it and marks it seen (`WidePages.kt:292-308`, `App.kt:513-521`).
  - "More" opens Settings › Changelog.
- **Onboarding** (in Nearby's sheet, while there is no catalogue)
  - **"I'm starting fresh"** / **"I already have some"** / **"I have a Meguri backup"** (`Onboarding.kt:134-147`). Owner rule (2026-12-02): a backup is offered in the onboarding in place of a catalogue file; it restores as Settings' Restore does and the app restarts on the collection.
  - **"Next"** asks for location (and notifications), then moves on whatever the answer (`:151-160`).
  - **Region rows**, **"Select all of Japan"**, **"Offline map"** (ticked by default, whatever the network), **"Load N regions"** (`:180-214`).
  - After loading, "Add manually" opens Bulk add (0.8.5).
  - Back: Permissions or Regions go back to Start (`NearbyScreen.kt`, the onboarding's BackHandler).
  - Rotation resets the onboarding to Start (`remember`, `Onboarding.kt`).
- Status: As built, to confirm.

---

## Open questions
Answered 2026-12-02 and built in c514d4d (not yet built into an APK):
- Nearby second tap fills the screen with the sheet; Search stays on + › Search, the hold menu and the search bar.
- Nearby during a search closes it and brings the sheet back; the typed text is cleared, as Back does (owner: "clear as we have currently").
- Holds act from any page.

Still open:
1. **Nearby second tap, TalkBack and Shortcuts.** The hold menu still offers "Search" and "Expand list", and Settings › Shortcuts still describes the old second tap (`MoreScreen.kt:1163-1174`). Reword Shortcuts to match?
2. **What "stow" looks like.** Phone: search drops the sheet to nothing, not to its handle. Tablet upright: the sheet goes to full for the results (owner, 2026-12-01) and the tiles slide into the bar. Should both stow to the handle instead?
3. **Tablet sideways.** Search leaves the sheet as it is, with the results at its top. Fine, or stow there too?
4. **"Every tap" scope for the tick.** Does it cover list rows, menus, switches, segmented buttons, map pins and dialog buttons, or only buttons and tiles? Today most of these are silent.
5. **Collect haptic.** Should collecting have its own firmer confirm, distinct from both tap and hold, and be the same on every surface? Today it is confirm on two surfaces, a tick from the fan, and nothing on the others. Below Android 11, confirm and hold are the same buzz today.
6. **Double buzz on holds.** Do holds on the bar and island buzz twice (Compose's built-in long-press haptic plus the app's own)? Check on the Poco and the Tab S9.
7. **Fan hover tick.** Is `TextHandleMove`, as the finger slides over fan buttons, an accepted third haptic, or should it follow the tap rule?
8. **Page sheets after background.** On a tablet, a stowed page sheet comes back to full when the app returns from the background (`WidePages.kt:109-118`). Intended?
9. **Rotation losing work.** These close on a turn of the phone: a scan in progress, Edit photo, the feedback sheet, the server dialog, the onboarding, and the merge. Which of these should survive a turn?
10. **Discard questions.** These close without asking while their siblings ask: Edit details' "Cancel", the server dialog's "Cancel", the Custom type dialog, "Already went", merge "Pick what to keep", and the photo dialog's tap outside. Should all of them ask?
11. **Dead marking mode in My book.** Marking mode (`BookScreen.kt:143`, `:219-302`) can no longer be reached. Remove it, or bring it back?
12. **Trip's back stack.** Trip from My book's ⋮ stacks on My book; Trip from the + card stacks on Nearby (`MenuButton.kt:43` vs `App.kt:508`). Which should Back return to?
13. **Trip's "Stop trip" state.** The Trip page can still show "Stop trip" after the notification's Stop or the end of the day (`TripScreen.kt:118-120`). Should it re-read the state on resume?
14. **Timeline vs Trip report.** A Timeline day made only of Bulk add or "Already went" finds opens Trip report on a different day (`TripReportScreen.kt:124`, `Timeline.kt:109`). Intended?
15. ~~**Backup texts.**~~ Answered (owner, 2026-12-31; #363): both. The behaviour: the weekly backup now posts a notice when it fails or loses its folder (once per failing spell), and a reminder comes after 14 days without a backup; both on Backups, opening Data & Backup. The words: the failure line is now "The last weekly backup failed. Choose where to save it again." (no "Tap"), so it fits the notice and the row; the row's tap still opens the Weekly backup page, where Where is.

