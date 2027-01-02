"""Adds the Aichi stations of data/aichi-new-lines.json (from build_aichi_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_aichi.py tools/packs/catalogue-regions.csv

refine_tokyo.py's rules (rerunnable, nothing written if a row already in the file would change), Aichi's stations only.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "aichi-new-lines.json", only_pref={"愛知県"})
