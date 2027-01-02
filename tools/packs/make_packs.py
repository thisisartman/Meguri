#!/usr/bin/env python3
"""
Region packs (0.5): the catalogue cut into one file per prefecture and type, plus one offline map per prefecture, and
an index.json the app reads to know what it can download.

    python3 tools/packs/make_packs.py <catalogue.csv> <prefectures.json> <out dir> [--map JP-15=map-niigata.pmtiles ...]
        [--previous <last release's index.json>]

Catalogue packs are gzip CSV with the catalogue's own header, so the app imports them the same way as a catalogue
file. Packs carry no sources (owner, 2026-12-03): `source_url` is emptied and the credit and status sentences come out
of `notes` (the credits are given once, in the data repository's licence file and on the app's About page and map).
Every row gets `availability`: `confirmed` where an official list says the thing is handed out there, else
`unconfirmed`; a value already in the catalogue is kept. A station on two lines keeps both rows in its prefecture's pack. Map packs are PMTiles cut along a widened
prefecture outline (tools/packs/README.md). Re-running with the same input gives the same files and checksums.
With --previous, each prefecture gets a version (MAJOR.MINOR.PATCH) by comparing with the last release's index
(region_versions.py, #394).
"""
import csv
import gzip
import hashlib
import io
import json
import os
import re
import shutil
import sys
from datetime import date

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region_versions import region_versions  # noqa: E402

# The kinds that come first (owner, 2026-11-11); the rest are optional downloads
TYPES = {
    "MANHOLE_CARD": ("manhole", True),
    "EKI_STAMP": ("stations", True),
    "EKITAG": ("ekitag", True),
    "DAM_CARD": ("dams", True),
    "MUSEUM_STAMP": ("museums", True),
    "ROADSIDE_STATION": ("roadside", False),
    "GOSHUIN": ("goshuin", False),
}


DROP_SENTENCES = [
    r"Map data © OpenStreetMap contributors\.",
    r"(Data: )?出典：国土交通省ウェブサイト\.?",
    r"Paper stamp not confirmed at this station\.",
    r"Name not checked yet\.",
    r"No English name yet\.",
]
NOT_CONFIRMED = "Paper stamp not confirmed at this station."

# Optional columns of schema v12 (item pages). A pack whose rows all leave one empty is written without it, so a
# catalogue that gains a column only changes the packs that use it (the app reads columns by name; older files have none)
OPTIONAL_COLUMNS = ["building_spot", "handout_status", "handout_since", "official_text", "price_yen", "line_colour"]


# An Ekitag row without a line is JR East's (the app's rule, StationOperators). Meguri 0.8.4's station page shows an
# Ekitag without a line only when no Ekitag at the station has one, so beside another railway's tag JR East's was
# hidden (Ueno, Omiya and 25 more with the 2027-01 packs). Its line name says whose it is instead: the line id stays
# empty, so the item's key, the station's lines and the import are as before
JR_EAST_TAG = ("JR東日本", "JR East")


def label_jr_tags(header, rows):
    """Gives each Ekitag row without a line the line name JR East where another Ekitag row of the same station (name,
    prefecture) has a line. Returns the rows changed."""
    col = {name: i for i, name in enumerate(header)}

    def station(r):
        return r[col["prefecture"]].strip(), r[col["name_ja"]].strip()

    tags = [r for r in rows if r[col["type"]].strip() == "EKITAG"]
    lined = {station(r) for r in tags if r[col["line_id"]].strip()}
    changed = []
    for r in tags:
        if station(r) in lined and not r[col["line_id"]].strip() and not r[col["line_name_ja"]].strip() \
                and r[col["catalog_key"]].strip() in ("", "EKITAG:" + r[col["name_ja"]].strip()):
            r[col["line_name_ja"]], r[col["line_name_romaji"]] = JR_EAST_TAG
            changed.append(r)
    return changed


def pack_columns(header, group):
    """The indexes of [header] a pack of [group] carries: all but the optional columns no row of it fills."""
    return [i for i, name in enumerate(header)
            if name not in OPTIONAL_COLUMNS or any(row[i].strip() for row in group)]


def clean_notes(text):
    for pat in DROP_SENTENCES:
        text = re.sub(pat, "", text)
    return re.sub(r"\s{2,}", " ", text).strip()


def availability(kind, notes):
    if kind == "GOSHUIN" or (kind == "EKI_STAMP" and NOT_CONFIRMED in notes):
        return "unconfirmed"
    return "confirmed"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main(argv):
    if len(argv) < 4:
        print(__doc__)
        return 2
    catalogue, prefs_path, out = argv[1], argv[2], argv[3]
    maps = {}
    previous = None
    rest = argv[4:]
    while rest:
        if rest[0] == "--map" and len(rest) > 1:
            code, path = rest[1].split("=", 1)
            maps[code] = path
            rest = rest[2:]
        elif rest[0] == "--previous" and len(rest) > 1:
            with open(rest[1], encoding="utf-8") as f:
                previous = json.load(f)
            rest = rest[2:]
        else:
            print("unknown argument:", rest[0])
            return 2
    os.makedirs(out, exist_ok=True)
    prefs = {p["ja"]: p for p in json.load(open(prefs_path, encoding="utf-8"))}
    by_code = {p["code"]: p for p in prefs.values()}

    with open(catalogue, encoding="utf-8", newline="") as f:
        reader = csv.reader(f)
        header = next(reader)
        rows = list(reader)
    if "availability" not in header:
        header = header + ["availability"]
        rows = [r + [""] for r in rows]
    rows = [r + [""] * (len(header) - len(r)) for r in rows]
    col = {name: i for i, name in enumerate(header)}
    for r in rows:
        if not r[col["availability"]]:
            r[col["availability"]] = availability(r[col["type"]].strip(), r[col["notes"]])
        r[col["source_url"]] = ""
        r[col["notes"]] = clean_notes(r[col["notes"]])
    jr = label_jr_tags(header, rows)
    if jr:
        print(f"JR East's Ekitag named at {len(jr)} stations with another railway's tag")

    groups = {}
    unknown = set()
    for r in rows:
        pref = r[col["prefecture"]].strip()
        kind = r[col["type"]].strip()
        if pref not in prefs or kind not in TYPES:
            unknown.add((pref, kind))
            continue
        groups.setdefault((prefs[pref]["code"], kind), []).append(r)
    if unknown:
        print("left out (no prefecture or type):", sorted(unknown))

    version = date.today().isoformat()
    packs = []
    for (code, kind), group in sorted(groups.items()):
        slug, core = TYPES[kind]
        name = f"{code}-{slug}.csv.gz"
        buf = io.StringIO()
        w = csv.writer(buf, lineterminator="\n")
        keep = pack_columns(header, group)
        w.writerow([header[i] for i in keep])
        w.writerows([row[i] for i in keep] for row in group)
        # mtime=0 so the same rows always give the same file and checksum
        with open(os.path.join(out, name), "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as gz:
            gz.write(buf.getvalue().encode("utf-8"))
        path = os.path.join(out, name)
        p = by_code[code]
        packs.append({
            "id": f"{code}/{slug}", "kind": "catalogue", "type": kind, "core": core,
            "code": code, "prefecture": p["ja"], "prefecture_en": p["en"],
            # A station on two lines is two rows but one thing to collect
            "items": len({row[col["catalog_key"]] or f"{kind}:{row[col['code']] or row[col['name_ja']]}" for row in group}),
            "file": name, "bytes": os.path.getsize(path), "sha256": sha256(path),
        })

    for code, src in sorted(maps.items()):
        name = f"{code}-map.pmtiles"
        dst = os.path.join(out, name)
        if os.path.abspath(src) != os.path.abspath(dst):
            shutil.copyfile(src, dst)
        p = by_code[code]
        packs.append({
            "id": f"{code}/map", "kind": "map", "core": True, "code": code,
            "prefecture": p["ja"], "prefecture_en": p["en"],
            "file": name, "bytes": os.path.getsize(dst), "sha256": sha256(dst),
            # The outline the app uses to decide where the offline map covers (same rings as prefectures.json)
            "rings": p["rings"],
        })

    index = {"format": 1, "version": version, "packs": packs}
    # A version per prefecture (#394); apps before 0.8.5 don't read it
    if previous is not None:
        index["regions"] = region_versions(packs, previous)
    with open(os.path.join(out, "index.json"), "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, separators=(",", ":"))
    total = sum(x["bytes"] for x in packs)
    print(f"{len(packs)} packs, {total / 1048576:.1f} MB, index.json written to {out}")
    for x in packs:
        print(f"  {x['id']:18} {x['bytes'] / 1024:9.1f} KB  {x.get('items', '')}")
    for code, v in index.get("regions", {}).items():
        print(f"  {code} version {(previous.get('regions') or {}).get(code, '-')} -> {v}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
