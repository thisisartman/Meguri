"""python -m unittest tools/packs/test_make_packs.py"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from make_packs import label_jr_tags, pack_columns  # noqa: E402


class PackColumnsTest(unittest.TestCase):
    header = ["type", "series", "line_id", "line_colour", "availability"]

    def test_an_optional_column_no_row_fills_is_left_out(self):
        group = [["EKI_STAMP", "", "JR_JOETSU", "", ""], ["EKI_STAMP", "", "JR_IIYAMA", " ", ""]]
        # series is empty too, but it is not one of the optional columns, so older packs keep their bytes
        self.assertEqual([0, 1, 2, 4], pack_columns(self.header, group))

    def test_one_filled_row_keeps_it(self):
        group = [["EKI_STAMP", "", "JR_JOETSU", "", ""], ["EKI_STAMP", "", "JR_YAMANOTE", "#B1CB39", ""]]
        self.assertEqual([0, 1, 2, 3, 4], pack_columns(self.header, group))


class JrTagLabelTest(unittest.TestCase):
    header = ["type", "catalog_key", "name_ja", "prefecture", "line_id", "line_name_ja", "line_name_romaji"]

    def row(self, name, line_id="", line_ja="", kind="EKITAG", pref="東京都", key=""):
        return [kind, key, name, pref, line_id, line_ja, line_ja and line_id]

    def test_jr_row_beside_another_railway_gets_jr_east(self):
        rows = [self.row("上野駅"), self.row("上野駅", "METRO_GINZA", "東京メトロ銀座線")]
        self.assertEqual(1, len(label_jr_tags(self.header, rows)))
        self.assertEqual(["", "JR東日本", "JR East"], rows[0][4:])
        self.assertEqual(["METRO_GINZA", "東京メトロ銀座線"], rows[1][4:6])

    def test_a_station_with_only_jr_or_only_lines_is_left_alone(self):
        rows = [self.row("神田駅"), self.row("十日町駅", "JR_IIYAMA", "飯山線", pref="新潟県"),
                self.row("十日町駅", "HOKUETSU_HOKUHOKU", "ほくほく線", pref="新潟県"), self.row("上野駅", kind="EKI_STAMP"),
                self.row("上野駅", "JR_YAMANOTE", "山手線", kind="EKI_STAMP")]
        before = [list(r) for r in rows]
        self.assertEqual([], label_jr_tags(self.header, rows))
        self.assertEqual(before, rows)

    def test_same_name_in_another_prefecture_or_a_given_key_is_not_matched(self):
        rows = [self.row("青海駅", pref="新潟県"), self.row("青海駅", "YURIKAMOME", "ゆりかもめ"),
                self.row("大宮駅", key="EKITAG:大宮駅 (JR)", pref="埼玉県"), self.row("大宮駅", "NEW_SHUTTLE", "ニューシャトル", pref="埼玉県")]
        self.assertEqual([], label_jr_tags(self.header, rows))


if __name__ == "__main__":
    unittest.main()
