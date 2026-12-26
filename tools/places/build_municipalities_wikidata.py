"""Fallback for build_municipalities.py when the Overpass servers are down: the same CSV from Wikidata (CC0), one
SPARQL request. Wikidata gives each municipality's point but no boundary, so south/north and west/east are the point
itself (Nearby then shows the town at town level, as for a city whose items sit at one spot).

Kinds: city of Japan (Q494721), town of Japan (Q1059478), village of Japan (Q4174776), special ward of Tokyo
(Q5327704), and the kinds of city under it (designated, core, special); dissolved ones (P576) are left out. The prefecture is the prefecture of Japan (Q50337) it is inside (P131,
followed up through districts and subprefectures).

    python tools/places/build_municipalities_wikidata.py
"""
import csv
import json
import os
import re
import sys
import time
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
PREFS = os.path.join(ROOT, "app", "src", "main", "assets", "map", "prefectures.json")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "places", "municipalities.csv")
CACHE = os.path.join(HERE, "cache", "wikidata.json")
AGENT = "Meguri-place-list-builder/1.0 (offline place list for the Meguri app; https://github.com/thisisartman/Meguri)"
QUERY = """
SELECT DISTINCT ?item ?ja ?en ?prefJa ?coord ?kind WHERE {
  VALUES (?cls ?kind) {
    (wd:Q494721 "CITY") (wd:Q1137833 "CITY") (wd:Q1145012 "CITY") (wd:Q1749269 "CITY") (wd:Q10840672 "CITY") (wd:Q9391358 "CITY")
    (wd:Q1059478 "TOWN") (wd:Q4174776 "VILLAGE") (wd:Q5327704 "WARD")
  }
  ?item wdt:P31 ?cls ; wdt:P625 ?coord .
  MINUS { ?item wdt:P576 [] }
  ?item rdfs:label ?ja . FILTER(LANG(?ja) = "ja")
  OPTIONAL { ?item rdfs:label ?en . FILTER(LANG(?en) = "en") }
  ?item wdt:P131+ ?pref . ?pref wdt:P31 wd:Q50337 ; rdfs:label ?prefJa . FILTER(LANG(?prefJa) = "ja")
}
"""
SUFFIX = {"CITY": "市", "TOWN": "町", "VILLAGE": "村", "WARD": "区"}


def plain(s):
    """Romaji as Meguri writes it: Tokamachi, without long-vowel marks."""
    return s.translate(str.maketrans("āēīōūĀĒĪŌŪôûÔÛ", "aeiouAEIOUouOU"))


def fetch():
    if os.path.exists(CACHE):
        with open(CACHE, encoding="utf-8") as f:
            return json.load(f)
    url = "https://query.wikidata.org/sparql?" + urllib.parse.urlencode({"query": QUERY, "format": "json"})
    wait = 30
    for _ in range(6):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": AGENT, "Accept": "application/sparql-results+json"})
            with urllib.request.urlopen(req, timeout=300) as r:
                body = json.loads(r.read().decode("utf-8"))
            os.makedirs(os.path.dirname(CACHE), exist_ok=True)
            with open(CACHE, "w", encoding="utf-8") as f:
                json.dump(body, f, ensure_ascii=False)
            return body
        except Exception as e:  # noqa: BLE001
            print(f"Wikidata failed ({e}); waiting {wait} s", flush=True)
            time.sleep(wait)
            wait = min(wait * 2, 600)
    raise SystemExit("gave up")


def main():
    with open(PREFS, encoding="utf-8") as f:
        prefs = [p["ja"] for p in json.load(f)]
    body = fetch()
    rows = {}
    for b in body["results"]["bindings"]:
        ja = b["ja"]["value"].strip()
        kind = b["kind"]["value"]
        pref = b["prefJa"]["value"].strip()
        if pref not in prefs or not ja.endswith(SUFFIX[kind]):
            continue
        m = re.match(r"Point\(([-\d.]+) ([-\d.]+)\)", b["coord"]["value"])
        if not m:
            continue
        lng, lat = float(m.group(1)), float(m.group(2))
        en = plain(b.get("en", {}).get("value", "").strip())
        key = (pref, ja)
        # One row per town; several points for one (old town hall and new) keep the first
        if key in rows:
            continue
        rows[key] = [ja, en, kind, pref, f"{lat:.4f}", f"{lng:.4f}", f"{lat:.4f}", f"{lng:.4f}", f"{lat:.4f}", f"{lng:.4f}"]
    order = {p: i for i, p in enumerate(prefs)}
    out = sorted(rows.values(), key=lambda r: (order[r[3]], r[0]))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(["name_ja", "name_en", "kind", "prefecture", "lat", "lng", "south", "west", "north", "east"])
        w.writerows(out)
    kinds = {}
    for r in out:
        kinds[r[2]] = kinds.get(r[2], 0) + 1
    print(f"{len(out)} places written to {OUT}: {kinds}")


if __name__ == "__main__":
    sys.exit(main())
