"""Builds data/okayama-new-lines.json (the station rows refine_okayama.py adds) from data/okayama-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-33 tools/trip-catalog/sources/osm-okayama-stations-2027-01-02.json
    python tools/trip-catalog/build_okayama_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Okayama, which had no pack before. The rows go to the
regional catalogue (tools/packs/catalogue-regions.csv); only its own snapshot is read, so a
station of the same name elsewhere is never taken; refine_okayama.py adds only Okayama rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, main

SNAPSHOT = HERE / "sources" / "osm-okayama-stations-2027-01-02.json"

if __name__ == "__main__":
    main("okayama-line-defs.json", HERE / "data" / "okayama-new-lines.json", "岡山県", "Okayama", "build_okayama_lines.py",
         snapshots={"岡山県": SNAPSHOT},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
