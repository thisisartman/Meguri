"""Builds data/tokyo-new-lines.json (the station rows refine_tokyo.py adds) from data/tokyo-line-defs.json.

    python tools/trip-catalog/build_tokyo_lines.py [--fetch]

The Niigata method (build_niigata_lines.py) for Tokyo, where many operators share station names. Inputs, in sources/
(not committed, like the other snapshots):
- osm-tokyo-stations-2026-12-22.json, osm-saitama-stations-2026-12-22.json: from fetch_osm_stations.py JP-13 / JP-11
  (station, halt and tram stop nodes; Saitama has a pack too, so a line that runs on into Saitama keeps those stations).
- wiki/<article>.json: ja.wikipedia wikitext of each line's article; --fetch saves missing ones (one request every 6 s).

For each line: the 駅一覧 table's stations in order (or 'order'), cut to 'from'/'to', without 'drop'; line_seq is the
position in what is left. A station gets a row when an OSM node of its name lies in Tokyo or Saitama. Of several
nodes of one name, the one whose operator runs the line, else the one nearest the line's previous station.

One station is one item (catalog key) on all its lines. A station joins an item of the same name (in the catalogue,
or made earlier in this run) when the item is within MERGE_M of the chosen node: same-name stations of different
operators at one place are a transfer. Further away it is a station of its own; if its plain key is taken, its key
names the line, e.g. "EKI_STAMP:白山駅 (都営三田線)". Prints each line, every station of the order with no node
between two kept ones (an error unless explained), the Tokyo station nodes on no line, merges further than 250 m,
and new stations within 300 m of another under another name (transfers this item model cannot join).
"""
import csv
import json
import math
import re
import sys
import unicodedata
from pathlib import Path

from build_niigata_lines import fetch_wiki

HERE = Path(__file__).parent
SNAPSHOTS = {"東京都": HERE / "sources" / "osm-tokyo-stations-2026-12-22.json",
             "埼玉県": HERE / "sources" / "osm-saitama-stations-2026-12-22.json"}
WIKI = HERE / "sources" / "wiki"
CSV_PATH = HERE.parent.parent / "app" / "src" / "main" / "assets" / "catalogue" / "trip-niigata.csv"
OUT = HERE / "data" / "tokyo-new-lines.json"
OSM_NOTE = "Map data © OpenStreetMap contributors."
STAMP_NOTE = "Paper stamp not confirmed at this station."
MACRONS = str.maketrans("ŌōŪūĀāĒēĪī", "OoUuAaEeIi")
MERGE_M = 500
# OSM operator tags seen for each operator
OPERATORS = {
    "東急電鉄": ("東急", "東京急行電鉄"),
    "京浜急行電鉄": ("京浜急行",),
    "東京モノレール": ("東京モノレール", "モノレール浜松町"),
    "東日本旅客鉄道": ("東日本旅客鉄道", "JR東日本", "East Japan Railway"),
    "東海旅客鉄道": ("東海旅客鉄道", "JR東海"),
    "東京地下鉄": ("東京地下鉄", "東京メト"),
    "名古屋鉄道": ("名古屋鉄道", "名鉄"),
    "名古屋市交通局": ("名古屋市交通局", "名古屋市営", "名古屋市"),
    "近畿日本鉄道": ("近畿日本鉄道", "近鉄"),
}


def norm(name):
    """Comparable form of a station name: NFKC, no 〈…〉 or (…), no trailing 駅/停留場, ヶ/ケ alike."""
    n = unicodedata.normalize("NFKC", name).strip()
    n = re.sub(r"[〈<(（].*?[〉>)）]", "", n).strip()
    n = n.removesuffix("駅").removesuffix("停留場").removesuffix("停留所")
    return n.replace("ヶ", "ケ").replace("ヵ", "ケ")


def metres(lat1, lng1, lat2, lng2):
    return 6371000 * math.hypot(math.radians(lat2 - lat1), math.radians(lng2 - lng1) * math.cos(math.radians(lat1)))


CELL = re.compile(r"^[|!][^|\n\[]*?\|?\s*(?:'''|\{\{[^}]*\}\}\s*)*\[\[([^\]|#]+?(?:駅|停留場))(?:[\s_]*\([^)]*\))?(?:\|([^\]]+))?\]\]", re.M)


def wiki_tables(title):
    """Station names of each subsection under 駅一覧, in table order: {subsection: [name, ...]}. As in
    build_niigata_lines.py, and tram stops (…停留場) count as stations."""
    t = json.loads((WIKI / f"{title}.json").read_text(encoding="utf-8"))["text"]
    heads = [(m.start(), m.group(2).strip(), len(m.group(1))) for m in re.finditer(r"^(=+)\s*(.+?)\s*=+\s*$", t, re.M)]
    start = next(i for i, h in enumerate(heads) if h[1] in ("駅一覧", "停留場一覧"))
    level = heads[start][2]
    end = next((p for p, _, lv in heads[start + 1:] if lv <= level), len(t))
    tables, title_now = {}, heads[start][1]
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
    if "order" in d:
        names = list(d["order"])
    else:
        tables = wiki_tables(d["wiki"])
        names = list(tables[d["table"]])
        # 'then': one more table, or a list of them (the Isesaki Line runs on over three tables)
        # a [article, table] pair: a table of another article (JR Central's Tokaido Line: Shizuoka, then Nagoya area)
        for then in ([d["then"]] if isinstance(d.get("then"), str) else d.get("then", [])):
            more = list(wiki_tables(then[0])[then[1]]) if isinstance(then, list) else tables[then]
            if isinstance(then, list) and names[-1] in more:
                # another article's table may start with a station before the join (熱海, 豊橋, ...)
                more = more[more.index(names[-1]):]
            names += more[1:] if more[0] == names[-1] else more
    names = d.get("prepend", []) + names
    if d.get("rotate"):
        # The Oedo Line: table = the loop from its first station to the station repeated... no repeat: the loop ends
        # at Shinjuku, then the radial part; the line is the radial part reversed, its first station, then the loop
        cut = names.index("新宿駅") + 1
        names = names[cut:][::-1] + names[:cut]
    names = [n for n in names if n not in d.get("drop", [])]
    if "from" in d:
        names = names[names.index(d["from"]):]
    if "to" in d:
        names = names[:names.index(d["to"]) + 1]
    return names


def romaji(en):
    """OSM name:en in the catalogue's style: no macrons, each part capitalised (Nishi-Kasai, Tokyo Skytree)."""
    def part(p):
        p = p.capitalize() if p.isupper() and len(p) > 1 else p
        return p[:1].upper() + p[1:]
    return " ".join("-".join(part(p) for p in w.split("-")) for w in en.translate(MACRONS).split())


def runs_line(node, op):
    tag = node["tags"].get("operator", "")
    return any(a in tag for a in OPERATORS.get(op, (op,)))


def main(defs_name="tokyo-line-defs.json", out_path=OUT, pref="東京都", pref_en="Tokyo",
         script="build_tokyo_lines.py", snapshots=None, csv_paths=None):
    """pref: the prefecture whose station nodes on no line are listed. build_saitama_lines.py calls this with its
    own defs and output. snapshots: {prefecture: OSM station snapshot}, the prefectures that get rows (default Tokyo
    and Saitama). csv_paths: the catalogues whose stations are items already (default the bundled one); with the
    regional catalogue (regions.csv) as well, a key published in any prefecture is never made twice."""
    OUT = out_path
    snapshots = snapshots or SNAPSHOTS
    defs = json.loads((HERE / "data" / defs_name).read_text(encoding="utf-8"))
    if "--fetch" in sys.argv:
        for d in defs["lines"]:
            if "wiki" in d:
                fetch_wiki(d["wiki"])
    nodes = []
    for snap_pref, path in snapshots.items():
        for s in json.loads(path.read_text(encoding="utf-8"))["stations"]:
            if s["tags"].get("name"):
                nodes.append(s | {"pref": snap_pref})
    # Nodes a prefecture snapshot misses, each with its reason in the defs
    nodes += [n for n in defs.get("extra_nodes", [])]
    by_name = {}
    for n in nodes:
        by_name.setdefault(norm(n["tags"]["name"]), []).append(n)
    # One station complex under a name per operator in OSM
    for name, osm in defs.get("osm_names", {}).items():
        if not name.startswith("_"):
            by_name[norm(name)] = [n for o in osm for n in by_name.get(norm(o), [])]
    rows = []
    for path in csv_paths or [CSV_PATH]:
        with open(path, encoding="utf-8", newline="") as f:
            rows += list(csv.DictReader(f))
    # Items: every station item already in the catalogue, then those made here; looked up by normalised name
    items = {}
    keys = set()
    # A station already on a line keeps its line_seq: a new order for that line must give it the same number
    on_line = {(r["line_id"], r["catalog_key"] or f"EKI_STAMP:{r['name_ja']}"): r["line_seq"]
               for r in rows if r["type"] == "EKI_STAMP" and r["line_id"]}
    for r in rows:
        if r["type"] == "EKI_STAMP":
            key = r["catalog_key"] or f"EKI_STAMP:{r['name_ja']}"
            if key not in keys:
                keys.add(key)
                items.setdefault(norm(r["name_ja"]), []).append(
                    {"key": key, "name_ja": r["name_ja"], "name_romaji": r["name_romaji"], "lat": r["lat"],
                     "lng": r["lng"], "prefecture": r["prefecture"], "municipality": r["municipality"], "existing": True})
    used, out, problems, merges, renumbered = set(), [], [], [], []
    for d in defs["lines"]:
        order = line_order(d)
        stations, prev, kept_at, missing = [], None, [], []
        # 'rows_from'/'rows_to': the stations before/after are numbered but get no row (another prefecture's, and a
        # station of the same name in this one must not stand in for them: Shizuoka's 清水 is not Nagoya's)
        first = order.index(d["rows_from"]) + 1 if "rows_from" in d else 1
        last = order.index(d["rows_to"]) + 1 if "rows_to" in d else len(order)
        for seq, name in enumerate(order, 1):
            if not first <= seq <= last:
                continue
            cands = by_name.get(norm(name), [])
            if not cands:
                missing.append((seq, name))
                continue
            mine = [n for n in cands if runs_line(n, d["op"])] or cands
            if prev is not None:
                node = min(mine, key=lambda n: metres(prev[0], prev[1], n["lat"], n["lon"]))
                jump = metres(prev[0], prev[1], node["lat"], node["lon"])
                if jump > 8000:
                    problems.append(f"{d['line_id']} {name}: {jump / 1000:.1f} km from the line's previous station")
            else:
                node = mine[0]
            used.update(c["id"] for c in cands if metres(node["lat"], node["lon"], c["lat"], c["lon"]) < MERGE_M)
            near = [(metres(float(i["lat"]), float(i["lng"]), node["lat"], node["lon"]), i)
                    for i in items.get(norm(name), []) if i["lat"]]
            near = [x for x in near if x[0] <= MERGE_M]
            # 'separate': {name: own name}: another operator's station of that name that must not join the item there
            # (Eizan's 出町柳 is not the published 出町柳駅（京阪）: joined, the app would make Eizan the main operator
            # and move the Keihan finds to it)
            own = d.get("separate", {}).get(name)
            if own:
                near, name = [], own
            if near:
                dist, item = min(near, key=lambda x: x[0])
                if dist > 250:
                    merges.append(f"{d['line_id']} {name}: joins {item['key']} {dist:.0f} m away")
            else:
                stop = name.endswith("停留場")
                en = node["tags"].get("name:en")
                ro = defs["romaji"].get(name) or (f"{romaji(en)} {'Stop' if stop else 'Station'}" if en else None)
                if ro is None:
                    problems.append(f"{d['line_id']} {name}: no romaji")
                key = f"EKI_STAMP:{name}"
                if key in keys:
                    key = f"EKI_STAMP:{name} ({d['line_name_ja']})"
                    problems.append(f"{d['line_id']} {name}: a station of this name is elsewhere, key {key}")
                keys.add(key)
                item = {"key": key, "name_ja": name, "name_romaji": ro, "lat": f"{node['lat']:.6f}",
                        "lng": f"{node['lon']:.6f}", "prefecture": node["pref"], "municipality": "",
                        "osm_node": node["id"]}
                items.setdefault(norm(name), []).append(item)
            st = {k: item[k] for k in ("key", "name_ja", "name_romaji", "lat", "lng", "prefecture", "municipality")}
            st["seq"] = seq
            if item.get("existing") or item.get("line") not in (None, d["line_id"]):
                st["existing"] = True
            item.setdefault("line", d["line_id"])
            if name in d.get("note_at", []):
                st["note"] = d["note"]
            stations.append(st)
            kept_at.append(seq)
            prev = (float(item["lat"]), float(item["lng"]))
        for seq, name in missing:
            if kept_at and kept_at[0] < seq < kept_at[-1]:
                problems.append(f"{d['line_id']} {name} (seq {seq}): no OSM node, between kept stations")
        for st in stations:
            was = on_line.get((d["line_id"], st["key"]))
            if was is not None and int(was) != st["seq"]:
                renumbered.append(f"{d['line_id']} {st['name_ja']}: line_seq {was} in the catalogue, {st['seq']} here")
        line = {k: d[k] for k in ("line_id", "line_name_ja", "line_name_romaji")}
        line["order_from"] = wiki_rev(d["wiki"]) if "wiki" in d else d.get("why", "")
        line["stations"] = stations
        out.append(line)
        print(f"{d['line_id']:26} {len(stations):3} of {len(order)}: "
              + " ".join(f"{s['seq']}:{norm(s['name_ja'])}{'' if s.get('existing') else '+'}" for s in stations))
    on_lines = {norm(r["name_ja"]) for r in rows if r["type"] == "EKI_STAMP" and r["line_id"]}
    left = [n for n in nodes if n["pref"] == pref and n["id"] not in used and norm(n["tags"]["name"]) not in on_lines]
    print(f"{pref_en} station nodes on no line:", ", ".join(
        f"{n['tags']['name']} ({n['id']}, {n['tags'].get('operator', '-')})" for n in left) or "none")
    every = [(r["name_ja"], float(r["lat"]), float(r["lng"])) for r in rows if r["type"] == "EKI_STAMP" and r["lat"]]
    every += [(s["name_ja"], float(s["lat"]), float(s["lng"])) for l in out for s in l["stations"]]
    near = set()
    for l in out:
        for s in l["stations"]:
            if s.get("existing"):
                continue
            for name, la, ln in every:
                if norm(name) != norm(s["name_ja"]) and metres(float(s["lat"]), float(s["lng"]), la, ln) < 300:
                    near.add(" / ".join(sorted((norm(name), norm(s["name_ja"])))))
    for m in merges:
        print("MERGE:", m)
    for p in sorted(set(problems)):
        print("CHECK:", p)
    print(f"Different names within 300 m ({len(near)}):", ", ".join(sorted(near)))
    if renumbered:
        sys.exit("line_seq of stations already on a line would change, nothing written:\n  " + "\n  ".join(renumbered))
    snaps = [p.name for p in snapshots.values()]
    OUT.write_text(json.dumps({
        "about": f"Built by {script} from data/{defs_name}, ja.wikipedia (order) and OpenStreetMap "
                 f"(positions, sources/{snaps[0]}" + "".join(f" and {s}" for s in snaps[1:]) + "); "
                 "do not edit by hand. 'key' is the station's item; 'existing': the item was already in the catalogue "
                 "or on an earlier line here, and its name, romaji and position are kept.",
        "notes": f"{STAMP_NOTE} {OSM_NOTE}", "source_url": "https://www.openstreetmap.org",
        "lines": out}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{sum(len(l['stations']) for l in out)} line rows, "
          f"{sum(1 for l in out for s in l['stations'] if not s.get('existing'))} new stations -> {OUT}")


if __name__ == "__main__":
    main()
