"""Builds data/aichi-new-lines.json (the station rows refine_aichi.py adds) from data/aichi-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-23 tools/trip-catalog/sources/osm-aichi-stations-2027-01-02.json
    python tools/trip-catalog/build_aichi_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Aichi, which had Ekitag rows but no station rows. The
rows go to the regional catalogue (tools/packs/catalogue-regions.csv). The Tokyo and Saitama snapshots are read too, so
the Tokaido Shinkansen's Tokyo stations are checked against their line_seq; refine_aichi.py adds only Aichi rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, SNAPSHOTS, main

AICHI = HERE / "sources" / "osm-aichi-stations-2027-01-02.json"

if __name__ == "__main__":
    main("aichi-line-defs.json", HERE / "data" / "aichi-new-lines.json", "愛知県", "Aichi", "build_aichi_lines.py",
         snapshots={"愛知県": AICHI, **SNAPSHOTS},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
