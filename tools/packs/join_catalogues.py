"""Joins the bundled catalogue and the regional one into the one file make_packs.py reads.

    python tools/packs/join_catalogues.py app/src/main/assets/catalogue/trip-niigata.csv \
        tools/packs/catalogue-regions.csv catalogue-packs.csv

The header is the first file's, then any column only the second has (`availability`). It refuses to write when
- one prefecture's rows of one type are in both files (a pack must come from one of them), or
- one station or Ekitag key is in two prefectures (a key is one item on the phone, whichever pack brings it).
"""
import csv
import sys

# Published before this check: each key is in two prefectures' packs since 2026-11 (Tokyo's Kyobashi and Osaka's,
# Saitama's Nitta and Kyoto's). Changing a published key loses finds, so these stay; no new one may join them
KNOWN = {"EKI_STAMP:京橋駅", "EKI_STAMP:新田駅"}


def key(r):
    return r["catalog_key"] or f"{r['type']}:{r['code'] or r['name_ja']}"


def main(paths, out):
    header, parts = [], []
    for path in paths:
        with open(path, encoding="utf-8", newline="") as f:
            reader = csv.DictReader(f)
            header += [c for c in reader.fieldnames if c not in header]
            parts.append(list(reader))
    groups = [{(r["prefecture"], r["type"]) for r in rows} for rows in parts]
    both = set.intersection(*groups) if len(groups) > 1 else set()
    if both:
        sys.exit(f"in more than one catalogue: {sorted(both)}")
    prefs = {}
    for rows in parts:
        for r in rows:
            if r["type"] in ("EKI_STAMP", "EKITAG"):
                prefs.setdefault(key(r), set()).add(r["prefecture"])
    shared = {k: v for k, v in prefs.items() if len(v) > 1 and k not in KNOWN}
    if shared:
        sys.exit(f"keys in two prefectures: {shared}")
    with open(out, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=header, lineterminator="\n")
        w.writeheader()
        for rows in parts:
            w.writerows({c: r.get(c, "") for c in header} for r in rows)
    print(f"{sum(len(p) for p in parts)} rows -> {out}")


if __name__ == "__main__":
    if len(sys.argv) < 4:
        sys.exit(__doc__)
    main(sys.argv[1:-1], sys.argv[-1])
