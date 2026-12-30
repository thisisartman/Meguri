"""Saves one prefecture's railway station, halt and tram stop nodes from OpenStreetMap (Overpass), without routes.

    python tools/trip-catalog/fetch_osm_stations.py JP-11 tools/trip-catalog/sources/osm-saitama-stations-2026-12-22.json

fetch_osm_lines.py also saves the route relations, which is too much for a whole second prefecture, and it leaves out
tram stops (railway=tram_stop: the Toden Arakawa Line). Same politeness: one request, a wait and a retry on a busy
server, nothing fetched when the output exists.
"""
import json
import sys
import time
from pathlib import Path

from fetch_osm_lines import fetch

QUERY = """[out:json][timeout:300];
area["ISO3166-2"="{code}"]->.a;
node(area.a)[railway~"^(station|halt|tram_stop)$"];
out body;
"""


def main(code, out):
    out = Path(out)
    if out.exists():
        print("cached:", out)
        return
    els = fetch(QUERY.replace("{code}", code))["elements"]
    snap = {
        "about": f"OpenStreetMap (ODbL) via Overpass, read {time.strftime('%Y-%m-%d')}: railway stations, halts and tram "
                 f"stops inside {code}.",
        "query": QUERY.replace("{code}", code),
        "stations": [{"id": e["id"], "lat": e["lat"], "lon": e["lon"], "tags": e.get("tags", {})} for e in els
                     if e["type"] == "node"],
    }
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(snap, ensure_ascii=False, indent=0) + "\n", encoding="utf-8")
    print(f"{len(snap['stations'])} nodes -> {out}")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
