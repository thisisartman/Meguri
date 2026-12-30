"""python -m unittest tools/trip-catalog/test_line_colours.py"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from line_colours import colour, forms, norm, pick  # noqa: E402


def master(rid, name, tag="", members=()):
    return ("route_master", rid, {"name": name, "colour": tag} if tag else {"name": name}, list(members))


class LineColoursTest(unittest.TestCase):
    def test_colour_is_hex_only(self):
        self.assertEqual("#80C241", colour("#80c241"))
        self.assertEqual("#80C241", colour("80C241"))
        self.assertEqual("#FFAA00", colour("#fa0"))
        self.assertIsNone(colour("blue"))
        self.assertIsNone(colour("#80C241;#000000"))
        self.assertIsNone(colour(""))

    def test_names_compare_without_operator_long_names_termini_or_jr(self):
        self.assertEqual("京王線", norm("京王電鉄京王線"))
        self.assertEqual("西武秩父線", norm("西武鉄道西武秩父線"))
        self.assertEqual("西武園線", norm("西武西武園線"))
        self.assertEqual("埼京線", norm("JR埼京線 (大崎 ↔ 大宮)"))
        self.assertEqual("東京メトロ丸ノ内線", norm("東京メトロ 丸ノ内線"))
        self.assertIn("東海道線", forms("JR東海道本線"))
        self.assertIn("つくばエクスプレス", forms("つくばエクスプレス線"))
        self.assertFalse(forms("京王線") & forms("西武線"))

    def test_one_colour_wins_and_anything_else_is_empty(self):
        lines = [master(1, "JR山手線", "#b1cb39", [10]), master(2, "JR中央線快速", "#F15620"),
                 ("route", 3, {"name": "JR中央線快速", "colour": "#f49824"}, []), master(4, "東武亀戸線", "blue"),
                 master(5, "只見線")]
        routes = {10: {"name": "山手線 内回り"}}
        self.assertEqual("#B1CB39", pick("JR_YAMANOTE", "山手線", lines, routes)[0])
        self.assertEqual(("", "OSM gives more than one colour: #F15620, #F49824"), pick("JR_CHUO", "中央線快速", lines, routes)[:2])
        self.assertEqual("", pick("TOBU_KAMEIDO", "東武亀戸線", lines, routes)[0])
        self.assertEqual(("", "no colour tag in OSM"), pick("JR_TADAMI", "只見線", lines, routes)[:2])
        self.assertEqual(("", "no OSM line of this name"), pick("JR_YAHIKO", "弥彦線", lines, routes)[:2])

    def test_a_member_route_with_another_colour_makes_it_empty(self):
        lines = [master(1, "京成本線", "#005AAA", [10])]
        self.assertEqual("", pick("KEISEI_MAIN", "京成本線", lines, {10: {"name": "京成本線", "colour": "#014ea0"}})[0])


if __name__ == "__main__":
    unittest.main()
