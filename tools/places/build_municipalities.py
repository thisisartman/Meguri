"""Builds app/src/main/assets/places/municipalities.csv: every city, town, village and Tokyo special ward in Japan,
for Nearby's offline place search.

Source: OpenStreetMap via the Overpass API (data (c) OpenStreetMap contributors, ODbL; Meguri credits OSM on its About
page). Municipalities are boundary=administrative relations at admin_level 7 (Tokyo's special wards included); level 8
is read only in Tokyo, for any ward tagged there. One request per prefecture, one at a time, with a pause between
requests and a growing wait after a failure. Each prefecture's answer is kept under tools/places/cache/, so a run that
stops part way starts again where it stopped.

Each row: name_ja, name_en, kind (CITY, WARD, TOWN, VILLAGE), prefecture (Japanese), lat, lng (the middle of its box),
south, west, north, east. The prefecture is the one whose outline (assets/map/prefectures.json) holds the middle, else
the prefecture it was asked for.

    python tools/places/build_municipalities.py
"""
import csv
import json
import os
import sys
import time
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
PREFS = os.path.join(ROOT, "app", "src", "main", "assets", "map", "prefectures.json")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "places", "municipalities.csv")
CACHE = os.path.join(HERE, "cache")
ENDPOINTS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
]
AGENT = "Meguri-place-list-builder/1.0 (offline place list for the Meguri app; https://github.com/thisisartman/Meguri)"
PAUSE = 5


def query(code):
    levels = "^(7|8)$" if code == "JP-13" else "^7$"
    return (
        "[out:json][timeout:300];"
        f'area["ISO3166-2"="{code}"]["admin_level"="4"]->.p;'
        f'rel(area.p)["boundary"="administrative"]["admin_level"~"{levels}"]["name"];'
        "out tags center bb;"
    )


def fetch(code):
    path = os.path.join(CACHE, code + ".json")
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    data = urllib.parse.urlencode({"data": query(code)}).encode()
    wait = 30
    for attempt in range(12):
        url = ENDPOINTS[attempt % len(ENDPOINTS)]
        try:
            req = urllib.request.Request(url, data=data, headers={"User-Agent": AGENT})
            with urllib.request.urlopen(req, timeout=360) as r:
                body = json.loads(r.read().decode("utf-8"))
            if not body.get("elements"):
                raise ValueError("no elements: " + str(body.get("remark", ""))[:200])
            os.makedirs(CACHE, exist_ok=True)
            with open(path, "w", encoding="utf-8") as f:
                json.dump(body, f, ensure_ascii=False)
            time.sleep(PAUSE)
            return body
        except Exception as e:  # noqa: BLE001 - any failure waits and tries the next server
            print(f"{code}: {url} failed ({e}); waiting {wait} s", flush=True)
            time.sleep(wait)
            wait = min(wait * 2, 600)
    raise SystemExit(f"{code}: gave up")


def inside(lng, lat, ring):
    hit = False
    j = len(ring) - 1
    for i in range(len(ring)):
        xi, yi = ring[i]
        xj, yj = ring[j]
        if (yi > lat) != (yj > lat) and lng < (xj - xi) * (lat - yi) / (yj - yi) + xi:
            hit = not hit
        j = i
    return hit


def kind(name):
    return {"市": "CITY", "区": "WARD", "町": "TOWN", "村": "VILLAGE"}.get(name[-1:])


def english(tags):
    for k in ("name:en", "name:ja-Latn", "name:ja_rm"):
        v = tags.get(k)
        if v:
            return v.strip()
    return ""


def main():
    with open(PREFS, encoding="utf-8") as f:
        prefs = json.load(f)
    rows = {}
    for p in prefs:
        body = fetch(p["code"])
        n = 0
        for e in body["elements"]:
            t = e.get("tags", {})
            name = t.get("name", "").strip()
            k = kind(name)
            c = e.get("center")
            b = e.get("bounds")
            if not k or not c or not b:
                continue
            # Wards of a big city (新潟市中央区) are level 8 outside Tokyo and not asked for; in Tokyo only 区 at 8
            if t.get("admin_level") == "8" and k != "WARD":
                continue
            lat, lng = c["lat"], c["lon"]
            pref = next((q["ja"] for q in prefs if any(inside(lng, lat, r) for r in q["rings"])), None)
            if e["id"] in rows and pref is None:
                continue
            rows[e["id"]] = [
                name, english(t), k, pref or p["ja"],
                f"{lat:.4f}", f"{lng:.4f}",
                f"{b['minlat']:.4f}", f"{b['minlon']:.4f}", f"{b['maxlat']:.4f}", f"{b['maxlon']:.4f}",
            ]
            n += 1
        print(f"{p['code']} {p['ja']}: {n}", flush=True)
    order = {q["ja"]: i for i, q in enumerate(prefs)}
    out = sorted(rows.values(), key=lambda r: (order.get(r[3], 99), r[0]))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["name_ja", "name_en", "kind", "prefecture", "lat", "lng", "south", "west", "north", "east"])
        w.writerows(out)
    print(f"{len(out)} places written to {OUT}")


if __name__ == "__main__":
    sys.exit(main())
