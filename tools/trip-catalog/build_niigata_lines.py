"""Builds data/niigata-new-lines.json (the station rows refine_niigata.py adds) from data/niigata-line-defs.json.

    python tools/trip-catalog/build_niigata_lines.py [--fetch]

Inputs, in sources/ (not committed, like the other snapshots):
- osm-niigata-lines-2026-12-22.json: from fetch_osm_lines.py JP-15 (station nodes inside Niigata).
- wiki/<article>.json: ja.wikipedia wikitext of each line's article; --fetch saves missing ones (one request every 6 s).

For each line: the 駅一覧 table's stations in order, cut to 'from'/'to', without 'drop'. line_seq is the position in
what is left. A station gets a row when an OSM railway=station/halt node with its name lies inside Niigata. A station
already in the catalogue CSV keeps that row's name, romaji and position (a second line row of one item must match the
first), and is reported if its OSM node is more than 1 km away (that would be a different station of the same name).
Prints each line, the Niigata station nodes on no line, and stations within 300 m of another under another name.
"""
import csv
import json
import math
import re
import sys
import time
import unicodedata
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).parent
SNAPSHOT = HERE / "sources" / "osm-niigata-lines-2026-12-22.json"
WIKI = HERE / "sources" / "wiki"
CSV_PATH = HERE.parent.parent / "app" / "src" / "main" / "assets" / "catalogue" / "trip-niigata.csv"
OUT = HERE / "data" / "niigata-new-lines.json"
OSM_NOTE = "Map data © OpenStreetMap contributors."
STAMP_NOTE = "Paper stamp not confirmed at this station."
MACRONS = str.maketrans("ŌōŪūĀāĒēĪī", "OoUuAaEeIi")


def norm(name):
    """Comparable form of a station name: NFKC, no trailing 駅, ヶ/ケ alike."""
    n = unicodedata.normalize("NFKC", name).strip().removesuffix("駅")
    return n.replace("ヶ", "ケ").replace("ヵ", "ケ")


def metres(lat1, lng1, lat2, lng2):
    return 6371000 * math.hypot(math.radians(lat2 - lat1), math.radians(lng2 - lng1) * math.cos(math.radians(lat1)))


def fetch_wiki(title):
    path = WIKI / f"{title}.json"
    if path.exists():
        return
    q = urllib.parse.urlencode({"action": "query", "prop": "revisions", "rvprop": "content|timestamp|ids",
                                "rvslots": "main", "format": "json", "formatversion": "2", "redirects": "1",
                                "titles": title})
    req = urllib.request.Request("https://ja.wikipedia.org/w/api.php?" + q,
                                 headers={"User-Agent": "meguri-catalogue-build/0.2 (station order check)"})
    with urllib.request.urlopen(req, timeout=60) as r:
        page = json.loads(r.read().decode("utf-8"))["query"]["pages"][0]
    rev = page["revisions"][0]
    WIKI.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps({"title": page["title"], "revid": rev["revid"], "timestamp": rev["timestamp"],
                                "text": rev["slots"]["main"]["content"]}, ensure_ascii=False), encoding="utf-8")
    print("saved", path)
    time.sleep(6)


CELL = re.compile(r"^[|!][^|\n\[]*?\|?\s*(?:'''|\{\{[^}]*\}\}\s*)*\[\[([^\]|#]+?駅)(?:\s*\([^)]*\))?(?:\|([^\]]+))?\]\]", re.M)


def wiki_tables(title):
    """Station names of each subsection under 駅一覧, in table order: {subsection: [name, ...]}."""
    t = json.loads((WIKI / f"{title}.json").read_text(encoding="utf-8"))["text"]
    heads = [(m.start(), m.group(2).strip(), len(m.group(1))) for m in re.finditer(r"^(=+)\s*(.+?)\s*=+\s*$", t, re.M)]
    start = next(i for i, h in enumerate(heads) if h[1] == "駅一覧")
    level = heads[start][2]
    end = next((p for p, _, lv in heads[start + 1:] if lv <= level), len(t))
    tables, title_now = {}, "駅一覧"
    for p in re.split(r"^(=+\s*.+?\s*=+)\s*$", t[heads[start][0]:end], flags=re.M):
        if re.match(r"^=+", p):
            title_now = p.strip("= ")
            continue
        names = []
        for row in re.split(r"\n\|-", p):
            m = CELL.search(row)
            if m:
                name = re.sub(r"\s*\(.*\)$", "", m.group(1))
                if not names or names[-1] != name:
                    names.append(name)
        if names:
            tables[title_now] = names
    return tables


def wiki_rev(title):
    d = json.loads((WIKI / f"{title}.json").read_text(encoding="utf-8"))
    return {"article": d["title"], "revid": d["revid"], "timestamp": d["timestamp"]}


def line_order(d):
    tables = wiki_tables(d["wiki"])
    names = list(tables[d["table"]])
    if "then" in d:
        more = tables[d["then"]]
        names += more[1:] if more[0] == names[-1] else more
    names = [n for n in names if n not in d.get("drop", [])]
    if "from" in d:
        names = names[names.index(d["from"]):]
    if "to" in d:
        names = names[:names.index(d["to"]) + 1]
    return names


def main():
    defs = json.loads((HERE / "data" / "niigata-line-defs.json").read_text(encoding="utf-8"))
    if "--fetch" in sys.argv:
        for d in defs["lines"]:
            fetch_wiki(d["wiki"])
    nodes = [s for s in json.loads(SNAPSHOT.read_text(encoding="utf-8"))["stations"] if s["tags"].get("name")]
    by_name = {}
    for n in nodes:
        by_name.setdefault(norm(n["tags"]["name"]), []).append(n)
    with open(CSV_PATH, encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
    known = {}
    for r in rows:
        if r["type"] == "EKI_STAMP":
            known.setdefault(norm(r["name_ja"]), r)
    used, out, problems = set(), [], []
    for d in defs["lines"]:
        order = line_order(d)
        stations = []
        for seq, name in enumerate(order, 1):
            cands = by_name.get(norm(name), [])
            if not cands:
                continue
            k = known.get(norm(name))
            if k:
                lat, lng = float(k["lat"]), float(k["lng"])
                node = min(cands, key=lambda n: metres(lat, lng, n["lat"], n["lon"]))
                dist = metres(lat, lng, node["lat"], node["lon"])
                if dist > 1000:
                    problems.append(f"{d['line_id']} {name}: catalogue row is {dist:.0f} m from the OSM node: another station?")
                st = {"name_ja": k["name_ja"], "name_romaji": k["name_romaji"], "seq": seq, "lat": k["lat"], "lng": k["lng"],
                      "osm_node": node["id"], "existing": True}
            else:
                # Two nodes of one station (two operators): the JR East one, else the first
                node = next((n for n in cands if "東日本" in n["tags"].get("operator", "")), cands[0])
                en = node["tags"].get("name:en")
                ja = node["tags"]["name"] + "駅"
                ro = defs["romaji"].get(ja) or (f"{en.translate(MACRONS)} Station" if en else None)
                if ro is None:
                    problems.append(f"{d['line_id']} {ja}: no romaji")
                st = {"name_ja": ja, "name_romaji": ro, "seq": seq, "lat": f"{node['lat']:.6f}", "lng": f"{node['lon']:.6f}",
                      "osm_node": node["id"]}
                if len(cands) > 1:
                    far = max(metres(node["lat"], node["lon"], c["lat"], c["lon"]) for c in cands)
                    st["nodes"] = len(cands)
                    if far > 500:
                        problems.append(f"{d['line_id']} {ja}: {len(cands)} same-name nodes up to {far:.0f} m apart")
            if name in d.get("note_at", []):
                st["note"] = d["note"]
            used.update(c["id"] for c in cands)
            stations.append(st)
        out.append({k: d[k] for k in ("line_id", "line_name_ja", "line_name_romaji")} | {"order_from": wiki_rev(d["wiki"]),
                   "stations": stations})
        print(f"{d['line_id']:24} {len(stations):3} in Niigata of {len(order)}: "
              + " ".join(f"{s['seq']}:{s['name_ja'].removesuffix('駅')}{'' if s.get('existing') else '+'}" for s in stations))
    # Stations of the existing lines count as placed
    on_lines = {norm(r["name_ja"]) for r in rows if r["type"] == "EKI_STAMP" and r["line_id"]}
    left = [n for n in nodes if n["id"] not in used and norm(n["tags"]["name"]) not in on_lines]
    print("Niigata station nodes on no line:", ", ".join(f"{n['tags']['name']} ({n['id']})" for n in left) or "none")
    # A missed transfer: a new station close to another catalogue or new station under another name
    every = [(r["name_ja"], float(r["lat"]), float(r["lng"])) for r in rows if r["type"] == "EKI_STAMP" and r["lat"]]
    every += [(s["name_ja"], float(s["lat"]), float(s["lng"])) for l in out for s in l["stations"]]
    for l in out:
        for s in l["stations"]:
            for name, la, ln in every:
                if norm(name) != norm(s["name_ja"]) and metres(float(s["lat"]), float(s["lng"]), la, ln) < 300:
                    problems.append(f"{s['name_ja']} is within 300 m of {name}")
    for p in sorted(set(problems)):
        print("CHECK:", p)
    OUT.write_text(json.dumps({
        "about": "Built by build_niigata_lines.py from data/niigata-line-defs.json, ja.wikipedia (order) and OpenStreetMap "
                 "(positions, sources/osm-niigata-lines-2026-12-22.json); do not edit by hand. 'existing': the station was "
                 "already in the catalogue, and its row's name, romaji and position are kept.",
        "notes": f"{STAMP_NOTE} {OSM_NOTE}", "source_url": "https://www.openstreetmap.org",
        "lines": out}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{sum(len(l['stations']) for l in out)} line rows -> {OUT}")


if __name__ == "__main__":
    main()
