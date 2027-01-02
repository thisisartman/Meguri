"""Adds the Fukui stations of data/fukui-new-lines.json (from build_fukui_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_fukui.py tools/packs/catalogue-regions.csv

refine_tokyo.py's rules (rerunnable, nothing written if a row already in the file would change), Fukui's stations only.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "fukui-new-lines.json", only_pref={"福井県"})
