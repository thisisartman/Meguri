"""Adds the Kyoto stations of data/kyoto-new-lines.json (from build_kyoto_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_kyoto.py tools/packs/catalogue-regions.csv

refine_tokyo.py's rules (rerunnable, nothing written if a row already in the file would change), Kyoto's stations only.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "kyoto-new-lines.json", only_pref={"京都府"})
