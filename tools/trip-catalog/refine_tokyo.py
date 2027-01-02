"""Adds the lines of data/tokyo-new-lines.json (from build_tokyo_lines.py) to the bundled catalogue.

    python tools/trip-catalog/refine_tokyo.py app/src/main/assets/catalogue/trip-niigata.csv

Rerunnable: a line row already there (same line_id and catalog key) is skipped. Every row of a station carries the
station's catalog key, so a station on several lines is one item. A station already in the catalogue is copied from
its first row (name, romaji, place, position, notes, source), so the new row is the same item; a new station takes
the OSM data from the JSON. New rows of a line already in the catalogue go among its rows in line_seq order; a new
line's rows follow the line before it. Refuses to write if any row already in the file would change.
"""
import csv
import json
import sys
from pathlib import Path

HERE = Path(__file__).parent
COPY = ("type", "catalog_key", "name_ja", "name_romaji", "prefecture", "municipality", "place_name", "lat", "lng",
        "notes", "source_url")


def key(r):
    return r["catalog_key"] or f"{r['type']}:{r['name_ja']}"


def main(path, data_name="tokyo-new-lines.json", only_pref=None):
    """data_name: refine_saitama.py passes saitama-new-lines.json. only_pref: add only the stations of these
    prefectures (refine_ibaraki.py: the regional catalogue takes the Ibaraki stations of a line whose Tokyo and
    Saitama rows are in the bundled one)."""
    with open(path, encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        cols, rows = reader.fieldnames, list(reader)
    before = [r.copy() for r in rows]
    data = json.loads((HERE / "data" / data_name).read_text(encoding="utf-8"))
    added = 0
    had = {r["line_id"] for r in rows if r["line_id"]}
    block = []  # rows of the new lines, in order, put after the last line row at the end
    for line in data["lines"]:
        lid = line["line_id"]
        target = rows if lid in had else block
        for s in line["stations"]:
            if only_pref and s["prefecture"] not in only_pref:
                continue
            # The line's stamp rows (another operator's Ekitag row carries the line too, with no line_seq)
            mine = [r for r in target if r["line_id"] == lid and r["type"] == "EKI_STAMP"]
            if any(key(r) == s["key"] for r in mine):
                continue
            same = next((r for r in rows + block if r["type"] == "EKI_STAMP" and key(r) == s["key"]), None)
            row = {c: "" for c in cols}
            if same is not None:
                row.update({k: same[k] for k in COPY})
                row["catalog_key"] = s["key"]
                if "availability" in cols:
                    # the regional catalogue's rows from the packs carry it, with no note to derive it from
                    row["availability"] = same["availability"]
            else:
                note = f"{s['note']} {data['notes']}" if s.get("note") else data["notes"]
                row.update(type="EKI_STAMP", catalog_key=s["key"], name_ja=s["name_ja"], name_romaji=s["name_romaji"],
                           prefecture=s["prefecture"], municipality=s["municipality"], place_name=s["name_ja"],
                           lat=s["lat"], lng=s["lng"], notes=note, source_url=data["source_url"])
            row.update(line_id=lid, line_name_ja=line["line_name_ja"], line_name_romaji=line["line_name_romaji"],
                       line_seq=str(s["seq"]))
            later = [r for r in mine if int(r["line_seq"]) > s["seq"]]
            if later:
                at = min(target.index(r) for r in later)
            elif mine:
                at = max(target.index(r) for r in mine) + 1
            else:
                at = len(target)
            target.insert(at, row)
            added += 1
    last = max(i for i, r in enumerate(rows) if r["line_id"])
    rows[last + 1:last + 1] = block
    # The rows that were there must all be there, unchanged and in the same order
    it = iter(rows)
    if not all(any(r == b for r in it) for b in before):
        sys.exit("a row already in the catalogue changed: nothing written")
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    print(f"line rows added {added} -> {path}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
