# Data licence and credits

The plugin's **source code** is licensed under the BSD 2-Clause licence (see `LICENSE`).

The **game data** bundled in `src/main/resources/com/bisfinder/` (`equipment.json`, `monsters.json`, `aliases.json`)
is **not** covered by that licence. It is a snapshot derived from:

- the **Old School RuneScape Wiki** (https://oldschool.runescape.wiki), whose content is licensed under
  **CC BY-NC-SA 3.0** (https://creativecommons.org/licenses/by-nc-sa/3.0/), and
- the data files of the **OSRS Wiki DPS calculator** (https://github.com/weirdgloop/osrs-dps-calc), which itself is
  built from OSRS Wiki data.

This data therefore stays under **CC BY-NC-SA 3.0**: credit the wiki, use it non-commercially, and share any changes
under the same licence. This plugin is free and non-commercial.

The plugin's damage formulas follow the mechanics documented by the OSRS Wiki and implemented in the DPS calculator.
They are written independently in Java; no code from the calculator (GPL-3.0) is copied.

**Changes made:** the data was converted into a compact JSON format, trimmed to the fields this plugin uses (item
slots, bonuses, attack speeds, ammo rules; monster levels, defences, attributes, weaknesses and attacks), merged with
the wiki's list of bosses, and had cosmetic variants of the same item grouped together. Some fields were derived from the
wiki's free-text descriptions (for example each monster's attack styles and maximum hits).

`scripts/update_data.py` regenerates the data files. Each refresh should note the date of the snapshot below.

| Snapshot date | Source |
|---|---|
| 2026-12-29 | same data (no upstream changes), with burn immunity added for monsters |
| 2026-12-20 | osrs-dps-calc `cdn/json` (equipment, monsters, aliases) |

RuneScape and Old School RuneScape are trademarks of Jagex Limited. This plugin is a fan-made tool and is not
endorsed by or affiliated with Jagex.
