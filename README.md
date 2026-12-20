# BIS Finder (beta)

A [RuneLite](https://runelite.net) plugin that finds your **best-in-slot setup against any monster, using only the
items you own**.

It reads your bank (once you've opened it), inventory and worn gear, then recommends a full loadout: equipment,
attack style, spell, ammo and special attacks. The damage calculations follow the
[OSRS Wiki DPS calculator](https://tools.runescape.wiki/osrs-dps/).

## Features

- **Three goals:** Max DPS, Balanced (least damage taken per kill) or Max defence (keeping a DPS floor you choose).
- **Every monster and boss**, with phases, raid scaling (CoX, ToB, ToA), weaknesses, immunities and special mechanics.
- **Set effects, passives and slayer/salve bonuses** worked out for you, plus the elemental fragments, Mark of Darkness,
  Charge and Sunfire runes.
- **Potions and prayers:** pick them, or let *Auto (best)* use the best prayers your account has unlocked.
- **Special attacks** ranked, including defence-lowering specs (DWH, Elder maul, BGS, Arclight) applied before the fight.
- **Prayer saver / slot overrides:** lock chosen slots (e.g. Proselyte) and optimise everything else around them.
- **Time to kill, damage taken, accuracy and max hit** shown like the wiki calculator.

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

Refresh the bundled data with `python scripts/update_data.py`.

## Building

Requires Java 11.

```
./gradlew runClient   # starts RuneLite in developer mode with the plugin
./gradlew test
```

## Licence

Code: BSD 2-Clause (see [LICENSE](LICENSE)). Bundled data: CC BY-NC-SA 3.0 (see [DATA-LICENSE.md](DATA-LICENSE.md)).
RuneScape is a trademark of Jagex Limited; this plugin is not affiliated with or endorsed by Jagex.
