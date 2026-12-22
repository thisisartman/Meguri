"""Builds data/saitama-new-lines.json (the station rows refine_saitama.py adds) from data/saitama-line-defs.json.

    python tools/trip-catalog/build_saitama_lines.py [--fetch]

The Tokyo method (build_tokyo_lines.py, which does the work) for the Saitama lines the Tokyo pass did not reach. The
same snapshots (sources/osm-saitama-stations-2026-12-22.json, osm-tokyo-stations-2026-12-22.json) and the same rules:
order from the ja.wikipedia 駅一覧 table, a row for each station whose OSM node lies in Saitama or Tokyo, one item per
station on all its lines, same-name stations within 500 m joined. Prints the Saitama station nodes on no line.
"""
from build_tokyo_lines import HERE, main

if __name__ == "__main__":
    main("saitama-line-defs.json", HERE / "data" / "saitama-new-lines.json", "埼玉県", "Saitama",
         "build_saitama_lines.py")
