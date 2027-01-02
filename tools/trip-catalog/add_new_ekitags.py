"""Adds Ekitag rows for Fukui, Shizuoka, Okayama and Hiroshima (no pack before v2.5) to the regional catalogue.

    python tools/trip-catalog/add_new_ekitags.py tools/packs/catalogue-regions.csv

Sources: jeki's news releases (https://www.jeki.co.jp/info/) and the Ekitag site's debut leaflets
(https://www.ekitag.jp/, news list of 2026-11-24), cached with their text. Only releases whose station list is in the
text are used. Rows take the Gunma rows' form: copied from the station row, one row per operator's tag, a private
railway's with its line (so a station with two operators' tags gets two items in the app). Rerunnable.

Not added: the debut leaflets of Izuhakone Railway (2023-09), Oigawa Railway (2023-08), Enshu Railway (2023-09),
Ibara Railway (2024-01), Gakunan Railway (2024-07) and JR Central's Minobu (2024-04) and Gotemba (2024-09) lines show
their stations only in pictures; they wait for a list in text. JR West has no Ekitag.
"""
import csv
import sys
from pathlib import Path

WHERE = "Where the tag is and when it can be read: the 'i' mark in the Ekitag app."
FUKUI = "jeki release 2024-09-17"
IZUKYU_ALL = "Izukyu, all 15 stations; Ekitag news 2024-03-27, list in jeki release 2024-07"
# prefecture: [(station, the operator's line at the station or "" for JR East, first day, operator and source)]. A
# private railway's tag carries its line, as the Gunma rows, so the app gives it the operator's own item (福井駅 has
# Echizen Railway's and Hapi-Line's tags). Izukyu's 15 are 南伊東 to 伊豆急下田; 伊東駅 has JR East's tag only.
NEW = {
    "福井県": [(s, "FUKUTETSU", "2024-10-01", f"Fukui Railway; {FUKUI}") for s in (
        "たけふ新駅", "北府駅", "西山公園駅", "神明駅", "足羽山公園口駅", "福井城址大名町駅")]
        + [("田原町駅", "FUKUTETSU", "2024-10-18", f"Fukui Railway; {FUKUI}")]
        + [(s, l, "2024-10-01", f"Echizen Railway; {FUKUI}") for s, l in [
            ("福井駅", "ECHIZEN_KATSUYAMA"), ("永平寺口駅", "ECHIZEN_KATSUYAMA"), ("勝山駅", "ECHIZEN_KATSUYAMA"),
            ("あわら湯のまち駅", "ECHIZEN_MIKUNI"), ("三国駅", "ECHIZEN_MIKUNI")]]
        + [(s, "HAPILINE", "2024-10-01", f"Hapi-Line Fukui; {FUKUI}") for s in (
            "芦原温泉駅", "福井駅", "鯖江駅", "武生駅", "敦賀駅")],
    "静岡県": [(s, "", "2023-12-01", "JR East Ito Line; jeki release 2023-11-27") for s in ("熱海駅", "伊東駅")]
        + [(s, "IZUKYU", "2023-12-01", "Izukyu; jeki release 2023-11-27") for s in (
            "伊豆高原駅", "伊豆熱川駅", "伊豆稲取駅", "河津駅", "伊豆急下田駅")]
        + [(s, "IZUKYU", "2024-03-27", IZUKYU_ALL) for s in (
            "南伊東駅", "川奈駅", "富戸駅", "城ヶ崎海岸駅", "伊豆大川駅", "伊豆北川駅", "片瀬白田駅", "今井浜海岸駅", "稲梓駅",
            "蓮台寺駅")]
        + [(s, "TENHAMA", "2023-09-21", "Tenryu Hamanako Railway; Ekitag debut leaflet 2023-09-21") for s in (
            "掛川駅", "桜木駅", "遠州森駅", "天竜二俣駅", "金指駅", "気賀駅", "三ヶ日駅", "知波田駅", "新所原駅")]
        + [(s, "SHIZUTETSU", "2026-03-20", "Shizuoka Railway; jeki release 2026-03-17") for s in (
            "新静岡駅", "草薙駅", "新清水駅")],
    "岡山県": [(s, "MIZUSHIMA", "2024-10-01", "Mizushima Rinkai Railway; jeki release 2024-09-24") for s in (
        "倉敷市駅", "球場前駅", "浦田駅", "栄駅", "水島駅")],
    "広島県": [(s, "ASTRAM", "2026-11-06", "Astram Line, all 22 stations; jeki release 2026-10-30") for s in (
        "本通駅", "県庁前駅", "城北駅", "新白島駅", "白島駅", "牛田駅", "不動院前駅", "祇園新橋北駅", "西原駅", "中筋駅", "古市駅",
        "大町駅", "毘沙門台駅", "安東駅", "上安駅", "高取駅", "長楽寺駅", "伴駅", "大原駅", "伴中央駅", "大塚駅", "広域公園前駅")],
}


# A tag whose station name is an Ekitag item in another prefecture takes its operator in brackets, as the Kansai tags
# (淀屋橋駅（京阪）), so the two stay two items: Astram's 大塚駅 and 牛田駅 (Tokyo has both).
BRACKET = {"ASTRAM": ("アストラムライン", "Astram Line")}
BUNDLED = Path(__file__).parent.parent.parent / "app" / "src" / "main" / "assets" / "catalogue" / "trip-niigata.csv"


def main(path):
    with open(path, encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f)
        cols, rows = reader.fieldnames, list(reader)
    elsewhere = {}
    for r in rows + list(csv.DictReader(open(BUNDLED, encoding="utf-8"))):
        if r["type"] == "EKITAG":
            elsewhere.setdefault(r["name_ja"], set()).add(r["prefecture"])
    have = {(r["prefecture"], r["name_ja"], r["notes"]) for r in rows if r["type"] == "EKITAG"}
    added = []
    for pref, tags in NEW.items():
        for name, line, since, what in tags:
            notes = f"Ekitag since {since} ({what}). {WHERE}"
            tag = name
            if elsewhere.get(name, set()) - {pref}:
                if line not in BRACKET:
                    sys.exit(f"{pref} {name}: an Ekitag item of this name is in {elsewhere[name]}; add {line} to BRACKET")
                tag = f"{name}（{BRACKET[line][0]}）"
            if (pref, tag, notes) in have:
                continue
            # a station joined with the tram stop above it keeps the stop's name (Astram's 本通駅: 本通停留場)
            for as_name in (name, name.removesuffix("駅") + "停留場"):
                st = [r for r in rows if r["type"] == "EKI_STAMP" and r["prefecture"] == pref
                      and r["name_ja"] == as_name and (not line or r["line_id"] == line)]
                if st:
                    break
            if len({r["catalog_key"] for r in st}) != 1:
                sys.exit(f"{pref} {name} {line}: {len(st)} station rows, keys {sorted({r['catalog_key'] for r in st})}")
            st = st[0]
            row = {c: "" for c in cols}
            for c in ("name_romaji", "prefecture", "municipality", "lat", "lng"):
                row[c] = st[c]
            if line:
                for c in ("line_id", "line_name_ja", "line_name_romaji", "line_colour"):
                    row[c] = st[c]
            row["name_ja"] = tag
            if st["name_ja"] != name:
                row["name_romaji"] = st["name_romaji"].removesuffix(" Stop") + " Station"
            if tag != name:
                row["name_romaji"] += f" ({BRACKET[line][1]})"
            row.update(type="EKITAG", place_name=name, availability="confirmed", notes=notes)
            added.append(row)
    rows += added
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, cols, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    print("Ekitag rows added", len(added), "->", path)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
