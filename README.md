# BIS Finder (beta)

A [RuneLite](https://runelite.net) plugin that finds your **best-in-slot setup against any monster, using only the
items you own**.

It reads your bank (once you've opened it), inventory and worn gear, then recommends a full loadout: equipment,
attack style, spell, ammo and special attacks. The damage calculations follow the
[OSRS Wiki DPS calculator](https://tools.runescape.wiki/osrs-dps/).

<img src="docs/screenshot.png" alt="BIS Finder's side panel: a melee setup against a wyrm, with its stats, equipment grid and recommended special attack" width="240">

## Features

- **Three goals:** Max DPS (fastest kill), Balanced (least damage taken per kill) or Max defence (least damage taken per second, keeping a DPS floor you choose).
- **Every monster and boss**, with phases, raid scaling (CoX, ToB, ToA), weaknesses, immunities and special mechanics.
  Variants with identical stats are listed once (hover to see which), with each monster's combat level.
- **Set effects, passives and slayer/salve bonuses** worked out for you, plus the elemental fragments, Mark of Darkness,
  Charge and Sunfire runes.
- **Potions and prayers:** pick them, or let *Auto (best)* use the best prayers your account has unlocked.
- **Spec planner:** compares every way to spend your special attack bar (defence specs like the DWH, Elder maul, BGS
  and Arclight, damage specs like claws, or a mix) by average kill time, counting the chance each defence spec misses,
  up to a *Max specs* limit you choose. With Max DPS it picks one setup and spec plan together, and shows the DPS after
  your specs land and the time to kill with them.
- **Defence reduction:** enter specs that have already landed to get the best setup for the lowered Defence.
- **Protection prayers:** *Auto* picks the overhead that blocks the most, and you're warned if the one you pick
  doesn't block the monster's attacks.
- **Overrides (prayer, ammo, darts):** lock chosen slots (e.g. Proselyte, or best prayer gear in one click) and
  optimise everything else around them, or fix the ammo and blowpipe darts so rare ammo isn't assumed. Picking
  *Free/Charged ammo* limits ranged to weapons that use nothing up, like the Bowfa, crystal bow or Craw's bow, and
  *Wear it on every style* keeps fixed ammo on for a weapon switch. With prayers on, a free ammo slot gets your best
  prayer blessing.
- **Time to kill, damage taken, accuracy and max hit** shown like the wiki calculator.
- **Weapon switch:** for fights that need a second style (e.g. shooting the Abyssal Sire's tentacles), the best weapon
  of that style to swap to in the same armour.
- **Show in bank / Inventory Setups:** open a bank tab with just the setup's items, or copy the setup into the
  Inventory Setups plugin.

See [CHANGELOG.md](CHANGELOG.md) for what's new in each version.

## How to use

1. Open the **BIS Finder** panel and open your bank once so your items are known (they're remembered afterwards).
2. Pick a monster, a goal and your boosts, then press **Find BIS Setup**.

## Good to know

- Results assume the potions and prayers you tick are kept up for the whole fight.
- Damage taken counts a monster's regular attacks only (no special attacks, minions or dodgeable mechanics).
- Only gear you have the levels to wear is used. Uncharged items count as charged (both can be changed in the settings).
- This is a beta: please report anything that looks off with the **Send Feedback** button in the panel.

## Data and credits

Item and monster data comes from the **OSRS Wiki** and the **Wiki DPS calculator**
([osrs-dps-calc](https://github.com/weirdgloop/osrs-dps-calc)): a huge thank you to both teams. The data is bundled in
the plugin (no network requests while you play). See [DATA-LICENSE.md](DATA-LICENSE.md) for the licences.

## Keeping the data current

A GitHub Action (`.github/workflows/data-refresh.yml`) runs every Monday, and can also be run by hand from the
**Actions** tab:

- It refreshes the data with `scripts/update_data.py`. If anything changed, it runs the tests and opens a pull request
  listing the added and changed items and monsters.
- It runs `scripts/check_formulas.py` and opens an issue when the wiki calculator's formula code has changed, since
  those changes need code updates here. After reviewing, run `python scripts/check_formulas.py --accept` and commit.

To release: merge the data pull request, bump `version` in both
`src/main/resources/com/bisfinder/version.properties` and `runelite-plugin.properties` (a test checks they match), and
update the commit in the Plugin Hub entry.

Items released after the last data update still work: new variants of known items use the known item's data, and
new armour, jewellery, capes and shields use RuneLite's own item stats (without special effects).

## Building

Requires Java 11.

```
./gradlew runClient   # starts RuneLite in developer mode with the plugin
./gradlew test
```

## Licence

Code: BSD 2-Clause (see [LICENSE](LICENSE)). Bundled data: CC BY-NC-SA 3.0 (see [DATA-LICENSE.md](DATA-LICENSE.md)).
RuneScape is a trademark of Jagex Limited; this plugin is not affiliated with or endorsed by Jagex.
