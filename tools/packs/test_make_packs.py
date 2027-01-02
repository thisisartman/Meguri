"""python -m unittest tools/packs/test_make_packs.py"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from make_packs import pack_columns  # noqa: E402


class PackColumnsTest(unittest.TestCase):
    header = ["type", "series", "line_id", "line_colour", "availability"]

    def test_an_optional_column_no_row_fills_is_left_out(self):
        group = [["EKI_STAMP", "", "JR_JOETSU", "", ""], ["EKI_STAMP", "", "JR_IIYAMA", " ", ""]]
        # series is empty too, but it is not one of the optional columns, so older packs keep their bytes
        self.assertEqual([0, 1, 2, 4], pack_columns(self.header, group))

    def test_one_filled_row_keeps_it(self):
        group = [["EKI_STAMP", "", "JR_JOETSU", "", ""], ["EKI_STAMP", "", "JR_YAMANOTE", "#B1CB39", ""]]
        self.assertEqual([0, 1, 2, 3, 4], pack_columns(self.header, group))


if __name__ == "__main__":
    unittest.main()
