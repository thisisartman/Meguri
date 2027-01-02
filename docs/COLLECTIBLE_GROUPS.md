# Collectible groups, sub-categories and station tiles

Agreed with the owner on 2026-12-15 from Lunacy boards 13 to 17 (Meguri.free, page Layouts).

## Why

Stations can have more than one Ekitag (celebration, limited and custom designs), and stamps have the same
kinds of variants. Collectors want to file these without the app growing a separate category for each one.
The owner also wants collectibles grouped the way people think of them (stamps, cards, your own), and a
station page that leads with the things themselves.

## Structure

- Places and Spots hold collectibles.
- Each category sits in a group:
  - **Stamps**: Station stamps, Museum stamps, Goshuin, Roadside station stamps.
  - **Cards**: Manhole cards, Dam cards (and your own, such as Ropeway cards).
  - Ekitag is in Stamps, with a small phone mark: Ekitag stamps are digital stamps (owner, 2027-01-02). Until 0.8.5 it
    had a group of its own, Digital.
  - Your own categories pick their group when created (Stamps, Cards, or Your own).
- Any category can have sub-categories. Ekitag starts with "Limited edition" and "Custom design";
  "Regular" means no sub-category. Station stamps and the others start with none; you add your own.

## Data (schema 10 to 11)

- `collection_type.group_key` TEXT: `stamps`, `cards` or null (Your own). A category saved in the Digital group keeps
  `digital`: it is read as Stamps and as collected on the phone (`CollectibleGroups.onPhone`: no Open block, no
  sentence for the staff, the phone mark). Nothing is rewritten, so backups go both ways.
- `collection_type.parent_type` TEXT: null for a category; for a sub-category, the built-in ItemType name
  (for example `EKITAG`) or the id of the parent custom category.
- `item.sub_type_id` TEXT: the sub-category (a `collection_type` id), null for Regular.
- `item.line_name` TEXT: the line a tag or stamp belongs to, as text (private lines such as Tokyo Metro are
  not in the station data).
- Built-in categories get their group from a fixed mapping in code (`CollectibleGroups`).
- The two Ekitag sub-categories are seeded on start when missing, with stable ids.
- Backups carry the columns (the zip holds the database; CSVs and merge rules gain the columns).

## Adding an Ekitag (board 13 A)

A screenshot added at a station opens one "Which tag?" sheet: the line (chips from the station's lines plus
free text; the line read from the picture is already selected but still asked), the design (Regular,
Limited edition, Custom design, + New) and a note. Save adds the photo to the station's Ekitag, or, when that
one is already collected or the user picks another line or design, to a new Ekitag of their own at the same
station.

## Tag page (board 14)

Title "<Station>, <Line>", line and design as chips, the date, the note, then photos.

## Station page (board 16)

- The big collect chips go. A "Collectibles" section shows three tiles: Station stamp, Ekitag (one) and
  Station photo, plus a small "+ Ekitag" tile to add another tag of your own. Extra tags show as tiles once
  added.
- Collected tiles are large, with a check and a small date on the picture. Empty tiles are small and light.
- Round 9 on the phone: only collectibles are tiles in this group, one each, so the page's "N of M" matches them. A
  second photo of a collectible (a card's cover photo) and the station photos sit apart under "Your photos", small,
  with no check, then "+ Station photo".
- Tapping a tile opens its page. The arrow under it, or holding the tile, opens a small menu:
  - empty: Collect, "Collected on…" (a date picker, for a stamp or Ekitag collected on an earlier day; the same
    as the calendar beside Collect in its sheet), Report availability. The station photo tile has no "Collected on…";
  - collected: Details, Report availability.
  - Report availability offers "None here" (marks it on this phone) and "Tell the catalogue" (the availability report form, ending in a ready email; 0.8.5, was the GitHub form).
- The cover swipes through the pictures of the station's collectibles, starting at the cover, and returns to
  the cover when the page is opened again. Tapping the picture opens that collectible's page. A small chip on
  the picture says what it is; it stays in place and its label fades. Dots on the picture count only the
  collectibles that have a picture.

## Your Categories and My Book (boards 15 A, 17)

Grouped under Stamps, Cards and Your own (Digital until 0.8.5), with "Add category" in each group. Sub-categories are
listed under their category with "Add sub-category". My Book uses the same groups, a total per group and
progress per category.

Since 0.8.4 (owner, 2026-12-22, mockup 07 "My Book groups") My Book's "Your Categories" shows only the four groups,
one tile each with a ring, "9 of 375" (or "6 collected", "None yet") and "5 categories". A tile opens the group's
own page (`ui/BookShelfScreen.kt`, route `shelf/{key}`), listing every category in the group, empty ones too, each
with its ring and count, and "Add category" for the group. Spots have no tile of their own: they are the first row of Your own's page
(owner, 2026-12-22), and the Your own tile's ring and counts include them. The counts come from `BookShelves.shelves` (`ui/BookShelves.kt`): what you collected adds up across the group;
the total adds up only the fixed lists, so goshuin, museum stamps, Spots and your own count without a total.

## Not in this change

The Add form still leaves Ekitag out (tags come from screenshots). Nearby filter pills keep their order.
