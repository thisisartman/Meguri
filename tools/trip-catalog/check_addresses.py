"""Lists catalogue items whose address and stored position disagree by more than 1 km (item pages, Task 5.2, step 3).

    python tools/trip-catalog/check_addresses.py app/src/main/assets/catalogue/trip-niigata.csv > address-check.csv

Run once by hand, online; it is not part of the unit suite and the app never runs it (the app opens addresses in
Google Maps and reads nothing back). Each address is looked up in the GSI address search
(https://msearch.gsi.go.jp/address-search/AddressSearch), one request a second. The output is a CSV of the items to
look at: catalog_key, name, address, stored lat/lng, the address's lat/lng and the distance in km. Nothing in the
catalogue is changed; the list is for the owner.
"""
import csv
import json
import math
import sys
import time
import urllib.parse
import urllib.request

URL = "https://msearch.gsi.go.jp/address-search/AddressSearch?q="
AGENT = "meguri-catalogue-check/0.1 (address check; one request a second)"
LIMIT_KM = 1.0


def km(lat1, lng1, lat2, lng2):
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp, dl = p2 - p1, math.radians(lng2 - lng1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def look_up(address):
    req = urllib.request.Request(URL + urllib.parse.quote(address), headers={"User-Agent": AGENT})
    with urllib.request.urlopen(req, timeout=30) as f:
        hits = json.load(f)
    if not hits:
        return None
    lng, lat = hits[0]["geometry"]["coordinates"]
    return lat, lng


def main(path):
    out = csv.writer(sys.stdout)
    out.writerow(["catalog_key", "name_ja", "address", "lat", "lng", "address_lat", "address_lng", "km"])
    with open(path, encoding="utf-8") as f:
        for row in csv.DictReader(f):
            address = (row.get("address") or "").strip()
            if not address or not row.get("lat") or not row.get("lng"):
                continue
            try:
                hit = look_up(address)
            except Exception as e:  # a failed lookup is listed, not skipped
                out.writerow([row["catalog_key"], row["name_ja"], address, row["lat"], row["lng"], "", "", "lookup failed: %s" % e])
                continue
            finally:
                time.sleep(1)
            if hit is None:
                out.writerow([row["catalog_key"], row["name_ja"], address, row["lat"], row["lng"], "", "", "not found"])
                continue
            d = km(float(row["lat"]), float(row["lng"]), hit[0], hit[1])
            if d > LIMIT_KM:
                out.writerow([row["catalog_key"], row["name_ja"], address, row["lat"], row["lng"], hit[0], hit[1], "%.2f" % d])


if __name__ == "__main__":
    main(sys.argv[1])
