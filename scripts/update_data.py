"""Regenerate the plugin's game data in src/main/resources/com/bisfinder/.

Sources:
  * Monster + equipment stats: the OSRS Wiki DPS calculator's data files
    (github.com/weirdgloop/osrs-dps-calc, cdn/json), which are built from the OSRS Wiki.
  * Boss list: the OSRS Wiki's Category:Bosses.
  * Slayer tasks each monster counts for, and its max hits: the info box on its OSRS Wiki page.
  * What an info box can't say about a monster's attacks: boss_hits.json, checked by hand on the wiki.
  * The HP and attacks of boss phases: boss_phases.json, checked by hand on the wiki too.

Run:  python scripts/update_data.py
"""
import json
import re
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import wear_needs

RAW = "https://raw.githubusercontent.com/weirdgloop/osrs-dps-calc/main"
WIKI = "https://oldschool.runescape.wiki/api.php"
UA = {"User-Agent": "runelite-bis-finder-plugin/data-script"}
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/com/bisfinder"

# Max hits checked by hand on the wiki, for bosses the calculator's data gets wrong
BOSS_HITS = json.loads((Path(__file__).resolve().parent / "boss_hits.json").read_text(encoding="utf-8"))
BOSS_PHASES = json.loads((Path(__file__).resolve().parent / "boss_phases.json").read_text(encoding="utf-8"))
MONSTER_RULES = json.loads((Path(__file__).resolve().parent / "monster_rules.json").read_text(encoding="utf-8"))
# The kinds of attack monster_rules.json can name, besides weapons and ammo (DpsCalc.isA reads them)
ATTACK_KINDS = {"melee", "ranged", "magic", "melee attack", "ranged attack", "magic attack", "stab", "slash", "crush", "spell", "standard spell",
                "strike spell", "air spell", "water spell", "earth spell", "fire spell", "halberd", "fire arrow", "karambwan poison",
                "Saradomin Strike", "Claws of Guthix", "Flames of Zamorak"}

# What an uncharged, inactive or worn-out item turns into once it's charged or repaired (the first version that exists)
CHARGED = ["Charged", "Active", "Activated", "New"]
CHARGED_TO = {
    "Uncharged": CHARGED,
    "Inactive": CHARGED,
    "Empty": CHARGED,
    "Locked + Uncharged": ["Locked + Charged"],
    "0": ["Undamaged"],
}
# Broken items mostly keep their stats in the calculator's data. The ones without any (Moons armour) count as repaired too
REPAIRED_TO = ["New", "Normal"]


def fetch(url):
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
        return r.read().decode("utf-8")


def wiki_category(category):
    names, cont = set(), {}
    while True:
        q = {"action": "query", "list": "categorymembers", "cmtitle": "Category:" + category,
             "cmnamespace": 0, "cmlimit": 500, "format": "json", **cont}
        data = json.loads(fetch(WIKI + "?" + urllib.parse.urlencode(q)))
        names |= {m["title"] for m in data["query"]["categorymembers"]}
        if "continue" not in data:
            return names
        cont = data["continue"]


def wiki_pages(names):
    """Monster or item name -> the text of its wiki page (redirects followed)."""
    found, names = {}, sorted(names)

    def load(i):
        q = {"action": "query", "prop": "revisions", "rvprop": "content", "rvslots": "main", "format": "json",
             "formatversion": 2, "redirects": 1, "titles": "|".join(names[i:i + 50])}
        data = json.loads(fetch(WIKI + "?" + urllib.parse.urlencode(q)))["query"]
        page_of = {e["from"]: e["to"] for kind in ("normalized", "redirects") for e in data.get(kind, [])}
        pages = {p["title"]: p["revisions"][0]["slots"]["main"]["content"] for p in data["pages"] if "revisions" in p}
        for name in names[i:i + 50]:
            title = page_of.get(name, name)
            found[name] = pages.get(page_of.get(title, title), "")

    with ThreadPoolExecutor(4) as pool:
        list(pool.map(load, range(0, len(names), 50)))
    return found


def quest_names():
    """Every quest's and miniquest's page title, except the one that's done in parts you can't tell apart by its name."""
    names = {n for c in ("Quests", "Miniquests", "Free-to-play quests", "Members' quests") for n in wiki_category(c) if "/" not in n}
    return {n for n in names if not n.startswith("Quest") and n not in ("Miniquests", "Optimal quest guide", "Recipe for Disaster")}


def slayer_tasks(text):
    """The Slayer tasks on a monster's page, e.g. Vorkath -> ["Blue Dragons"]."""
    found = []
    for line in re.findall(r"^\|[ \t]*cat\d*[ \t]*=(.*)$", text, re.M):
        for task in re.split(r"\{\{|<", line)[0].split(","):
            task = task.strip()
            # every boss has "Bosses": a boss task names the boss itself
            if task and task not in ("Bosses", "None", "No", "N/A") and task not in found:
                found.append(task)
    return found


def info_boxes(text):
    """The fields of every monster info box on a page."""
    boxes = []
    for start in re.finditer(r"\{\{\s*Infobox Monster", text, re.I):
        depth, parts, part, i = 0, [], "", start.start()
        while i < len(text):
            pair = text[i:i + 2]
            if pair in ("{{", "[["):
                depth += 1
            elif pair in ("}}", "]]"):
                depth -= 1
                if depth == 0:
                    break
            elif text[i] == "|" and depth == 1:
                parts.append(part)
                part, i = "", i + 1
                continue
            else:
                part, i = part + text[i], i + 1
                continue
            part, i = part + pair, i + 2
        fields = {}
        for p in (parts + [part])[1:]:
            key, _, value = p.partition("=")
            value = re.sub(r"<ref[^>/]*/>|<ref.*?</ref>|<!--.*?-->", "", value, flags=re.S)
            value = re.sub(r"\[\[(?:[^|\]]*\|)?([^\]]*)\]\]", r"\1", re.sub(r"<br\s*/?>", "; ", value))
            fields[" ".join(key.lower().split())] = " ".join(value.split())
        boxes.append(fields)
    return boxes


def max_hit_line(boxes, monster_id, version):
    """The "max hit" line for this version of a monster, found by its game id. Empty when the page doesn't have it."""
    same_id = [(box, key[2:]) for box in boxes for key, value in box.items()
               if re.fullmatch(r"id\d*", key) and str(monster_id) in re.findall(r"(?<![a-z\d])\d+", value.lower())]
    named = [(box, n) for box, n in same_id if box.get("version" + n, "").lower() == version.lower()]
    # one id can have several versions, of which only one has the id (an awakened boss)
    named += [(box, key[7:]) for box in (boxes if same_id else []) for key, value in box.items()
              if re.fullmatch(r"version\d+", key) and value.lower() == version.lower()]
    for box, n in (named or same_id)[:1]:
        return box.get("max hit" + n) or box.get("max hit") or ""
    return ""


STYLE_WORDS = {"melee": r"melee|stab|slash|crush", "ranged": r"ranged?\b|arrow", "magic": r"magic|mage"}
# Words that mean a max hit isn't the monster's usual attack
NOT_USUAL = (r"special|spec\b|charge|stomp|explo|laser|fire|breath|poison|venom|typeless|recoil|with |without|protect|prayer|if |when |through|"
             r"knock|whirl|aoe|drain|lightning|portal|drum|axe|slam|surge|per |heal|bomb|meteor|unconfirmed|phase|total")


def listed_hits(line):
    """Style -> max hit in an info box's "max hit" line, with "any" for a number without a style."""
    out = {}
    for hit, times, unsure, label in re.findall(r"(\d+(?:\s*[-\u2013]\s*\d+)?)\s*((?:[x\u00d7]\s*\d+)?)\s*([+?%]?)\s*(?:\(([^()]*)\))?", line):
        label = label.strip().lower()
        if times or unsure in ("?", "%") or re.search(r"[x\u00d7]\s*\d", label):
            continue  # hits several times, or nobody is sure: boss_hits.json has those
        styles = [k for k, words in STYLE_WORDS.items() if re.search(words, label)]
        rest = re.sub("|".join(STYLE_WORDS.values()), "", label)
        if re.search(NOT_USUAL, rest):
            continue
        number = int(re.split(r"[-\u2013]", hit)[-1])
        for style in styles or (["any"] if re.fullmatch(r"(?:normal|standard|regular|auto.?attacks?|basic|default|approx)?", label) else []):
            out.setdefault(style, number)
    return out


def use_listed_hits(attacks, line):
    """Replaces max hits worked out from a monster's stats with the ones its info box lists."""
    listed = listed_hits(line)
    style = lambda a: a["p"] if a["p"] in STYLE_WORDS else "melee" if a["r"] == "melee" else a["r"]
    unlisted = [a for a in attacks if style(a) not in listed]
    highest = max((a["m"] for a in unlisted), default=0)
    several = len({style(a) for a in attacks}) > 1
    for a in attacks:
        if style(a) in listed:
            a["m"] = listed[style(a)]
        elif "any" in listed and (not several or highest < listed["any"] or a["m"] > listed["any"] or a["m"] <= 1):
            # one number for several styles is the highest of them: the others can't be higher, and where the stats
            # give less for all of them (or 1, for a stat it doesn't have) they don't describe its attacks
            a["m"] = listed["any"]
    return [a for a in attacks if a["m"] > 0]


def parse_ammo_table(ts):
    """Parse ammoForRangedWeapons from the calculator's Equipment.ts: weapon id -> allowed ammo ids."""
    cats = {}
    block = ts[ts.index("const commonAmmoCategories"):ts.index("const ammoForRangedWeapons")]
    for name, body in re.findall(r"(\w+): \[([^\]]*)\]", block):
        cats[name] = [int(x) for x in re.findall(r"\b\d+\b", body)]
    for name, base, body in re.findall(r"ret\.(\w+) = \[\.\.\.ret\.(\w+),([^\]]*)\]", block):
        cats[name] = cats[base] + [int(x) for x in re.findall(r"\b\d+\b", body.split("//")[0])]
    table = {}
    block = ts[ts.index("const ammoForRangedWeapons"):ts.index("export enum AmmoApplicability")]
    for line in block.splitlines():
        m = re.match(r"\s*(\d+): (.*?),\s*(//.*)?$", line)
        if not m:
            continue
        wid, val = int(m.group(1)), m.group(2)
        cm = re.match(r"commonAmmoCategories\(\)\.(\w+)", val)
        if cm:
            table[wid] = cats[cm.group(1)]
        else:
            ids = []
            for part in re.findall(r"\.\.\.commonAmmoCategories\(\)\.(\w+)|(\d+)", val):
                ids += cats[part[0]] if part[0] else [int(part[1])]
            table[wid] = ids
    return table


RAID_LISTS = {
    # constants.ts list name -> tag stored on the monster
    "TOMBS_OF_AMASCUT_MONSTER_IDS": "toa", "KEPHRI_OVERLORD_IDS": "kephriOverlord",
    "TOMBS_OF_AMASCUT_PATH_MONSTER_IDS": "toaPath", "BABA_MONKEY_ROOM_IDS": "babaMonkey",
    "TOA_WARDEN_CORE_EJECTED_IDS": "toaCore", "TOB_MONSTER_IDS": "tob", "TOB_EM_MONSTER_IDS": "tobEm",
    "COX_USE_SINGLES_SCALING_IDS": "coxSingles", "COX_MAGIC_IS_DEFENSIVE_IDS": "coxMagicDef",
    "OLM_IDS": "olm", "OLM_MELEE_HAND_IDS": "olmMelee", "OLM_MAGE_HAND_IDS": "olmMage",
    "GUARDIAN_IDS": "guardian", "GLOWING_CRYSTAL_IDS": "glowingCrystal", "TEKTON_IDS": "tekton",
}

# Raid monsters missing from the calculator's lists: their data uses an id the list leaves out (the lists name the
# other forms only), so they'd get no party-size health scaling. Checked against constants.ts on 2026-12-29.
EXTRA_RAID_TAGS = {
    8354: "tob",     # Nylocas Vasilias (Normal); the list has 8355-8357
    10807: "tob",    # Nylocas Vasilias (Hard); the list has 10808-10810
    10803: "tob",    # Nylocas Prinkipas (Melee); the list has 10804-10806
    10786: "tobEm",  # Nylocas Vasilias (Entry); the list has 10787-10789
}


def parse_id_lists(ts):
    """Resolve `export const NAME = [ids, ...OTHER]` lists from the calculator's constants.ts."""
    defs = {m.group(1): m.group(2) for m in
            re.finditer(r"export const (\w+)\s*(?::[^=]+)?=\s*\[(.*?)\];", ts, re.S)}

    def resolve(name):
        body = re.sub(r"//[^\n]*", "", defs[name])
        out = []
        for spread in re.findall(r"\.\.\.(\w+)", body):
            out += resolve(spread)
        out += [int(x) for x in re.findall(r"(?<![\w.])(\d+)(?!\w)", re.sub(r"\.\.\.\w+", "", body))]
        return out

    tags = {}
    for name, tag in RAID_LISTS.items():
        for i in resolve(name):
            tags.setdefault(i, []).append(tag)
    for i, tag in EXTRA_RAID_TAGS.items():
        if tag not in tags.setdefault(i, []):
            tags[i].append(tag)
    return tags


UNMODELLED = {"dragonfire", "poison", "icy", "breath", "none", "na", "all", "special", "venom", "bleed"}
MELEE_WORDS = {"stab", "slash", "crush", "melee"}


def parse_attacks(m):
    """Turn a monster's free-text attack styles into structured attacks we can model.

    Returns (attacks, unmodelled names). Each attack: def = defence bonus it's rolled against,
    roll = which NPC skill/bonus rolls accuracy, pray = protection prayer that blocks it ("none" for typeless attacks,
    which ignore prayer but not defence), max = max hit worked out from its stats.
    """
    skills, off = m["skills"], m.get("offensive", {})

    def formula(kind):
        if kind == "melee":
            return ((9 + skills.get("str", 0)) * (off.get("str", 0) + 64) + 320) // 640
        if kind == "ranged":
            return ((9 + skills.get("ranged", 0)) * (off.get("ranged_str", 0) + 64) + 320) // 640
        return ((9 + skills.get("magic", 0)) * (off.get("magic_str", 0) + 64) + 320) // 640

    attacks, unmodelled, seen = [], [], set()
    for raw in m.get("style") or []:
        through = "prayer penetration" in raw.lower() or "typeless" in raw.lower()
        words = re.sub(r"[^a-z ]", " ", re.sub(r"\(100% prayer penetration\)|typeless", " ", raw.lower())).split()
        if not words:
            if through:
                unmodelled.append(re.sub(r"[^A-Za-z ]", "", raw).strip())
            continue
        if any(w in UNMODELLED for w in words):
            unmodelled.append(re.sub(r"[^A-Za-z ]", "", raw).strip())
            continue
        first, last = words[0], words[-1]
        to_kind = lambda w: "melee" if w in MELEE_WORDS else "magic" if w.startswith("magic") else "ranged" if w == "ranged" else None
        roll, pray = to_kind(first), to_kind(last)
        if roll is None or pray is None:
            unmodelled.append(re.sub(r"[^A-Za-z ]", "", raw).strip())
            continue
        if roll == "melee":
            d = next((w for w in words if w in ("stab", "slash", "crush")), "crush")
        else:
            d = roll
        key = (d, roll, pray)
        if key in seen:
            continue
        seen.add(key)
        attacks.append({"d": d, "r": roll, "p": "none" if through else pray, "m": formula(pray)})
    return attacks, unmodelled


def apply_boss_hits(name, version, attacks):
    """Corrects this monster's max hits from boss_hits.json. Returns the attacks and the key used (None if it has none)."""
    key = next((k for k in (f"{name}|{version}", name) if k in BOSS_HITS), None)
    if key is None:
        return attacks, None
    if "attacks" in BOSS_HITS[key]:
        return [dict(a) for a in BOSS_HITS[key]["attacks"]], key
    out, styles = [], set()
    for a in attacks:
        fixed = BOSS_HITS[key].get(a["p"])
        if fixed is None:
            out.append(a)
            continue
        if a["p"] in styles:
            continue  # the entry already lists every attack of this style
        styles.add(a["p"])
        for hit in fixed if isinstance(fixed, list) else [fixed]:
            hit, _, times = str(hit).partition("x")
            low, _, high = hit.rpartition("-")
            row = {**{k: v for k, v in a.items() if k != "n"}, "m": int(high)}
            if low:
                row["n"] = int(low)
            if times:
                row["x"] = int(times)
            out.append(row)
    missing = set(BOSS_HITS[key]) - styles - {"speed", "avoid", "drop"}
    if missing:
        raise SystemExit(f"boss_hits.json: {key} has no {', '.join(sorted(missing))} attack")
    return out, key


def entry_of(table, name, version):
    """This monster's entry in boss_phases.json or monster_rules.json, and its key (None if it has none)."""
    key = next((k for k in (f"{name}|{version}", name) if k in table), None)
    return table.get(key, {}), key


# Ornamented items the calculator's alias list leaves out: Deadman dark bow and toxic staff of the dead.
EXTRA_ALIASES = {29611: 11235, 33036: 12904, 33035: 12902}


def main():
    equipment = json.loads(fetch(RAW + "/cdn/json/equipment.json"))
    monsters = json.loads(fetch(RAW + "/cdn/json/monsters.json"))
    aliases = {int(k): v for k, v in json.loads(fetch(RAW + "/cdn/json/equipment_aliases.json")).items()}
    for item, base in EXTRA_ALIASES.items():
        aliases.setdefault(item, base)
    ammo = parse_ammo_table(fetch(RAW + "/src/lib/Equipment.ts"))
    bosses = wiki_category("Bosses")
    raid_tags = parse_id_lists(fetch(RAW + "/src/lib/constants.ts"))

    by_id = {e["id"]: e for e in equipment}
    charged = {}
    for e in equipment:
        no_stats = not any([*e["offensive"].values(), *e["defensive"].values(), *e["bonuses"].values()])
        for v in CHARGED_TO.get(e["version"], REPAIRED_TO if e["version"] == "Broken" and no_stats else []):
            match = next((x for x in equipment if x["name"] == e["name"] and x["version"] == v), None)
            if match:
                charged[e["id"]] = match["id"]
                break

    wear = wear_needs.Reader(wiki_pages({e["name"] for e in equipment}), quest_names())
    eq_out = []
    for e in equipment:
        o, b = e["offensive"], e["bonuses"]
        canon = by_id.get(aliases.get(e["id"], e["id"]), e)
        row = {
            "id": e["id"], "n": e["name"], "cn": canon["name"], "v": e["version"] or "",
            "s": e["slot"], "c": e.get("category") or "", "sp": e.get("speed") or 0,
            "h": 1 if e.get("isTwoHanded") else 0,
            "o": [o["stab"], o["slash"], o["crush"], o["magic"], o["ranged"]],
            "b": [b["str"], b["ranged_str"], b["magic_str"], b["prayer"]],
            "d": [e["defensive"]["stab"], e["defensive"]["slash"], e["defensive"]["crush"],
                  e["defensive"]["magic"], e["defensive"]["ranged"]],
        }
        if e["id"] in charged:
            row["ch"] = charged[e["id"]]
        if e["id"] in ammo:
            row["am"] = ammo[e["id"]]
        for field, value in zip(("rq", "qs", "qb"), wear.needs(e["name"], canon["name"])):
            if value or (field == "rq" and value is not None):
                row[field] = value
        eq_out.append(row)
    readable = sum("rq" in row for row in eq_out)
    if readable < 0.4 * len(eq_out):
        raise SystemExit(f"Levels found for only {readable} of {len(eq_out)} items: have the wiki's pages changed?")

    pages = wiki_pages({m["name"] for m in monsters})
    boxes = {name: info_boxes(text) for name, text in pages.items()}
    tasks = {name: found for name, found in ((m["name"], slayer_tasks(pages[m["name"]])) for m in monsters if m.get("is_slayer_monster")) if found}
    if len(tasks) < 400:
        raise SystemExit(f"Slayer tasks found for only {len(tasks)} monsters: has the wiki's info box changed?")
    listed = sum(bool(max_hit_line(boxes[m["name"]], m["id"], m.get("version") or "")) for m in monsters)
    if listed < 0.9 * len(monsters):
        raise SystemExit(f"Max hits found for only {listed} of {len(monsters)} monsters: has the wiki's info box changed?")
    unknown = {k for rule in MONSTER_RULES.values() if isinstance(rule, dict) for k in rule.get("only", []) + rule.get("not", [])}
    unknown -= ATTACK_KINDS | {e["name"] for e in equipment}
    if unknown:
        raise SystemExit("monster_rules.json: no such attack or item: " + ", ".join(sorted(unknown)))
    mon_out, seen, hits_used, phases_used, rules_used = [], set(), set(), set(), set()
    for m in monsters:
        s, d, off = m["skills"], m["defensive"], m.get("offensive", {})
        if not s.get("hp"):
            continue
        weak = m.get("weakness") or None
        row = {
            "id": m["id"], "n": m["name"], "v": m.get("version") or "", "lvl": m.get("level") or 0,
            "sz": m.get("size") or 1, "hp": s["hp"], "def": s["def"], "mag": s.get("magic", 0),
            "omag": off.get("magic", 0), "atk": s.get("atk", 0), "str": s.get("str", 0), "rng": s.get("ranged", 0),
            "d": [d.get("stab", 0), d.get("slash", 0), d.get("crush", 0), d.get("magic", 0),
                  d.get("light", 0), d.get("standard", 0), d.get("heavy", 0)],
            "fa": d.get("flat_armour") or 0,
            "at": m.get("attributes") or [],
            "sl": bool(m.get("is_slayer_monster")),
            "bo": m["name"] in bosses,
        }
        if row["sl"] and m["name"] in tasks:
            row["tk"] = tasks[m["name"]]
        attacks, unmodelled = parse_attacks(m)
        attacks = use_listed_hits(attacks, max_hit_line(boxes[m["name"]], m["id"], m.get("version") or ""))
        attacks, key = apply_boss_hits(m["name"], m.get("version") or "", attacks)
        hits_used.add(key)
        phase, phase_key = entry_of(BOSS_PHASES, m["name"], m.get("version") or "")
        phases_used.add(phase_key)
        if "attacks" in phase:
            missing = set(phase["attacks"]) - {a["p"] for a in attacks}
            if missing:
                raise SystemExit(f"boss_phases.json: {phase_key} has no {', '.join(sorted(missing))} attack")
            attacks = [a for a in attacks if a["p"] in phase["attacks"]]
        attacks = [a for a in attacks if a["p"] not in BOSS_HITS.get(key, {}).get("drop", [])]
        unmodelled = phase.get("other", [] if "attacks" in BOSS_HITS.get(key, {}) else unmodelled)
        if BOSS_HITS.get(key, {}).get("avoid"):
            row["av"] = BOSS_HITS[key]["avoid"]
        for field, name in (("hp", "ph"), ("picked", "pp"), ("note", "nt"), ("part_of", "po"), ("no_kill", "nk"), ("skips", "sk"), ("boss", "bo"), ("then", "th"), ("heals", "hl")):
            if field in phase:
                row[name] = phase[field]
        rule, rule_key = entry_of(MONSTER_RULES, m["name"], m.get("version") or "")
        rules_used.add(rule_key)
        for field, name in (("only", "on"), ("not", "no"), ("most", "mx"), ("weapon_only", "wo"), ("no_prayers", "np"), ("no_specs", "ns"), ("note", "nt")):
            if field in rule:
                if name in row:
                    raise SystemExit(f"{rule_key} has a {field} in both boss_phases.json and monster_rules.json")
                row[name] = rule[field]
        if attacks:
            row["ak"] = attacks
            row["spd"] = BOSS_HITS.get(key, {}).get("speed") or m.get("speed") or 4
            if not BOSS_HITS.get(key, {}).get("speed") and (m.get("speed") or 0) <= 0:
                row["vs"] = True  # it varies, or the wiki doesn't say: 4 ticks are assumed
            row["ob"] = [off.get("atk", 0), off.get("ranged", 0), off.get("magic", 0)]
        if not attacks and unmodelled and all(u.lower() in ("none", "na", "does not attack") for u in unmodelled):
            row["pa"] = True
        elif unmodelled:
            row["um"] = unmodelled
        if m["id"] in raid_tags:
            row["rt"] = raid_tags[m["id"]]
        if (m.get("immunities") or {}).get("burn") in ("Normal", "Strong"):
            row["bi"] = True  # "Weak" immunity only stops weaker burns than the special attacks we model
        if weak and weak.get("element"):
            row["we"], row["ws"] = weak["element"], weak.get("severity", 0)
        key = json.dumps({k: v for k, v in row.items() if k != "id"}, sort_keys=True)
        if key in seen:
            continue
        seen.add(key)
        mon_out.append(row)
    unused = {k for k in BOSS_HITS if not k.startswith("_")} - hits_used
    if unused:
        raise SystemExit("boss_hits.json: no such monster: " + ", ".join(sorted(unused)))
    unused = {k for k in BOSS_PHASES if not k.startswith("_")} - phases_used
    if unused:
        raise SystemExit("boss_phases.json: no such monster: " + ", ".join(sorted(unused)))
    unused = {k for k in MONSTER_RULES if not k.startswith("_")} - rules_used
    if unused:
        raise SystemExit("monster_rules.json: no such monster: " + ", ".join(sorted(unused)))
    defence = {(r["n"], r["v"]): r["def"] for r in mon_out}
    for r in mon_out:
        if "th" in r and defence.get((r["n"], r["th"])) != r["def"]:
            raise SystemExit(f"boss_phases.json: {r['n']}|{r['v']} can't keep its lowered Defence in {r['th']}")
    mon_out.sort(key=lambda r: (r["n"].lower(), r["v"]))

    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "equipment.json").write_text(json.dumps(eq_out, separators=(",", ":")), encoding="utf-8")
    (OUT / "monsters.json").write_text(json.dumps(mon_out, separators=(",", ":")), encoding="utf-8")
    (OUT / "aliases.json").write_text(json.dumps(aliases, separators=(",", ":")), encoding="utf-8")
    print(f"{len(eq_out)} items, {len(mon_out)} monsters ({sum(m['bo'] for m in mon_out)} boss entries), "
          f"{len(aliases)} aliases, {len(ammo)} ammo rules")


if __name__ == "__main__":
    main()
