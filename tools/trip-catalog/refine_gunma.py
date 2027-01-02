"""Adds the lines of data/gunma-new-lines.json (from build_gunma_lines.py) to the bundled catalogue.

    python tools/trip-catalog/refine_gunma.py app/src/main/assets/catalogue/trip-niigata.csv

The same rules as refine_tokyo.py, which does the work: rerunnable, a station already in the catalogue is the same
item, and nothing is written if a row already in the file would change.
"""
import sys

from refine_tokyo import main

if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1], "gunma-new-lines.json")
