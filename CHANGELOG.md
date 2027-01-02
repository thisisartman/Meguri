# Changelog

All notable changes to Meguri are listed here, newest first. Versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Each pull request adds its own lines under [Unreleased]; at release they become the version's list. The release page tells the story of each version, then lists everything in it.

## [Unreleased]

### New
- Background downloads: a switch under Check for updates. With it on, "Download" in the new-version notification downloads the update with Meguri closed, with its progress in a notification, and "Install" takes the place of Download when it is ready, in the notification and on the update page. Region downloads and card pictures keep going the same way. With it off, the notification opens the update page and the download runs there, as before. Turning it on asks Android for notifications (Android 13 and up); without them the switch still works and the progress shows in Meguri
- Install automatically: the last switch under Check for updates. With it on, an update installs as soon as it is downloaded and checked, with no Install tap, on Android 12 and up, whichever app first installed Meguri; Android asks once to allow Meguri to install apps, and Android 10 and 11 always ask to confirm. Afterwards "Meguri updated to 0.8.6" says so. The first time a download finishes, Meguri asks once: "Not now" or "Install automatically"
- Downloads on mobile data: tapping Download for an update or a region on mobile data asks first, with the size: "Download" or "Wait for Wi-Fi", which starts it by itself on Wi-Fi. The region rows say "Waiting for Wi-Fi"
- A download that fails says so with "Retry", in the notification and on the update page, and on the region's row. Cancel and Retry continue an update download from where it stopped
- Two new categories: Place cards, for mountain, ropeway and similar cards such as the Hakkaisan Ropeway's, and Ferry stamps. Add them by hand from Add; they are in My Book under Cards and Stamps
- Every card, built-in or one of your own in Cards, has a "Back" photo square after the card's own, for the back of the card
- Edit Details: "Where in the building", one or two short lines on where the stamp or card is inside the place
- A thing's hours show the week, Monday to Sunday, under "Open now": closed days faint and struck through, today in bold
- One page for every place and collectible. At the top, the picture beside a box of key facts (a wide picture goes across the top instead): the name, the day collected, the lines or the card's series, the city and prefecture, a goshuin's price, and icons for the kind of place and each kind to collect there, with how many are collected and still to collect. Under it the tabs Info, the place's collectibles ("Stamps and Ekitags" on a station) and Photos; every page opens on Info. A bar stays at the bottom: Call, Report and Collect before collecting; Share, Add photo and Report after
- A stamp, an Ekitag or a card opened by itself, from a list, a search, a pin, the Timeline, an alert or Add photos, opens its own page with Info and Photos. Back returns to where you were
- "Show on the map" in a page's top bar opens the map with that pin picked
- Info on a page: a station's lines as labels in their colours, each opening its line page; "Open" with the week and a Call button with the number; "Way there" (on a card "Hand-out place") with when you last confirmed it, the address opening Google Maps, and Directions; "Ask at" with where in the building (or "(to add)") and one Japanese sentence to show the staff, with Copy and Show full screen
- A goshuin's Info shows its listed price, or "Unknown" with "Add price"; Edit Details has "Listed price" for a goshuin
- The collectibles tab of every place is one grid of squares, with the kinds there as filters above it and how many of each are collected and still to collect. Tap a kind to see only those; the cross shows all again
- Every photo shows its label on a strip at its foot. Tap the strip to change it: pick one of the labels for that kind of place (Station stamp, Ekitag, Station photo and Sign at a station; Card, Back, Manhole cover and Location for a card), one you typed before, or type a new one. A photo opens full screen with a tap
- Bulk add: + › Add › "Bulk add" ticks what you already have from the whole catalogue, a group per page, with a search for stations, cards and places. "Collected: Today" sets one day for the whole batch (no future days), and "Add N" adds them, with Undo. The welcome screen's "Add manually" opens it too
- My Book: two squares under the totals. My Map shows your finds on a small map and opens the full map; Timeline shows the latest day, its count and a few of its finds, and opens the Timeline
- When the weekly backup fails, or can no longer reach its folder or file, a notification titled "Weekly backup" says so in one sentence: "Failed: choose a new folder.", or the server's own line. It comes once until a backup works again, and a backup that works takes it away
- After 14 days without a backup, a notification reminds you: "No backup for 14 days" (or "No backup yet"), "Back up now, or turn on Weekly backup." At most once every 14 days, never while the weekly backup is working, and only once you have collected something
- Both follow the "Backups" switch in Settings › Notifications, and open Data & Backup on a tap. The reminder is quiet, on the Backups channel; the failure sounds once, on its own channel "Failed backups"
- Nearby alerts stack under one notification, "3 places nearby" (「近くに3か所」), once there are two or more; a tap on it opens Nearby. Get off, "You are at …" after two minutes at a station, Travelling Alerts and the backup notifications stay on their own
- Region updates found by themselves: once a day, while "Automatically check for updates" is on, Meguri checks the region downloads and, when a region on your phone has a newer one, a notification names it ("Catalogue updates: Saitama, Tokyo"). Tap it for Settings › Catalogue and "Update all". It asks only the site the region downloads come from, never with the switch off, and tells about each update once (#394)
- Catalogue: a region with an update shows its version and the new one, such as "2.1 → 2.2", once the region downloads carry versions; until then it says "Update available" as before. Major means new kinds of place, minor new places, patch fixes (#394)
- Ekitag at Higashi-Hanno, Hanno and Kawagoe in Saitama, so they can be collected
- Ekitag at every Saitama, Tokyo and Gunma station that jeki's announcements name and Meguri has: 218 stations in Saitama, 335 in Tokyo and 8 in Gunma, from JR East, Tokyo Metro, Seibu, Tobu, Keio, Odakyu, Tokyu, Keisei, the Chichibu Railway, the New Shuttle, the Saitama Railway, the Rinkai Line, the Yurikamome and the Tokyo and Tama monorails. Where two operators each have a tag at a station, such as Ikebukuro with four, each is an Ekitag of its own, with its own square on the station page. Niigata gains 24 Echigo Tokimeki and Hokuetsu Express tags
- Custom spots: when a region download or update brings a place whose name is like one of your custom spots, such as Hannō Station for a spot you named Hanno, Meguri asks "Same place?" with Merge and Skip, under that region on Regions, on the custom spot's page and in Unclassified finds. Merge puts the spot's finds, with their days, photos and notes, on the catalogue's place and removes the spot. Skip keeps both, and Meguri does not ask about that pair again; the custom spot's page menu still offers Merge. Unclassified finds uses Merge and Skip for a station of your own too, in place of Link and Keep apart. Names match with or without long vowels, in kana or romaji, and with or without Station or 駅, and only a place of the same Type, near the spot where both have a position. Before, a custom spot stayed apart, although the custom spot sheet said it would move into the list

### Improved
- Add photos: any photo with no match in your regions can be added as a custom spot, camera photos too; before, only screenshots could. The custom spot sheet has Card among its Types, and what the place is starts from the Type, such as Shrine or temple for a goshuin
- Back on a page's Photos tab or its collectibles tab goes to Info first; on Info, Back leaves the page as before. A sheet, a dialog or a full-screen photo open over the page still closes first, and the same goes for a page in a tablet's sheet
- A station page shows on each line whether there is something to collect there for that line: a stamp icon for a station stamp, a phone icon for an Ekitag. Lines with neither move to "Hidden lines" in the page menu, where each still opens its line page. Hold a line (or tap the icon beside it in Hidden lines) to set "Here" or "Not here" for the stamp and the Ekitag when the catalogue is wrong or says nothing; "Use the catalogue" takes your mark away. Your marks are kept for each station and line, and go in backups
- A station page with many lines, such as Ueno with 10, shows 4 of them and a "+6 more" button; tap it for all of them, and "Show less" folds them again. JR's lines come first where JR stops, or those of the station's main operator. Stations with 4 lines or fewer look as before
- A station's photos and a collectible's second photos are on the Photos tab, not under the squares
- Report availability, Suggest a correction and Add something here open a short form in Meguri instead of a GitHub page: pick what is wrong (for availability also when: now, until a day, or from one day to another), add a note if you like, and your mail app opens with the report ready to send. A station tile's "Tell the catalogue" opens the same form. Nothing is sent until you press Send in your mail app, and no GitHub account is needed. The email's subject starts with [Meguri feedback], as Send feedback's does
- Line labels in the catalogue that comes with the app now have their official colours: 99 of its 107 lines, among them the Yamanote Line, the Tokyo Metro and Toei lines, the Tokyu, Keio and Odakyu lines, and the Niigata JR lines such as the Joetsu Line in sky blue and the Echigo Line in green. The colours come from OpenStreetMap, and from Japanese Wikipedia where OpenStreetMap has none or more than one. A line with no stated colour, or where the sources disagree, stays grey: the Hokuhoku Line, the Hokuriku Shinkansen, the Oito Line, the Keisei Oshiage Line, the Tobu Nikko Line, the Chichibu Main Line and the two cable cars. Phones that use region packs get the colours when the packs are next updated
- Backups carry the fields the new item pages need: where in the building, a hand-out status, the official hand-out text, a listed price, a photo's own label, a line's colour, a card's details and your stamp and Ekitag marks on a station's lines. Older backups still restore and add as before, with these empty
- Add page: "From your photos" and "Bulk add" sit side by side at the top, the same size
- My Map: the full map of your finds is called My Map (was "Where you collected")
- Catalogue: while card pictures aren't on the phone, a banner at the top offers to download them, asking first with how many and about how big. It was on the Rapid check page
- My Book: Rapid check is gone (Bulk add replaces it), and the Timeline row is now the Timeline square
- App guide updated for Bulk add, My Map and the Timeline square
- A tap on a backup, restore, Add from a backup or photo file notification opens Data & Backup instead of Nearby
- The update notification no longer says "Tap to update.": its "Update" button says it
- The Alerts channel says "near", as Settings does; the Backups channel and its switch in Settings say the same short line, naming Add from a backup and reminders
- The weekly backup's failure line says "Choose where to save it again." instead of "Tap to choose where again."
- In Japanese the get-off alert says 「浦佐駅で降りる」, as the Trip page does, instead of 「浦佐駅で降車」
- Regions: a region with no offline map, such as Gunma, no longer promises "the map" in its note (#324)
- Help & About: What's new says "Changes in 0.8.5" instead of the build's name; Logs reads "For bug reports" and Show tips again "Each tip once more" (#324)
- About: Map and data sources reads "Map, cards, stations, dams" instead of every source over three lines; Third-party licences reads "9 libraries" (#324)
- Map and data sources and the other credit lists: each source's linked name opens its site, without its address printed again under it, and the page's line no longer explains how to tap (#324)
- Data & Backup, Help & About and About: a row that opens a page ends in a chevron, as Settings' rows do (#324)
- Settings: Alerts' line fits on one line, "Type, distance, frequency, bedtime" (#324)
- Appearance: "Label view buttons" (was "Show names on the switch", which read like the toggle beside it), and the Wallpaper colours line is one short line (#324)
- Trip: Trip report's icon is a bar chart in the style of Clear and Share, not a filled square (#324)
- Backups and custom categories count "collectibles", not "items" (#324)
- Catalogue: "On this phone" has no full stop, like the app's other labels (#324)
- My Book: Ekitag is in Stamps, as the digital stamp it is; the Digital group is gone. Ekitag keeps its own row and count ("38 of 259") with a small phone mark, in My Book and in Settings › Your Categories, and Stamps' count includes it. A category of your own made in Digital moves to Stamps with everything in it

### Fixed
- Removing a region in Settings › Regions could close Meguri on a phone with several regions. The region's places now go in one step, and the lists on screen read the places as before or after, never halfway
- Region download and update notifications name a region as the Regions page does: "Kyoto", not "Kyōto"
- "Open now" and the week read many more hours texts: closed days after 「ただし」 (「ただし、年末年始はお休みです」), dotted day lists (「土・日・祝日を含む」), the 2nd and 4th Monday with the day after a holiday, 「祝日の翌日」, labelled weekday and holiday hours, lunch breaks, the last entry and 24-hour machines; a weekday closed "except holidays" (「月曜（祝日を除く）」) is now open on a holiday Monday. Hours with a part Meguri can't be sure of still show as written, with Call
- Remove on a collectible's or a place's page closes the page, back to where it was opened. Before, the page stayed open showing the removed thing as collected
- Back on a place or collectible page never closes Meguri: a page with nothing under it, such as a new collectible's page, goes to Nearby
- New collectible: the name fields show how many of their 80 letters are used once you are close to the limit; before, typing just stopped
- Back during the tour closed the page under it, or left Meguri, while the tour kept going. Back now goes one step back in the tour, and on the first step ends it, as "Skip tour" does
- Back while a tile's Collect fan is open closes the fan first, without collecting
- Hours that say to check the open days with the place or the shop's page (「営業日は施設に確認」), such as Niigata City's card at 15-100-A001, showed no "Open now" or "Closed today". They now do, with "dates may vary"; hours Meguri can't read still show as written, with Call
- A report's email subject names a station once: "浦佐駅", not "浦佐駅 浦佐駅" when its place has the same name; the town stands in when known
- Get off, the two-minute station alert and Meguri's other single notifications each keep a card of their own. Android had bundled them into one collapsed "Meguri" card that showed only Get off, with the station alert hidden inside it. Only Nearby alerts share a stack
- Turning the weekly backup off takes its failure notification away
- The Weekly backup page's "Where" row is "Backup location", and a folder that can no longer be found says "Folder not found" instead of "Folder, ?"
- Map: things a few metres apart, such as Kawagoe Station's stamp and the manhole card at its tourist office, sit side by side around their spot, and groups open into single pins from one zoom level earlier. At close zoom, tapping a group whose things all share one spot shows them around it, without zooming; a tap on the map or zooming out puts them back in their group
- Map: the blue dot showing where you are is drawn above every pin and group, so it is never hidden. Its soft halo stays under the pins
- Every station stamp and Ekitag names its city, town or Tokyo ward: 875 stations had none, Hanno and Hon-Kawagoe among them, so searching a city found its other stations but not these
- Add photos: a name typed in a photo's "Search your regions" with no result is offered as a custom spot, "No match for “Takedera”" with "Add as a custom spot", of the Type picked in the sheet. Done with such a name adds it the same way; before, Done did nothing with it
- Add photos knows the Ekitag app's "stamp acquired" screen by its スタンプ獲得 line and files it as an Ekitag of the station named above it, on the day printed under it. The name is matched exactly, never a close or nearby station: a Higashi-Hanno screen was taken for Minami-Senju. Where a station has an Ekitag per company, the one the stamp names (JR東日本) is taken, else it asks "Which railway's Ekitag?". A station with no Ekitag in the catalogue yet says so and offers its stamps, and one the catalogue lacks says "Not in the catalogue yet" and guesses nothing. Such a screen is no longer marked Already added because it looks like another station's screen
- A station's stamp and its Ekitag are no longer swapped when you add photos. A screenshot is never filed as the station's stamp, and a stamp photo picked for an Ekitag goes on the station's stamp. Where a station has an Ekitag per company and the screenshot names none, Add photos asks "Which railway's Ekitag?" instead of taking the first. A screenshot picked for a station with no Ekitag in the catalogue yet becomes an Ekitag of your own at that station, not a photo on its stamp. Choosing a screenshot on a station stamp's tile does the same
- A manhole cover photo no longer collects its card. Added to a card you have not collected (Add photos, Scan, a share, or the card's Manhole cover square), it is saved as a find of its own, "Manhole cover photographed", and shows in the card's Manhole cover square, while the card stays to get until you add the card itself or tap Collect. In Add photos such a row is under Adds photos as "Manhole cover photographed". A cover photo is never offered or filed as a station's stamp
- A gallery photo chosen again on a collectible's page is no longer added a second time. When the picture is already on that thing or another one at the same place, nothing is added and "Already added to …" says so
- Add photos: two copies of one picture in the same batch, picked for the same thing, are added once. The second copy shows under "Already added", with "Add anyway" in its sheet
- Add photos: Tokamachi's Ekitag "stamp acquired" screen naming JR East goes on JR East's Ekitag; before, it asked "Which railway's Ekitag?"
- My book: categories of your own made at the same moment, such as two lists in one place list file, each have their own tile and page; before, they were shown as one
- Loading a catalogue: a row that reuses the key of something you have collected, but names another kind, is left out, and the message after loading says how many rows were left out. Before, it changed that thing's kind (a collected station stamp became a goshuin)
- A manhole cover photo in which part of a card's frame shows stays a cover photo. Before, it went in the card's square and collected the card; only a photo with the whole card in it does that now. A cover shared with no type to a card you have not collected is read as a cover too, so it no longer collects the card
- At a station with a stamp and an Ekitag for each company, such as Tokamachi, each company's stamp shows its own company's Ekitag on the station page and on Nearby, and the other tag is no longer hidden
- A screenshot shared to a station's stamp, or chosen on New collectible for a new station stamp, goes on the station's Ekitag (a new Ekitag of your own there when it has none), as from the stamp's own tile. Other shared photos stay on the stamp
- Notebook: the same stamp picture saved twice is added once
- The card's own photo chosen on a card's page after you photographed its cover on the same visit joins that "Manhole cover photographed" find and collects the card, as in Add photos; before, it made a second find a few minutes later
- Add photos: a photo added while Meguri is closed or stopped no longer leaves the thing collected without its photo. The photo is copied first, and the find and its photo are saved together, so either both are there or nothing is added
- Add photos: a photo is only marked Already added when it is of the same thing. A stamp read as 八色駅 is no longer Already added to Kawagoe Station because it looks like Kawagoe's stamp, and an Ekitag screen of another day is a new visit, not Already added. Two screens of one station from two days in one batch are both added
- Add photos: a row that makes visits on two days names both, "New visits, 20 and 21 Dec 2026" (「新しい訪問、2026年12月20日・21日」); before, it named only the first day
- Add photos: a Type you pick in a photo's sheet is kept, even when the picture looks like another kind. The row then says what it looks like, such as "Looks like an Ekitag screen", with Switch to change to that kind
- Add photos: the Collected date picker opens on the photo's day, or today. Before, in the early morning in Japan it opened on the day before
- Add photos: "No date on the tag" shows only for an Ekitag; a stamp or a cover photo with no date has no line under Collected
- Add photos: the name of a spot of your own shows how many of its 80 letters are used once you are close to the limit
- Add photos: manhole cards with red or yellow frames are read as cards, no longer as manhole covers. A card is known by its white border and its printed code or cover position, whatever its frame colour, and a card whose whole code is read is never filed as a cover. When only part of the code is read, such as 298-A001, the town printed on the card picks the card, or its cards are offered. A card of a region not on the phone says what was read instead of "No name read": "02-398-B002" with "Aomori card" and the region's Download button, or "Aomori card. Aomori isn't in Meguri yet" when there is no region to download
- Add photos: a blurry card photo whose cover position is read with its degree, minute or second marks misread is a card, no longer a manhole cover. A cover photo with no card in it stays a cover
- Add photos: a card picked by part of its code shows what was read, its town and the part of the code, in its sheet, and the sheet no longer says "No name found" beside a match
- Add photos: a find removed from its page after Add is no longer listed under Added when you go back
- Sharing more photos while an Add photos list was open left the old list behind the new one, and Done then showed an empty page. A new share now replaces the open list.
- A double tap on Done, or a second Back while a page was closing, could close the screen under it too and leave an empty page that Back could not leave. Back from Add photos, a place page or New item now closes only that screen, and never the last one.
- A photo chosen from the gallery takes its date from the time the camera wrote in it, as its find does. Before, many photos took the file's date instead, so a station's square could show the day the photo was copied to the phone, such as 2 Jan for a find of 20 Dec
- Add photos: a photo of many small round shapes, such as leaves, is no longer taken for a manhole cover, and no longer says "Looks like a manhole cover" under the type you picked. A cover is known by its round rim

### Changed
- Map: things to collect show as rounded tiles, like the tiles in My Book. Collected is a tile filled in its category colour; not collected is a dark tile with a dashed edge in that colour (white in the light theme), so the two differ by more than colour. Pictures from street level are tiles too, with a check tag when collected
- Map: a group is a dark pill with its count in gold and dots in the colours of up to three kinds it holds, so you can see what is in it before you tap
- Map: the blue dot showing where you are is larger, with a white edge and a soft shadow, and its halo is wider
- Map: things on one spot spread wider, so each sits at least 48 dp from its neighbour and is easier to tap
- Map: railway lines are a thin grey line, dashed only in tunnels, in place of the heavy black dashed line

### Known limits
- A backup made by this version and restored in an older version counts each "Manhole cover photographed" find as collected, so the card shows as collected there. The older version restores the backup's database as it is and counts every find. Restoring in this version or a newer one counts them correctly

## [0.8.4] - 2026-12-27

### New
- My Book: "Unclassified finds", a row with a count while finds wait for a choice. Its page lists each station whose old finds need a line (tap one for the "Which line is each?" choice) and each spot of your own that matches a catalogue station, with Link and Keep apart on the row. Nothing pops up at start any more, and the row goes once the list is empty
- Search on Nearby finds every city, town, village and Tokyo ward in Japan and every prefecture, offline, also those with nothing to collect yet: "Tokamachi", "Setagaya", 檜原村. From the app's own list of about 1,700 places (Wikidata)
- My Book: Your Categories shows four groups, Stamps, Cards, Digital and Your own, each with a ring, what you collected of the catalogue ("9 of 375") and how many categories. A group opens its own page with its categories, empty ones too, and Add category for that group. Spots are in Your own, its first row, not a tile of their own
- Search on Nearby: places come first. Prefectures, cities and stations from the catalogue on your phone, in English or Japanese, each with a pin. Tap one and the map moves there, and the tiles follow it; no connection needed
- Eight more manhole cards: seven from series 30 (Nagaoka, Sanjo and Sado in Niigata, Minato and Machida in Tokyo, Chichibu and Kasukabe in Saitama) and the UR card in Tokyo. Minato's card is handed out from 26 December 2026 and Kasukabe's from 17 January 2027
- Every railway line in Niigata, with all its stations: Tokamachi, the Iiyama and Hokuhoku lines, the Hakushin, Uetsu, Ban'etsu West, Tadami, Oito and Yonesaka lines, both Echigo Tokimeki lines, the Hokuriku Shinkansen and the Shin'etsu Line from Naoetsu. That is 122 more stations, 20 more of them with Ekitag. Trip changes trains wherever these lines meet, and "Local lines" leaves out the Hokuriku Shinkansen too
- Every railway line in Tokyo: the nine Tokyo Metro lines, the four Toei subway lines, the Arakawa tram and the Nippori-Toneri Liner, the Tokyu, Keio, Odakyu, Seibu, Tobu, Keisei, Keikyu and Hokuso lines, the Tokyo and Tama monorails, the Yurikamome, the Rinkai Line, the Tsukuba Express, the Takao and Mitake cable cars, the Tokaido and Tohoku Shinkansen, and the Yokosuka Line. Lines that run on into Saitama keep their Saitama stations, so Asaka to Ikebukuro on the Tobu Tojo Line now plans (#322). That is 586 more stations. Trip changes trains wherever two lines share a station, and "Local lines" leaves out the Tohoku and Tokaido Shinkansen too
- Every railway line in Saitama: the Chichibu Railway from Hanyu to Mitsumineguchi, the Seibu Chichibu and Sayama lines, the Tobu Urban Park, Nikko and Ogose lines, and the New Shuttle from Omiya to Uchijuku. That is 74 more stations, 229 in Saitama in all. Trip changes trains where these lines meet the others, for example at Kumagaya, Yorii, Hanyu, Ogose, Agano and Omiya
- Station page: an empty tile's menu has "Collected on…", to collect a stamp or Ekitag on an earlier day, as the calendar beside Collect does
- Photos already in Meguri are cut the way new ones are, once after the update and after a restore, in the background: cards found, cut flat, turned upright and made clear; stamps cut to their shape and boosted; goshuin cut to their page; covers cut to their circle. Only when Meguri is sure, never a photo you edited by hand, and the photo as it was stays as its original, so Reset in the editor brings it back
- A small mark in the corner of a photo shows when Boost image is on: on the photo squares, the station page's tiles, the photo dialog and the full-screen view
- Manhole covers photographed at a slant come out as circles: Meguri finds the cover's oval rim and stretches it back to round before cutting
- Oval stamps, such as the Matsudai Furusato Kaikan roadside station stamp, are cut as ovals. An oval on white paper stays an oval; on anything else it is a round thing seen at a slant and is made round
- A stamp page photographed at a slant, with all its edges in view, is flattened by its edges first, so a round stamp on it comes out round
- Add photos: a photo already in Meguri shows under "Already added" and is not added, also a copy saved again, sent through a chat app or made smaller. Its sheet says where it is, with "Add anyway" to add it all the same. A different photo of the same stamp is added as usual
- Photo editor: three buttons, Circle, Square and Free. Free puts handles on the shape you chose: on Square it moves each corner, on Circle it stretches the circle into an oval. Place the oval on the rim: a cover comes out as a circle, a stamp keeps its oval. A rare many-sided stamp is fitted inside a circle
- "Collected on…": a calendar beside Collect picks the day, for something collected before today (#361)

### Improved
- Catalogue: a region on the phone from an earlier version reads "Update available" with an Update button and its size, and the top button reads "Update all" when only updates are left; before, every region said "On this phone" under "Download all"
- Add photos is reworked. The photos are grouped by what will happen: Needs you, New and Adds photos, each name pinned while you scroll. New is only for things not collected yet and new custom spots; a photo of something you already have is always under Adds photos, "To the 22 Dec 2026 find" within 30 minutes of that find, else "New visit, 23 Dec 2026". Each row is the picture, the name, its kind marks and one plain line, such as "Stamp, 22 Dec 2026" or "New custom spot", and an Adds photos row whose item has a picture says "Cover photo stays". No more ticks: every photo in New and Adds photos is added, and Skip in a photo's sheet leaves one out. A photo that needs you is answered in its row with Yes, or Change or Name it, and Add counts the photos it adds
- Add photos: after Add the screen stays as "Added N photos" in the same groups. A row opens its page, Back returns to the list where you left it, and Done returns to where you started
- Add photos: the sheet for one photo uses plainer words. A line at the top says what will happen ("New find: Kurosu Ten Tokamachi", or "Tokamachi-shi C001: New visit, 23 Dec 2026" for something you have) and follows your answers, also for something picked by search, and Type shows icons. The sheet sits above the keyboard, so search results can be tapped while you type
- Add photos: a photo without a name, such as a stamp photo or a manhole cover, is offered the place it was taken at, from its own position ("Taken 30 m away"), or by its time: within 30 minutes of a find you already have or of a named photo in the batch, closest first ("Same visit as Kurosu Ten Tokamachi?"), under Needs you. A cover goes only by cards, a stamp never by cards. Positions stay on the phone
- Add photos: a manhole cover is never offered a station from its text. A photo of many colours is never taken for a stamp, and a cover with its city printed on it is offered that city's cards
- Add photos: a manhole cover taken within 30 minutes of a find of one card goes straight to Adds photos, "To the 22 Dec 2026 find", as a card's number does. A row that asks "Same visit as …?" no longer says "No name read" when text was read
- Add photos: an Ekitag screenshot taken on its tag's day keeps its time (09:44), not noon. With no time saved in the photo, the time in its file name or the clock at the top of its screen is used
- Add photos: in dev builds, Logs shows two short lines per photo, always in this order: what was made of it, with the type its sheet shows (a card photo says card), then the text read. Add photos writes no Share lines
- Add photos: a station name that is not on the phone says "Not in your regions yet", with the region's download or update when Meguri knows the region
- Add photos: a stamp photo is named from its text only when a name on the phone is printed on it in full. Part of a name, a close name or a misread is no longer offered: 道の駅スチン, a misread of Kurosu Ten's stamp, was offered Michi-no-Eki Chichibu. Such a photo is offered the place it was taken at, by its position or the batch's other photos, under Needs you, or says "No name read" with Name it
- Add photos: after Put back the note at the top keeps counting the photos still skipped ("Skipped 4 photos."); it went away after one Put back
- Trip: alerts use the trip's Distance from stops only once you tap Start trip; a plan not started keeps your usual alert distances
- Adding a card photo is quicker: Meguri looks for the card once, not twice
- A station on lines of different operators has a stamp for each operator and an Ekitag for each line, each its own tile on the station page with its line: Tokamachi has JR East's stamp and Ekitag for the Iiyama Line and Hokuetsu Express's for the Hokuhoku Line. Stamps you already collected stay collected, on the main operator's stamp
- Once after the update, and after a restore, finds made before are put right: a catch-up dated from its photo takes the photo's time; a station you added yourself that the catalogue has is offered for linking ("Link “Tokamachi Station” to 十日町駅?"); a find holding stamps or Ekitags from two visits becomes a find per visit; an Ekitag screenshot on a station stamp moves to the station's Ekitag at its own time. Where a station has several lines, which line each photo is waits in My Book's Unclassified finds
- Photos already in Meguri are looked at again with the new cover and stamp cuts, once after the update; photos you edited by hand stay as they are
- A stamp page that came out with a strong colour cast, such as sky blue, is still read as paper
- Region updates take away what the region no longer has: items you never touched and places on lines that left the file (#361)
- During a trip, alerts use the trip's "Distance from stops", except station stamps and Ekitag, which alert at the stops (#361)
- The shared trip text says the trip's distance in place of a fixed 2 km (#361)
- On mobile data, the region's offline map starts unticked and says "uses mobile data" (#361)
- Catalogue: while one region's card pictures download, the other regions say so under their greyed Download (#361)
- Settings and My Book do less work: Settings reads the items once for its counts, and My Book sorts once per change (#361)
- App guide brought up to date for 0.8.1 to 0.8.3, with how to take an Ekitag screenshot and the two-minute question at a station (#362)

### Fixed
- Station page: Your photos sits under the squares in its own space. Before, it was drawn on top of them, and tapping a square could open the Station photo choice. "Which line?" sits under a tile's name, no longer on top of it
- Add photos: a station stamp that shows its station's name without 駅, such as 十日町 on Tokamachi Station's stamp, is offered that station under Needs you. A name in a line (飯山線) or a prefecture (新潟県) is not taken for a station
- Add photos: Meguri keeps turning a stamp photo until it reads a name it can place, so a misread name no longer stops the reading early
- Add photos: the reason beside each match agrees with where the photo sits. A card found by its number says "Card number matches"; "Read from the photo" shows the name found, not "No name found"
- Dev app: the log records what Meguri read off each photo shared into Meguri, to help check why a photo found nothing. Add photos writes its own lines, last in the batch, so Logs opens on them
- Add photos: the note after Skip counts the photos skipped ("Skipped 5 photos."); it said "Skipped 1 photo." after five skips
- Add photos: a roadside station's stamp is counted as a stamp with the roadside mark, never as a station stamp
- Station page: a tile's line name wraps to a second line instead of being cut ("Hokuhoku Li…" under Tokamachi's tiles)
- Add photos: each stamp photo gets offers of its own, from its own text, then where and when it was taken. A card is offered only for a card or cover photo, a roadside stamp gets roadside stations first, and Kurosu Ten is found from クロステン十日町. A stamp photo starts on Type Stamp. Before, three stamp photos all got the same three offers, a card among them, and started on Other
- Photo editor: turning Free off keeps the oval and only hides the handles; turning it on shows them on the same oval. Only switching between Circle and Square changes the shape. The straighten angle stays when you tap these
- Station page: only collectibles have squares at the top, so "2 of 3" matches the squares you see. A card's cover photo and the station photos sit apart under Your photos, small and unticked
- Trip: typing in the From or To station search no longer freezes the app. The search runs in the background a moment after you type and lists the first 200 stations
- My Book: the Unclassified finds row and the new totals show straight after a catalogue update or a restore, not only after opening the app again
- Search on Nearby: the first search after opening the app lists Places too; the place list is made in the background at start. Ekitag rows show their line, as stamp rows do
- Catalogue: a downloaded region reads "On this phone", with "No offline map" on a line of its own when it has no map; it read "Downloaded, no map". The size at the top counts the cards and stamps too, so it changes after an update instead of staying at 20 kB
- Photo editor: an oval stamp on a card, such as Matsudai's, opens in Circle with Free where it was cut, not on the card
- Photo editor: a round or oval stamp saved in Free by an earlier version opens in Circle with Free on the corners you saved. An edit saved with the Oval button of a test build opens the same way
- Search on Nearby: Ekitag rows show their line ("Iiyama Line"), also for Ekitags that came with the catalogue
- Search on Nearby: typing no longer stalls or loses letters. The search runs in the background a moment after you type
- Search on Nearby: a collectible you tap opens its own card over its place page; it opened only the place page
- Station page: anything else at the station, such as a roadside station, has a square of its own, and "2 of 3" counts the things it has squares for; Matsudai Station said "2 of 3" beside two squares
- Add photos: a roadside station's stamp (道の駅 on it, also misread, or a national road's number) is matched only against roadside stations, never a railway station; a name is never offered twice, and a stamp with nothing that fits says "No name found"
- Add photos: a card photo starts on Card, and its row counts it as a card, not a station stamp
- Add photos: photos added to something you already collected keep the picture it shows, and photos taken at another time that day are a find of their own at that time; photos taken within half an hour of a find still join it
- Add photos: a card in the photo, also one lying on its side in its box, is cut flat and turned upright before its code is read, and its thumbnail shows the card that way
- Add photos: a stamp whose name runs round its edge is cut to its shape and read again, turned in steps and with its edge unrolled flat; a stamp's name found in what was read is offered (Kurosu Ten, Matsudai)
- Add photos: a photo that looks like a manhole cover stays "Manhole cover" when you pick the card; it became "Card". The Type follows the picked item only when the photo's kind is not known
- Add photos: "Not an Ekitag screenshot" no longer shows on ordinary photos, only on one you marked as an Ekitag
- Unclassified finds: the link question names your spot, then the catalogue station in Japanese and English once each ("Link “Tokamachi Station” to 十日町駅 (Tokamachi Station)?"); it said the English name twice
- Add photos: an Ekitag read as 十日町駅 is only ever Tokamachi; it was offered as Muikamachi Station, a close match. A loose match goes under Needs you
- Add photos: a weak read such as "ミい駅" is no longer made a new spot by itself. Any read name becomes a spot only on your tap, and a name a kana slip away from a station on the phone (まつたい for まつだい) is offered as that station
- Search on Nearby: tapping a place such as Tokamachi moves the map; while the keyboard was closing the move could find no room and did nothing
- Timeline: each find opens its own item. The Matsudai roadside station, Tokamachi's card A001 and Matsudai Station's stamp, all at one spot, each opened the station page; now a Timeline row for the roadside station or the card opens its own card over the page
- Add photos: an Ekitag screenshot is filed as the station's Ekitag, also when its file does not look like a screenshot (the "スタンプ獲得" screen); it was added as a second station stamp
- Add photos: picking an item for a photo sets its Type to that item's own square (a roadside station's stamp, a station stamp, a card, a goshuin) unless you chose a Type; it stayed "Other" and landed uncut. The Type choices are those the picked item has
- Add photos: a stamp photo's station or roadside station name is read and shown, also from a name round the stamp's edge (the photo is read turned too), and offered against the names on the phone; a roadside station's stamp finds its roadside station
- Add photos and Search on Nearby: a station's stamps and Ekitags of different lines show their line, so Tokamachi's two of each read apart
- Nakano's manhole card (13-100-R101) now says it is no longer handed out: stock ran out (Nakano City, 30 October 2026)
- The Tokyo Metropolitan Government Building card (13-100-P101) is in series 29, not 28
- Timeline, Trip report and My book give the same count for a day. Trip report left out catch-ups and finds dated from a photo; now it counts every find of the day and lists catch-ups under "Caught up", and its photos are those of the finds it counts
- A find dated from its photo shows the time the photo was taken, not a day only
- A second stamp or Ekitag for a station, taken hours later or on another day, is a find of its own; before, it was added to the first find, so a day with two stamps counted one
- Station page: the stamp and both Ekitags at a station with two operators' lines are separate tiles; before, there was one stamp for both lines
- Trip: trains still change at a station where two operators' lines meet, such as the Iiyama and Hokuhoku lines at Tokamachi
- Station page: the first-time tip speaks of tiles, as the page shows them
- About and Privacy no longer name the document scanner: Scan uses the phone's own camera, and only the Japanese text reader runs through Google Play services
- Manhole cards: a card on a white desk, small in the photo, seen at a slant or lying on its side is now found, cut flat and turned upright, from a tile, Add photo or Scan; before, it came in uncut and opened in the editor
- Manhole cards: a card lying on its side in its translucent box, seen steeply or under the lid's glare, is now found, cut flat and turned upright; a stamp in a blue box the shape of a card is no longer cut as a card
- Station page: holding a tile opens its menu, as the arrow under it does; holding an empty tile did nothing
- Nearby search lists every match under the search bar, best first and then nearest, and the list scrolls; before, it stopped at the 8 nearest, so "Tokyo 23" searched from Niigata left out Tokyo 23-ku A001 and most of its series
- A photo keeps the kind its square or tile asked for, also when Android restarts Meguri under the camera or the picker (#361)
- The notebook and Scan close their text readers, also when you leave mid-read (#361)
- About: no second "Copied" on Android 13 and later (#361)
- The place page tour no longer mentions an address line (#361)
- App guide: "Collected on…", region updates, the trip distance and the mobile-data line (#371)

## [0.8.3] - 2026-12-14

### Highlights
- **Station page.** A big picture of the station at the top, chips to collect its stamp, Ekitag or goshuin in one tap, and your photos grouped by kind

  Every time I opened the station page, I would feel depressed. It just looked like a dead space. Well, not anymore! Now, it looks like a more lively dead space!

- **Share your route from Google Maps.** Share a train or driving route from Google Maps to Meguri, or plan one in Trip. A trip can be part train, part car (#218)

  Every time I wanted to plan a trip, I had to make it again by hand in Meguri, copying what I already had in Google Maps. Not anymore! Now, I can share a link to my train or road trip route, and Meguri fills your trip with the collectibles along the way.

- **Trip, roomier.** Pick how far from your stops counts, and Nearby shows what is near your stops while a trip runs
- **Welcome screen.** Two choices on a new phone: start fresh, or bring in the collection you already have

### Everything in this release
- Station page: the station's picture fills the top edge to edge and the page scrolls over it; the page behind takes the colour of the picture's bottom edge; the kind and the place are muted chips; no address line
- Station page: chips collect the station stamp, Ekitag or goshuin with a tap; hold opens the camera, or the sheet once there is a photo; an Ekitag uses the picker
- Station page: an Ekitag kept as the stamp's cover counts as the station's picture; Ekitag pictures already in the app are made again on their ink wash
- Driving trips: a Google Maps driving link shared to Meguri, or pasted in Trip, becomes a car part with its stops in order and the road route on the map; train and car parts in one trip; Continue by train and Continue by car add the next part (#218)
- Driving trips: a shared drive goes on after a planned trip; the same drive shared again replaces its part instead of coming twice; long drives load faster
- Trip: only the last station is ticked at first, the boarding station counts, Distance from stops (500 m to 5 km) is on the Trip page, and Nearby offers Near your stops or Show everything while a trip runs
- Trip: each part has its own block, drive stops are one per line, and each control says what it does; TalkBack reads each stop button once, a drive as its stops, and sections as headings
- Trip: the notification on a drive says "Next stop" and its alert "Stop at", in place of the train words "Get off"
- Welcome screen: "I'm starting fresh" or "I already have a collection", which asks how to bring it in (a Meguri backup, or add manually), with a link to import a backup
- Region Remove: the dialog says how many places you haven't collected go, and that a region that came with the app can be downloaded again
- Station names keep "Station" on tiles; a station stamp or Ekitag sheet leads with what it is, the station under it
- Titles of two words are capitalised and use "&" in place of "and" ("My Book", "Data & Backup")
- Status bar icon: the 駅 stamp, tilted slightly
- A share that starts Meguri matches the items it already has


## [0.8.2] - 2026-12-08

### Highlights
- Add many photos at once: Meguri reads them on the phone and shows a review before anything is added
- Catalogue, now inside Settings › Data & backup: one list of regions, Download all, and a queue you can cancel (#321)
- Your lists: import your own list of places from a template file (#326)
- Spots: say what one of your own places is, with its icon on the map
- Check for updates in Help and about, with a daily check and an update channel

### Everything in this release
- New collectible: "From your photos" reads many photos at once on the phone and shows them in a review before anything is added: Ready (sure matches), Ready, uncategorised (a station read off an Ekitag screenshot that isn't in your regions, added as a Spot of your own) and Check these (not ticked). Each photo can be changed, dated or skipped; finds are dated from the tag, else from the photo
- Spots: "What is this place?" chips (Station, City or town, Shrine or temple, Roadside station, Dam, Spot) set what one of your own places is, and its icon on the map and in lists (schema 10)
- Help and about: Check for updates, Last checked, Automatically check for updates (once a day) and Update channel (Stable or Pre-release), with a new-version sheet
- A photo picked from the gallery for something not yet collected makes the find on the day it was taken (from the photo, then the gallery's date taken) and at the place it was taken, never now or where you are; with no date it shows "Date unavailable" and an "Add date" button
- Backing out of the camera without a photo no longer collects the item
- Your Photos updates its count as photos are added, edited or removed
- The display picture no longer changes to the newest photo: until you choose one, the first photo of the item's main kind is shown (stamp, goshuin, Ekitag or card), a find with no date last
- A second photo of a kind sits right after that kind's square, not after the empty squares
- The place page's first tip mentions Cover only where there is a manhole card
- Settings › Catalogue is one list of regions: each region is a compact row with its counts, size and state (Downloaded, Downloaded, no map, Update available, Not downloaded, Waiting, Downloading), regions on this phone first. Tap one to see its parts, each with its own size and Download, Update or Remove: cards and stamps, the offline map and that prefecture's card pictures. It replaces the Regions, Installed catalogues and Card pictures rows; Load catalogue (CSV) is in the page's menu. Download all and Update all download one region at a time in a queue shown on the rows, and a waiting or downloading region can be cancelled. On mobile data the offline map still starts unticked (#321)
- Catalogue moved inside Settings › Data & backup, after Your Photos; Back returns to Data & backup
- Your lists: a place list you fill in from a template file is imported into Catalogue and its places appear like any other (#326)
- English dates read day first everywhere ("3 Apr 2026"), and parts of a line are joined with commas
- Settings pages on phones open at their top; Back after changing a photo's sheet asks before dropping the change
- Titled Ekitag pictures have no black corners; the tour's step 4 reads "Add" with the + icon; tips show the real button icons
- Goshuin and Museum stamps show a count in a filled circle, as they have no fixed total
- "Collected on": a calendar button beside Collect logs a find on a day you pick
- Fixes from the trial runs: a blank map at one place, a place's name shown twice, Nearby during a search, location switched off, the Get-off alert after a trip, and Rapid check counting "No stamp here" places
- Sharing a photo into Meguri while it was closed no longer offers things you already have as new Spots

## [0.8.1] - 2026-12-04

I was using my phone to look things up, but then I thought I should open it up on my tablet. On my tablet, the application just stretched across the screen. It did not look good at all. That's when I realized that Meguri needs to be optimized for tablet layouts. Additionally, it's very tough to use tablets with either one hand or both hands. So there is a special one-handed mode for people who are so busy that they can't even use their tablet with both hands.

If you are installing the application on a new device, whether or not you have a backup anywhere else, you can now import a backup on the onboarding screen to bring back all of your collection directly. The Nearby and My book navigation buttons, when you press and hold them, now give you the hold actions from any screen.

Also, fun fact, we now have a new icon, because the previous one made no sense. What is this random Japanese flag with a circle around it? It made no sense. Now you see a stamp with the Eki kanji on it. Is it very cliché and generic? Yes. Do I still like it because it's the icon that I made myself? Also yes.

Some improvements made in this version. The photo editing option is now a lot better. Places that you add are called Spots. You can add your own places if they're not available. The alert settings have been improved. The photo management system for all of the photos you have added has been streamlined. The trip mode now has a refined layout. Previously, when you edited a photo and went back into the photo editor, it reset to the original version. It did not remember the edits you had made. It was incredibly infuriating. Now it remembers them, like a normal application would.

### Highlights
- Tablets and foldables get their own layout: the map fills the screen and every page opens in a sheet beside the corner buttons
- One-handed mode for tablets (Settings › Appearance)
- A new icon: a stamp with 駅 on it
- Photo editor: Circle and Square reach the edge of a straightened photo, a new Auto-crop button, and Edit from the item's own picture

### Everything in this release
- Tablets: One-handed mode, a new switch in Settings › Appearance (off by default). It gathers +, Search, My book, My location, Nearby and Settings into one island in the bottom corner on your Interface alignment side, and every sheet opens right beside it, so the map stays in view on the other side. Upright the sheet opens halfway and drags up or down; Search on the island opens the search bar in the sheet. The tour on a tablet ends with a step that points to the switch (#306)
- Tablets: every page's sheet has a handle like Nearby's. Drag it to full or half height, or down to the handle so the map shows; tap the handle or press Back to bring it up again (on My book and Settings, their island does it too). Turned sideways, the side panel stows to a strip at the bottom the same way (#309)
- Tablets: one map and one sheet for the whole app. Going between Nearby, My book, Settings, Trip and any other page no longer reloads the map; each page gets its own view back as it left it, and the sheet stays on screen, moving to where the next page needs it while its content fades over (#309)
- Tablets, upright: Nearby's search bar is at the bottom of the sheet, in thumb reach. Tapping it raises the sheet to full height, sitting on the keyboard, with the results above the bar and the best match nearest it; leaving an empty search puts the sheet back (#309)
- Tablets: holding a tile fans out bigger buttons, with bigger names (#309)
- Tablets: the + card opens just above the + button on the bottom-left island, and every page opens in a sheet between the corner islands instead of full screen or a narrow column: a scan's result, New item, notebook stamps, adding shared photos, a place opened from My book's map or anywhere outside Nearby, Timeline, Already went and the rest. "Where you collected" fills the window under the islands. The camera, the scanner and the photo viewer and editor stay full screen. An island tap on a page with unsaved changes asks "Discard changes?" first (#302)
- Tablets: Trip, Trip report and Rapid check open in a sheet between the corner islands. Turned sideways, Trip shows the plan on the left and the route on a map on the right, Trip report the days on the left and the day's report on the right, and Rapid check the prefectures on the left and the card deck on the right; upright, each sits in a sheet over the map, the deck opening in the same sheet with a back arrow (#304)
- Tablets: My book and Settings open in a sheet between the corner islands. Turned sideways, the list sits on the left and the category or settings page you pick on the right; upright, what you pick opens in the same sheet with a back arrow. What's new opens in a sheet over the map instead of a pop-up (#299)
- Tablets: a place opens inside Nearby's sheet (full height sideways, halfway upright) with a back arrow, while the map pans to it; Back returns to the list where you left it (#292)
- Tablets: corner islands take the place of the bottom bar, Nearby and + at the bottom left, My book and Settings at the bottom right. Nearby's list is a sheet beside them that you can drag to full height or stow down to its handle; tap Nearby to bring it back. Settings › Appearance › Interface alignment picks the side the sheet opens on. Phones are unchanged (#291)
- Tablets and foldables: the map fills the screen, with every page in a sheet beside the corner islands; My book and Settings open full height, and stow to show the map (#302, #300, #301, #304)
- Tablets: One-handed mode puts the buttons and the sheet on one side (#306)
- New icon: a stamp with the 駅 kanji; test versions keep their DEV, ALPHA or BETA band
- Photo editor: Circle and Square now reach the photo's edge after straightening (they stopped short in a smaller centred box)
- Photo editor: Auto-crop (the wand) finds the cover, stamp or card in the photo you're editing again
- The item's own picture on a place page has Edit in its full-screen view, like the photo squares, when it is one of your photos (a downloaded card picture has nothing to edit)
- The update notification opens Meguri on the update note instead of the release page in the browser, and its Update button starts the download
- Help: "Installing updates" explains Android's and Play Protect's warnings for an app from GitHub, and the update note links to it
- Region packs no longer carry source links, and loading a pack again clears the old ones
- Fixed Undo and "Remove this find" leaving a display picture that points at a photo no longer there (#269)
- Fixed Edit details' Save putting back a display picture or "No stamp here" as they were when the page opened: only what the page edits is saved now (#269)
- Fixed the hold-to-collect fan staying on screen when the list re-sorted under your finger mid-hold (#269)
- Faster with many photos: changing or removing one photo, or removing a collectible, reads only its own rows instead of every photo and find (#269)
- Pages have the same 16 dp side margins everywhere: My book's tiles, Trip and the place page used 12 (#269)
- Fixed Edit photo opening on the original after a saved edit: it now opens where you left it (straightening, turn, crop, corners), so switching on Boost image later no longer undoes the straightening
- Edit photo: the Filter switch is now called Boost image, and the button that opens the editor shows a pencil instead of a crop mark, since it does more than crop
- Fixed the Nearby list staying hidden after a search: closing the keyboard on an empty search brings it back, and tapping Nearby calls it back from any search, where before only a second Back did. The list slides away into the search bar and back out
- Nearby tapped again on Nearby pulls the sheet up to full height (searching stays on + and in the search bar)
- Holds work from any page: hold Nearby to open it at full height, hold My book to open Settings
- Every tap on the bar and the islands gives a light tick; a hold keeps its stronger buzz
- Settings › Data & backup: "Photos kept in Meguri" is now "Your Photos"
- Parts of a line are separated by | in place of the dot ("Open now | until 17:00"); Japanese keeps its own ・
- Alerts: the slider sets one distance for every category; "Set custom alert distance" gives a category its own from a menu on its row (the category menu above the slider is gone)
- First start: "I have a Meguri backup" brings your collection back from a backup file straight away, in place of "I have a catalogue file" (a catalogue file still loads from Settings › Catalogue)
- Test versions say so on their icon: a banner along the bottom reads DEV (blue), ALPHA (green) or BETA (black); stable releases keep the plain icon
- Rapid check counts everything, as My book does, so the same category shows the same numbers on both (#324)
- My book: a category with no total (Goshuin, Museum stamps, Spots) shows its count in a plain circle, not a full ring that looked complete (#324)
- Your own places are called Spots in English (スポット in Japanese, as before); Nearby's Places view keeps its name (#324)
- Trip: Paste a Google Maps link sits under From and To instead of a chain icon in the top bar (#324)
- Alerts: with Alert type Off, the settings that only matter when alerts are on are hidden, instead of faded but still working (#324)
- Tablets: switching One-handed mode off (or turning the tablet) no longer leaves My book and Settings at the half height they had in one-handed mode; they open where they now should
- Tablets, one-handed mode sideways: My book and Settings open at half height, as Nearby does, so the top stays in reach (#306)
- Tablets, Appearance: the Interface alignment explanation shows once, not again under One-handed mode
- Trip report: the day's card sits right under the day chips, without a gap above it (#324)
- Rapid check: Not yet, Undo and Collect sit on one line under their circles (#324)
- Settings: Notifications has its own icon (sliders) instead of Meguri's logo (#324)
- A station's "Not every station has a stamp" tip shows only until you have its stamp (#324)
- Alerts lists Ekitags in the plural, like every other category (#324)
- Restore backup's line says what it offers: replace everything, add what's missing, or add photos from a file (#324)
- Search results say "Collected" only on what you have, so the category and prefecture no longer get cut off by "Not collected" on every other row (#324)
- A station's Ekitag note reads plainly, "Ekitag since Jul 12, 2024 (JR East Niigata branch). The Ekitag app shows where to tap it.", instead of four lines of catalogue text with an ISO date and a map credit (#324)
- A failed weekly backup reads in red in Settings and on Data & backup, instead of grey text that looked like any other line (#324)
- Prefectures are listed in Japan's usual order (Hokkaido to Okinawa) in My book and Rapid check, instead of an order that looked random (#324)
- A collection page's title reads category first, "Manhole cards · Niigata", as Rapid check does (#324)
- Rapid check: the card pictures banner says how many are missing (not that none are here), and Download asks first with how many and about how big, as Settings does (#324)
- Smoother first open: the prefectures and the downloaded maps' list are read in the background as Meguri starts, not while Nearby or a map first draws (#269)
- Sharing photos: your ticks on the suggestions stay while Meguri fills in a find's position or other data in the background (#269)
- The notebook closes its text reader after each page, instead of keeping its memory until Meguri closes (#269)
- Add only what's missing: when this phone has no display picture and the backup has one, this phone's side says No picture instead of being blank (#282)
- Photo editor: Back and Cancel wait while Save runs, so choosing Discard can't be followed by the photo changing anyway (#282)
- A link Meguri can't open (no browser, a work profile) is copied, with a message saying so, instead of nothing happening (#282)
- The notebook uses far less memory on a page with many stamps: each stamp keeps a small preview on screen and its full pictures in a file until Save (#282)
- The notebook asks "Which stamp is this?" instead of "Which station?", since a stamp can be a roadside station, museum or goshuin (#282)

## [0.8.0] - 2026-12-02

Phones. The tablet layout was built during 0.8.0 but switched on in 0.8.1, so its lines are listed there.

### Everything in this release
- Fixed the map turning blank around a box when zoomed out (Where you collected, Catalogue): with a connection the map is now always the online one, which covers everywhere; the downloaded maps are used when there is no connection
- Phones: with Nearby's list pulled down to its handle, the list fades away instead of its chips peeking out under the handle (#287)
- A cleaner map: shops, restaurants and other points of interest, and house numbers, are no longer labelled; towns, roads and water keep their names, and Meguri's own pins mark what you collect
- What's new on a phone: the three version chips sit on one line at the top, and More is at the bottom beside Close
- Changed the wording to one name for each thing, in English and Japanese: "collectible" (アイテム) instead of "item" (項目), "Your categories" on My book, コレクション for My book only (Nearby's view is スタンプ・カード), トリップ for Trip, and setup no longer points at a 「マイブック」 button that doesn't exist; 12 unused texts removed (#267)
- The photo editor's Filter switch is on every photo now, goshuin and cards too; it starts on only for a stamp the app cleaned (#295)
- Fixed Nearby drawing only a downloaded region's map, with no roads or names outside it, after opening Meguri from cold somewhere else: the map now picks the downloaded or the online map again once it knows where you are; and a map scrolled past or a theme changed while the map loads no longer sets an old style (#266)
- Trip: when Android stops Meguri mid-ride and won't let the trip start again from the background, the trip stays on and starts again when you open Meguri, instead of turning itself off; a problem while working on a position is logged instead of closing the app; "Get off at" sounds once per stop even when two positions arrive together; and Stop trip no longer leaves a notification you can't clear or turns GPS back on (#265)
- Backups: checking a backup Meguri has just written no longer needs room for all its photos unzipped, and a phone short of space now says so instead of calling the backup damaged; the one-file (Google Drive) weekly backup keeps its checked copy in Meguri until the file reads back whole and writes it again next week if it didn't; Add from a backup keeps two finds of one day in a backup as two; a backup opened from Settings and left unanswered no longer stays in Meguri's storage; a server restore stops at the size limit and no longer fails if the server is forgotten meanwhile (#263)
- Fixed Add from a backup adding a second copy of your own thing, with copies of all its finds, after you renamed it: it is now found by what it is, whatever its name (#262)
- Fixed a find collected during a restore being lost: if you collect or change something while Restore saves its safety copy, the restore now stops without replacing anything, keeps what you did and asks you to restore again (#260)
- Phones: pull Nearby's list down below its resting height and it goes out of the way, leaving only its handle at the bottom so the map has the whole screen; My location and the map's framing follow it down. Drag the handle up, tap it, tap Nearby or press Back to bring it back (#287)
- The highlight when you tap a row, tile, card or switch is a rounded square, like the one behind My book, instead of a sharp rectangle (#316)
- Tips grow out of the button or tile they explain and point straight at it, on phones and on both sides of a tablet. They wait until the page and its sheet have stopped moving, never show over What's new, a dialog or the + card, and come one at a time; My book's tip points at the first ring, then a second one at My book itself (#315)
- A Place no longer has its own Stamp and Goshuin squares: what is handed out there is a thing of its own at the place. In a photo file, a stamp or goshuin filed for your Place goes to the stamp or goshuin at that place, and the dialog says where ("Stamp → Mt. Hakkai Ropeway stamp"); with none there, tick "Add as your own stamp here" (or goshuin) to make one, or it stays on the Place as an Other photo. Stamp and Goshuin photos a Place already has stay as they are, shown after its Location square (#296)
- Fixed a place you added yourself (a Place) reading "Shrine or temple" when a goshuin is handed out there: its page now says "Place", and Group by kind lists it under "Other" (#296)
- Fixed one picture showing twice on a place page: a picture already on another thing at the same place shows once, and shared photos and "Restore backup" (photo files, "Add only what's missing") no longer add it again (same file name and size); the thing is still collected (#296)
- A place's picture now comes from what you collected there: the photo of the thing you collected first (its cover, else its stamp, goshuin, card or Ekitag photo) shows on the place page, its Nearby tile and, for a Place, in My book. A cover you chose yourself on any of its things comes first and is never replaced; removing the first find passes the picture to the next one; with nothing collected the place keeps its icon (#293)
- A thing with only an English or only a Japanese name shows `Add the Japanese name` (or `Add the English name`) under its name. It opens `Edit details` at `Search` with the name it has already searched on OpenStreetMap; picking a result fills in only the missing name, which you can still change before `Save`. Without a connection the line says it needs the internet once (#297)
- Lined up the tiles: on Nearby (Collectibles, Places and search) and in a line's stamp book each tile fills an equal column with its circle centred and its name centred under it, so circles line up row to row; My book's collection tiles line up with "Your collections" above them, and the title row's actions sit together at its end (#298)
- Photo editor: in Free you can drag each corner on its own onto a card's or stamp's corners, with a magnifier while you drag, and Save straightens the shape when it is no longer a rectangle; sides and the inside still drag as before, and Free starts from the card Meguri found; a Filter switch for stamp photos shows the stamp cleaned or as taken and remembers your choice. The filter now keeps every colour: the paper goes white and the colours get more vivid, so a goshuin keeps its red seals and a manhole card its colours, where before everything came out in one dark ink. On tablets the editor uses the corner islands: frames on the left, Filter, Rotate, Reset and Save on the right, Straighten between them (#308)
- Changed Settings names to Android's own where it has them: Alerts has Alert type, Within distance, Update frequency, Bedtime mode and Allow background activity; Backup and data is now Data & backup, with your data first and Custom types in place of Categories. Restore backup replaces three rows and asks whether to replace everything, add only what's missing or add photos from a photo file. Card pictures asks before downloading, with how many and about how big. Shortcuts is now a page, Show tips again brings back every tip, Got it sits on its own row in every tip, About › Inspired by says what came from each app, and Regions says Downloaded or Downloaded, no map. On a tablet, What's new opens inside Settings and the map behind Catalogue shows Japan, a downloading prefecture filling in as it goes (#300)
- My book's small map: the button says Open map, and the Timeline's line and its dots are easier to see (#305)
- My book: a collection page shows Collected or All, one choice, Collected first. Collection check is now Rapid check and sits under Your collections. The Timeline draws a line through the days, each day with its date, how many you collected and those finds beside it. On tablets, collection pages, line stamp books, the Timeline and items open inside My book's sheet, and Back steps out one level at a time (#301)
- Tile size: + makes the tiles bigger and − smaller, and the number shows the size (1 to 4) instead of how many fit in a row (#303)
- What's new has chips for the three latest versions at the top, each showing only that version's notes, and More, which opens the new Changelog page (Help and about): every version Meguri carries with its date and notes, and a button to all releases on GitHub. On tablets, going to another page puts What's new away instead of leaving it over My book or Settings (#309)
- My location puts you in the middle of the map you can see, above the sheet (or beside it), instead of the middle of the screen (#309)
- Settings rows say what is inside each section, listed with commas like Android's own Settings ("Theme, colours, Nearby, language") (#290, #299)
- Small fixes in the notebook, Trip, Trip report, Share and New item pages, and buttons now use their standard names: My location, More options, Cover photo, Search (#286)
- Trip report image: full place names, every left-out find counted, and one total (#284)
- Trip report: the route shows only for a day a trip actually ran, finds added in bulk don't count as trip finds, and Offline map starts unticked on mobile data (#283)
- Start trip asks to allow notifications when they are off (#271)
- Fixed three crashes: Undo while a photo was still being attached, a catalogue file with only half a position, and a region pack of a type Meguri doesn't know (#270)
- Trip is on the + card; each photo type has its own camera button; Collect straight from a nearby alert; tips show one sentence per line (#258)
- Back works step by step: it clears the search, lowers a full sheet and closes a map pin's card before leaving; it no longer left Meguri after tapping Nearby again (#249)
- Privacy and README cover backups to Drive and WebDAV and the permission to install updates (#272)

## [0.7.4] - 2026-11-29

Tap My book, tap it again, and Meguri just left. Turns out the little map was still drawing your stamps onto its pins, and the second tap pulled the map out from under it. After much RnD (and one very helpful crash log from the S23), the map now lets go of the old pins quietly and draws the new ones.

### Highlights
- An extra tap on the My book button while My book was already open crashed Meguri. Not anymore. Tap away.
- After a crash test across all the different pages, that seems to have been the only issue, as of now.

### Everything in this release
- Fixed the app closing when My book was tapped again while its map was still drawing pins: map updates on a replaced map style are skipped, and the new style draws the pins (#243)
- Fixed holding a tile whose things are all collected: it opened one greyed button over the next tile, read as "Collect, collected"; now the tile shows a `Collected` label and no fan, and done buttons on other tiles say `Collected` (#246)

## [0.7.3] - 2026-11-29

When I checked Nearby, it said there were 336 station stamps near me. 336?! That's not nearby, that's half the prefecture. Also, the Stamps and Cards switch sat right under the Places switch. Those two were stuck at the hip, best friends forever. And tile size was a toggle, for no reason. After much further ado, Nearby now shows what's actually close by, keeps the list short, and tucks the rest away neatly. And tile size is just a − and a +. Why this wasn't considered earlier is a question for the past, and I do not pay attention to it.

Collecting got quicker too. Press and hold a tile and options pop up, so you can collect things in one go. New to the app? A short intro tour shows you around, and you can skip it. (But please don't. 🥺)

### Highlights
- Hold a tile and slide to Stamp, Ekitag or Card. Let go and it's collected. Changed your mind? Undo.
- Nearby shows the nearest few in each section and folds the rest. 336 stations was a bit much.
- Stamps and Cards are proper tabs now. Swipe between them.
- Tile size is − and +. The mystery switch is gone.
- Shortcuts on the bottom bar: tap Nearby again to search, hold + to scan, hold My book for Settings.
- First time in? A quick tour shows you around. Skip it if you like; Help and about has it if you change your mind.
- Collected something? Meguri can nudge you to take a photo of the place. Settings › Notifications › Suggestions turns it off.
- If notifications are off, the Alerts page says so now, with a button to fix it. No more waiting for alerts that can't arrive.
- Typed a note and swiped away by accident? Meguri asks before throwing it out.

### Everything in this release
- Added hold-and-slide on tiles in Nearby, My book and place pages: the buttons fan out around the tile, the one under your finger shows its name, let go to collect (#227)
- Added bottom bar shortcuts: tap Nearby again to search, hold Nearby to open the sheet full, hold + for Scan, hold My book for Settings; the + card keeps Scan and Add (#223)
- Added first-time tips on the + card, place page, photo sheet, My book, Trip, Collection check and Back up now, and `Show tips again` in Help and about (#224)
- Added a short tour after setup, with `Skip tour`, and `Take the tour again` in Help and about (#236)
- Added a photo suggestion after you collect, with `Take photo` and `Not now`; not after saving a notebook page (#228)
- Added `Settings › Notifications` with a switch each for Alerts, Suggestions, Backups and Updates; Photo hints is now part of Suggestions (#228)
- Changed Nearby: the sheet animates between Places and Collectibles, Stamps and Cards are tabs you can swipe, the sort button uses the Sort icon, tile size is − and + from 3 to 6, and each section shows the nearest few with a tile to show more (#225)
- Changed the help bubble so `Got it` sits on the last line, with no empty space (#224)
- Changed wording across the new tips, tour and labels to match the words other apps use (#230)
- Fixed the Alerts page claiming all is well while Notifications › Alerts is off; it now says so, with `Turn on` (#237)
- Fixed `Get off at …` only updating the silent trip notification; it now rings once per stop (#237)
- Fixed typed text being dropped on Edit details, Send feedback, the server form, New item, Share, the notebook page and the photo editor; Meguri asks `Discard changes?` and keeps input when the phone turns (#237)
- Fixed the keyboard covering `Collect` on New item and `Save` on the notebook page (#237)
- Fixed a scanned card being thrown away by a stray tap (#237)
- Fixed clearing a trip plan with no Undo, and `Stop trip` hiding during a trip (#237)
- Fixed empty My book pointing at + when the next step is to download a region (#237)

## [0.7.2] - 2026-11-28

What if you're doing 60 on a country road and Meguri politely mentions the roadside station you passed a minute ago? Thanks, buddy. After much RnD, places you drive to now speak up a whole kilometre early, and a new High priority mode keeps pace with the car.

Meanwhile, I visited my first roadside station and added its stamp. But the stamp showed up as a tiny circle in the middle of an ocean of white paper, because Meguri kept the whole photo. Not anymore. Stamps now crop themselves by shape: round ones fill a circle, square ones get a neat white border. Oh, and Meguri can update itself now.

Meguri is now available for public testing. The era of suffering begins.

### Highlights
- Roadside stations, manhole cards and dam cards now alert from 1 km away. Early enough to actually take the exit.
- Pick how hard Meguri watches the road: Low power for every day, High priority for trips, with your location every 5 seconds. Your battery gets a say.
- Round stamps become circles. Square ones get a neat white border. Unsure? Meguri leaves the photo alone, like a responsible adult.
- The photo editor now has Circle, Square and Free frames. The frame stays put; drag and pinch the photo under it until it sits just right.
- Edit sits right on the photo now, next to full screen. No digging.
- Meguri updates itself. It checks the download really is Meguri before Android installs it. Obtainium fans, the README has you covered.
- A bad week can no longer overwrite your best backup with a nearly empty one. Accidents happen; disappearing collections shouldn't.
- Two phones, one collection. Add from a backup merges the other phone in, and where they disagree, you pick what stays.
- Share a pile of stamp photos and Meguri reads the station names on them and suggests where each one goes. If it can't read one, it leaves it for you. No guessing.

### Everything in this release
- Added `Location updates` in `Settings › Alerts`: `Low power` (every 20 s to 2 min, the default) or `High priority` (every 5 s, for trips), each saying what it costs (#218)
- Added in-app updates: `Update` downloads the release, checks its size, SHA-256, package and signing certificate, then opens Android's installer; the update check is on for new installs (#222)
- Added an Obtainium section to the README (#222)
- Added `Add from a backup` in `Settings › Backup and data`: merges a backup into this phone without removing anything; where both sides differ, `Pick what to keep` shows `This phone` and `Backup` side by side, with `Keep all from this phone` and `Keep all from the backup` (#209)
- Added suggestions when sharing photos into Meguri: each photo's text is read on the phone and matched to a station, card or place already in Meguri; anything unclear stays unsorted (#206)
- Added `Circle`, `Square` and `Free` to the photo editor; in Circle and Square the frame stays fixed and the photo moves and zooms under it, and a cropped stamp opens in its own shape (#221)
- Added an `Edit` button on the photo in the photo sheet, next to full screen (#221)
- Added credits in `About`: Image Toolbox, Cashew and KashCal, as inspiration
- Changed roadside stations, manhole cards and dam cards to alert from 1 km by default, and to report reaching the alert area within 5 s; a distance you set yourself still applies (#218)
- Changed stamp photos to be cut by their shape on every way in (camera, `Add photo`, sharing, files): round to a circle, square to a square with a white margin, anything unclear left whole; place and other photos are never cut (#221)
- Changed place search to send a position rounded to about 1 km, and logs to keep positions rounded; the Privacy page says what backups and trip reports contain
- Changed Drive single-file backup to refuse replacing a backup with far fewer finds, to read the file back after writing, and to keep the backup with the most finds when tidying old ones
- Changed backups to run one at a time, each with its own temporary file
- Fixed Travelling alerts crashing when location access was taken away; it now turns off and says why
- Fixed backup and region files being able to name paths outside Meguri's folders, and capped the size of files Meguri unpacks
- Fixed other apps being able to start Meguri's internal actions
- Fixed alert areas being refreshed twice at once
- Fixed `finds.csv` in backups still writing the old "had before" column, `lines.csv` dropping the operator, and regions showing as installed after a restore removed their items (#209)

## [0.7.1] - 2026-11-28

Your collection lived in three places: the app, a camera roll full of stamp photos, and a binder of manhole cards with weird numbers printed on them. Time to bring them all together.

### Highlights
- Nearby now splits into Places and Collectibles. Every station, city office or shrine gets a ring that fills as you collect there, a tiny progress bar of joy. A help bubble explains both.
- Every station and shrine gets one page with everything you can get there, each with its own card, photos and Collect. One stop, one page, maximum efficiency.
- Got a folder full of stamp photos from last summer? Bring the whole batch in at once. Nothing gets replaced, and stamps are cropped for you automatically.
- Every find now has the date it was added. The mysterious "had before Meguri" era is officially over.
- Station stamps wear red and Ekitag teal, so you can tell a station's two halves apart at a glance. Colour coordination is a love language.
- Add photo and Collect now stay pinned at the bottom of a place page. Your thumb knows exactly where to go, even mid-sprint to catch the train.
- Tile size now lives in the sort menu, and grouping is an on/off switch there too. Everything for tidying your view sits in one spot.
- Screenshot a station's Ekitag details page and Meguri keeps just the stamp now.
- The card has these weird numbers written on it. Meguri couldn't decode those ancient runes. After much RnD, Claude & I finally cracked the code. Turns out, they were just coordinates to the manhole cover. Now that we know, you can finally visit the actual cover. Go wild. Seek out your manhole covers! (What are we doing with our lives, guys?)

### Everything in this release
- Added `Places` and `Collectibles` to Nearby. Places gives each station, city office or shrine one tile with a ring that fills as you collect what's there, and a help bubble explains both views (#192)
- Added `Group by type` to the sort menu in Places, with headings for stations, cities and towns, shrines and temples, roadside stations and dams (#192)
- Added a page for each place, with a tile for each thing you can get there; tap one to open its card with its picture, `Directions` and `Collect`, and see the photos from the whole place below (#192)
- Added `Add photos from a file` in `Settings › Backup and data`, which brings in a batch of your own photos without replacing anything and crops stamp photos to the stamp (#188)
- Added a `Cover` button beside `Directions` on manhole cards (`Dam` on dam cards) that shows how far the cover is and opens directions to it; Meguri reads the position printed on the card when you scan it, and you can type it in `Edit details` (#203)
- Added `Edit` to the full-screen photo view: crop, rotate a quarter turn, straighten and reset, from the photo as it came in (#208)
- Added app shortcuts: long-press the Meguri icon for `Add`, `My book` and `Trip` (#205)
- Changed added photos to sort by what they show: card photos go to the card, station screenshots to the Ekitag, and only a real cover photo is cut to a circle (#207)
- Changed the alert distances to one list, `Distance by category`, with each category's distance and the default ones marked (#164)
- Removed `Collect again` from the place page (#211)
- Changed `Back up now`, `Restore` and `Add photos from a file` to show their progress on their row and keep `Last backup: …` with the time, counts and file name once done; a failed weekly backup now says it was the weekly one (#217)
- Changed every way of marking something you already have (first open, Collection check, My book and notebook pages) to save a find with the date it was added, so "had before Meguri" is gone (#194)
- Changed station stamps to red, so they stand apart from teal Ekitags (#192)
- Changed `Add photo` and `Collect` to stay pinned at the bottom of a place page
- Changed `Tile size` to live in the sort menu (#192)
- Fixed an Ekitag screenshot of a station's details page saving the whole screen as the stamp (#190)

## [0.7.0] - 2026-11-25

Remember the first region showing up half built, like flat-pack furniture with the screws missing? And maps opening on the whole planet whenever you wandered far from your finds? After much RnD, 0.7.0 tidies all of that up, and it brings friends. (Your wallet has been notified.)

### Highlights
- Ibaraki, Kyoto, Osaka and Aichi are new regions to download. Your weekend plans just got a lot more expensive. They work in 0.6.0 too. So, you can waste money while using a dated release too.
- Ekitags can alert you now, at the stations you get off at on today's trip. Categories with nothing on your phone stay out of the alert list, so no ghost options.
- Switch it on and Meguri checks once a day whether a newer version is out, and tells you. It never downloads or installs anything by itself. Polite king behaviour.
- Setting up for the first time? The region step now offers the offline map too, already ticked, same as in Regions. One less trip to Settings.
- Backups now carry every detail in their readable spreadsheet files, plus a list of your categories. Your data, fully portable, fully yours.
- Times follow your phone's 12 or 24-hour setting on every screen. Team 5 PM and team 17:00 can finally live in peace.
- Back up now is a single dialog with an Include photos switch, so backing up takes about as long as saying "itadakimasu".
- Settings keeps its bar and Back button on screen while you scroll. Scrolling all the way back up is for peasants.
- The first region you loaded sometimes came in only partly, like a jigsaw with missing pieces. Now every pack loads, and Regions tells you when part of a prefecture is missing, with "Download the rest".
- Maps used to open on the whole planet when you were far from your finds. Now they frame your finds, because you're the main character here.

### Everything in this release
- Added Ibaraki, Kyoto, Osaka and Aichi to `Settings › Catalogue › Regions`; they download in 0.6.0 too
- Added Ekitags to alerts under the station rule, so they alert only at stations you get off at on today's trip; categories with nothing on your phone stay out of the alert list (#138)
- Added `Check for updates` in `Help and about`, off until you switch it on; once a day Meguri asks GitHub whether a newer release is out and tells you, and it never downloads or installs anything (#131)
- Added the offline map to the first-open region step, ticked as in `Regions` (#135)
- Added every detail to the readable spreadsheet files inside a backup, plus a list of your categories (#170)
- Changed the wording so each thing has one word, with `Collect` and `Collect again` everywhere and "find" for what you collected (#143, #144)
- Changed times to follow your phone's 12 or 24-hour setting on every screen (#145)
- Changed `Back up now` to one dialog with an `Include photos` switch (#163)
- Changed Settings pages to keep their bar and `Back` on screen while the page scrolls (#141)
- Changed the map credits to open from a bigger, easier-to-tap `Map data` button (#152)
- Changed explanations to be shorter where the controls already say it (#148, #149)
- Fixed the first region you load coming in only in part; every pack loads now, and `Regions` says when part of a prefecture is missing, with `Download the rest` (#134)
- Fixed maps opening on the whole world when you were far from your finds; they frame your finds now (#136)
- Fixed card pictures the card site hasn't put up yet counting as failures every time (#160)
- Fixed a display picture still pointing at a removed photo; it is cleared now, and the item can go with its region (#168)
- Fixed station totals and line pages counting differently from My book; totals also say how many have no stamp (#156)
- Fixed road numbers shared by two routes showing as "8;17"; they show one number now (#150)
- Fixed stutters at start, while scanning and in the log, where Meguri did heavy work while drawing the screen (#166)

## [0.6.0] - 2026-11-20

The weekly backup lived on the same phone it was meant to protect. One puddle, one banana peel, and it would all be gone. Meanwhile the keyboard kept eating the Save button. (It was getting fat.)

### Highlights
- Backups sitting on the same phone that falls in the puddle drove me nuts. Now the weekly backup asks where to go, whether that's a folder, Google Drive or another cloud app, or your own server.
- Backing up to my own server with no way to bring it back felt like a prank. Now you can restore from your server too.
- Every time a stamp moved or a shrine stopped doing goshuin, I had nowhere to say so. Now an item's ⋮ menu lets you report it, send a correction or suggest something new.
- Watching the keyboard eat the Save button was my villain origin story. Send, Cancel and Save now stay on screen above the keyboard.
- I wanted to know exactly what the app talks to and why. The Privacy page now lists every online service and permission.
- Places I added myself kept ending up in the wrong spot in My book. Now they sit under their prefecture, where they belong.
- Downloading a map and still staring at the old one was a special kind of sad. Maps now redraw right after a map download.

### Everything in this release
- Added a choice of place for the weekly backup, with a folder, one file in Google Drive or another cloud app (replaced each week), or your own server such as Nextcloud over HTTPS (#3)
- Added `Restore` from your own server (#3)
- Added reporting from an item's `⋮` menu, to say whether it is still there, send a correction or suggest something new
- Changed `Send`, `Cancel` and `Save` to stay on screen above the keyboard (#16)
- Changed the Privacy page to list every online service and permission (#15)
- Fixed places you add yourself landing outside their prefecture in My book (#17)
- Fixed maps not redrawing after a map download (#18)

## [0.5.0] - 2026-11-15

Meguri weighed 134 MB, which is a lot for an app about stamps. Everyone got every map, even people who had never left Niigata. Time for a diet.

### Highlights
- It bugged me that everyone got every map whether they wanted it or not. Now each prefecture is its own download, offline map optional, and "Remove" keeps your finds, photos and edits.
- Nothing ruins a day like reaching a shrine that closed ten minutes ago. Items now say whether they're open, in Japan time with holidays counted, and trip stops warn you when they're closed today.
- Some spots have a stamp and a goshuin, and cramming them into one type annoyed me. Places is a new type for exactly that, with its own tile in My book.
- I picked the wrong type once and had to add the whole thing again. Now the pencil on its page changes the type, and the photos stay put.
- Writing bug reports with screenshots scattered everywhere got old fast. Send feedback puts your note, screenshots and app details into one mail.
- One misread digit and the scanner just shrugged at me. Now it offers the closest cards ("Or is it ...?"), lets you type the code, or pick it by hand.
- The app felt like a slideshow from 2009. Pages slide in and out now, steps fade into place and choice cards show their press.
- A 134 MB app for collecting stamps was honestly embarrassing. Meguri is 28 MB now because the offline map is its own download, and updating keeps everything.
- A station's stamp and its Ekitag living on separate pages made zero sense to me. Now they share one page, and the Ekitag gets its own Collect.
- Zoomed out, the map was a blob of identical dots. Now every marker shows its category icon, and groups are bigger and easier to tap.

### Everything in this release
- Added region downloads in `Settings › Catalogue › Regions`; each prefecture is its own download with what you can collect there and, if you want it, its offline map (36 to 43 MB). `Update all` fetches what changed, `Remove` keeps your finds, photos and edits, the first-open region step downloads too, and prefectures on your phone come first (#19)
- Added opening hours to items, such as "Open until 17:00", "Closed now · opens at 9:30" or "Closed today", in Japan time with national holidays and the "closed Monday, or the next day when Monday is a holiday" rule; trip stops you haven't collected warn when they are closed today, and hours Meguri can't read for certain show no status (#20)
- Added Places, a new type for somewhere with more than one thing to collect (a stamp and a goshuin, say), with its own `Places` tile in My book; add one from `Add › Category › Place` (#21)
- Added changing the type of something you added yourself, from the pencil on its page; its photos stay (#22)
- Added `Send feedback` in `Settings › Help and about`, which puts your note, screenshots, the app version, phone model and, if ticked, the app log into one mail (#23)
- Added `Or is it ...?`, `Type code` and `Pick by hand` to Scan when a code isn't in Meguri (often one misread digit); `Near you` in `Pick by hand` looks 50 km around you when the photo has no place (#24)
- Added motion, with pages sliding in and out, onboarding and Collection check steps fading into place and choice cards showing their press (#25)
- Changed the app to 28 MB, down from 134 MB in 0.4.0, by moving the offline map into its own download; updating from 0.4.0 keeps everything, and the old built-in map keeps working until each prefecture's map is downloaded (#26)
- Changed a station's stamp and its Ekitag to open the same page, with an Ekitag section that has its own `Collect` and finds; collecting it says "Collected Urasa Station · Ekitag" (#27)
- Changed the map so that zoomed out, every marker shows its category icon, a tapped group glides in with its pins already drawn, and groups are larger and easier to tap; water is plain grey and light-mode land a neutral light grey (#28)
- Changed the Nearby category filter to the same pill and menu as Alerts (`All categories` or one category), in search results too (#29)
- Changed manhole cards, dam cards and the other categories to list prefectures you have started first; station stamps list lines you have started first, then the nearest (#30)
- Changed What's new to a new layout with an icon, a title, the version in a pill and the notes in a scrolling box (#31)
- Changed the photo slot `Where you got it` to `Location` (#32)
- Changed a card's page to show its code once (#33)
- Fixed the first-open picker; `Nearest` starts at the top, tapping a place puts the keyboard away, `OK` clears the search and `Done` stays above the keyboard (#34)
- Fixed `Back` in Nearby leaving the app with a typed search still there; it clears the search first (#35)
- Fixed Collection check not offering the card picture download while pictures are missing (#36)
- Fixed card pictures saying "Downloading 0 of 0"; a failed download says to tap `Card pictures` to try again, and the card site's "image coming soon" picture is no longer kept (#37)
- Fixed road number signs showing blank on the offline map (#38)
- Fixed a saved Ekitag stamp image not filling its tile (#39)
- Fixed the spelling of the Nagaoka mascot card, "Kawagutchi" (かわぐっち) (#40)
- Fixed the app log naming pages vaguely; each page is logged with what it opened on (#41)

## [0.4.0] - 2026-11-09

I had months of station stamps sitting in paper notebooks, and typing them in one by one was a hard no. So Meguri had to learn to read.

### Highlights
- Typing in every stamp from my old notebooks was killing me. Now you scan a page and Meguri boxes each stamp, cleans it up and finds the station, or asks when unsure.
- Ticking off a giant list of what I already had felt like doing taxes. Now it's a card deck you swipe, right for "Have it" and left for "Not yet", with Undo for butterfingers.
- Card scans kept failing on sideways or stacked cards. Now the scanner trims to the top card, turns it the right way up, and offers to retake or type the code.
- Something I added by mistake just sat there judging me, with no way to get rid of it. Now the item page can remove it, after asking first.
- Digging around for theme and language settings got on my nerves. Theme, Colours and Language are one-tap choices now, and the map follows your theme.
- I made a category with a typo in it and couldn't rename it. Now you can rename, recolour, change the icon or remove an empty one. Because ARTman learns from his mistakes.
- Backups felt like a mystery box, and I like knowing where my stuff is. Backup and data now has Back up now, a weekly backup page, Restore and how much space your photos take.
- The map and data people deserved credit. The About page has the version, credits, licences and privacy in one place.
- Logs record activity only in Developer mode, and errors and crashes are always kept. Nerds only, move along.
- The + button took over the whole screen when I just wanted to scan something. Now it opens a small card with Scan, Search and Add, and the bottom bar stays usable.

### Everything in this release
- Added scanning a notebook page of stamps. Meguri boxes each stamp (move, resize, remove or add boxes), cleans it, reads the station name and picks the station when sure, suggests one when fairly sure, or lets you search; they save as had before Meguri, with an optional date (#42)
- Added a card deck to Collection check; choose a category and a prefecture, then swipe right (`Have it`) or left (`Not yet`) through what you don't have yet, with `Undo` (#43)
- Added trimming to the top card when you scan a card, turning it so the code reads the right way up, `Or is it ...?` for look-alike codes, and `Retake photo` or `Type code` when the code can't be read; the first time you type a code, a short animation shows where it is on the card (#44)
- Added `Remove item` (for something you added) and `Remove from my collection` (for a catalogue item) to the item page, both asking first (#45)
- Added `Theme` (Phone, Light or Dark, and the map follows it), `Colours` (Meguri or Wallpaper) and `Language` to Settings as one-tap choices (#46)
- Added renaming a category, changing its colour or icon, and removing it when empty; a type you write on the Add form that Meguri doesn't have becomes a category of its own (#47)
- Added `Backup and data`, with `Back up now` (asks `Without photos` or `With photos`), a `Weekly backup` page (folder, `Include photos`, keep the last 2, 4 or 8), `Restore`, `Suggest new photos` and `Photos kept in Meguri` (how many and how much space) (#48)
- Added an About page with the version (tap to copy), credits for map and data sources, fonts and icons with their licences, third-party licences and privacy (#49)
- Added activity logs in Developer mode (`Help and about › About`); errors and crashes are always recorded (#50)
- Changed `+` to open a small card with `Scan`, `Search` and `Add`, so the bottom bar stays usable (#51)
- Changed map pins to the item's picture in a ring of its category colour; places with many items show a gold circle with a count, items on the same spot sit side by side, and the land is a shade apart from the app so the search bar and sheet stand out (#52)
- Changed a station's stamp and its Ekitag to one tile in Nearby, with a badge that fills in once you have the Ekitag; tile names are shorter, empty tiles show their category icon in grey, and distances update as you move (#53)
- Changed Alerts to be simpler; `When to alert` is `Off`, `Travelling` or `Always`, one `How close` slider sets the distance (500 m to start, 200 m for station stamps), any category can keep its own, and `Always` leaves Proximity mode running (#54)
- Changed search to forgive everywhere, matching any part of a card code, full-width typing, hiragana or katakana, either language and the town, best match first, then nearest; results name their category (#55)
- Changed the word for what you collect to "category" everywhere, with clearer wording such as `Collected` and `Not collected`, Roadside station, Travelling alerts and "added to My book" (#56)
- Changed the Settings list to show an icon and a summary of what is set in each section (#57)
- Changed manhole cards to show the design as the title, with place and code below (#58)
- Changed photos so Meguri's own copy is 3000 pixels across and stays sharp full screen and zoomed in; an `Other` photo can be named, and `Remove photo` asks first (#59)
- Changed dates to follow the phone's date style everywhere (#60)
- Changed backups, restores, card picture downloads and catalogue imports to keep running after you leave Settings; files Meguri saves start with "meguri-" (#61)
- Fixed Scan losing your place after you collect a card; it keeps where you were, with `Undo`, and the full screen button works (#62)
- Fixed `Back` in Nearby closing the page while a tapped pin's card was open; it closes the card first, and location is asked for once per visit (#63)
- Fixed search treating letters in order as an abbreviation from the middle of a name; it counts them only from the start (#64)
- Fixed taps not vibrating on some phones (#65)

## [0.3.0] - 2026-11-08

Planning one collecting day took three apps, a train timetable and an alarming amount of squinting. Then came typing every card code by hand. Something had to give.

### Highlights
- On the map, you can now tap on the items and go to their pages to add them easily.
- Getting thrown into the app with no idea why it wanted my location was weird. Now the first open explains the permissions, lets you pick your prefectures and tick what you already have.
- Working out which stamps were on my train route took three apps and forever. Now you pick a start and end, or paste a Google Maps link, and Meguri finds every station and what's within 2 km.
- I had a great collecting day and nothing to show off. Now you can share it as a story image or a spreadsheet file.
- Remembering what I collected on which day was hopeless. The Timeline in My book lists everything by day, like a diary that writes itself.
- Typing card codes by hand was the most boring part of the hobby. Now the scanner reads the printed code and offers the matching card, and manhole cover photos get cut into a circle.
- A manhole card list with no pictures is just a boring list. Now you can download each card's picture onto your phone, for your own use only.
- Adding photos one at a time after a long trip was soul-crushing. Now you can share a pile from your gallery, and Meguri groups them by place and matches each to the nearest item.
- I kept forgetting to attach the photo I'd just taken. Turn this on and a camera photo near something you haven't collected brings a quiet nudge to attach it.
- I collect things the app had never heard of, which felt lonely. Now you can make your own collections, count duplicates, and keep track of what you paid for goshuin.

### Everything in this release
- Added a map to Nearby with a sheet of round tiles (`Stamps` and `Cards` tabs, filters, nearest or A to Z, three tile sizes); tapping a pin opens a small card with `Directions` and `Collect` (#66)
- Added a first-open guide that explains the permissions Meguri needs, lets you pick the prefectures you collect in and, if you already have some, offers a picker to tick what you have (#67)
- Added Trip. Pick where you start and end, or paste a Google Maps directions link, and Meguri finds the train, every station on the way and what is within 2 km; station stamps count only where you tap `Get off`, and `Start trip` turns on Proximity mode, which says where you get off next (#68)
- Added the trip report, which shares a day you collected on as a story image or a spreadsheet file (#69)
- Added Timeline in My book, listing everything you collected by day (#70)
- Added card scanning; the scanner on your phone finds the card, reads its printed code and offers the matching card to collect with the photo, and a photo filed as a manhole cover is cut out as a circle (#71)
- Added `Card pictures` in `Settings › Catalogue`, which downloads each manhole card's picture onto your phone, for your own use only (#72)
- Added sharing photos to Meguri from Android's share menu; photos are grouped by where they were taken and matched to the nearest item (#73)
- Added photo suggestions, off at first; a camera photo taken near something you haven't collected brings a quiet notification to attach it (#74)
- Added your own collections, with duplicate counts and, for goshuin, what you paid (#75)
- Added Collection check, to tick off what you already have (#76)
- Added `No stamp here`, to mark a place where there was nothing to get (#77)
- Added editing an item's details (names, where to get it, hours, notes, position); your edits stay when the catalogue is updated (#78)
- Added several photos per find, kept as Meguri's own copies so clearing the gallery loses nothing; choose the display picture, or let the first matching photo become it (#79)
- Added dam cards, museum stamps and roadside stations as categories; goshuin show the official map symbol (torii or 卍) (#80)
- Added to the catalogue every Niigata, Saitama and Tokyo manhole card with where to get it, JR East station stamps and dam cards for Saitama and Tokyo, 20 Niigata Ekitag stations and Kamitokoro Station (#81)
- Added backing up with photos, for moving to a new phone (#82)
- Added What's new, shown once after an update (#83)
- Changed My book to one page with your totals, a map of where you collected and one tile per category with a progress ring (#84)
- Changed the bottom bar to Nearby, a gold `+` for logging a find, and My book; the menu (Trip, Collection check, Settings, Logs) moved to My book (#85)
- Changed the buttons to say `Collect` and `Collect again` (#86)
- Changed Settings to a short list of sections, each opening its own page; Alerts have a distance for each category (#87)
- Changed the offline map to cover all of Niigata (with Sado), Saitama and Tokyo, and to look the same online and offline, light and dark (#88)
- Changed search to forgive spaces, hyphens, long vowels, small typos and Japanese, across every name and code (#89)
- Changed the item page to put `Where to get it` right under the name; `Directions` opens the place in Google Maps (#90)
- Changed start-up to be faster (#91)
- Changed the database, which upgrades when you update; back up first (#92)
- Fixed the release build crashing when starting the card scanner (#93)
- Fixed a restore onto a new phone linking a find to the wrong picture (#94)
- Fixed the welcome screen flashing on start after an update (#95)
- Fixed What's new listing older changes; it lists the current version's now (#96)

## [0.2.0] - 2026-11-06

Picture strolling right past a manhole card office with your phone in your pocket, and only finding out from the map that evening. Devastating, right?

### Highlights
- Royalty got better by enabling Trip mode to receive alerts whenever there’s anything nearby. Because we cool like that.
- Background alerts quietly stopped working and I had no clue why. Now More tells you when they can't work and opens the right settings page, battery settings included.
- Nearby just showed nothing when it had no position, and I'd stare at it confused. Now it says why, gives you the right button, and tells you when nothing is within 30 km.
- Your book looks better now, because that’s what bros do for one another.
- Every button looked a bit different and my thumb kept missing the tiny ones. Now buttons and chips share one style, with visible borders and bigger spots to tap.
- Being told something was 7 m away while standing on it felt silly. Anything under 25 m now just says "here".
- Japanese mode read like a robot translated it, and it made me cringe. It reads more naturally now. Yokatta.
- Backups went somewhere and I never knew where. Now they name the file they saved, and the weekly backup says its folder and how many it keeps.
- Choosing "Approximate" location gave no position at all, which is approximately useless. Now it gives a position.
- A double tap on Got it logged the same find twice, and I am not that good. Now it logs one.

### Everything in this release
- Added alerts near things still to get, with Trip mode (checks your position until midnight, from More or a quick settings tile) and alerts while the app is closed; the notification has `Got it`, `Photo` and `Dismiss`, the distance runs from 200 m to 1 km, each type has a switch, and alerts stay quiet at night and come once a visit (#97)
- Added a note in More when background alerts can't work, with a button to the right settings page; `Keep alerts working` opens battery settings (#98)
- Changed Nearby to say why there is no position, with the right button, and to say when nothing is within 30 km (#99)
- Changed My book so sections fold, headers stay at the top and complete collections show a check (#100)
- Changed buttons and chips to one style, with visible borders and bigger spots to tap (#101)
- Changed distances under 25 m to read "here" (#102)
- Changed Japanese mode to read more naturally (#104)
- Changed backups to name the file they saved; the weekly backup dialog says its folder and how many it keeps (#105)
- Fixed `Approximate` location giving no position (#106)
- Fixed a double tap on `Got it` logging the same find twice (#107)
- Fixed "Logged ... Undo" going missing after the camera closes (#108)
- Fixed reloading the same catalogue giving no sign it was up to date (#109)
- Fixed screen readers not hearing which item a button is for (#110)
- Fixed a white flash before the first frame (#111)

## [0.1.0] - 2026-11-03

Finally got something to track my collections, hehehe. Nothing complicated, nothing full blown, just a little app for a little hobby.

Narrator: he did not, in fact, keep it little, and proceeded to spend ungodly hours on this hobby project for weeks on end.

### Highlights
- I collected a thing but the process of adding it was tedious and time-consuming. So, now, I can just mark it as collected to make sure it doesn’t cause me to lose aura points.
- Only peasants keep looking for nearby cards and stamps via kanji-heavy apps and a 100 different websites and forums. Royalty uses the nearby feature to see collectibles.
- Where can you see the stuff you collected? In your book, of course! Check the My book page for the most clear idea of what you’ve collected, where you did and more information!
- Sometimes, you just find something at random that’s not available on the already awesome app. It’s okay. Nobody’s perfect. Now you can add it yourself.
- Oh no! Your phone fell into a puddle of water, because you slipped on a banana peel that you dropped. It’s okay. Meguri backs up your data.
- Oh! Nihongo ga dekimasu ka? Sasuga na! Nihongo ga jouzu desu ne!
- You can’t find the location or wanna call to check? Who you gonna call? Ask Meguri. It has an answer.
- I wanted a name that felt like a trip around Japan. Meguri (巡り) means going round a circuit, and it's open for anyone under the MIT license.
- Because Google knows enough already.
- The nearby wasn’t nearbying. Now it will.

### Everything in this release
- Added `Got it` to log a find, with or without a photo; the time and position are saved, with `Undo` for a few seconds (#112)
- Added Nearby, with the nearest things you still need and your collections with progress (#113)
- Added My book, with manhole cards by prefecture, station stamps as a stamp book per railway line, and goshuin; mark the ones you already have in one go (#114)
- Added a way to add a goshuin, stamp or card that isn't in the list (#115)
- Added backing up all finds to a file and restoring from a backup (your current data is saved first), with an optional weekly backup to a folder you pick (#116)
- Added loading a catalogue from a spreadsheet file, with a catalogue for Niigata (Nagaoka, Tsubame, Niigata City, Sado and Kashiwazaki cards, and Yahiko, Echigo and Shin'etsu Line stamp books) and Tokyo (#117)
- Added English or Japanese, chosen in the app (#118)
- Added an item page with `Directions` and `Call`; a station says which lines it is on (#119)
- Added a Logs screen with `Export logs`; errors and crashes are saved on the phone (#120)
- Changed the app's name to Meguri (巡り, going round a circuit), under the MIT license (#121)
- Changed Meguri to run with no internet permission, and turned off Android backup and device-to-device transfer (#122)
- Fixed photos taken in the app being deleted after capture (#123)
- Fixed Nearby crashing for items under 1 km (#124)
- Fixed a find logged with a photo losing its position (#125)
- Fixed large text hiding distances, titles and labels (#126)
- Fixed removing a "had before the app" mark without asking first (#127)

[Unreleased]: https://github.com/thisisartman/Meguri/compare/v0.7.4...testing
[0.7.4]: https://github.com/thisisartman/Meguri/releases/tag/v0.7.4
[0.7.3]: https://github.com/thisisartman/Meguri/releases/tag/v0.7.3
[0.7.2]: https://github.com/thisisartman/Meguri/releases/tag/v0.7.2
[0.7.1]: https://github.com/thisisartman/Meguri/releases/tag/v0.7.1
[0.7.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.7.0
[0.6.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.6.0
[0.5.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.5.0
[0.4.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.4.0
[0.3.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.3.0
[0.2.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.2.0
[0.1.0]: https://github.com/thisisartman/Meguri/releases/tag/v0.1.0
