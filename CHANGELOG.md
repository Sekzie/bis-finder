# Changelog

What's changed in BIS Finder, newest first. "Unreleased" changes are on GitHub but not yet on the Plugin Hub.

## Unreleased

### Added
- Protective gear is worn where a monster calls for it, with a warning when you don't own any: mirror or V's shield for
  basilisks and cockatrices, breath-blocking shields for wyverns, earmuffs, nose pegs and facemasks (or a Slayer helmet),
  Karuulm boots until you've done the elite Kourend diary, insulated boots for killerwatts, slayer gloves for fever
  spiders, reinforced goggles for sourhogs and the tortugan shield for gryphons.
- Special attacks: Zorya's tome (with the boosted casts that follow it), Ursine chainmace and Tonalztics of Ralos.
- A reminder to bring an antifire potion or shield when a monster breathes dragonfire.
- Sarachnis's spawns count in damage taken. Her magic spawns get past Protect from Melee, so Balanced and Max defence
  now value magic defence there.
- Aranea boots: worn for melee at Sarachnis, where her web would cost you about a quarter of your attacks. They also stop
  every other ranged attack from Araxxor.
- A line under damage taken says what tankier gear would change with the same weapon ("45 less damage per kill, 4.4s
  slower"), or faster gear when your goal is Balanced or Max defence.
- In the Fortis Colosseum, arrows for your ranged switch go in the ammo slot instead of a blessing.

### Fixed
- The search now finds the true best setup. It changed one or two slots at a time, which could miss a max hit that takes
  three: up to about 3% more damage with end-game melee gear at bosses like Sol Heredit, K'ril and Tormented Demons.
  Balanced and Max defence are fixed too.
- Eclipse atlatl setups use melee strength gear such as the Infernal cape, as its damage comes from melee strength.
- Slots aren't left empty when you own something that costs no damage, like plain platelegs with a whip.
- Kurasks: crossbows and bows fall back to broad ammo when you also own stronger ammo that can't hurt them.
- Halberds can hit Aviansies.
- Defence can't be lowered below 60 on the Doom of Mokhaiotl or 125 on the Phantom Muspah, and the Maggot King gets his
  back after every screech, so damage specs are suggested there.
- Damage taken from about 30 bosses whose max hits were wrong, such as Vardorvis, Callisto, the Abyssal Sire, TzTok-Jad,
  Nex, General Graardor, Sarachnis, the Corporeal Beast and the Kalphite Queen.
- Vardorvis, the Abyssal Sire, the Mad Angel and the Corporeal Beast still hurt you through prayer.
- Protection prayers: Protect from Magic at the Corporeal Beast and Kalphite Queen, as the wiki advises, and Protect from
  Melee at the Mad Angel. Obor's and Mithril dragons' attacks are used as often as the wiki says.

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
