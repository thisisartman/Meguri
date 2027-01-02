"""python -m unittest tools/trip-catalog/test_line_colours.py"""
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import json  # noqa: E402

from line_colours import RECORD, colour, decide, forms, norm, pick  # noqa: E402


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

    def test_full_width_letters_and_small_operators_names_compare_away(self):
        self.assertEqual("信越本線", norm("ＪＲ信越本線"))
        self.assertEqual("越後線", norm("JR越後線 （吉田 ↔ 新潟）"))
        self.assertTrue(forms("ほくほく線") & forms("北越急行ほくほく線"))
        self.assertTrue(forms("秩父鉄道秩父本線") & forms("秩父本線"))
        self.assertTrue(forms("妙高はねうまライン") & forms("えちごトキめき鉄道妙高はねうまライン"))
        # A big operator's name stays, so its line never meets JR's of the same name
        self.assertFalse(forms("東武日光線") & forms("JR日光線"))
        self.assertFalse(forms("西武秩父線") & forms("秩父本線"))

    def test_the_trains_relations_win_over_the_tracks(self):
        lines = [master(1, "西武新宿線", "#00A6BF"),
                 ("route", 2, {"name": "西武新宿線", "route": "railway", "colour": "#01A4B0"}, []),
                 ("route", 3, {"name": "秩父本線", "route": "railway", "colour": "#4169E1"}, [])]
        self.assertEqual("#00A6BF", pick("SEIBU_SHINJUKU", "西武新宿線", lines, {})[0])
        # With no train relation, the track's colour is what OSM gives
        self.assertEqual("#4169E1", pick("CHICHIBU_MAIN", "秩父鉄道秩父本線", lines, {})[0])

    def test_a_decided_line_wins_over_osm_and_names_its_source(self):
        lines = [master(1, "JR上越線"), master(2, "秩父本線", "#4169E1")]
        decided = {"JR_JOETSU": {"colour": "#00b3e6", "source": "wikipedia:日本の鉄道ラインカラー一覧", "note": "sky blue"},
                   "CHICHIBU_MAIN": {"colour": "", "source": "", "note": "no stated colour"}}
        joetsu = decide("JR_JOETSU", "上越線", lines, {}, decided)
        self.assertEqual(("#00B3E6", "wikipedia:日本の鉄道ラインカラー一覧"), (joetsu["colour"], joetsu["source"]))
        chichibu = decide("CHICHIBU_MAIN", "秩父鉄道秩父本線", lines, {}, decided)
        self.assertEqual(("", "", "no stated colour", "#4169E1"),
                         (chichibu["colour"], chichibu["source"], chichibu["why_empty"], chichibu["osm_result"]))
        self.assertEqual(("#B1CB39", "osm"), tuple(decide("JR_YAMANOTE", "山手線", [master(3, "JR山手線", "#b1cb39")], {}, {})[k]
                                                   for k in ("colour", "source")))

    def test_the_record_names_a_source_for_every_colour(self):
        lines = json.loads(RECORD.read_text(encoding="utf-8"))["lines"]
        for line_id, r in lines.items():
            if r["colour"]:
                self.assertRegex(r["source"], r"^(osm|operator:https?://\S+|wikipedia:\S+)$", line_id)
            else:
                self.assertTrue(r["why_empty"], line_id)
        self.assertEqual("#CB7B35", lines["JR_BANETSU_WEST"]["colour"])
        self.assertEqual("#0072BA", lines["JR_TOKAIDO_SHINKANSEN"]["colour"])
        self.assertEqual("osm", lines["METRO_GINZA"]["source"])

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
