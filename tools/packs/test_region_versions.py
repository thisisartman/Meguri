"""Tests for the version per region (#394): python3 -m unittest discover -s tools/packs -p "test_*.py" """
import csv
import json
import os
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from region_versions import bump, change, region_versions  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
PREFECTURES = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "map", "prefectures.json")


def pack(pid, sha, items=10, kind="catalogue"):
    code = pid.split("/")[0]
    p = {"id": pid, "kind": kind, "code": code, "sha256": sha}
    if kind == "catalogue":
        p["items"] = items
    return p


OLD = {
    "format": 1, "version": "2026-12-22",
    "regions": {"JP-15": "2.1.0", "JP-13": "1.0.3"},
    "packs": [
        pack("JP-15/manhole", "a", 48), pack("JP-15/stations", "b", 120), pack("JP-15/map", "m", kind="map"),
        pack("JP-13/manhole", "c", 101),
    ],
}


class BumpTest(unittest.TestCase):
    def test_levels(self):
        self.assertEqual(bump("2.1.3", "major"), "3.0.0")
        self.assertEqual(bump("2.1.3", "minor"), "2.2.0")
        self.assertEqual(bump("2.1.3", "patch"), "2.1.4")
        self.assertEqual(bump("2.1.3", None), "2.1.3")

    def test_no_version_starts_from_one(self):
        self.assertEqual(bump(None, "minor"), "1.1.0")
        self.assertEqual(bump("2026-12-22", None), "1.0.0")


class ChangeTest(unittest.TestCase):
    old = [pack("JP-15/manhole", "a", 48), pack("JP-15/map", "m", kind="map")]

    def test_new_kind_of_place_is_major(self):
        self.assertEqual(change(self.old + [pack("JP-15/dams", "d", 5)], self.old), "major")

    def test_kind_taken_away_is_major(self):
        self.assertEqual(change([self.old[1]], self.old), "major")

    def test_more_places_is_minor(self):
        self.assertEqual(change([pack("JP-15/manhole", "a2", 50), self.old[1]], self.old), "minor")

    def test_a_fix_is_patch(self):
        self.assertEqual(change([pack("JP-15/manhole", "a2", 48), self.old[1]], self.old), "patch")

    def test_places_taken_out_is_patch(self):
        self.assertEqual(change([pack("JP-15/manhole", "a2", 40), self.old[1]], self.old), "patch")

    def test_new_map_is_patch(self):
        self.assertEqual(change([self.old[0], pack("JP-15/map", "m2", kind="map")], self.old), "patch")
        self.assertEqual(change([self.old[0]], self.old), "patch")

    def test_nothing_changed(self):
        self.assertIsNone(change(list(self.old), self.old))


class RegionVersionsTest(unittest.TestCase):
    def test_each_prefecture_from_the_previous_release(self):
        new = [
            pack("JP-15/manhole", "a2", 50), pack("JP-15/stations", "b", 120), pack("JP-15/map", "m", kind="map"),
            pack("JP-13/manhole", "c", 101),
            pack("JP-11/manhole", "e", 30),
        ]
        self.assertEqual(region_versions(new, OLD), {"JP-15": "2.2.0", "JP-13": "1.0.3", "JP-11": "1.0.0"})

    def test_first_release_with_versions_starts_at_one(self):
        old = dict(OLD)
        del old["regions"]
        new = [pack("JP-15/manhole", "a", 48), pack("JP-15/stations", "b2", 120), pack("JP-15/map", "m", kind="map"),
               pack("JP-13/manhole", "c", 101)]
        self.assertEqual(region_versions(new, old), {"JP-15": "1.0.1", "JP-13": "1.0.0"})

    def test_no_previous_index(self):
        self.assertEqual(region_versions([pack("JP-15/manhole", "a")], None), {"JP-15": "1.0.0"})


class MakePacksTest(unittest.TestCase):
    """make_packs.py writes the versions with --previous and leaves the index as it was without it."""

    def build(self, out, extra):
        with open(PREFECTURES, encoding="utf-8") as f:
            niigata = next(p for p in json.load(f) if p["code"] == "JP-15")["ja"]
        cat = os.path.join(out, "cat.csv")
        with open(cat, "w", encoding="utf-8", newline="") as f:
            w = csv.writer(f)
            w.writerow(["type", "catalog_key", "code", "name_ja", "prefecture", "notes", "source_url"])
            w.writerow(["MANHOLE_CARD", "MANHOLE_CARD:15-001", "15-001", "新潟市", niigata, "", ""])
            w.writerow(["MANHOLE_CARD", "MANHOLE_CARD:15-002", "15-002", "長岡市", niigata, "", ""])
        r = subprocess.run([sys.executable, os.path.join(HERE, "make_packs.py"), cat, PREFECTURES, out] + extra,
                           capture_output=True, text=True, encoding="utf-8")
        self.assertEqual(r.returncode, 0, r.stdout + r.stderr)
        with open(os.path.join(out, "index.json"), encoding="utf-8") as f:
            return json.load(f)

    def test_versions_with_previous(self):
        with tempfile.TemporaryDirectory() as out:
            prev = os.path.join(out, "prev.json")
            with open(prev, "w", encoding="utf-8") as f:
                json.dump({"format": 1, "version": "x", "regions": {"JP-15": "2.1.0"},
                           "packs": [pack("JP-15/manhole", "old", 1)]}, f)
            index = self.build(out, ["--previous", prev])
            self.assertEqual(index["format"], 1)
            self.assertEqual(index["regions"], {"JP-15": "2.2.0"})

    def test_no_versions_without_previous(self):
        with tempfile.TemporaryDirectory() as out:
            self.assertNotIn("regions", self.build(out, []))


if __name__ == "__main__":
    unittest.main()
