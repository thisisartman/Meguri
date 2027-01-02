"""Builds data/shizuoka-new-lines.json (the station rows refine_shizuoka.py adds) from data/shizuoka-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-22 tools/trip-catalog/sources/osm-shizuoka-stations-2027-01-02.json
    python tools/trip-catalog/build_shizuoka_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Shizuoka, which had no pack before. The rows go to the
regional catalogue (tools/packs/catalogue-regions.csv); only its own snapshot is read, so a
station of the same name elsewhere is never taken; refine_shizuoka.py adds only Shizuoka rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, main

SNAPSHOT = HERE / "sources" / "osm-shizuoka-stations-2027-01-02.json"

if __name__ == "__main__":
    main("shizuoka-line-defs.json", HERE / "data" / "shizuoka-new-lines.json", "静岡県", "Shizuoka", "build_shizuoka_lines.py",
         snapshots={"静岡県": SNAPSHOT},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
