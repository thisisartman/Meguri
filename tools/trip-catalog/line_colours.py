"""Writes each catalogue line's official colour into the catalogue's `line_colour` column: from OpenStreetMap, or
from the operator or Japanese Wikipedia where `data/line-colour-sources.json` names one.

    python tools/trip-catalog/fetch_osm_lines.py --colours JP-15 <dir>/osm-colours-JP-15.json   (and JP-13, JP-11)
    python tools/trip-catalog/line_colours.py app/src/main/assets/catalogue/trip-niigata.csv <dir>/osm-colours-JP-*.json

A line is matched by its Japanese name (`line_name_ja`) against the `name`, `name:ja` and `official_name` of OSM's
route_master and route relations, and of the track's railway relations. Names are compared after `norm()`: full-width
letters become half-width (ＪＲ is JR), termini in brackets, spaces and a leading "JR" go, an operator's long name
becomes its short one (東京地下鉄 → 東京メトロ, 京王電鉄 → 京王, 西武鉄道 → 西武 ...), a doubled operator is said once
(京王京王線 → 京王線), and 本線 or a final 線 may be left out. A small operator's name in front of its line
(北越急行ほくほく線, えちごトキめき鉄道妙高はねうまライン, 秩父鉄道秩父本線) may be left out too; the big operators'
(東武, 西武, JR ...) stay, so 東武日光線 never meets JR日光線. A branch the catalogue keeps as a line of its own (丸ノ内線（方南町支線）) is compared without its bracket, so it takes its line's colour.
`ALIASES` names the OSM lines where the names differ.

The colour is the `colour` tag of every train relation that matches, and of the routes of a matching route_master; the
track's relations count only when no train relation has a colour. When they all give one hex colour it is written as #RRGGBB. Where OSM gives none, more than one, or only a colour word
("blue", which is a mapper's guess, not a published colour), the column stays empty, so the app draws the line in its
neutral grey.

`data/line-colour-sources.json` decides a line where OSM does not settle it: a colour with its source
("operator:<url>" or "wikipedia:<ja article title>"), or an empty colour with the reason the line stays neutral. It
wins over OSM. Each line's result is kept in `data/line-colours.json` with its source ("osm" for OSM) and the
relations read. Every row of a line gets the same value; no row, line or station is added or removed. `--check`
writes nothing.
"""
import csv
import json
import re
import sys
import unicodedata
from pathlib import Path

COLUMN = "line_colour"
RECORD = Path(__file__).parent / "data" / "line-colours.json"
SOURCES = Path(__file__).parent / "data" / "line-colour-sources.json"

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
    # Nagoya: OSM names the subway lines with their number
    "NAGOYA_HIGASHIYAMA": ["名古屋市営1号線東山線"],
    "NAGOYA_MEIJO": ["名古屋市営名城線"],
    "NAGOYA_MEIKO": ["名古屋市営名港線"],
    "NAGOYA_TSURUMAI": ["名古屋市営3号線鶴舞線"],
    "NAGOYA_SAKURADORI": ["名古屋市営6号線桜通線"],
    "NAGOYA_KAMIIIDA": ["名古屋市営上飯田線"],
    "LINIMO": ["愛知高速交通東部丘陵線"],
    # Kyoto: OSM keeps the operator's long name (and the local trains' 普通)
    "KEIFUKU_ARASHIYAMA": ["京福電気鉄道嵐山本線"],
    "KEIFUKU_KITANO": ["京福電気鉄道北野線"],
    "KINTETSU_KYOTO": ["近畿日本鉄道京都線"],
    # Osaka
    "KITAKYU": ["北大阪急行電鉄南北線"],
    "OSAKA_MONORAIL_SAITO": ["大阪モノレール国際文化公園都市モノレール線"],
    # Fukui, Shizuoka, Okayama: OSM names with the operator's name, or the line's common name
    "FUKUTETSU": ["福井鉄道福武線"],
    "GAKUNAN": ["岳南電車岳南線"],
    "SHIZUTETSU": ["静岡鉄道静岡清水線"],
    "OIGAWA_IKAWA": ["大井川鐵道井川線: 千頭 => 井川"],
    "JR_HONSHIBISAN": ["JR瀬戸大橋線"],
}

# Long operator names in OSM line names, and the short form the catalogue uses
OPERATORS = [
    ("東京地下鉄", "東京メトロ"), ("東京都交通局", "都営"), ("東急電鉄", "東急"), ("京王電鉄", "京王"),
    ("西武鉄道", "西武"), ("東武鉄道", "東武"), ("京成電鉄", "京成"), ("小田急電鉄", "小田急"), ("京浜急行電鉄", "京急"),
    ("名古屋鉄道", "名鉄"),
    ("大阪市高速電気軌道", "OsakaMetro"), ("近畿日本鉄道", "近鉄"), ("阪急電鉄", "阪急"), ("阪神電気鉄道", "阪神"),
    ("南海電気鉄道", "南海"), ("京阪電気鉄道", "京阪"),
]
SHORT = ["東京メトロ", "都営", "東急", "京王", "西武", "東武", "京成", "小田急", "京急", "名鉄", "OsakaMetro", "近鉄", "阪急",
         "阪神", "南海", "京阪"]
# Operators of one or two lines, whose name in front of a line's may be left out
SMALL = ["北越急行", "えちごトキめき鉄道", "秩父鉄道", "首都圏新都市鉄道", "東京臨海高速鉄道", "埼玉高速鉄道"]
PREF_CODES = {"茨城県": "JP-08", "群馬県": "JP-10", "埼玉県": "JP-11", "東京都": "JP-13", "新潟県": "JP-15", "福井県": "JP-18",
              "静岡県": "JP-22", "愛知県": "JP-23", "京都府": "JP-26", "大阪府": "JP-27", "岡山県": "JP-33", "広島県": "JP-34"}


def colour(value):
    """An OSM colour tag as #RRGGBB, or None when it is not one hex colour (empty, a list, a colour word)."""
    v = (value or "").strip()
    if re.fullmatch(r"#?[0-9A-Fa-f]{6}", v):
        return "#" + v.lstrip("#").upper()
    if re.fullmatch(r"#[0-9A-Fa-f]{3}", v):
        return "#" + "".join(c * 2 for c in v[1:]).upper()
    return None


def norm(name):
    s = unicodedata.normalize("NFKC", name or "")
    s = re.sub(r"\([^)]*\)", "", s)
    s = re.sub(r"\s+", "", s)
    s = s.removeprefix("JR")
    # Kintetsu's and Hanshin's local trains: 近畿日本鉄道大阪線 普通 (大阪上本町 <=> 伊勢中川)
    s = s.removesuffix("普通")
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
    for op in SMALL:
        if n.startswith(op) and len(n) > len(op) + 1:
            n = n[len(op):]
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
        track = "railway" in (tags.get("route"), tags.get("route_master"))
        read[f"{kind}/{rid}"] = (tags.get("name", ""), tags.get("colour", ""), track)
        for m in members:
            if m in routes:
                read[f"route/{m}"] = (routes[m].get("name", ""), routes[m].get("colour", ""),
                                      routes[m].get("route") == "railway")
    rels = [f"{k} {name}" + (" (track)" if track else "") + (f" [{tag}]" if tag else "")
            for k, (name, tag, track) in read.items()]
    if not read:
        return "", "no OSM line of this name", rels
    # The trains' relations speak for the line; the track's are read only when no train relation has a colour
    service = {tag.strip() for _, tag, track in read.values() if tag.strip() and not track}
    tags = service or {tag.strip() for _, tag, track in read.values() if tag.strip()}
    hexes = {colour(t) for t in tags if colour(t)}
    words = sorted(t for t in tags if not colour(t))
    if not tags:
        return "", "no colour tag in OSM", rels
    if not hexes:
        return "", "OSM gives only a colour word: " + ", ".join(words), rels
    if len(hexes) > 1 or words:
        return "", "OSM gives more than one colour: " + ", ".join(sorted(hexes) + words), rels
    return hexes.pop(), "", rels


def sources():
    """The lines decided outside OSM: line id → {"colour", "source", "note"}."""
    if not SOURCES.exists():
        return {}
    return json.loads(SOURCES.read_text(encoding="utf-8"))["lines"]


def decide(line_id, name, lines, routes, decided):
    """One line's record: colour, source, why it is empty, a note, and the OSM relations read."""
    c, why, rels = pick(line_id, name, lines, routes)
    out = {"name_ja": name, "colour": c, "source": "osm" if c else ""}
    if line_id in decided:
        d = decided[line_id]
        out["colour"] = colour(d["colour"]) or ""
        out["source"] = d["source"] if out["colour"] else ""
        out["why_empty"] = "" if out["colour"] else d["note"]
        out["note"] = d["note"] if out["colour"] else ""
        out["osm_result"] = c or why
    else:
        out["why_empty"] = why
    out["osm"] = rels
    return {k: v for k, v in out.items() if v != "" or k in ("colour", "source")}


def main(args):
    check = "--check" in args
    args = [a for a in args if a != "--check"]
    if len(args) < 2:
        sys.exit(__doc__)
    # Catalogues (.csv: the bundled one, and tools/packs/catalogue-regions.csv) and OSM snapshots (.json), in any order;
    # the record covers the lines of every catalogue given
    paths = [Path(a) for a in args if a.endswith(".csv")]
    snapshots = [a for a in args if not a.endswith(".csv")]
    files = []
    for path in paths:
        with path.open(encoding="utf-8", newline="") as f:
            reader = csv.DictReader(f)
            cols, rows = list(reader.fieldnames), list(reader)
        if COLUMN not in cols:
            cols.insert(cols.index("line_seq") + 1, COLUMN)
        files.append((path, cols, rows))
    rows = [r for _, _, part in files for r in part]
    # A line reads the snapshots of the prefectures it has stations in (the file name's JP-xx), so JR Central's
    # Tokaido Line in Aichi does not decide JR East's in Tokyo; a snapshot with no code in its name is read for every line
    by_code = {}
    for s in snapshots:
        m = re.search(r"JP-\d\d", Path(s).name)
        by_code.setdefault(m.group(0) if m else "", []).append(s)
    names, prefs = {}, {}
    for r in rows:
        if r["line_id"]:
            names.setdefault(r["line_id"], r["line_name_ja"])
            prefs.setdefault(r["line_id"], set()).add(PREF_CODES.get(r["prefecture"], ""))
    read_for = {}
    for line_id in names:
        chosen = tuple(s for code, ss in sorted(by_code.items()) if code == "" or code in prefs[line_id] for s in ss)
        read_for[line_id] = chosen
    cache = {}
    record, empty, decided = {}, [], sources()
    unknown = set(decided) - set(names)
    assert not unknown, f"line-colour-sources.json names lines not in the catalogue: {sorted(unknown)}"
    for line_id, name in names.items():
        if read_for[line_id] not in cache:
            cache[read_for[line_id]] = osm_lines(read_for[line_id])
        lines, routes = cache[read_for[line_id]]
        record[line_id] = decide(line_id, name, lines, routes, decided)
        if not record[line_id]["colour"]:
            empty.append(f"{line_id} {name}: {record[line_id]['why_empty']}")
    before = [dict(r) for r in rows]
    for r in rows:
        r[COLUMN] = record[r["line_id"]]["colour"] if r["line_id"] else ""
    # Only the colour may change
    assert all({k: v for k, v in a.items() if k != COLUMN} == {k: v for k, v in b.items() if k != COLUMN}
               for a, b in zip(before, rows))
    print(f"{len(names)} lines: {len(names) - len(empty)} with a colour, {len(empty)} without")
    by = {}
    for r in record.values():
        if r["colour"]:
            by[r["source"].split(":")[0]] = by.get(r["source"].split(":")[0], 0) + 1
    print("  by source:", ", ".join(f"{k} {v}" for k, v in sorted(by.items())))
    for line in empty:
        print("  neutral:", line)
    if check:
        return
    # The record keeps its order: lines already in it first, new lines after
    old = list(json.loads(RECORD.read_text(encoding="utf-8"))["lines"]) if RECORD.exists() else []
    record = {k: record[k] for k in [k for k in old if k in record] + [k for k in record if k not in old]}
    for path, cols, part in files:
        with path.open("w", encoding="utf-8", newline="") as f:
            w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
            w.writeheader()
            w.writerows(part)
    RECORD.write_text(json.dumps({
        "about": "Each catalogue line's colour, written by line_colours.py: from the colour tags of OpenStreetMap "
                 "(ODbL) route_master and route relations (source osm), or as line-colour-sources.json gives it from "
                 "the operator or Japanese Wikipedia (source operator:<url> or wikipedia:<ja article title>). Empty: "
                 "no source settles one colour (why_empty says why), and the app draws the line in neutral grey. "
                 "OSM relations are listed with their colour tag; osm_result is what OSM alone gave.",
        "lines": record,
    }, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    print("wrote", ", ".join(str(p) for p in paths), "and", RECORD)


if __name__ == "__main__":
    main(sys.argv[1:])
