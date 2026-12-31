"""Adds the Ekitag rows of data/ekitag-stations.json to the bundled catalogue; nothing but EKITAG rows changes.

    python tools/trip-catalog/add_ekitags.py app/src/main/assets/catalogue/trip-niigata.csv
    python tools/trip-catalog/add_ekitags.py app/src/main/assets/catalogue/trip-niigata.csv --check

One EKITAG row per station and operator, copied from the station row (name, romaji, city, position). A JR East tag
has no line, as every JR tag row; another operator's tag takes the station's first line of that operator (line_id,
no line_seq), so the app makes it that operator's Ekitag at the station. Batches are in date order and the first one
naming a station gives its note and source. Rows already there keep their place: in Saitama, Tokyo and Gunma their
note and source follow the data; Niigata's rows are refine_niigata.py's and are left alone. Rerunnable.

--check writes nothing. Both modes print the stations a release names that the catalogue cannot place.
"""
import csv
import json
import sys
from pathlib import Path

HERE = Path(__file__).parent
PREFS = ("新潟県", "埼玉県", "東京都", "群馬県")
OSM_NOTE = "Map data © OpenStreetMap contributors."
WHERE = "Where the tag is and when it can be read: the 'i' mark in the Ekitag app."


def operator(line_id):
    """As StationOperators.operatorOf in the app: a tag row with no line is JR East's."""
    return line_id.split("_")[0] if line_id else "JR"


def tag_key(row):
    """The tag's item key: its own key when the station's key names its line (青海駅 (ゆりかもめ)), else by name."""
    return row["catalog_key"] or f"EKITAG:{row['name_ja']}"


def note(batch, collected):
    when = (f"Ekitag since {batch['from']} ({batch['operator']})." if batch["from"]
            else f"Ekitag ({batch['operator']}), named in a release of {batch['listed']}.")
    return " ".join(x for x in (when, "Collected 2026-12." if collected else "", WHERE, OSM_NOTE) if x)


def main(path, check):
    with open(path, encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        cols, rows = reader.fieldnames, list(reader)
    data = json.loads((HERE / "data/ekitag-stations.json").read_text(encoding="utf-8"))
    aliases, sources = data["aliases"], data["sources"]
    others = [dict(r) for r in rows if r["type"] != "EKITAG"]

    stations = {}
    for r in rows:
        if r["type"] == "EKI_STAMP" and r["prefecture"] in PREFS and r["line_id"]:
            stations.setdefault(r["name_ja"], []).append(r)

    def station(name, prefixes):
        for r in stations.get(aliases.get(name, name), []):
            if any(r["line_id"].startswith(p) for p in prefixes):
                return r
        return None

    # A tag row put in as JR's at a station JR East does not serve: give it its operator's line
    retagged = 0
    for entry in data.get("retag", []):
        for r in rows:
            if r["type"] == "EKITAG" and r["name_ja"] == entry["station"] and not r["line_id"]:
                batch = next(b for b in data["batches"] if entry["station"] in b["stations"] and b["lines"] != ["JR_"])
                st = station(entry["station"], batch["lines"])
                r.update(line_id=st["line_id"], line_name_ja=st["line_name_ja"], line_name_romaji=st["line_name_romaji"])
                retagged += 1

    have = {(tag_key(r), operator(r["line_id"])): r for r in rows if r["type"] == "EKITAG"}
    done, new, updated, missing = set(), [], 0, []
    for batch in data["batches"]:
        src = sources[batch["source"]]
        for name in batch["stations"]:
            st = station(name, batch["lines"])
            if st is None:
                missing.append(f"{name} ({batch['operator']}, release {batch['source']})")
                continue
            jr = batch["lines"] == ["JR_"]
            key = st["catalog_key"].replace("EKI_STAMP:", "EKITAG:", 1) if st["catalog_key"] not in ("", f"EKI_STAMP:{st['name_ja']}") else ""
            row = {c: "" for c in cols}
            row.update(type="EKITAG", catalog_key=key, name_ja=st["name_ja"], name_romaji=st["name_romaji"],
                       prefecture=st["prefecture"], municipality=st["municipality"], place_name=st["place_name"],
                       lat=st["lat"], lng=st["lng"], source_url=src["url"])
            if not jr:
                row.update(line_id=st["line_id"], line_name_ja=st["line_name_ja"], line_name_romaji=st["line_name_romaji"])
            ident = (tag_key(row), operator(row["line_id"]))
            if ident in done:
                continue
            done.add(ident)
            there = have.get(ident)
            if there is None:
                row["notes"] = note(batch, False)
                new.append(row)
                have[ident] = row
            elif there["prefecture"] != "新潟県":
                text = note(batch, "collected 2026-12" in there["notes"].lower())
                if there["notes"] != text or there["source_url"] != src["url"]:
                    there.update(notes=text, source_url=src["url"])
                    updated += 1

    last = max(i for i, r in enumerate(rows) if r["type"] == "EKITAG")
    rows[last + 1:last + 1] = new
    if [dict(r) for r in rows if r["type"] != "EKITAG"] != others:
        sys.exit("refusing to write: a row other than an Ekitag row changed")

    by_pref = {}
    for r in rows:
        if r["type"] == "EKITAG":
            by_pref[r["prefecture"]] = by_pref.get(r["prefecture"], 0) + 1
    for m in missing:
        print("not in the catalogue:", m)
    print(f"Ekitag rows added {len(new)}, notes updated {updated}, retagged {retagged}; rows by prefecture "
          + ", ".join(f"{p} {by_pref.get(p, 0)}" for p in PREFS) + ("" if check else f" -> {path}"))
    if check:
        return
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)


if __name__ == "__main__":
    if len(sys.argv) == 2 or (len(sys.argv) == 3 and sys.argv[2] == "--check"):
        main(sys.argv[1], len(sys.argv) == 3)
    else:
        sys.exit(__doc__)
