"""Writes each catalogue line's official colour, as OpenStreetMap gives it, into the catalogue's `line_colour` column.

    python tools/trip-catalog/fetch_osm_lines.py --colours JP-15 <dir>/osm-colours-JP-15.json   (and JP-13, JP-11)
    python tools/trip-catalog/line_colours.py app/src/main/assets/catalogue/trip-niigata.csv <dir>/osm-colours-JP-*.json

A line is matched by its Japanese name (`line_name_ja`) against the `name`, `name:ja` and `official_name` of OSM's
route_master and route relations. Names are compared after `norm()`: termini in brackets, spaces and a leading "JR"
go, an operator's long name becomes its short one (東京地下鉄 → 東京メトロ, 京王電鉄 → 京王, 西武鉄道 → 西武 ...),
a doubled operator is said once (京王京王線 → 京王線), and 本線 or a final 線 may be left out. A branch the catalogue
keeps as a line of its own (丸ノ内線（方南町支線）) is compared without its bracket, so it takes its line's colour.
`ALIASES` names the OSM lines where the names differ.

The colour is the `colour` tag of every relation that matches, and of the routes of a matching route_master. When
they all give one hex colour it is written as #RRGGBB. Where OSM gives none, more than one, or only a colour word
("blue", which is a mapper's guess, not a published colour), the column stays empty, so the app draws the line in its
neutral grey. Each case is printed and kept in `data/line-colours.json` with the relations read. Every row of a line
gets the same value; no row, line or station is added or removed. `--check` writes nothing.
"""
import csv
import json
import re
import sys
from pathlib import Path

COLUMN = "line_colour"
RECORD = Path(__file__).parent / "data" / "line-colours.json"

# Catalogue line → the OSM lines' names (after norm) where the names differ
ALIASES = {
    "JR_KEIHIN_TOHOKU": ["京浜東北線・根岸線"],
    "JR_CHUO_SOBU": ["中央・総武緩行線"],
    # Ueno to Kanamachi: the rapid and the local stops, which OSM keeps as three lines
    "JR_JOBAN": ["常磐線", "常磐線快速", "常磐線各駅停車"],
    "TOKYO_MONORAIL": ["東京モノレール羽田空港線"],
    "TAMA_MONORAIL": ["多摩都市モノレール線"],
    "NEW_SHUTTLE": ["埼玉新都市交通伊奈線"],
    "TAKAO_CABLE": ["高尾登山電鉄"],
    "MITAKE_CABLE": ["御岳登山鉄道"],
}

# Long operator names in OSM line names, and the short form the catalogue uses
OPERATORS = [
    ("東京地下鉄", "東京メトロ"), ("東京都交通局", "都営"), ("東急電鉄", "東急"), ("京王電鉄", "京王"),
    ("西武鉄道", "西武"), ("東武鉄道", "東武"), ("京成電鉄", "京成"), ("小田急電鉄", "小田急"), ("京浜急行電鉄", "京急"),
]
SHORT = ["東京メトロ", "都営", "東急", "京王", "西武", "東武", "京成", "小田急", "京急"]


def colour(value):
    """An OSM colour tag as #RRGGBB, or None when it is not one hex colour (empty, a list, a colour word)."""
    v = (value or "").strip()
    if re.fullmatch(r"#?[0-9A-Fa-f]{6}", v):
        return "#" + v.lstrip("#").upper()
    if re.fullmatch(r"#[0-9A-Fa-f]{3}", v):
        return "#" + "".join(c * 2 for c in v[1:]).upper()
    return None


def norm(name):
    s = re.sub(r"[(（][^)）]*[)）]", "", name or "")
    s = re.sub(r"\s+", "", s)
    s = s.removeprefix("JR")
    for long, short in OPERATORS:
        if s.startswith(long):
            s = short + s[len(long):]
    for short in SHORT:
        if s.startswith(short + short):
            s = s[len(short):]
    return s


def forms(name):
    """The names a line is known by: as normalised, with 本線 as 線, and without a final 線."""
    n = norm(name)
    out = {n}
    if n.endswith("本線"):
        out.add(n[:-2] + "線")
    if n.endswith("線") and len(n) > 2:
        out.add(n[:-1])
    return {f for f in out if f and f not in SHORT}


def osm_lines(snapshots):
    """Every route_master and route of the snapshots, once each: (kind, id, names, colour tag, member route ids)."""
    masters, routes = {}, {}
    for path in snapshots:
        snap = json.loads(Path(path).read_text(encoding="utf-8"))
        for r in snap["routes"]:
            routes[r["id"]] = r["tags"]
        for m in snap["masters"]:
            masters[m["id"]] = (m["tags"], m["routes"])
    lines = []
    for mid, (tags, members) in sorted(masters.items()):
        lines.append(("route_master", mid, tags, members))
    for rid, tags in sorted(routes.items()):
        lines.append(("route", rid, tags, []))
    return lines, routes


def names_of(tags):
    return [tags[k] for k in ("name", "name:ja", "official_name") if tags.get(k)]


def pick(line_id, name_ja, lines, routes):
    """(colour or "", why it is empty, every relation read with its colour tag) for one catalogue line."""
    if line_id in ALIASES:
        want = {norm(a) for a in ALIASES[line_id]}
    else:
        want = forms(name_ja)
    read = {}
    for kind, rid, tags, members in lines:
        if not any(want & forms(n) for n in names_of(tags)):
            continue
        read[f"{kind}/{rid}"] = (tags.get("name", ""), tags.get("colour", ""))
        for m in members:
            if m in routes:
                read[f"route/{m}"] = (routes[m].get("name", ""), routes[m].get("colour", ""))
    rels = [f"{k} {name}" + (f" [{tag}]" if tag else "") for k, (name, tag) in read.items()]
    if not read:
        return "", "no OSM line of this name", rels
    tags = {tag.strip() for _, tag in read.values() if tag.strip()}
    hexes = {colour(t) for t in tags if colour(t)}
    words = sorted(t for t in tags if not colour(t))
    if not tags:
        return "", "no colour tag in OSM", rels
    if not hexes:
        return "", "OSM gives only a colour word: " + ", ".join(words), rels
    if len(hexes) > 1 or words:
        return "", "OSM gives more than one colour: " + ", ".join(sorted(hexes) + words), rels
    return hexes.pop(), "", rels


def main(args):
    check = "--check" in args
    args = [a for a in args if a != "--check"]
    if len(args) < 2:
        sys.exit(__doc__)
    path, snapshots = Path(args[0]), args[1:]
    with path.open(encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        cols, rows = list(reader.fieldnames), list(reader)
    if COLUMN not in cols:
        cols.insert(cols.index("line_seq") + 1, COLUMN)
    lines, routes = osm_lines(snapshots)
    names = {}
    for r in rows:
        if r["line_id"]:
            names.setdefault(r["line_id"], r["line_name_ja"])
    record, empty = {}, []
    for line_id, name in names.items():
        c, why, rels = pick(line_id, name, lines, routes)
        record[line_id] = {"name_ja": name, "colour": c, "osm": rels} | ({"why_empty": why} if why else {})
        if not c:
            empty.append(f"{line_id} {name}: {why}")
    before = [dict(r) for r in rows]
    for r in rows:
        r[COLUMN] = record[r["line_id"]]["colour"] if r["line_id"] else ""
    # Only the colour may change
    assert all({k: v for k, v in a.items() if k != COLUMN} == {k: v for k, v in b.items() if k != COLUMN}
               for a, b in zip(before, rows))
    print(f"{len(names)} lines: {len(names) - len(empty)} with a colour, {len(empty)} without")
    for line in empty:
        print("  neutral:", line)
    if check:
        return
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    RECORD.write_text(json.dumps({
        "about": "Each catalogue line's colour from the colour tags of OpenStreetMap (ODbL) route_master and route "
                 "relations, written by line_colours.py. Empty: OSM gives no colour, more than one, or only a colour "
                 "word, and the app draws the line in neutral grey. Relations are listed with their colour tag.",
        "lines": record,
    }, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print("wrote", path, "and", RECORD)


if __name__ == "__main__":
    main(sys.argv[1:])
