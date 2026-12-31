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
- **Protective gear where you need it:** a mirror shield for basilisks, earmuffs for banshees, a shield that stops a wyvern's
  breath, and so on, with a warning when you don't own any.
- **Potions and prayers:** on from the start, with a super combat, a ranging potion, your best magic boost and the best
  prayers your account has unlocked. Change any of them in the panel.
- **Spec planner:** compares every way to spend your special attack energy (defence specs like the DWH, Elder maul, BGS
  and Arclight, damage specs like claws, or a mix) and shows how many seconds each spec saves, counting the chance each
  defence spec misses, up to a *Max specs* limit you choose. Set the energy you start with; on longer kills it also says
  when to spec again as energy comes back. With Max DPS it picks one setup and spec plan together, and wears a
  Lightbearer if you own one and it kills faster.
- **Defence reduction:** enter specs that have already landed to get the best setup for the lowered Defence.
- **Protection prayers:** *Auto* picks the overhead that blocks the most, and you're warned if the one you pick
  doesn't block the monster's attacks.
- **Overrides (prayer, ammo, darts):** lock chosen slots (e.g. Proselyte, or best prayer gear in one click) and
  optimise everything else around them, or fix the ammo and blowpipe darts so rare ammo isn't assumed. Picking
  *Free/Charged ammo* limits ranged to weapons that use nothing up, like the Bowfa, crystal bow or Craw's bow, and
  *Wear it on every style* keeps fixed ammo on for a weapon switch. With prayers on, a free ammo slot gets your best
  prayer blessing.
- **Time to kill, damage taken, accuracy and max hit** shown like the wiki calculator, and what tankier (or faster) gear
  would change per kill.
- **Weapon switch:** for fights that need a second style (e.g. shooting the Abyssal Sire's tentacles), the best weapon
  of that style to swap to in the same armour.
- **Show in bank / Inventory Setups:** open a bank tab with just the setup's items, or copy the setup into the
  Inventory Setups plugin.

See [CHANGELOG.md](CHANGELOG.md) for what's new in each version.

## How to use

1. Open the **BIS Finder** panel and open your bank once so your items are known (they're remembered afterwards).
2. Pick a monster, a goal and your boosts, then press **Find BIS Setup**.

## Good to know

- Results assume the potions and prayers you have selected are kept up for the whole fight.
- Damage taken counts a monster's regular attacks only (no special attacks, dodgeable mechanics or minions, apart from
  Sarachnis's spawns).
- Only gear you have the levels to wear is used. Uncharged items count as charged (both can be changed in the settings).
- Items released after the last data update still work: new variants of known items use the known item's data, and new
  armour, jewellery, capes and shields use RuneLite's own item stats (without special effects).
- This is a beta: please report anything that looks off with the **Send Feedback** button in the panel.

## Data and credits

Item and monster data comes from the **OSRS Wiki** and the **Wiki DPS calculator**
([osrs-dps-calc](https://github.com/weirdgloop/osrs-dps-calc)): a huge thank you to both teams. The data is bundled in
the plugin (no network requests while you play).

Code: BSD 2-Clause ([LICENSE](LICENSE)). Data: CC BY-NC-SA 3.0 ([DATA-LICENSE.md](DATA-LICENSE.md)). RuneScape is a
trademark of Jagex Limited; this plugin is not affiliated with or endorsed by Jagex. Building it or updating the data:
[docs/MAINTAINING.md](docs/MAINTAINING.md).
