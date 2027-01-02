"""Builds data/gunma-new-lines.json (the station rows refine_gunma.py adds) from data/gunma-line-defs.json.

    python tools/trip-catalog/fetch_osm_stations.py JP-10 tools/trip-catalog/sources/osm-gunma-stations-2027-01-02.json
    python tools/trip-catalog/build_gunma_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for Gunma, with the Gunma snapshot beside the Tokyo and
Saitama ones: the Takasaki, Hachiko, Isesaki (TOBU_SKYTREE), Tobu Nikko and Hokuriku Shinkansen lines are built over
their whole length, and every station already on them must keep its line_seq (the build stops otherwise). Stations in
Gunma, Saitama or Tokyo get rows; Tochigi, Nagano and Chiba have no pack. Keys already published in another
prefecture's pack (tools/packs/catalogue-regions.csv) are not made again. Prints the Gunma station nodes on no line.
"""
from build_tokyo_lines import CSV_PATH, HERE, SNAPSHOTS, main

GUNMA = HERE / "sources" / "osm-gunma-stations-2027-01-02.json"

if __name__ == "__main__":
    main("gunma-line-defs.json", HERE / "data" / "gunma-new-lines.json", "群馬県", "Gunma", "build_gunma_lines.py",
         snapshots={"群馬県": GUNMA, **SNAPSHOTS},
         csv_paths=[CSV_PATH, HERE.parent / "packs" / "catalogue-regions.csv"])
