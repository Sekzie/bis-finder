"""What the OSRS Wiki's item pages say you need to wear each item: skill levels and finished quests.

The game's own item file has levels too, but only for some items, and for a few they're the level to make the item, so
the pages are the source. They say it in plain sentences ("requires 70 Attack to wield, along with completion of ..."),
which this reads. What a page leaves out, or this gets wrong, is in wear_needs.json.
"""
import json
import re
from pathlib import Path

FIXED = json.loads((Path(__file__).resolve().parent / "wear_needs.json").read_text(encoding="utf-8"))
# A variant of an item, whose page often only says what's different about it
_VARIANT = re.compile(r" \((?:or|e|i|ei|c|cr|o|u|s|l|g|t|b|et|pe|pr|max|nz|wrapped|ornate handle|[Dd]eadman|Deadman Mode|broken|uncharged|charged|upgraded|off-hand|"
                      r"Amlodd|Cadarn|Crwys|Hefin|Iorwerth|Ithell|Meilyr|Trahaearn|Trailblazer|Pete Kayer's Challenges)\)$")

# The skills that can keep you from wearing something. (Others named on the pages are for making it, or for using a tool.)
SKILLS = ["Attack", "Defence", "Strength", "Hitpoints", "Ranged", "Prayer", "Magic", "Slayer", "Agility", "Hunter", "Thieving"]
_SKILL = "(?:" + "|".join(SKILLS) + ")"
_LIST = _SKILL + r"(?:(?:, and |,? and |, | & |/)" + _SKILL + ")*"
# "70 Attack", "level 70 in Attack, Strength and Defence", "Attack level (or requirement) of at least 70"
_LEVELS = re.compile(r"(?<![+\-\d.,])(\d{1,2})\+?(?: or (?:higher|more|above))?(?: levels?)?(?: in)?(?: (?:both|each of))?(?: the)? (" + _LIST + r")\b"
                     r"(?! (?:bonus|point|experience|XP|potion|cape|guild|boost|armour|training|logs?|attack|damage|strength bonus))"
                     r"|(" + _LIST + r") (?:levels?|requirements?) of (?:at least |a minimum of |level )?(\d{1,2})\b", re.I)
_WEAR = re.compile(r"\b(?:re-?)?(?:equip(?:ped|ping|s)?|wear(?:ing|s)?|worn|wield(?:ed|ing|s)?|don(?:ned|ning)?)\b|\bto (?:be )?used?(?= it\b| them\b|[.,;]|$| and )", re.I)
_MAKE = re.compile(r"\b(?:ma[kd]e|making|creat\w*|craft(?:ed|ing|s)?|smith(?:ed|s)?|fletch(?:ed|es)?|strung|enchant\w*|cut(?:ting)?|catch\w*|caught|cast(?:ing)?|"
                   r"obtain\w*|purchas\w*|b(?:uy|ought)(?! and wear)|kill\w*|slay|defeat\w*|repair\w*|upgrad\w*|attach\w*|combin\w*|imbu\w*|assembl\w*|add(?:ed|ing)?|"
                   r"chop\w*|mine[ds]?|drop\w*|access|enter\w*|earn\w*|receiv\w*|recharg\w*|forg\w*|tann\w*|steal\w*|pickpocket\w*|build\w*|built|autocast\w*|unlock\w*)\b", re.I)
_NEED = re.compile(r"requir|\bneed|\bmust\b|minimum|at least|only be|prerequisite|can be (?:worn|equipped|wielded)|\bhave\b|players? with|who (?:has|have)", re.I)
# the sentence goes on about another item
_OTHER = re.compile(r"\b(?:compared|instead of|rather than|similar to|whereas|while the|no (?:level )?requirements?|(?:not|n't) require|as opposed|outclass\w*|despite|"
                    r"would|alternatively|counterpart|used to|previously|formerly)\b|\b(?:unlike|than)\b[^.]*\bwhich (?:also )?requir", re.I)


def plain(text):
    """A page's introduction without templates, tables and markup. Links stay as [[target|text]]."""
    text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
    text = re.sub(r"<ref[^>/]*/>|<ref.*?</ref>", "", text, flags=re.S | re.I)
    text = re.sub(r"\{\{SCP\|(\w+)\|(\d+)[^{}]*\}\}", r"\2 \1", text, flags=re.I)
    text = re.sub(r"\{\{SCP\|(\w+)[^{}]*\}\}", r"\1", text, flags=re.I)
    for _ in range(8):
        text = re.sub(r"\{\{[^{}]*\}\}", "", text, flags=re.S)
    text = re.sub(r"\{\|.*?\|\}", "", text, flags=re.S)
    text = re.sub(r"\[\[(?:File|Category|Image):[^\[\]]*(?:\[\[[^\]]*\]\][^\[\]]*)*\]\]", "", text)
    return re.split(r"\n==", text)[0].replace("'''", "").replace("''", "")


def _sentences(text):
    return [s.strip(" *:#") for s in re.split(r"(?<=[.!?;])\s+|\n+", text) if s.strip()]


def _unlinked(s):
    return re.sub(r"\[\[(?:[^|\]]*\|)?([^\]]*)\]\]", r"\1", s)


def _nearest(pattern, text, start, end):
    """How far the nearest match is from text[start:end], what follows counting as closer than what comes before."""
    after = pattern.search(text, end)
    before = None
    for m in pattern.finditer(text, 0, start):
        before = m
    return min((after.start() - end if after else 999), (start - before.end() + 40 if before else 999))


def levels(text):
    """{skill: level} needed to wear the item, from a page's text."""
    sentences = [_unlinked(s) for s in _sentences(plain(text))]
    out = {}
    for about_wearing in (True, False):
        for s in sentences:
            # a sentence that doesn't talk about wearing it counts too if it just names a level: "the hasta requires an Attack level of 70"
            if not _NEED.search(s) or about_wearing != bool(_WEAR.search(s)) or (not about_wearing and (_MAKE.search(s) or re.match(r"This |By |It can ", s))):
                continue
            for part in re.split(r" and (?=can be |is |was |are |may )|, but | while (?=it |the )", s):
                for m in _LEVELS.finditer(part):
                    if _OTHER.search(part[:m.start()]):
                        continue
                    wear, make = _nearest(_WEAR, part, m.start(), m.end()), _nearest(_MAKE, part, m.start(), m.end())
                    if make < wear or (wear == 999 and not re.search(r"requir|\\bneed|must have", part, re.I)):
                        continue
                    level, skills = (m.group(1), m.group(2)) if m.group(1) else (m.group(4), m.group(3))
                    for skill in re.findall(_SKILL, skills, re.I):
                        out.setdefault(skill.capitalize(), int(level))
    return {k: v for k, v in out.items() if v > 1}


_NOT_NEEDED = re.compile(r"\bnot (?:a )?(?:requir|need|necessary)|(?:n't|\bnot) (?:require|need)|without (?:completing|having)", re.I)


def quests(text, names):
    """(quests to finish, quests to start) before you can wear the item, from a page's text. names: every quest's page title."""
    done, begun = [], []
    for s in _sentences(plain(text)):
        whole = _unlinked(s)
        # "although Dragon Slayer I must be completed to wear the green one, it's not required for this one"
        if not re.search(r"complet|finish|start", whole, re.I) or not _NEED.search(whole) or not _WEAR.search(whole) or _NOT_NEEDED.search(whole):
            continue
        for m in re.finditer(r"\[\[([^|\]#]*)[^\]]*\]\]", s):
            quest = m.group(1).strip()
            quest = quest[:1].upper() + quest[1:]
            if quest not in names or quest in done or quest in begun:
                continue
            at = len(_unlinked(s[:m.start()]))
            wear, make = _nearest(_WEAR, whole, at, at + 5), _nearest(_MAKE, whole, at, at + 5)
            if make < wear or _OTHER.search(whole[max(0, at - 90):at]):
                continue
            (begun if re.search(r"start|partial|progress|reach", whole[max(0, at - 40):at], re.I) else done).append(quest)
    return done, begun


def _bases(name):
    """An item's name, then the names of what it's a variant of: "X (c) (Ithell)", "X (c)", "X"."""
    names = [name]
    while _VARIANT.search(names[-1]):
        names.append(_VARIANT.sub("", names[-1]))
    return names


class Reader:
    """Reads every item's page once. pages: item name -> page text. quest_names: every quest's page title."""

    def __init__(self, pages, quest_names):
        self.pages, self.quest_names = pages, set(quest_names)
        self.read = {}
        unknown = set(FIXED) - {"_about"} - set(pages)
        if unknown:
            raise SystemExit("wear_needs.json: no such item: " + ", ".join(sorted(unknown)))

    def _page(self, name):
        if name not in self.read:
            text, fixed = self.pages.get(name, ""), FIXED.get(name, {})
            done, begun = quests(text, self.quest_names)
            self.read[name] = (fixed.get("levels", levels(text) or None), fixed.get("quests", done), fixed.get("begun", begun))
        return self.read[name]

    def needs(self, name, canonical):
        """What this item needs: ({skill: level} or None when nothing says, quests to finish, quests to start)."""
        pages = [self._page(n) for n in dict.fromkeys(_bases(name) + _bases(canonical))]
        wanted = next((p[0] for p in pages if p[0] is not None), None)
        done, begun = next(((p[1], p[2]) for p in pages if p[1] or p[2]), ([], []))
        return wanted, done, begun
