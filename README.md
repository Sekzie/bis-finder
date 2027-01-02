# BIS Finder (beta)

**Finds your best gear against any monster in Old School RuneScape, using only what you own.**
A plugin for [RuneLite](https://runelite.net).

The wiki's DPS calculator can load the gear you're wearing, but I kept wondering if something else in my bank would be
better. So this checks all of it: every weapon, every piece of armour, every special attack.

<!-- Main picture. Replace docs/screenshot.png with a new one of a full result. -->
<img src="docs/screenshot.png" alt="BIS Finder's side panel with a melee setup: its stats, the gear to wear and the special attacks to use" width="240">

## What makes it different

- **It uses your bank, not a wish list.** Open your bank once and it only ever suggests gear you have.
- **It plans your special attacks.** It works out which specs to use, how many seconds each one saves, and when to spec
  again as your energy comes back. Misses are counted.
- **It isn't only about DPS.** Pick *Balanced* or *Max defence* when staying alive matters more. With *Max DPS*, it tells
  you when tankier gear would save you a lot of damage.
- **It knows what monsters call for.** It wears a mirror shield for basilisks or earmuffs for banshees, and warns you if
  you don't own any.

## How to use it

Sarachnis is the example here, but the steps are the same for any monster.

**1. Open your bank once.** Your items are remembered after that.
<!-- Guide picture 1: the BIS Finder panel, just opened. -->

**2. Pick the monster.** Type part of its name. Untick *Bosses only* to see regular monsters, and tick *Slayer task* if
you're on one.
<!-- Guide picture 2: Sarachnis picked. -->

**3. Pick your goal.** *Max DPS* for the fastest kill, *Balanced* for the least damage taken per kill, or *Max defence*
for the least damage per second. If you don't start kills with a full special attack bar, change the spec energy here too.
<!-- Guide picture 3: the Goal section open. -->

**4. Check your boosts.** It starts with a super combat, a ranging potion, your best magic boost and your best prayers,
and counts them for the whole fight. Change anything you don't use.
<!-- Guide picture 4: the Boosts section open. -->

**5. Press Find BIS Setup.** You get a tab each for melee, ranged and magic.
<!-- Guide picture 5: the full result, from DPS down to the special attack section. -->

- **DPS and TTK:** your damage per second, and the average time to kill.
- **Damage taken:** how much gets through, and which prayer to use.
- **Special attack:** what to use, in order, and the time it saves.
- **Active effects:** what's helping you, and anything to watch out for.

**6. Get your gear.** *Show in bank* opens a bank tab with just those items (RuneLite's Bank Tags plugin has to be on).
*Inventory Setups* copies the setup for that plugin: choose Import there and paste.
<!-- Guide picture 6: the bank tab after pressing Show in bank. -->

## More you can do

- **Overrides:** fix a slot, like Proselyte for prayer or a ring you won't take off, and everything else is worked out
  around it. You can also save rare ammo and darts.
- **Never use:** right-click an item in your results to leave it out of every setup from then on.
- **Right-click a monster** in game and choose *Find BIS setup*, or click your Slayer task in the panel to pick its monster.
- **Gear outside your bank:** with the *Dude, Where's My Stuff?* plugin, gear in your house, STASH units or grave counts
  too, and the results say where to get it.
- **Weapon switch:** also find the best weapon of a second style, for fights that need one.
- **Defence reduction:** enter specs that have already landed to see what's best afterwards.
- **Raids and phases:** set your party size, raid level or the phase you're on.

## Good to know

- **The maths is checked:** on 30,000 random setups its numbers match the OSRS Wiki's DPS calculator, apart from a few details
  the wiki's own pages describe differently.
- Damage taken counts regular attacks only: no special attacks, dodgeable mechanics or minions, apart from Sarachnis's
  spawns.
- Only gear you have the levels for is used, and uncharged or broken items count as charged or repaired. You can change
  both in the settings.
- Darts inside a blowpipe can't be seen. With none in your bank, rune darts are assumed: pick what's loaded in *Overrides*.
- Brand new armour and jewellery work before the next update, without their special effects. New weapons need the update.
- **It's a beta.** If a setup looks wrong, press *Send Feedback* in the panel and tell me what you'd wear instead.

[What's new in each version](CHANGELOG.md)

## Credits

Built with Claude (AI) by an ironman who wanted to know what in their bank was actually best.

The item and monster data comes from the **OSRS Wiki** and its
[DPS calculator](https://github.com/weirdgloop/osrs-dps-calc), and the maths follows that calculator. Huge thanks to both
teams. All of it is built into the plugin, so nothing is downloaded while you play.

Code: BSD 2-Clause ([LICENSE](LICENSE)). Data: CC BY-NC-SA 3.0 ([DATA-LICENSE.md](DATA-LICENSE.md)). RuneScape is a
trademark of Jagex Limited; this plugin is not affiliated with or endorsed by Jagex. Building or updating it:
[docs/MAINTAINING.md](docs/MAINTAINING.md).
