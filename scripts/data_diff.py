"""Summarise how the bundled data changed (working copy vs the last commit), as Markdown.

Used by the weekly data-refresh workflow for its pull request description.

Run:  python scripts/data_diff.py
"""
import json
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = "src/main/resources/com/bisfinder/"
LIMIT = 25


def committed(name):
    out = subprocess.run(["git", "show", f"HEAD:{RES}{name}"], cwd=ROOT, capture_output=True, text=True,
                         encoding="utf-8")
    return json.loads(out.stdout) if out.returncode == 0 and out.stdout else []


def current(name):
    return json.loads((ROOT / RES / name).read_text(encoding="utf-8"))


def label(row):
    v = row.get("v")
    return f"{row['n']} ({v})" if v else row["n"]


def section(title, old_rows, new_rows):
    def key(r):
        return (r["id"], r.get("v") or "")

    old = {key(r): r for r in old_rows}
    new = {key(r): r for r in new_rows}
    added = [label(new[k]) for k in new if k not in old]
    removed = [label(old[k]) for k in old if k not in new]
    changed = [label(new[k]) for k in new if k in old and new[k] != old[k]]
    lines = [f"### {title}", f"{len(added)} added, {len(changed)} changed, {len(removed)} removed", ""]
    for name, items in (("Added", added), ("Changed", changed), ("Removed", removed)):
        if items:
            shown = ", ".join(sorted(items)[:LIMIT])
            more = f" and {len(items) - LIMIT} more" if len(items) > LIMIT else ""
            lines.append(f"**{name}:** {shown}{more}")
            lines.append("")
    return lines


def main():
    lines = []
    lines += section("Items", committed("equipment.json"), current("equipment.json"))
    lines += section("Monsters", committed("monsters.json"), current("monsters.json"))
    print("\n".join(lines))


if __name__ == "__main__":
    main()
