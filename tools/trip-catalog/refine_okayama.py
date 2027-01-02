"""Adds the Okayama stations of data/okayama-new-lines.json (from build_okayama_lines.py) to the regional catalogue.

    python tools/trip-catalog/refine_okayama.py tools/packs/catalogue-regions.csv

refine_tokyo.py's rules (rerunnable, nothing written if a row already in the file would change), Okayama's stations only.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "okayama-new-lines.json", only_pref={"岡山県"})
