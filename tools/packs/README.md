# Region packs

Since 0.5, the catalogue and the offline map come to the phone as downloads, one prefecture at a time, instead of inside the app. This folder builds those downloads.

## What a pack is

- **Catalogue pack:** one prefecture, one type, as a gzip CSV with the catalogue's own header (`JP-15-manhole.csv.gz`). The app imports it the same way as a catalogue file: it adds and updates by catalogue key and never deletes a find. A station on two lines keeps both rows.
- **Map pack:** one prefecture's OpenStreetMap data from Protomaps as PMTiles (`JP-15-map.pmtiles`), cut along the prefecture's outline widened by about 3 km, so tiles at the coast and border aren't lost.
- **`index.json`:** lists every pack with its prefecture, type, item count, size and SHA-256, and each prefecture's version (below). The app reads it to show what can be downloaded, checks each file against its checksum, and offers an update when a checksum changes.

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

## The regional catalogue (2027-01)

Prefectures the app does not bundle (Ibaraki, Aichi, Kyoto, Osaka and later ones) keep their rows in `catalogue-regions.csv`, not in the app's `trip-niigata.csv`, so adding them changes no app asset or test. It has the bundled header plus `availability`, and was seeded from the published packs' station-stamp and Ekitag rows (`seed_regions.py <release> catalogue-regions.csv JP-08 JP-23 JP-26 JP-27`, which refuses to overwrite). The trip-catalog scripts write to it as to the bundled file. For a build, join the two:

```sh
python3 tools/packs/join_catalogues.py app/src/main/assets/catalogue/trip-niigata.csv tools/packs/catalogue-regions.csv <joined.csv>
```

`join_catalogues.py` refuses a prefecture and type found in both files, and a key used in two prefectures, except the two already published (`EKI_STAMP:京橋駅` in Tokyo and Osaka, `EKI_STAMP:新田駅` in Saitama and Kyoto).

Maps of the prefectures new in v2.5 (Fukui JP-18, Shizuoka JP-22, Okayama JP-33, Hiroshima JP-34) were cut from the Protomaps build of 2026-12-30 along `tools/map-pack/regions/<code>-region.geojson`: the union of the prefecture's municipal boundaries (OSM, admin level 7) and the app's ring in `prefectures.json`, each widened 3 km, as the Ibaraki map. Every station row of the prefecture lies inside it.

```sh
pmtiles extract https://build.protomaps.com/20261230.pmtiles JP-18-map.pmtiles --region=tools/map-pack/regions/JP-18-region.geojson --maxzoom=14
python3 tools/packs/make_packs.py <joined.csv> app/src/main/assets/map/prefectures.json <out> --map JP-18=JP-18-map.pmtiles
```

Sizes: Fukui 16 MB, Shizuoka 46 MB, Okayama 35 MB, Hiroshima 38 MB.

## Region versions (2026-12, #394)

Each prefecture has a version, `MAJOR.MINOR.PATCH`, in `index.json` under `"regions"` (`{"JP-15": "2.1.0", ...}`). The app shows it on the region's Catalogue row when an update is waiting ("2.1 → 2.2"). Give the last release's `index.json` to the build and it works the versions out by comparing each prefecture's packs with that release:

```sh
python3 tools/packs/make_packs.py <catalogue.csv> app/src/main/assets/map/prefectures.json <out> --map ... --previous <last release>/index.json
# or, for a release folder put together by other means, stamp its finished index in place:
python3 tools/packs/region_versions.py <out>/index.json <last release>/index.json
```

| What changed in the prefecture | Version | Example |
|---|---|---|
| New to the list | 1.0.0 | |
| A kind of place added or taken away (a catalogue pack new or gone) | MAJOR | 2.1.3 → 3.0.0 |
| More places in a pack (its item count went up) | MINOR | 2.1.3 → 2.2.0 |
| Any other change to a file: fixes, places taken out, a new map | PATCH | 2.1.3 → 2.1.4 |
| Nothing | Stays | 2.1.3 |

- The first release that carries versions starts every prefecture already in the last release at 1.0.0 and applies the rules to it, so a prefecture that changed in that release starts at 1.0.1, 1.1.0 or 2.0.0.
- The rules read the two lists only, not the files: one place added and another taken out in the same pack keeps the count, so it reads as PATCH. Bump by hand in `index.json` when that matters.
- Stamp the index that is published. A step that rewrites `index.json` after the build (such as a script that carries packs over from the last release) must keep `"regions"` or run `region_versions.py` again on its result.
- `"format"` stays 1. Apps before 0.8.5 don't read `"regions"` and keep comparing checksums, as do newer ones for a prefecture without a version.
- Tests: `python3 -m unittest discover -s tools/packs -p "test_*.py"`.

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
