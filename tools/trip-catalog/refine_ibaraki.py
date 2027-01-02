"""Adds the Ibaraki stations of data/ibaraki-new-lines.json (from build_ibaraki_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_ibaraki.py tools/packs/catalogue-regions.csv

The same rules as refine_tokyo.py, which does the work (rerunnable, a station already in the catalogue is the same
item, nothing is written if a row already in the file would change), for Ibaraki's stations only: the Tsukuba
Express's Tokyo and Saitama rows stay in the bundled catalogue.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "ibaraki-new-lines.json", only_pref={"茨城県"})
