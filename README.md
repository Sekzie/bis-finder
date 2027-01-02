# BIS Finder (beta)

**Finds your best gear against any monster in Old School RuneScape, using only what you own.**
A plugin for [RuneLite](https://runelite.net).

The wiki's DPS calculator can load the gear you're wearing, but I kept wondering if something else in my bank would be
better. So this checks all of it: every weapon, every piece of armour, every special attack.

<img src="docs/images/main.jpg" alt="RuneLite with the BIS Finder panel open beside the game, showing a melee setup for Abyssal demons: its stats, the gear to wear and the special attacks to use">

*Checking an Abyssal demon setup from the Abyssal Sire's lair. Items with an orange border are ones the player chose to keep on.*

**New here? The [How To](docs/HOW-TO.md) shows every step, with pictures.**

## What it does

- **Uses your bank, not a wish list.** Open your bank once, and the plugin only suggests gear you own.
- **Aims for kills per hour, not just DPS.** *Balanced* counts the time it takes to eat back the damage you take. You can also pick
  *Max DPS* or *Max defence*.
- **Plans your special attack.** See which one to use and how many seconds it takes off the kill, with misses counted.
- **Knows the bosses.** Damage taken is based on the OSRS Wiki's pages for all 172 bosses, including bodyguards, raid levels and which
  attacks you can dodge.
- **Wears what a monster calls for,** like a mirror shield for basilisks, and warns you if you don't own one.
- **Fits how you play.** Force an item, never use another, add a weapon switch, or set your raid and phase.
- **Helps you gear up.** *Show in bank* shows just the setup's items, and *Inventory Setups* copies the setup for that plugin.

## Quick start

1. **Open your bank once.** The plugin remembers your items after that.
2. **Pick a monster,** or right-click one in the game and choose *Find BIS setup*.
3. **Check your boosts.** Potions and prayers count for the whole fight, so turn off what you don't use.
4. **Press Find BIS Setup.** You get a tab each for melee, ranged and magic.

> [!IMPORTANT]
> **Old School RuneScape is a complex game, and the plugin doesn't know everything yet.** If you know an item that helps most in a fight,
> force that item in [Overrides](docs/HOW-TO.md#want-to-force-an-item-or-save-prayer). If a setup looks wrong, please
> **[Send Feedback](https://forms.gle/gA3vfZt6hBVHGUHG8)** and say what you'd wear instead.

## Good to know

- **The maths is checked.** Damage was compared with the OSRS Wiki's DPS calculator on over 100,000 random setups.
- *Balanced* counts eating, but not trips to the bank.
- Only gear you have the levels for is used, and uncharged or broken items count as ready to use. You can change both in the settings.
- Nothing about your account is sent anywhere. The plugin works everything out on your computer.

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
