# BIS Finder (beta)

**Finds your best gear against any monster in Old School RuneScape, using only what you own.**
A plugin for [RuneLite](https://runelite.net).

The wiki's DPS calculator can load the gear you're wearing, but I kept wondering if something else in my bank would be
better. So this checks all of it: every weapon, every piece of armour, every special attack.

<img src="docs/images/main.jpg" alt="RuneLite with the BIS Finder panel open beside the game, showing a melee setup for Abyssal demons: its stats, the gear to wear and the special attacks to use">

*Checking an Abyssal demon setup from the Abyssal Sire's lair. Items with an orange border are ones the player chose to keep on.*

**New here? Read the [How To](docs/HOW-TO.md)**, with pictures of every step.

## What makes it different

- **It uses your bank, not a wish list.** Open your bank once and it only ever suggests gear you have.
- **It plans your special attacks.** It works out which specs to use, how many seconds each one saves, and when to spec
  again as your energy comes back. Misses are counted.
- **It isn't only about DPS.** *Balanced* counts the time to eat back the damage you take, so you get more kills per hour. With
  *Max DPS*, it tells you when tankier gear would save you a lot of damage.
- **It knows what monsters call for.** It wears a mirror shield for basilisks or earmuffs for banshees, and warns you if
  you don't own any.

## How to use it

1. **Open your bank once.** Your items are remembered after that.
2. **Pick the monster** and your goal: *Balanced* for the most kills per hour, *Max DPS* for the fastest kill, or *Max defence*
   for the least damage per second.
3. **Check your boosts.** Potions and your best prayers are counted for the whole fight, so turn off what you don't use.
4. **Press Find BIS Setup.** You get a tab each for melee, ranged and magic, with the special attacks to use.
5. **Get your gear.** *Show in bank* opens a bank tab with just those items, and *Inventory Setups* copies the setup for that plugin.

The [How To](docs/HOW-TO.md) explains each step, what the results mean and what to watch out for.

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
- Damage taken counts a boss's regular attacks, and minions like the God Wars bodyguards. Attacks you can dodge aren't counted. Where
  the wiki doesn't say how often a boss uses each attack, you get a range, and *Balanced* plans for the worst of it.
- *Balanced* counts eating, not trips to the bank.
- Only gear you have the levels for is used, and uncharged or broken items count as charged or repaired. You can change
  both in the settings.
- Darts inside a blowpipe can't be seen. With none in your bank, rune darts are assumed: pick what's loaded in *Overrides*.
- Brand new armour and jewellery work before the next update, without their special effects. New weapons need the update.
- **It's a beta.** If a setup looks wrong, press *Send Feedback* in the panel and tell me what you'd wear instead.

[What's new in each version](CHANGELOG.md)

## Credits

**A big thank you to [WillZero](https://github.com/willzero123)** for contributing ideas and considerations to the plugin.

Built with Claude (AI) by an ironman who wanted to know what in their bank was actually best.

The item and monster data comes from the **OSRS Wiki** and its
[DPS calculator](https://github.com/weirdgloop/osrs-dps-calc), and the maths follows that calculator. Huge thanks to both
teams. All of it is built into the plugin, so nothing is downloaded while you play.

Code: BSD 2-Clause ([LICENSE](LICENSE)). Data: CC BY-NC-SA 3.0 ([DATA-LICENSE.md](DATA-LICENSE.md)). RuneScape is a
trademark of Jagex Limited; this plugin is not affiliated with or endorsed by Jagex. Building or updating it:
[docs/MAINTAINING.md](docs/MAINTAINING.md).
