"""Builds data/hiroshima-new-lines.json (the station rows refine_hiroshima.py adds) from data/hiroshima-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-34 tools/trip-catalog/sources/osm-hiroshima-stations-2027-01-02.json
    python tools/trip-catalog/build_hiroshima_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Hiroshima, which had no pack before. The rows go to the
regional catalogue (tools/packs/catalogue-regions.csv); only its own snapshot is read, so a
station of the same name elsewhere is never taken; refine_hiroshima.py adds only Hiroshima rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, main

SNAPSHOT = HERE / "sources" / "osm-hiroshima-stations-2027-01-02.json"

if __name__ == "__main__":
    main("hiroshima-line-defs.json", HERE / "data" / "hiroshima-new-lines.json", "広島県", "Hiroshima", "build_hiroshima_lines.py",
         snapshots={"広島県": SNAPSHOT},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
