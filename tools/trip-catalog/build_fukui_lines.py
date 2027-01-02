"""Builds data/fukui-new-lines.json (the station rows refine_fukui.py adds) from data/fukui-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-18 tools/trip-catalog/sources/osm-fukui-stations-2027-01-02.json
    python tools/trip-catalog/build_fukui_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Fukui, which had no pack before. The rows go to the
regional catalogue (tools/packs/catalogue-regions.csv); only its own snapshot is read, so a
station of the same name elsewhere is never taken; refine_fukui.py adds only Fukui rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, main

SNAPSHOT = HERE / "sources" / "osm-fukui-stations-2027-01-02.json"

if __name__ == "__main__":
    main("fukui-line-defs.json", HERE / "data" / "fukui-new-lines.json", "福井県", "Fukui", "build_fukui_lines.py",
         snapshots={"福井県": SNAPSHOT},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
