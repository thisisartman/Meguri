# Region packs

Since 0.5, the catalogue and the offline map come to the phone as downloads, one prefecture at a time, instead of inside the app. This folder builds those downloads.

## What a pack is

- **Catalogue pack:** one prefecture, one type, as a gzip CSV with the catalogue's own header (`JP-15-manhole.csv.gz`). The app imports it the same way as a catalogue file: it adds and updates by catalogue key and never deletes a find. A station on two lines keeps both rows.
- **Map pack:** one prefecture's OpenStreetMap data from Protomaps as PMTiles (`JP-15-map.pmtiles`), cut along the prefecture's outline widened by about 3 km, so tiles at the coast and border aren't lost.
- **`index.json`:** lists every pack with its prefecture, type, item count, size and SHA-256. The app reads it to show what can be downloaded, checks each file against its checksum, and offers an update when a checksum changes.

The main types (manhole cards, station stamps, Ekitag, dam cards, museum stamps) are marked `core` and come with a prefecture. Roadside stations and goshuin are optional extras.

## Building

```sh
# 1. Map files: join the old combined pack (or download a newer Protomaps build) and cut one file per prefecture
pmtiles extract region.pmtiles map-niigata.pmtiles --region=niigata.geojson --maxzoom=14
# 2. The packs and the index
python3 tools/packs/make_packs.py <catalogue.csv> app/src/main/assets/map/prefectures.json <out> \
    --map JP-15=map-niigata.pmtiles --map JP-13=map-tokyo.pmtiles --map JP-11=map-saitama.pmtiles
```

Running it twice on the same input gives the same files and checksums, so an update only shows for packs that really changed.

## Checked place lists (2026-12)

A prefecture's checked place lists (`Place lists/<Prefecture> <date>/`, kept outside the repository) go into the catalogue before step 2:

```sh
python3 tools/packs/merge_place_lists.py app/src/main/assets/catalogue/trip-niigata.csv "Place lists/Niigata 2026-12-03" JP-15 catalogue-packs.csv
python3 tools/packs/make_packs.py catalogue-packs.csv app/src/main/assets/map/prefectures.json <out> --map JP-15=map-niigata.pmtiles
```

- Stations, dams and roadside stations: a place already in the catalogue keeps its key and Japanese name and takes the list's English name; a new one is added. Goshuin comes from the list's catalogue-format file, with English names from its checked review list. Rows marked `drop` are left out.
- Packs carry **no sources**: `source_url` is empty and the credit and status sentences are taken out of `notes`. The OpenStreetMap and ministry credits are given once, in the data repository's licence file and on the app's About page. The lists' own source columns never reach a pack.
- Every row gets `availability`: `confirmed` where an official list says the thing is handed out there, else `unconfirmed`. Apps that don't know the column ignore it.
- The optional columns of schema 12 (`building_spot`, `handout_status`, `handout_since`, `official_text`, `price_yen`, `line_colour`) go only into packs where a row fills them, so a pack that doesn't use them keeps its bytes and checksum. With the line colours of 2026-12-30 only `JP-11/stations` and `JP-13/stations` changed; with those of 2026-12-31 the Niigata lines have colours too, so `JP-10/stations`, `JP-15/stations` and `JP-15/ekitag` change as well (`python -m unittest tools/packs/test_make_packs.py`).

## Testing on a phone

Debug builds read packs from `http://127.0.0.1:8765/`. Serve the output folder from the laptop and forward the port over USB:

```sh
cd <out> && python3 -m http.server 8765
adb reverse tcp:8765 tcp:8765
```

Release builds read the latest release of the public data repository (see `PACKS_URL` in `app/build.gradle.kts`).
