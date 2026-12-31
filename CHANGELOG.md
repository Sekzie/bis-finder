# Changelog

What's changed in BIS Finder, newest first. "Unreleased" changes are on GitHub but not yet on the Plugin Hub.

## 0.3.47

A full check of everything. The damage numbers were compared with the OSRS Wiki's DPS calculator on more than 100,000 random
setups, the search with trying every weapon and every swap in thousands of random banks, and the boss rules with the wiki's
boss pages.

### Added
- Protective gear is worn where a monster calls for it, with a warning when you don't own any: mirror or V's shield for
  basilisks and cockatrices, breath-blocking shields for wyverns, earmuffs, nose pegs and facemasks (or a Slayer helmet),
  Karuulm boots until you've done the elite Kourend diary, insulated boots for killerwatts, slayer gloves for fever
  spiders, reinforced goggles for sourhogs, the tortugan shield for gryphons, a lit bug lantern for harpie bug swarms and a
  witchwood icon for cave horrors when you don't pray against melee.
- Special attacks: Zorya's tome (with the boosted casts that follow it), Tonalztics of Ralos, Ursine chainmace, Darklight and
  Dragon shortsword. The Eye of Ayak's now counts for lowering Magic defence too.
- A line under damage taken says what tankier gear would change with the same weapon ("45 less damage per kill, 4.4s
  slower"), or faster gear when your goal is Balanced or Max defence.
- Blowpipes: when there are no darts in your bank, rune darts are assumed to be loaded, with a note. Pick what yours really
  holds in Overrides. Before, the blowpipe was left out.
- Arrows and bolts inside Dizana's quiver count as yours.
- Sarachnis: her spawns count in damage taken, and Aranea boots are worn for melee, as her web would cost you about a quarter
  of your attacks. They also stop every other ranged attack from Araxxor.
- A charged bracelet of ethereum's 75% less damage from revenants.
- In the Fortis Colosseum, arrows for your ranged switch go in the ammo slot instead of a blessing.
- A reminder to bring an antifire potion or shield when a monster breathes dragonfire.

### Changed
- Much faster with a big endgame bank.
- Reset All leaves the spec planner on, like a new install.
- *Assume items are charged* also counts broken Barrows and Moons armour as repaired.
- The Auto prayer assumes you switch prayers at the Alchemical Hydra, the Doom of Mokhaiotl, both Nightmares, the Hueycoatl,
  Akkha, Zebak, the Wardens, the Great Olm, Nylocas Vasilias, Verzik and demonic gorillas, as players do.

### Fixed
- The search finds the true best setup. It changed one or two slots at a time, which could miss a max hit that takes three:
  up to about 3% more damage with end-game melee gear at bosses like Sol Heredit, K'ril and Tormented Demons. It also missed
  a tome, its elemental amulet and its spell when they're only best together.
- Twinflame staff: it casts waves, blasts or bolts, which hit twice. From level 81 on it was only tried with surges, which don't.
- Chaos gauntlets are tried with the bolt spells they boost.
- Rosewood, Ironwood and Camphor blowpipes only use darts they can hold, and no blowpipe uses poisoned ones.
- Dragon and burning claws: a monster's armour counts against each hit, not once against the total. Their special is weaker
  against drakes, wyrms and Elite Black Knights, and stronger against gargoyles, naguas and the Blue and Blood Moons.
- The Voidwaker's special deals magic damage: armour doesn't lower it, and the Great Olm's head, Tekton and Dusk resist it.
- Armadyl crossbow's special costs 50% energy (it was 40%), and doubles the chance of enchanted bolts' effects.
- Eclipse atlatl: melee strength gear such as the Infernal cape, but ranged prayers instead of melee ones.
- A locked Dizana's quiver keeps its bonus.
- Demonbane is twice as strong against Yama's Void Flares, and a quarter as strong against the Jelly (Dreadnoth).
- Defence can't be lowered below 60 on the Doom of Mokhaiotl or 125 on the Phantom Muspah, and the Maggot King gets his
  back after every screech, so damage specs are suggested there. Ocellus's can go to 0 in his second phase.
- What's left of a Bandos godsword's hit once Defence is gone lowers the monster's Magic.
- Slots aren't left empty when you own something that costs no damage, like plain platelegs with a whip.
- Kurasks: crossbows and bows fall back to broad ammo when you also own stronger ammo that can't hurt them.
- Halberds can hit Aviansies.
- Damage taken from more than 40 bosses whose max hits were wrong, such as Vardorvis, Callisto, the Abyssal Sire, TzTok-Jad, Nex,
  General Graardor, Sarachnis, the Corporeal Beast, the Kalphite Queen, Yama, the Alchemical Hydra and both Nightmares.
- Protection prayers only stop part of the damage at more than 30 bosses, such as Vardorvis, the Abyssal Sire, the Mad Angel, the
  Corporeal Beast, Yama, The Nightmare, Callisto, Duke Sucellus, Nex, the Great Olm, Akkha, Kephri, Sotetseg and Verzik. A quarter
  of Verac's hits ignore both prayer and armour.
- Attacks that always hit, whatever you wear: Duke Sucellus's slam, both Nightmares' melee, the Maiden's and Sotetseg's magic.
- The spec planner no longer suggests lowering Defence where it can't be done: the Moons of Peril, the Awakened bosses, Demonic
  Brutus and Yama's contracts (or doesn't last: the Vanguards).
- Yama's Glyphic Attenuation contract: ruby and diamond bolts' effects don't work, and he hits harder and faster. No enchanted
  bolt's effect works on Demonic Brutus, no Ancient Magicks on the Archive Guardian, and no spells on Xamphur.
- The Rondache takes its 2 damage off after your prayer, as in the October update.
- Protect from Magic at the Corporeal Beast and Kalphite Queen, as the wiki advises, and Protect from Melee at the Mad Angel.
  Obor and Mithril dragons use each attack as often as the wiki says.
- Kill times with Karil's set and the Dual macuahuitl, whose second hit depends on the first.
- Guardians in the Chambers of Xeric have the health your Mining level gives them.

## 0.3.44

### Added
- *Spec energy at the start* setting (Goal section, 100% by default), for back-to-back kills or fights like the Colosseum.
- The spec planner uses the energy that comes back during a kill (10% every 30 seconds, or 15 with a Lightbearer). It
  says when to spec again, how many kills last that long, and the time it saves.
- With Max DPS, a Lightbearer you own takes the ring slot when its extra specs kill faster than your best ring, and the
  result says by how much.
- Crimson kisten special attack. When it's within half a second of another spec, the other one stays on top and the
  kisten is listed as about the same.
- Magic boost has an *Auto (best owned)* option: your Saturated or Imbued heart, or a magic potion if you have neither.

### Changed
- *Max specs* goes up to 10, as long kills have energy for more than 4. If yours was at 4, the old maximum, it's now 10.
- Potions and prayers start switched on: super combat, ranging potion, your best magic boost and your best prayers. With
  everything off, results were far too low. If you already had the plugin and never picked a boost, they're switched on
  for you once. Reset All goes back to these too.
- The Special attack section shows how many seconds each spec saves, instead of only the average kill time. A second
  defence spec shows what it adds if the first one lands.

### Fixed
- The right protection prayer when you melee monsters that only melee you up close: Sarachnis, Venenatis, Spindel,
  Callisto, Artio, Duke Sucellus, dark beasts, night beasts, Lava Strykewyrms, Nezikchened, Tarn and the small Muttadile.
- Callisto, Artio and Duke Sucellus still hurt you through Protect from Melee, and damage taken now shows it.
- General Graardor and K'ril Tsutsaroth use melee two thirds of the time and the Corporeal Beast 40%, not half. In some
  gear Graardor's suggested prayer was Protect from Missiles.
- The +10% standard-spell bonus in the effects list names the staff you're wearing. It said "Smoke battlestaff" for the
  Twinflame staff and Mystic smoke staff too.
- The Plugin Hub list shows the version number instead of a code like "3733b525".

## 0.3.40

### Fixed
- Gear that only works in PvP is never suggested: Bounty Hunter (bh) weapons and armour, Vesta's blighted longsword and
  Deadman Mode gear.
- The Deadman dark bow and Deadman toxic staff count as their normal versions, special attacks included.
- 34 monsters that take extra damage from every melee and ranged hit now do: gargoyles, naguas, the Moons of Peril,
  Amoxliatl, Pest Control portals, shades and more. Their kill times were too long, by up to about 18%.
- Osmumten's fang is more accurate inside Tombs of Amascut, where it rolls twice.
- Vardorvis's Defence can't be lowered, so the spec planner no longer suggests a warhammer or maul against him. Several
  other bosses now have their proper Defence limits, and the phase 2 Wardens no longer start with too much Defence.
- Volatile, Eldritch and Accursed (a) staff special attacks are now suggested on the Magic tab.
- Special attacks: blowpipes without darts and a Dual macuahuitl without the Blood Moon set are no longer suggested,
  crossbow specs pick the best bolts for the spec, and Eye of Ayak's is timed correctly.
- Burning claws' burn is left out for monsters that can't burn.
- Ruby bolts do full effect damage to the Corporeal Beast, and less to the Gemstone Crab.
- Twisted bow against the phase 2 Wardens, freezing spells against Maiden's Matomenos, the Tormented Demon, Maggot King,
  Mad Angel and Hueycoatl phases, and a few rare item combinations match the wiki calculator more closely.
- Show in bank and Inventory Setups include the bolts or darts your special attack and switch weapons need.
- Weapon switch keeps your fixed ammo when "Wear it on every style" is ticked.
- Show in bank tells you when RuneLite's Bank Tags plugin is off.
- Your saved bank loads straight away when the plugin is turned on while you're logged in.
- Nylocas Vasilias (Normal, Hard and Entry mode) now scales his health with your team size, as does the melee form of
  Nylocas Prinkipas in Hard mode. Before, they always had their full five-player health, so kill times were too long
  in smaller teams.

### Added
- Iban Blast, for Iban's staff.
- Special attacks for the Magic longbow, Magic comp bow, Seercull, Arkan blade and Saradomin's blessed sword.
- Dinh's bulwark's strength from defence, every blowpipe's darts, and the salamanders' magic style.

### Changed
- Shorter, punchier description on the Plugin Hub.

## 0.3.35 — first Plugin Hub release

BIS Finder recommends the best gear setup against any monster using only the items you own (bank, inventory and worn
gear), with damage maths that follows the OSRS Wiki DPS calculator.

- Max DPS, Balanced and Max defence goals, with damage taken and time to kill for every setup.
- Melee, Ranged and Magic tabs, searched side by side.
- Special attack planner: which spec weapons to use, how many times, and the DPS and kill time with them.
- Weapon switch: the best weapon of another style to swap to in the same armour.
- Pick your potions and prayers or let it choose the best, and fix any slot, ammo (including free/charged ammo) or
  blowpipe darts.
- Raid scaling for Chambers of Xeric, Theatre of Blood and Tombs of Amascut.
- Show in bank (a bank tab with just the setup's items) and copy to Inventory Setups.
