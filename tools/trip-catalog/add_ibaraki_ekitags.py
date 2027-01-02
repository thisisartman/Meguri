"""Adds the Ibaraki Ekitag rows the published pack (2026-11-23) lacked to the regional catalogue.

    python tools/trip-catalog/add_ibaraki_ekitags.py tools/packs/catalogue-regions.csv

Sources: jeki's news releases (https://www.jeki.co.jp/info/), cached as PDFs and their text. Rows take the published
rows' form: copied from the station row, a JR East tag with no line, put after the last Ibaraki Ekitag row. The
published rows are never changed (their Kanto Railway and Kashima Rinkai tags carry no line, as published). Rerunnable.

Not added: ekitag.net, a fan site, lists about 14 more Ibaraki stations (Tomobe, Ushiku, Omika, Fukuroda ...) whose
official releases are not cached here; they wait for an official list.
"""
import csv
import sys

WHERE = "Where the tag is and when it can be read: the 'i' mark in the Ekitag app."
NEW = [  # station, first day, what the release says (release number and date)
    ("古河駅", "2024-01-25", "JR East Utsunomiya Line; jeki release 2024-01-24"),
    ("常陸鴻巣駅", "2025-10-04", "JR East Suigun Line; jeki release 2025-09-22"),
    ("山方宿駅", "2025-10-04", "JR East Suigun Line; jeki release 2025-09-22"),
    ("稲田駅", "2025-10-04", "JR East Mito Line; jeki release 2025-09-22"),
    ("結城駅", "2025-10-04", "JR East Mito Line; jeki release 2025-09-22"),
    ("勝田駅", "2026-02-01", "JR East Joban Line; jeki release 2026-01-28"),
    ("鹿島サッカースタジアム駅", "2026-08-07",
     "JR East Kashima Line; jeki release 2026-07-31. The stamp also shows in Kashima Rinkai Railway's stamp book"),
]
PREF = "茨城県"


def main(path):
    with open(path, encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        cols, rows = reader.fieldnames, list(reader)
    have = {r["name_ja"] for r in rows if r["type"] == "EKITAG" and r["prefecture"] == PREF}
    last = max(i for i, r in enumerate(rows) if r["type"] == "EKITAG" and r["prefecture"] == PREF)
    added = []
    for name, since, what in NEW:
        if name in have:
            continue
        st = next(r for r in rows if r["type"] == "EKI_STAMP" and r["prefecture"] == PREF and r["name_ja"] == name)
        row = {c: "" for c in cols}
        for c in ("name_ja", "name_romaji", "prefecture", "municipality", "lat", "lng"):
            row[c] = st[c]
        row.update(type="EKITAG", place_name=st["place_name"] or name, availability="confirmed",
                   notes=f"Ekitag since {since} ({what}). {WHERE}")
        added.append(row)
    rows[last + 1:last + 1] = added
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, cols, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    print("Ekitag rows added", [r["name_ja"] for r in added], "->", path)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
