#!/usr/bin/env python3
"""
A version per region in index.json (#394): MAJOR.MINOR.PATCH for each prefecture, found by comparing the new pack
list with the previous release's.

    python3 tools/packs/region_versions.py <new index.json> <previous index.json>

writes the versions into the new index.json in place (for a release folder put together by hand). make_packs.py does
the same with --previous. The rules, for each prefecture in the new list:

- not in the previous list: 1.0.0
- in the previous list without a version (the first release that carries them): starts from 1.0.0, then the rules below
- a kind of place added or taken away (a catalogue pack that is new or gone): MAJOR, e.g. 1.4.2 -> 2.0.0
- more places in a pack (its item count went up): MINOR, e.g. 1.4.2 -> 1.5.0
- any other change to a file (fixes, places taken out, a new map): PATCH, e.g. 1.4.2 -> 1.4.3
- nothing changed: the same version

The versions go in "regions": {"JP-15": "2.1.0", ...}. Apps before 0.8.5 don't read it and still compare checksums.
"""
import json
import sys

FIRST = "1.0.0"


def parse(version):
    """[major, minor, patch] from "2.1.0", or None."""
    try:
        parts = [int(x) for x in str(version).split(".")]
    except ValueError:
        return None
    return parts if len(parts) == 3 and all(x >= 0 for x in parts) else None


def bump(version, level):
    major, minor, patch = parse(version) or parse(FIRST)
    if level == "major":
        return f"{major + 1}.0.0"
    if level == "minor":
        return f"{major}.{minor + 1}.0"
    if level == "patch":
        return f"{major}.{minor}.{patch + 1}"
    return f"{major}.{minor}.{patch}"


def change(new_packs, old_packs):
    """How one prefecture's packs changed: "major", "minor", "patch" or None. Each list holds that prefecture's packs."""
    new = {p["id"]: p for p in new_packs}
    old = {p["id"]: p for p in old_packs}
    kinds_new = {i for i, p in new.items() if p.get("kind") == "catalogue"}
    kinds_old = {i for i, p in old.items() if p.get("kind") == "catalogue"}
    if kinds_new != kinds_old:
        return "major"
    if any(new[i].get("items", 0) > old[i].get("items", 0) for i in kinds_new):
        return "minor"
    if set(new) != set(old) or any(new[i]["sha256"] != old[i]["sha256"] for i in new):
        return "patch"
    return None


def region_versions(packs, previous):
    """Code to version for every prefecture in [packs], from the [previous] index (a dict, or None for none)."""
    previous = previous or {}
    old_versions = previous.get("regions") or {}
    old_packs = previous.get("packs") or []
    codes = []
    for p in packs:
        if p["code"] not in codes:
            codes.append(p["code"])
    out = {}
    for code in codes:
        mine_old = [p for p in old_packs if p.get("code") == code]
        if not mine_old:
            out[code] = FIRST
            continue
        base = old_versions.get(code) if parse(old_versions.get(code)) else FIRST
        out[code] = bump(base, change([p for p in packs if p["code"] == code], mine_old))
    return out


def main(argv):
    if len(argv) != 3:
        print(__doc__)
        return 2
    with open(argv[1], encoding="utf-8") as f:
        index = json.load(f)
    with open(argv[2], encoding="utf-8") as f:
        previous = json.load(f)
    index["regions"] = region_versions(index["packs"], previous)
    with open(argv[1], "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, separators=(",", ":"))
    for code, v in index["regions"].items():
        was = (previous.get("regions") or {}).get(code, "-")
        print(f"  {code}  {was:>7} -> {v}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
