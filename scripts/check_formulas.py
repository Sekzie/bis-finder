"""Warn when the OSRS Wiki DPS calculator's formula code changes.

BIS Finder's calculator is an independent Java version of the wiki calculator's formulas. Data changes are picked up
by update_data.py, but formula changes (a new boss mechanic, a new item effect) need code changes here. This script
compares the calculator's formula files with the versions last reviewed (stored in upstream-formulas.json) and
lists the ones that changed.

Run:
  python scripts/check_formulas.py                  # report changes (exit code 1 if any)
  python scripts/check_formulas.py --report out.md  # also write a Markdown report
  python scripts/check_formulas.py --accept         # mark the current versions as reviewed
"""
import hashlib
import json
import sys
import urllib.request
from pathlib import Path

REPO = "weirdgloop/osrs-dps-calc"
RAW = f"https://raw.githubusercontent.com/{REPO}/main/"
UA = {"User-Agent": "runelite-bis-finder-plugin/formula-check"}
BASELINE = Path(__file__).resolve().parent / "upstream-formulas.json"

# The calculator files whose logic BIS Finder reimplements.
FILES = [
    "src/lib/PlayerVsNPCCalc.ts",
    "src/lib/BaseCalc.ts",
    "src/lib/NPCVsPlayerCalc.ts",
    "src/lib/HitDist.ts",
    "src/lib/Math.ts",
    "src/lib/MonsterScaling.ts",
    "src/lib/Equipment.ts",
    "src/lib/constants.ts",
    "src/lib/scaling/ChambersOfXeric.ts",
    "src/lib/scaling/TheatreOfBlood.ts",
    "src/lib/scaling/TombsOfAmascut.ts",
    "src/lib/scaling/Vardorvis.ts",
    "src/lib/scaling/Phases.ts",
    "src/lib/scaling/DefenceReduction.ts",
    "src/lib/dists/bolts.ts",
    "src/lib/dists/claws.ts",
    "src/types/SpellMax.ts",
    "src/types/Spell.ts",
    "src/enums/Prayer.ts",
]


def digest(path):
    req = urllib.request.Request(RAW + path, headers=UA)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return hashlib.sha256(r.read()).hexdigest()
    except Exception as e:  # a moved or deleted file is a change worth reviewing too
        return f"missing ({e.__class__.__name__})"


def main(args):
    current = {f: digest(f) for f in FILES}
    if "--accept" in args:
        BASELINE.write_text(json.dumps(current, indent=2) + "\n", encoding="utf-8")
        print(f"Marked {len(current)} files as reviewed.")
        return 0

    reviewed = json.loads(BASELINE.read_text(encoding="utf-8")) if BASELINE.exists() else {}
    changed = [f for f in FILES if reviewed.get(f) != current[f]]
    if not changed:
        print("No formula changes since the last review.")
        return 0

    lines = [
        "The OSRS Wiki DPS calculator changed files whose formulas BIS Finder reimplements. "
        "Review each change and update the Java calculator if needed, then run "
        "`python scripts/check_formulas.py --accept` and commit `scripts/upstream-formulas.json`.",
        "",
    ]
    for f in changed:
        lines.append(f"- [`{f}`](https://github.com/{REPO}/commits/main/{f}) (history)")
    report = "\n".join(lines) + "\n"
    print(report)
    if "--report" in args:
        Path(args[args.index("--report") + 1]).write_text(report, encoding="utf-8")
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
