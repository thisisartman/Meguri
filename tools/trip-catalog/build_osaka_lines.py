"""Builds data/osaka-new-lines.json (the station rows refine_osaka.py adds) from data/osaka-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-27 tools/trip-catalog/sources/osm-osaka-stations-2027-01-02.json
    python tools/trip-catalog/build_osaka_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Osaka, which had Ekitag rows but no station rows. The
rows go to the regional catalogue (tools/packs/catalogue-regions.csv). The Tokyo and Saitama snapshots are read too, so
the Tokaido Shinkansen's Tokyo stations are checked against their line_seq; refine_osaka.py adds only Osaka rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, SNAPSHOTS, main

OSAKA = HERE / "sources" / "osm-osaka-stations-2027-01-02.json"

if __name__ == "__main__":
    main("osaka-line-defs.json", HERE / "data" / "osaka-new-lines.json", "大阪府", "Osaka", "build_osaka_lines.py",
         snapshots={"大阪府": OSAKA, **SNAPSHOTS},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
