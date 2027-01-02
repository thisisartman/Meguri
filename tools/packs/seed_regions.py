"""Starts the regional catalogue (tools/packs/catalogue-regions.csv) from a published release's packs.

    python tools/packs/seed_regions.py <release dir> tools/packs/catalogue-regions.csv JP-08 JP-23 JP-26 JP-27

The bundled catalogue (app/src/main/assets/catalogue/trip-niigata.csv) holds Niigata, Saitama, Tokyo and Gunma, the
prefectures the app itself knows. The packs of the other prefectures were built in folders outside the repository and
published as they were (Ibaraki 2026-11-23, Aichi, Kyoto and Osaka 2026-11-24). Their station and Ekitag rows come
back here exactly as the phones have them, so a line added to one of these prefectures keeps every published key:
the rows of the release's EKI_STAMP and EKITAG packs of each prefecture given, with the bundled catalogue's header
plus `availability`. Their notes are the packs' (sources already out) and `source_url` is empty. Refuses to overwrite
an existing file.
"""
import csv
import gzip
import io
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
BUNDLED = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "catalogue", "trip-niigata.csv")
TYPES = ("EKI_STAMP", "EKITAG")


def main(release, out, codes):
    if os.path.exists(out):
        sys.exit(f"{out} exists")
    with open(BUNDLED, encoding="utf-8", newline="") as f:
        header = next(csv.reader(f)) + ["availability"]
    idx = json.load(open(os.path.join(release, "index.json"), encoding="utf-8"))
    rows = []
    for p in idx["packs"]:
        if p["kind"] != "catalogue" or p["code"] not in codes or p["type"] not in TYPES:
            continue
        text = gzip.decompress(open(os.path.join(release, p["file"]), "rb").read()).decode("utf-8")
        got = list(csv.DictReader(io.StringIO(text, newline="")))
        extra = set(got[0]) - set(header)
        if extra:
            sys.exit(f"{p['file']}: columns the catalogue has not: {extra}")
        rows += [{c: r.get(c, "") for c in header} for r in got]
        print(f"{p['id']:16} {len(got)} rows")
    with open(out, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=header, lineterminator="\n")
        w.writeheader()
        w.writerows(rows)
    print(f"{len(rows)} rows -> {out}")


if __name__ == "__main__":
    if len(sys.argv) < 4:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2], set(sys.argv[3:]))
