"""Builds data/kyoto-new-lines.json (the station rows refine_kyoto.py adds) from data/kyoto-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-26 tools/trip-catalog/sources/osm-kyoto-stations-2027-01-02.json
    python tools/trip-catalog/build_kyoto_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Kyoto, which had Ekitag rows but no station rows. The
rows go to the regional catalogue (tools/packs/catalogue-regions.csv). The Tokyo and Saitama snapshots are read too, so
the Tokaido Shinkansen's Tokyo stations are checked against their line_seq; refine_kyoto.py adds only Kyoto rows.
"""
from build_tokyo_lines import CSV_PATH, HERE, SNAPSHOTS, main

KYOTO = HERE / "sources" / "osm-kyoto-stations-2027-01-02.json"

if __name__ == "__main__":
    main("kyoto-line-defs.json", HERE / "data" / "kyoto-new-lines.json", "京都府", "Kyoto", "build_kyoto_lines.py",
         snapshots={"京都府": KYOTO, **SNAPSHOTS},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
