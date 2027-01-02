# How to use BIS Finder

BIS Finder looks through the gear you own and finds your best setup for a monster, including which special attacks to use.

The pictures show example setups. Yours will depend on your own gear and levels.

- [Before you start](#before-you-start)
- [Find a setup](#find-a-setup)
- [Read the result](#read-the-result)
- [Get the gear](#get-the-gear)
- [Make the plugin fit how you play](#make-the-plugin-fit-how-you-play)
- [Settings](#settings)
- [Good to know](#good-to-know)
- [Something looks wrong?](#something-looks-wrong)

## Before you start

1. Install **BIS Finder** from RuneLite's Plugin Hub, then click the **BIS** button in the sidebar.<br><br>
   <img src="images/plugin-hub.png" width="233" alt="BIS Finder in RuneLite's Plugin Hub, with the Install button"><br><br>
2. Log in and **open your bank once**. The panel then says how many items were loaded, and the plugin remembers them
   for next time. Each of your accounts has its own list.

> **Open your bank again after big changes.** The plugin only knows what was in it the last time you looked. What you're wearing
> and carrying is always up to date.

These are optional, but work well with BIS Finder:

| RuneLite plugin | What it adds |
|---|---|
| Bank Tags | Needed for *Show in bank* |
| Slayer | Fills in your Slayer task |
| Inventory Setups (Plugin Hub) | Lets you save the setup |
| Dude, Where's My Stuff? (Plugin Hub) | Counts gear in your house, STASH units or grave |

## Find a setup

### 1. Pick the monster and your goal

<img src="images/start-monster.png" width="229" alt="The Monster and Goal sections, with Sarachnis picked">

Type part of the monster's name, then pick it from the list. You can also:

- Untick **Bosses only** to see every monster.
- Click **Pick your Slayer task** to jump to your task.
- Right-click a monster in the game and choose **Find BIS setup**:

<img src="images/right-click.png" width="320" alt="The right-click menu on the Abyssal Sire, with Find BIS setup near the bottom">

**Slayer task** ticks itself when the monster counts for your task. It decides whether your Slayer helm's bonus counts, so check
it's right. **Wilderness** is for monsters you can fight there, and counts weapons that are stronger in the Wilderness.

Then choose what "best" means:

| Goal | Finds | Good for |
|---|---|---|
| **Balanced** | The fastest kills once you count eating back the damage you take | More kills per hour, against most monsters |
| **Max DPS** | The setup that deals the most damage, however much you take | Monsters that do little or no damage to you |
| **Max defence** | The least damage taken per second, while keeping the share of your DPS you set | Staying alive |

**The highest DPS isn't always the best setup.** What you usually want is more kills per hour, not just more damage per second. If a
setup takes a lot more damage, you spend more time eating and banking, so your kills per hour can drop, even with the highest DPS.

Sarachnis is a good example. She calls in spawns, and some of them attack with magic. While you're praying against her melee, those
magic hits get through, and gear built only for damage does little to stop them:

| Goal at Sarachnis | Average kill | Damage taken per kill |
|---|---|---|
| **Balanced** | 52.5 seconds | About 32 |
| **Max DPS** | 51.6 seconds | About 59 |

*Balanced* takes about a second longer per kill here, but you take a little over half the damage.

*Balanced* counts the attacks you miss while eating (1.8 seconds for most food, 1.2 for halibut and karambwans), the damage you take while
you eat, and what your own attacks heal. It uses the fastest food in your bank or inventory. Trips to the bank aren't counted, so taking
less damage helps you even more than the plugin shows.

The plugin starts on *Balanced*. When you pick *Max DPS*, this message explains the difference, until you tick **Never show again**:

<img src="images/max-dps-message.png" width="384" alt="The message about Max DPS, with an OK button and a Never show again box">

> [!IMPORTANT]
> **NOTICE: Old School RuneScape is a complex game, and the plugin doesn't know everything yet.** Every fight has a lot of variables, and
> some of them haven't been considered.
>
> **Know an item that helps most in a fight, but the plugin doesn't suggest it?** Force that item in
> **[Overrides](#want-to-force-an-item-or-save-prayer)**, and the plugin works out the best gear for every other slot around it. Overrides
> stay on for every monster, so clear them when you're done.
>
> Does a monster's setup look obviously wrong? Do you know a situation the plugin hasn't considered? Your suggestions and ideas are
> welcome: **[Send Feedback](https://forms.gle/gA3vfZt6hBVHGUHG8)**. Say which monster it was and what you'd wear or do instead. There's also a **Send Feedback**
> button at the bottom of the panel.

If a *Max DPS* result shows a yellow **Tankier gear** line, click **Show that setup** to see what *Balanced* would wear.

**Protecting** is the overhead prayer you'll use in the fight. *Auto* picks the one that blocks the most damage, so most of the time
you can leave it alone. Change it if you plan to pray something else, or pick *None* if you won't be using one.

### 2. Check your boosts

<img src="images/boosts.png" width="233" alt="The Boosts section, with potions and prayers">

The plugin assumes a super combat, a ranging potion, your best magic boost and your best prayers, **all kept up for the whole fight**.
Turn off anything you won't use, or the result will be too good to be true.

### 3. Check the phase or raid, if you see them

<img src="images/raid.png" width="233" alt="The Raid box, with party size and Tombs of Amascut settings">

These only show up for monsters that need them, and they change the monster's stats. Set your party size, and your raid level for
the Tombs of Amascut. Some bosses have their phases listed separately: the times and special attacks then cover only that phase. If you
lower the boss's Defence and it stays low in the next phase, like at the Alchemical Hydra, the time that saves there counts too.

### 4. Press Find BIS Setup

You get a tab each for **Melee**, **Ranged** and **Magic**, and the plugin opens the one with the most DPS.

## Read the result

<img src="images/start-result.png" width="233" alt="A melee result for Sarachnis: the numbers, the gear and the two buttons">

| Line | Meaning |
|---|---|
| **DPS** | Your damage per second, without special attacks |
| **Avg. TTK** | Average time to kill, without special attacks |
| **TTK with specs** | Average time to kill, using the special attacks below |
| **Max hit, Accuracy, Attack speed** | Your biggest hit, how often you land one, and the time between attacks |
| **Lunge (stab)** | The attack style to use |
| **Damage taken** | What gets through with the prayer shown, from attacks you can't dodge. Sometimes that's [two numbers](#why-does-damage-taken-show-two-numbers) |
| **Tankier gear** | What you'd save by wearing tankier gear with the same weapon. Click **Show that setup** to see it |
| **Assumes** | The potions, prayers and settings used. **Check this first if a number looks odd** |
| **Ammo slot** | A prayer blessing for your ammo slot, when your weapon doesn't need the slot |

If your special attacks lower the monster's Defence, you'll also see **DPS after specs**: your DPS once they've landed. You can see it
in the mid-game picture under [Good to know](#good-to-know).

Hover over an item to see its name and stats. An orange border means you chose it in Overrides.

> **Times assume you're attacking non-stop.** Moving, eating and dodging will make real kills longer, so use them to compare setups.

### Why does Damage taken show two numbers?

<img src="images/start-range.png" width="233" alt="A ranged result for Kree'arra: Damage taken 85 to 253 per kill">

For some monsters, the OSRS Wiki doesn't say how often they use each attack. The plugin doesn't guess, so you see the least and the most
you could take. *Balanced* plans for halfway between them. **Active effects** tells you the reason for each monster.

### Special attacks

<img src="images/start-special.png" width="233" alt="The Special attack and Active effects sections">

- **Best** is what to use. *Dragon claws (50%)* means use it once, for 50% of your energy. If you raise **Max specs**, you can also see
  *x2*, which means use it twice.
- **TTK reduction** is the time it takes off the kill on average, with misses counted.
- **Lands** is each one's chance to hit.
- **Later** is when to use it again on a long kill, as your energy comes back. It only shows with **Max specs** above 1.
- **2nd best** and **3rd best** are there in case you'd rather not bring the first one.
- **Yellow text** is a tip, like when in the fight to use it.

**Active effects** lists what's helping you, and anything to watch out for.

## Get the gear

- **Show in bank** opens a bank tab with just those items. If your bank is closed, the tab shows the next time you open your bank.
  The tab only shows once: after you close your bank, your own bank is back.
- **Inventory Setups** copies the setup. In the Inventory Setups plugin, choose *Import* and paste.

<img src="images/show-in-bank.png" width="492" alt="The bank after pressing Show in bank: only the setup's items are shown">

With *Dude, Where's My Stuff?*, the result also tells you where to find gear that isn't in your bank.

## Make the plugin fit how you play

### Don't want to use an item?

<img src="images/never-use-option.png" width="241" alt="Right-clicking gloves in the result, with the option Never use Ferocious gloves">

Right-click it in your result and choose **Never use**. It's left out of every setup until you remove it from the **Never use**
section.

> **Reset All clears your Never use list.** You'd have to add those items again.

### Want to force an item or save prayer?

<img src="images/overrides.png" width="233" alt="The Overrides section, with a choice for every slot">

Open **Overrides** and pick the item you want for that slot. The plugin then works out the best gear for every other slot around it.

**Prayer items are listed first** in each slot, with the highest bonus at the top, like *Proselyte hauberk (+8 pray)*. Everything else
you own for that slot is listed below them, from A to Z.

- **To save some prayer:** pick just the prayer items you want.
- **To save max prayer:** press **Fill with best prayer gear**. That picks your highest prayer item for every slot except weapon,
  shield and ammo.
- **To save expensive or rare ammo:** pick a cheaper kind in **Ammo**, or in **Darts** for a blowpipe.

> **Overrides stay on for every monster** until you press **Clear all overrides** or **Reset All**.

### Need two combat styles?

Some fights need a second weapon, like shooting the Abyssal Sire's respiratory systems before you melee it. Set **Weapon switch** in
the **Goal** section to the style you'll swap to:

<img src="images/start-switch.png" width="231" alt="The Goal section, with Weapon switch set to Ranged">

Press **Find BIS Setup**, and the best weapon of that style shows up under your gear. The DPS next to it is in the same armour, so
you only need to bring the weapon and its ammo:

<img src="images/weapon-switch.png" width="229" alt="A melee setup with a Ranged switch below the gear: Scorching bow and Rune arrow">

### Special attack options

These are in the **Goal** section:

- **Max specs:** the most to use per kill. The plugin starts at 1, which leaves energy for the next kill. Raise it for long fights, or if
  your energy is full at the start of every kill.
- **Spec energy at start:** lower it if you don't start kills with a full bar.
- **Spec planner:** untick it to leave special attacks out.

### Already landed defence specs, or want to assume they land?

<img src="images/defence-reduction.png" width="233" alt="The Defence reduction section">

Enter them in **Defence reduction**, and the plugin finds your best setup against the lowered Defence. For a Bandos godsword, enter the
damage it dealt. For the others, enter how many specs landed.

> **Anything you enter here counts as a guaranteed hit.** Leave these at 0 if you'd rather have the plugin plan your specs and count
> the chance of missing.

### Using a certain spell?

<img src="images/magic.png" width="233" alt="The Magic section, with the spell and its buffs">

Pick it in the **Magic** section. Only tick the buffs you'll really have on.

## Settings

Click RuneLite's wrench and search for **BIS Finder**.

<img src="images/settings-page.png" width="237" alt="BIS Finder's settings">

The plugin checks your levels, quests, diaries and prayers for you, so you can leave most of these alone. Change one if you want to:

- **Ancient Magicks** and **Arceuus spellbook:** untick one if you don't want to use its spells.
- **Assume items are charged:** uncharged and broken items count as ready to use. Untick it to count them as they are.
- **Gear stored elsewhere** and **Right-click option:** turn off either one if you don't want it.
- **Ask before Reset All:** best left on, as *Reset All* clears your Overrides and Never use list too.
- **Explain Max DPS:** tick this to see the *Max DPS* message again after choosing **Never show again**.

## Good to know

- **The plugin only suggests gear you own** and have the levels and quests for. The same boss looks very different from one bank to the next:

| Mid-game account | Maxed account |
|---|---|
| <img src="images/start-mid.png" width="233" alt="Mid-game result for Sarachnis, 6.344 DPS"> | <img src="images/start-maxed.png" width="233" alt="Maxed result for Sarachnis, 13.865 DPS"> |

- **Damage taken doesn't cover everything.** Regular attacks count, and so do minions like the God Wars bodyguards. Attacks you can
  dodge, poison and most special attacks don't, so expect to take more damage than the number shown.
- **The plugin doesn't plan your inventory,** like food, potions or how many switches you can carry.
- **Some monsters need protective gear,** like a mirror shield for basilisks. The plugin adds that to your setup, and warns you if you don't own
  any.
- **The plugin can't see the darts in your blowpipe.** If you have none in your bank, the plugin assumes up to rune darts. Pick yours in Overrides.
- **Very new items:** armour and jewellery work straight away, without their special effects. New weapons need a plugin update.
- **PvP-only gear is never suggested.**
- **Nothing about your account is sent anywhere.** The plugin works everything out on your computer.

## Something looks wrong?

| What you see | Try this |
|---|---|
| "Bank not loaded yet" | Open your bank |
| "Log in first" | The plugin needs your levels, so log in and press **Find BIS Setup** again |
| "Skipped 3 items you can't wear yet" | Normal. Turn off **Only gear I can wear** in the settings to include them |
| "2 newer items use RuneLite's stats" | Normal. They're too new for their special effects to count yet |
| Gear you own is missing | Open your bank again, then check **Never use**, your levels and **Overrides** |
| The DPS looks too high | Check the potions, prayers and Slayer task on the **Assumes** line |
| *Show in bank* does nothing | Turn on RuneLite's **Bank Tags** plugin |
| No Slayer task link | Turn on RuneLite's **Slayer** plugin. It only shows while you have a task |
| Old choices keep coming back | Press **Reset All** to start fresh. Your bank is kept |

Still odd? BIS Finder is in beta, so **[Send Feedback](https://forms.gle/gA3vfZt6hBVHGUHG8)**, here or at the bottom of the panel. Say which monster it was and what you'd wear
instead.

[Back to the main page](../README.md)
