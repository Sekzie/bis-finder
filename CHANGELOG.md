# Changelog

## 0.3.74

### Added
- Special attacks: granite maul, dragon thrownaxe, dragon crossbow, scorching bow and Sunspear, and the bone dagger and Dorgeshuun crossbow as the
  first hit of a fight

### Changed
- *Balanced* now counts the damage you take while you're eating, what your own attacks heal (like the amulet of blood fury), and how fast your food
  is to eat: halibut and karambwans cost you fewer attacks than a manta ray
- Where the wiki doesn't say how often a boss uses each attack, *Balanced* plans for halfway instead of the worst

### Fixed
- Damage taken, checked again for every monster in the game: 184 of them had a wrong max hit or attack, and more of them hit you through prayer,
  like venators and the Wardens
- Monsters that follow a pattern now use it, like Venenatis and Spindel swapping style every 8 attacks, so fewer of them show a range
- Revenants, and a few others, go for the style you aren't praying against
- *Max defence* at Sarachnis picks tank gear without Aranea boots too
- Monsters only some attacks can hurt, checked for every monster on the wiki: about 140 no longer get gear that does nothing to them, like Derwen,
  Cave krakens, the Animated Armours and the Nylocas. You'll see what does work instead
- The Knight Waves and the Champions' Challenge follow the rules of each fight, like no prayers or only melee
- Ice gloves for melee at Fareed and Flambeed, so you keep hold of your weapon
- *Only gear I can wear* checks the levels on the wiki for every item, and the quests too, like Dragon Slayer I for a rune platebody. Before, more
  than 1,000 items slipped through, like god d'hide at 60 Ranged. Battlestaves no longer go missing when your Crafting is too low to make them
- The special attack plan, checked against millions of simulated kills:
  - Short kills showed up to 28% too much time saved
  - Bosses get lowered Defence back, some of them fast: at the Nightmare and Corp a damage special is often better than a Dragon warhammer
  - At the Abyssal Sire, Alchemical Hydra, Dusk, Kalphite Queen, Yama and Zebak, lowering Defence early counts for the phases after it too
  - Ranged specials use Rapid, which makes them worth it at many more bosses
- The Whisperer's kill time counts the health she heals at the end
- The Void orbs in the Ocellus fight take your max hit, as on the wiki

## 0.3.67

### Added
- *Instructions / How-To* button at the bottom of the panel
- Never use: right-click an item in your results to leave it out of every setup
- Right-click a monster in game and choose *Find BIS setup*
- Pick your Slayer task's monster with one click
- Gear in your house, STASH units or grave counts too, with the *Dude, Where's My Stuff?* plugin

### Changed
- *Balanced* now means the most kills per hour: it counts the kill and the time to eat back the damage you take, with the best food you own
- New players start on *Balanced*, and picking *Max DPS* explains what it leaves out. Your own goal stays as it was
- *Max specs* starts at 1, so there's energy left for the next kill. A number you picked yourself stays
- Zulrah: *Balanced* wears a ring of recoil or suffering, which kills the snakelings
- Checks your quests and diaries for Ancient spells, Arceuus spells and the enchanted bolt bonus, instead of asking you
- A new monster opens on its best combat style, not the tab you had open before
- Shorter special attack section: the time each spec takes off the kill, and only specs worth bringing
- The tankier (or faster) setup is one click away, where the trade is worth a look
- Sarachnis: says when in the kill to use your specs

### Fixed
- *Show in bank* shows its tab once, when you press it. Close your bank, and your own bank is back the next time you open it
- *Slayer task*, *Wilderness* and the phase you picked stay when you clear the search box
- The wiki calculator's newest fixes: magic is more accurate against Xarth, enchanted bolts do nothing extra to shielded Wardens, and the Dark bow's
  special counts Dragon fire and Seeking dragon arrows
- With a big bank, the special attack plan could miss your best weapon, like Dragon claws
- The note about your Slayer task's monsters goes away once you search for something else
- *Slayer task* ticks itself for every monster that counts, like Vorkath on a blue dragon task
- No more setups that can't hurt the boss: Salarin the twisted, the Slug Prince, Kamil, the Penance Queen and the Maggot King from range
- Recipe for Disaster, Dream Mentor and Bouncer's ghost: no prayers counted, as none work there
- Newest stats from the wiki, like Bork's and Xarth's health
- Damage taken, checked against the wiki for all 172 bosses: attacks you can dodge don't count, God Wars bodyguards do, and the ToA raid level matters
- Damage taken shows a range, like "12 to 20", where the wiki doesn't say how often a boss uses each attack

## 0.3.53

### Changed
- Boss phases are listed apart, like the Abyssal Sire's, Galvek's and Verzik's in normal and hard mode
- Times, damage taken and specs for a boss phase count only that phase's HP, and only the attacks used in it

### Fixed
- The Melee prayer setting shows its name again in the settings window
- Number boxes cut off long numbers: Max specs showed 10 as 1, and ToA invocation showed 300 as 30

## 0.3.47

### Added
- Wears protective gear where a monster calls for it, like a mirror shield for basilisks, and warns you if you don't own any
- Special attacks: Zorya's tome, Tonalztics of Ralos, Ursine chainmace, Darklight and Dragon shortsword
- Damage taken tells you what tankier or faster gear would change
- Blowpipes are suggested even with no darts in your bank (rune darts are assumed, change it in Overrides)
- Ammo inside Dizana's quiver counts
- A reminder to bring antifire

### Changed
- Much faster with a big bank
- Reset All leaves the spec planner on

### Fixed
- Some setups weren't the true best, by up to about 3%
- Damage for claws, Voidwaker, Armadyl crossbow, Twinflame staff, Eclipse atlatl and a few others
- Damage taken from more than 40 bosses, including what gets through your prayer
- Defence specs are no longer suggested where they don't work, like the Moons of Peril and Awakened bosses
- Ruby and diamond bolts in Yama's Glyphic contract, where their effects are turned off

## 0.3.44

### Added
- The spec planner counts energy that comes back during a kill, and you can set how much you start with
- Suggests a Lightbearer when its extra specs beat your best ring
- Crimson kisten special attack
- *Auto (best owned)* magic boost

### Changed
- Potions and prayers start switched on
- Shows how many seconds each spec saves, for up to 10 specs

### Fixed
- The right prayer for bosses that only melee you up close, like Sarachnis and Callisto
- Damage taken from bosses that hit through Protect from Melee

## 0.3.40

### Added
- Iban Blast, and more special attacks: Magic longbow, Seercull, Arkan blade and Saradomin's blessed sword
- Dinh's bulwark's strength bonus and the salamanders' magic style

### Fixed
- PvP-only gear is never suggested
- Kill times for monsters that take extra damage from every hit, like gargoyles and the Moons of Peril
- Defence limits for Vardorvis and other bosses
- Nylocas Vasilias's health scales with team size
- Show in bank and Inventory Setups include the ammo for your spec and switch weapons
- Your saved bank loads when you turn the plugin on while logged in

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
