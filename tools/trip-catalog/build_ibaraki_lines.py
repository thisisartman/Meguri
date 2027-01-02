"""Builds data/ibaraki-new-lines.json (the station rows refine_ibaraki.py adds) from data/ibaraki-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-08 tools/trip-catalog/sources/osm-ibaraki-stations-2027-01-02.json
    python tools/trip-catalog/build_ibaraki_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for the Ibaraki lines the Ibaraki pack lacks: the private
railways and the Ibaraki part of the Tsukuba Express. Ibaraki's stations are in the regional catalogue
(tools/packs/catalogue-regions.csv, from the published pack), so a station already there (Mito, Toride, Shimodate,
Katsuta, Kashima-Jingu, Ryugasaki-shi) is the same item on its new lines. The Tokyo and Saitama snapshots are read too,
so the Tsukuba Express's stations there are checked against their line_seq; refine_ibaraki.py adds only the Ibaraki
rows. Prints the Ibaraki station nodes on no line.
"""
from build_tokyo_lines import CSV_PATH, HERE, SNAPSHOTS, main

IBARAKI = HERE / "sources" / "osm-ibaraki-stations-2027-01-02.json"

if __name__ == "__main__":
    main("ibaraki-line-defs.json", HERE / "data" / "ibaraki-new-lines.json", "茨城県", "Ibaraki", "build_ibaraki_lines.py",
         snapshots={"茨城県": IBARAKI, **SNAPSHOTS},
         csv_paths=[HERE.parent / "packs" / "catalogue-regions.csv", CSV_PATH])
