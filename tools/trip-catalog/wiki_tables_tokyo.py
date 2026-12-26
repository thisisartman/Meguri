"""Fetches the ja.wikipedia article of each line in data/tokyo-line-defs.json (one request every 6 s, cached in
sources/wiki/) and prints the station tables found under 駅一覧, to choose each line's 'table'.

    python tools/trip-catalog/wiki_tables_tokyo.py [article ...]
"""
import json
import sys
from pathlib import Path

from build_niigata_lines import fetch_wiki, wiki_tables

HERE = Path(__file__).parent


def main(only):
    defs = json.loads((HERE / "data" / "tokyo-line-defs.json").read_text(encoding="utf-8"))
    seen = []
    for d in defs["lines"]:
        if "wiki" in d and d["wiki"] not in seen and (not only or d["wiki"] in only):
            seen.append(d["wiki"])
    for title in seen:
        fetch_wiki(title)
        try:
            tables = wiki_tables(title)
        except StopIteration:
            print(f"== {title}: no 駅一覧 heading")
            continue
        print(f"== {title}")
        for name, names in tables.items():
            print(f"  [{name}] {len(names)}: " + " ".join(n.removesuffix("駅") for n in names))


if __name__ == "__main__":
    main(sys.argv[1:])
