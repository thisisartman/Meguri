"""Adds the Shizuoka stations of data/shizuoka-new-lines.json (from build_shizuoka_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_shizuoka.py tools/packs/catalogue-regions.csv

refine_tokyo.py's rules (rerunnable, nothing written if a row already in the file would change), Shizuoka's stations only.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "shizuoka-new-lines.json", only_pref={"静岡県"})
