"""Rank each missing ABI symbol by the number of distinct frozen corpus JARs referencing it."""
import argparse
import json
from collections import defaultdict
from pathlib import Path

def rank(rows):
    incidence = defaultdict(set)
    for jar, row in rows.items():
        for symbol in row["missing"]:
            incidence[symbol].add(jar)
    return [{"symbol": symbol, "count": len(jars), "jars": sorted(jars)}
            for symbol, jars in sorted(incidence.items(), key=lambda pair: (-len(pair[1]), pair[0]))[:20]]

def rankings(survey):
    return {when: {platform: rank(json.loads((survey / f"{when}-{platform}.json").read_bytes()))
                   for platform in ("forge", "neoforge", "fabric")} for when in ("before", "after")}

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("survey", type=Path)
    parser.add_argument("out", type=Path)
    args = parser.parse_args()
    args.out.write_text(json.dumps(rankings(args.survey), indent=2) + "\n", encoding="utf8")
