"""Saves one prefecture's railway stations and the train route relations through them from OpenStreetMap (Overpass).

    python tools/trip-catalog/fetch_osm_lines.py JP-15 tools/trip-catalog/sources/osm-niigata-lines-2026-12-22.json

The output has three lists: `stations` (railway=station/halt nodes inside the prefecture), `routes` (route=train
relations with a member stop or station inside it, members in relation order) and `stops` (every node member of
those relations, inside the prefecture or not, so a line's order can be counted from its first station). One request
at a time; on a busy server (429/502/503/504) it waits and tries again, as the Overpass usage policy asks. An
existing output is not fetched again.

    python tools/trip-catalog/fetch_osm_lines.py --colours JP-13 <out.json>

saves, instead, the tags of every rail route relation (train, subway, tram, monorail, light rail, funicular, and the
railway relations of the track, as OSM maps many JR, Shinkansen and private lines) with a member inside the prefecture, and the route_master relations above them with their member lists. Their `colour` tags
are what `line_colours.py` writes into the catalogue.
"""
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

URL = "https://overpass-api.de/api/interpreter"
AGENT = "meguri-catalogue-build/0.2 (station stamp catalogue; one request at a time)"

QUERY = """[out:json][timeout:300];
area["ISO3166-2"="{code}"]->.a;
node(area.a)[railway~"^(station|halt)$"]->.s;
node(area.a)[public_transport=stop_position][train=yes]->.p;
.s out body;
rel(bn.s)[type=route][route=train]->.r1;
rel(bn.p)[type=route][route=train]->.r2;
(.r1; .r2;)->.r;
.r out body;
node(r.r);
out body;
"""

COLOUR_QUERY = """[out:json][timeout:300];
area["ISO3166-2"="{code}"]->.a;
rel(area.a)[type=route][route~"^(train|subway|tram|monorail|light_rail|funicular|railway)$"]->.r;
.r out tags;
rel(br.r)[type=route_master]->.m;
.m out body;
"""


def fetch(query):
    data = urllib.parse.urlencode({"data": query}).encode()
    req = urllib.request.Request(URL, data=data, headers={"User-Agent": AGENT})
    wait = 60
    for attempt in range(5):
        try:
            with urllib.request.urlopen(req, timeout=360) as r:
                return json.loads(r.read())
        except urllib.error.HTTPError as e:
            if e.code not in (429, 502, 503, 504) or attempt == 4:
                raise
            print(f"HTTP {e.code}, waiting {wait} s")
            time.sleep(wait)
            wait *= 2


def colours(code, out):
    out = Path(out)
    if out.exists():
        print("cached:", out)
        return
    els = fetch(COLOUR_QUERY.replace("{code}", code))["elements"]
    rels = [e for e in els if e["type"] == "relation"]
    snap = {
        "about": f"OpenStreetMap (ODbL) via Overpass, read {time.strftime('%Y-%m-%d')}: rail route relations with a member "
                 f"inside {code} (tags only) and their route_master relations (tags and route members).",
        "query": COLOUR_QUERY.replace("{code}", code),
        "routes": [{"id": e["id"], "tags": e.get("tags", {})} for e in rels if e.get("tags", {}).get("type") == "route"],
        "masters": [{"id": e["id"], "tags": e.get("tags", {}),
                     "routes": [m["ref"] for m in e.get("members", []) if m["type"] == "relation"]}
                    for e in rels if e.get("tags", {}).get("type") == "route_master"],
    }
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(snap, ensure_ascii=False, indent=0) + "\n", encoding="utf-8")
    print(f"{len(snap['routes'])} routes, {len(snap['masters'])} route masters -> {out}")


def main(code, out):
    out = Path(out)
    if out.exists():
        print("cached:", out)
        return
    els = fetch(QUERY.replace("{code}", code))["elements"]
    # The first block of nodes is the stations inside the prefecture; relations follow, then their node members
    first_rel = next(i for i, e in enumerate(els) if e["type"] == "relation")
    inside = [e for e in els[:first_rel] if e["type"] == "node"]
    routes = [e for e in els if e["type"] == "relation"]
    stops = {e["id"]: e for e in els[first_rel:] if e["type"] == "node"}
    snap = {
        "about": f"OpenStreetMap (ODbL) via Overpass, read {time.strftime('%Y-%m-%d')}: railway stations inside {code}, "
                 "the route=train relations through them, and those relations' node members.",
        "query": QUERY.replace("{code}", code),
        "stations": [{"id": e["id"], "lat": e["lat"], "lon": e["lon"], "tags": e.get("tags", {})} for e in inside],
        "routes": [{"id": e["id"], "tags": e.get("tags", {}),
                    "members": [{"ref": m["ref"], "role": m["role"]} for m in e["members"] if m["type"] == "node"]}
                   for e in routes],
        "stops": [{"id": e["id"], "lat": e["lat"], "lon": e["lon"], "tags": e.get("tags", {})} for e in stops.values()],
    }
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(json.dumps(snap, ensure_ascii=False, indent=0) + "\n", encoding="utf-8")
    print(f"{len(snap['stations'])} stations, {len(snap['routes'])} routes, {len(snap['stops'])} stops -> {out}")


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "--colours":
        colours(sys.argv[2], sys.argv[3])
        sys.exit()
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
