# BIS Finder: to do

## Plugin Hub roadmap (in order of importance)
1. Licensing: DONE. Code is BSD-2 (LICENSE); bundled data stays CC BY-NC-SA 3.0 (DATA-LICENSE.md). Weird Gloop
   contacted via the wiki's Special:Contact page (waiting for a reply; not strictly required, see findings below).
2. Git + GitHub: DONE. Public repo https://github.com/Sekzie/bis-finder (commits use the GitHub noreply email).
3. Hub files: DONE (README, LICENSE BSD-2 by Sekzie, DATA-LICENSE.md, icon.png 48x48, runelite-plugin.properties).
   The test launcher in src/test is the Hub template's own, so it stays. runelite-plugin.properties matches the official
   example plugin; with build=standard the Hub builds with its own build.gradle, so nothing the plugin needs may depend
   on our build.gradle (the version lives in version.properties for that reason).
4. New items: DONE in v0.3.0. New variants of known items (same name, or + "(or)"/"(l)"/...) use that item's data;
   other new armour/jewellery/capes/shields use RuneLite's stats (no effects). New weapons and ammo wait for a data update.
5. Weekly GitHub Action: DONE (.github/workflows/data-refresh.yml, Mondays 06:00 UTC + manual run). Data PR with a
   summary and tests; formula-change issue (scripts/check_formulas.py, baseline scripts/upstream-formulas.json).
   Permissions set and a manual test run passed (green, 28s) on 2026-12-20.
6. Plugin Hub: DONE, live since v0.3.40. Later releases: merge the data PR if there is one, bump the version in
   src/main/resources/com/bisfinder/version.properties and runelite-plugin.properties (they must match), then update the
   commit in the Hub list. One Hub update per run of batches, not one per batch.

### Licensing findings (not legal advice)
- osrs-dps-calc code is GPL-3.0; its data (cdn/json) has no licence of its own and is described as wiki data.
- OSRS Wiki content is CC BY-NC-SA 3.0 (attribution required; non-commercial; derived data stays share-alike).
  GPL-3.0 and CC BY-NC-SA are not compatible, so don't relicense the bundled data under GPL or BSD: keep its own licence
  stated separately.
- Plugin Hub: LICENSE file required (BSD-2 suggested), GPL not excluded; no rule against bundled data; no ads, donations
  or paid features (keeps it non-commercial); don't imply Jagex endorsement; check Jagex's third-party client guidelines.
- Never copy code from osrs-dps-calc (ours is an independent Java reimplementation). Record the date of each data snapshot.

## Queued for next update
Plan from the first outside tester's feedback (2026-12-30). Batches in order; each is its own version.

### Ideas, not started
- [ ] Maggot King from a distance: each fire spell hit burns him (5 damage) and lowers his magic defence by 20, stacking. The
      harmonised staff is already our pick there, as on the wiki, but its lead is bigger than we show.
- [ ] The Nightmare and Phosani's Nightmare win back drained Defence during the fight (about 20 a minute); Bloat at each stomp.
- [ ] Nylocas Vasilias heals from the wrong style: the tabs for the other two styles should say so.
- [ ] Specials that aren't planned: granite maul (an extra hit that takes no time), dragon thrownaxe (next tick), dragon crossbow
      (+20%, no bolt effects), dragon battleaxe (a boost, not a hit), Seercull lowering Magic.
- [ ] Set effects of Eclipse and Blue Moon armour (the wiki calculator leaves them out too).
- [ ] Forgotten and ancient brews in the Magic boost list.
- [ ] God Wars bodyguards in damage taken (most solo players fight the boss with them alive). Needs a decision on what to assume.
- [ ] Bosses whose wiki page gives one max hit for several styles, still partly on the calculator's formula: Akkha, Ba-Ba's ranged,
      Glough, Skotizo's and The Mimic's magic, Vet'ion's and Calvar'ion's magic, Flambeed, Ezekiel, Bork.
- [ ] No attacks in the data, so no damage taken: The Whisperer (melee 42 twice, ranged 40, magic 36), Kraken, the Moons, Sol Heredit,
      TzKal-Zuk, Xarpus, Vespula. Missing a style: Sotetseg's ranged, Verzik's last melee, the Archive Guardian's rocks.
- [ ] The Archive Guardian's Defence falls and Magic rises after each time it's grounded; the Eye of Ayak can lower its Magic defence
      with a big enough hit.
- [ ] Reading a blowpipe's darts from the "Check" message, instead of assuming rune darts when none are in the bank.

Not planned: kills per hour with banking, inventory space for switches, speedrun routing. Showing seconds saved lets players
judge whether a switch is worth its slot.

## Later: finishing the README (not needed for the next Hub update)
- [ ] Reword the intro in the author's own words. What's there now is a draft.
- [ ] A new main picture, docs/screenshot.png: a full result. The current one is v0.3.28.
- [ ] Guide pictures, or a GIF or video instead. Their places are marked in README.md as "Guide picture 1" to 6: the panel just
      opened, Sarachnis picked, the Goal section, the Boosts section, the full result, and the bank after Show in bank.

## Done in v0.3.47
The last full check before the Hub update.
- [x] The damage formula against the wiki calculator's own code, run in its web page (BIS/tools/wiki-compare/maths.js): about 110,000
      random setups, the last 14,000 with the finished code. What's left differs on purpose: exact kill times where damage depends on
      HP (theirs is a shortcut; stepping theirs through every HP gives our number), Defence floors and party scaling from the wiki's
      pages, and variants their page doesn't recognise. 315 setups are kept as a test (`WikiCalculatorTest`).
- [x] Damage taken the same way: 6,230 setups, 18 differences, all meant (enraged Araxxor's speed, the Kalphite Queen always hits).
- [x] Every item and monster stat equals the live calculator's. `namesInTheRulesExist` checks the names in the rules, as the game
      renames things (Dragon sword is now Dragon shortsword).
- [x] Hits that depend on each other (claws, Karil's set, macuahuitl, abyssal dagger, Twinflame): monster rules on every hitsplat.
- [x] The search with thousands of random but realistic banks (BIS/tools/wiki-compare/stress.sh): every swap of one or two items and
      every other weapon, over 100,000 weapon comparisons. Found: spells that only win with their own gear, waves for the
      Twinflame staff, bolts for chaos gauntlets.
- [x] Speed: `pairSwaps` took 80% of the time with good gear in the bank, which random items never showed. The `Combiner` drops
      part-built setups that can't win any more. A rich bank went from 3.6 s to 0.2 s per style, Yama's Glyphic phase from 15 s to 1 s.
- [x] Special attack costs and effects against the wiki's Special attacks page: Armadyl crossbow, Darklight, Eye of Ayak.
- [x] Max hits of all 291 boss entries against their info boxes: 23 more in `boss_hits.json`. Bosses where players switch prayers.
- [x] The wiki's Slayer equipment page against `Protection`: bug lantern, witchwood icon (only without Protect from Melee).
- [x] Patch notes and rule sentences of about 200 boss pages and 220 item pages, for rules the calculator leaves out. Stats that
      can't be drained (`Target.drainImmune`), how much a prayer lets through (`DefenceCalc.THROUGH_PRAYER`), attacks that always
      hit, bolt effects and spells some bosses stop, Yama's contract. Worth doing again after big game updates.

## Done after v0.3.46
- [x] README rewritten for players: what sets it apart, then a guide with Sarachnis as the example. These notes moved to docs/.

## Done in v0.3.46
Compared with the wiki's gear tables: 365 comparisons from 350 of its 508 tables. Left out: skilling, free-to-play and pure guides, and setups for several targets at once.
- [x] Best weapon within 1% of the wiki's first choice in 316 of 363; the rest have a reason (several targets at once, special
      phases, healing, cost, or the page predates a newer weapon). Special attacks: 154 of 227 within half a second.
- [x] Checks that came out right on their own: the Noxious halberd passes Osmumten's fang at Corp around 67 Defence (wiki: below
      70), Emberlight for Yama solo, the harmonised staff over the shadow at the Maggot King, Balanced picks the wiki's
      survival body armour in 14 of 18.
- [x] `Optimizer.combine`: every slot together, not one or two at a time. Checked against trying every possible setup in random
      small banks (max 0.1% off, only at Verzik phase 1, where damage is capped). `searchFindsTheBestOfEverySetup` keeps it so.
- [x] `Protection`: required protective gear, from each monster's wiki page. Cave horrors (Protect from Melee works too) and rune
      dragons' insulated boots (optional) left out. Skeletal Wyverns only for melee.
- [x] Empty slots filled, atlatl strength gear, Kurask ammo, halberds on Aviansies, three special attacks, three Defence limits.
- Zorya's tome: two specials back to back get a bigger boost in game than we count.
- The comparison scripts are kept outside the repo (BIS/tools/wiki-compare).

## Done in v0.3.45
- [x] Max hits checked by hand on the wiki: `scripts/boss_hits.json`, applied by `update_data.py` (43 entries changed). It stops
      with an error if a boss or attack in it no longer exists. A full refresh gives the same file as the one committed.
- [x] Attack shares per boss (`DefenceCalc.SHARES`), Obor's by prayer. Protect from Magic at Corp and the Kalphite Queen (wiki).
- [x] Sarachnis's spawns (`Monster.minions`), assumed left alive.
- [x] Aranea boots at Sarachnis (`Optimizer.WEBBED`: 6 ticks lost in about 24, my estimate from the wiki's timings; not in the DPS
      shown) and Araxxor's ranged. Checked and left out: Venenatis / Spindel (only the first web tick) and Verzik (avoidable).
- [x] Colosseum arrows in the ammo slot; trade-off line with the same weapon.

## Done in v0.3.44
- [x] "Spec energy at the start" setting (`Optimizer.setStartEnergy`).
- [x] Energy coming back during the kill: `SpecPlanner.extend` adds later specs to each opening, valued at the HP left by
      then and the share of kills that last that long. Within 1% of played-out kills (`laterSpecsMatchSimulatedKills`),
      ruby bolts and Vardorvis included. A late defence spec now loses to claws by itself.
- [x] Lightbearer compared with the best ring (`Optimizer.withLightbearer`, Max DPS only). It loses to the Ultor and
      Berserker ring (i) in the fights checked, and wins with weaker rings and in long ranged kills.
- Assumed: with less than a full bar, the first 10% comes back after a full 30 / 15 seconds. Swapping the Lightbearer in and
  out during the kill isn't modelled.

## Done in v0.3.43
- [x] Boosts on by default (super combat, ranging potion, best owned magic boost, Auto prayers), also after Reset All.
      Existing users are switched once, only if every boost was off (hidden setting `boostsOnByDefault`).
- [x] Monsters that only melee you up close (`MELEE_WHEN_CLOSE`, 11 more and the small Muttadile), the part of Callisto's,
      Artio's and Duke's melee that goes through prayer, and how often Graardor, K'ril and Corp use melee (wiki).
- [x] Crimson kisten spec, checked against the live wiki calculator with no other gear: 24.3 at Sarachnis, 18.9 at Sol
      Heredit. On a near tie (`SpecPlanner.NEAR_TIE`, 0.5s) the other spec stays first.
- [x] Special attack section shows the time each spec saves.
- [x] README for players; building, data and release steps moved to docs/MAINTAINING.md.

## Done in v0.3.42
- The Plugin Hub list shows the version number, not the commit hash: `version` is set in runelite-plugin.properties too.
  Bump both files each update; VersionTest fails if they differ.

## Done in v0.3.41
- The +10% standard-spell note names the staff worn (Twinflame, Mystic smoke or Smoke battlestaff). Label only, same maths.

## Done in v0.3.40
- PvP-only gear is never used (Equip.pvpOnly): all "(bh)" gear, Vesta's blighted longsword, "(Deadman Mode)" gear and the
  Deadman starter kit. The wiki says these only work in PvP areas or modes. "(Deadman)" recolours stay: they work everywhere.
- Dark bow (Deadman) and Toxic staff (Deadman) are linked to their normal versions (EXTRA_ALIASES in update_data.py).

## Done in v0.3.39
- Plugin Hub tile description: "Best-in-slot gear for any monster, from your bank." The v0.3.37 one didn't fit after all:
  drawn with the Hub's tile layout (235 px list, two lines), it stopped at "finder, built".

## Done in v0.3.38 (full check before the first Hub update)
Read the wiki calculator's formula code side by side with ours (PlayerVsNPCCalc, BaseCalc, Equipment, bolts, claws,
scaling, NPCVsPlayerCalc). Its formulas and data are unchanged since our review, but these were ported wrongly or missed:
- Negative flat armour (34 monster names) adds damage per hit; it was ignored. Now noted as "Weak armour: +N".
- Fang in ToA: 1 - (1 - p)^2 instead of the one-defence-roll formula.
- Defence floors: Vardorvis can't be drained (his data has 0 Defence, so he had no floor); added the ToA obelisk, Ocellus,
  Xarth, Moia, Ezekiel, Bork and Archive Guardian; the Wardens' 120 is phase 3 only; a floor never raises Defence.
- Spec weapons: Volatile / Eldritch / Accursed (a) were never offered (autocast staves were skipped); blowpipes without
  darts and the macuahuitl without its set were; ammo is picked by spec damage, not ranged strength; Eye of Ayak takes 5
  ticks; added MLB, magic comp bow, Seercull, Arkan blade, Saradomin's blessed sword; burn immunity (new `bi` data field).
- Ruby bolts apply after Corp's halving, cap at 60 / 66 on the Gemstone Crab; a missed ZCB spec keeps the normal proc chance.
- TD unshielded bonus comes before bolt effects; Maggot King's lowered defence only helps the first hit; Mad Angel uses the
  real first-hit distribution; Hueycoatl's pillar bonus comes after the tail's cap; Tbow accuracy counts twice at P2 Wardens.
- Freeze thresholds, Sanguinesti at always-max monsters, Brimstone ring with Confliction gauntlets, Dawnbringer, Dinh's
  strength, all blowpipes' darts, Obligator's Thrust styles, salamander Blaze, Iban Blast, Keris note for Amascut.
- Setups list the ammo / darts their spec and switch weapons need; a switch respects "Wear it on every style".
- Plugin: Bank Tags being off is detected (the old check never fired); the saved bank loads when turned on while logged in
  and only once per login, not after every loading screen.

## Done in v0.3.37
- Plugin Hub tile description: "The most comprehensive best-in-slot finder, built from your own bank." (fits the
  tile's two lines; was "Finds your best-in-slot gear against any monster from the items you own: ...").

## Done in v0.3.36
- Nylocas Vasilias (Normal 8354, Hard 10807, Entry 10786) and Nylocas Prinkipas (Melee 10803) now scale their health
  with party size. The DPS calculator's ToB id lists leave these ids out (they list the bosses' other forms), so they
  had no raid tag; scripts/update_data.py now adds them (EXTRA_RAID_TAGS) and the bundled data has the tags.

## Done in v0.3.35
- Results: the "Inventory Setups" button's label was cut off. The two buttons now have slim inner margins, and the
  label switches to "Inv. Setups" if the panel is still too narrow (the tooltip keeps the full name).

## Done in v0.3.34
- Weapon switch (Goal section: None / Melee / Ranged / Magic): each other style's tab shows the best weapon of that
  style to swap to in the same armour, with its ammo and DPS (e.g. a crossbow for the Abyssal Sire's tentacles). If it
  fires ammo, that ammo takes the ammo slot and the numbers are redone with it.
- Show in bank: opens a bank tab ("bis finder", registered through RuneLite's Bank Tags API, nothing saved) with the
  setup's worn items, blowpipe darts, spec weapons and switch; if the bank is closed it opens on the next bank visit.
- Inventory Setups: copies the setup in that plugin's import format (worn gear as equipment, spec weapons and switch
  as inventory); in Inventory Setups choose Import and paste.
- The three styles are searched side by side (one optimizer each): the 1000-item worst case went from about 6.2 s to
  4.0 s (Araxxor) and 3.7 s to 2.2 s (Nex).
- README screenshot (docs/screenshot.png) and the new features listed; About text updated.

## Done in v0.3.33 (pre-submission sweep)
- Checked against the wiki DPS calculator again: its formula files are unchanged since our review, and its data is
  identical to ours (5100 items, 2921 monsters). Every item / monster name its damage code uses is handled here, apart
  from what it leaves out too (now noted, see below).
- New: monsters that always hit you (troll throwers, Jal-Nib, Wighted Leech) and the Neitiznot shield capping troll
  throwers at 2, as in the wiki calculator.
- Active effects now say when something isn't modelled: Blue Moon / Eclipse Moon set effects, recoil damage.
- Fixed: with a setup picked around the spec plan, its "Ammo slot: blessing" line was missing.
- Hub and plugin descriptions match and mention the spec planner; About and README cover the latest features.
- Health: no compiler warnings (-Xlint:all), no unused code, Plugin Hub API checks clean, no personal data in the repo.

## Done in v0.3.32
- Hovering a merged monster (in the list or the selected box) shows the variants it covers, e.g. "Same stats as:
  Phase 1, Phase 2, Phase 3 (stage 1)".
- Pre-submission check: tracked files contain no personal data or secrets; all commits use the GitHub no-reply address.

## Done in v0.3.31
- Smarter monster merge: variants also merge when their special rules match (same id-rule sets and phase list), e.g.
  "Abyssal Sire (Phase 1 / 2 / 3 (stage 1))" with the Standard / Transition dropdown, and "Phase 3 (stage 2)" apart.
  Merged labels show a shared start once ("Phase 1 / 2 / 3 (stage 1)", "Task only, 1 / 2 / 3").
- "Wear it on every style" tick under the Ammo override: the fixed ammo stays in the ammo slot on Melee and Magic (and
  with bows that fire nothing), for weapon switches like the Sire's tentacles; no blessing then. Saved, reset, and on
  the Assumes lines.

## Done in v0.3.30
- Attack-mix note in Active effects for monsters that mix melee with ranged / magic: "In melee range it mixes its
  attacks: assumed equally often (melee 50%, magic 50%)" on the Melee tab, "Out of melee range: only its magic attack
  can reach you" on the others. Wording only.
- Tie-break: with Max DPS, items or setups with exactly the same DPS are decided by less damage taken (with the chosen
  prayer), then more prayer bonus (e.g. Fighter torso vs Blood Moon chestplate with the fang).

## Done in v0.3.29
- The results area is only as tall as the tab being shown (it used the tallest tab's height, so a short Ranged tab
  next to a long Melee tab with a spec plan ended in a big blank space).

## Done in v0.3.28
- Free ammo slot blessing prefers the highest Rada's blessing owned (2 to 4; 1 adds no prayer) for its teleports, even
  over a blessing with more prayer; without one, the item with the most prayer.

## Done in v0.3.27
- The prayer blessing in a free ammo slot now applies whenever prayers are on (an overhead, or an offensive prayer for
  that style), not only when armour slots are fixed for prayer saving. Still only when it costs no DPS.

## Done in v0.3.26
- Fixed the equipment grid's slot tiles: since v0.3.25 a misplaced "else" painted the plain brown stand-in over every
  normal slot's stone tile.

## Done in v0.3.25
- Results tab: no more big gap between the equipment grid and Special attack (the grid's row is capped at its height,
  and a shorter tab's spare room goes to the bottom).
- Saving prayer (any armour slot fixed in Overrides) with a weapon that fires nothing from the ammo slot: the owned item
  with the most prayer (Rada's blessing, god blessings, ...) goes in the ammo slot when it costs no DPS, with an
  "Ammo slot: X (+N prayer, no DPS lost)" line. Fired ammo (arrows, bolts, ...) is never used for this.
- Blowpipe darts get their own smaller, darker "loaded" tile between the weapon and the gloves; the ammo slot only
  shows what's really worn.

## Done in v0.3.24
- "Free/Charged ammo" is now a choice in the Ammo dropdown (replacing the separate row from v0.3.22-0.3.23): ranged
  then only uses weapons that use nothing up (Bow of Faerdhinen, crystal / corrupted bow, Craw's bow, Webweaver bow,
  Starter bow); blowpipes, thrown weapons, chinchompas and salamanders are left out, and so are their specs.
- Bow / crossbow variants that came without an ammo list (Dark bow recolours and Deadman, Dragon crossbow (cr), Dragon
  hunter crossbow (b)/(t), Heavy ballista (or), Rune crossbow (or), Karil's crossbow) now use their base item's, so
  they fire their bolts/arrows instead of nothing. Still without one: Echo venator bow, Painted shortbow, Silvthrill
  ballista.

## Done in v0.3.23
- Free/Charged ammo list only offers items worn for their own bonus (blessings, Rada's blessings, ...): arrows, bolts,
  javelins, darts and grapples are left out (items any weapon fires are marked when the data loads).

## Done in v0.3.22
- Overrides section renamed "Overrides (prayer, ammo, darts)" (About, tooltips, Reset warning and README match).
- New "Free/Charged ammo" override: what to wear in the ammo slot when the weapon fires no ammo (Bowfa, Craw's bow,
  blowpipe, thrown, melee, magic), e.g. a blessing. Label sits above its dropdown; "Fill with best prayer gear" fills
  it too; shown on the Assumes line ("ammo slot: ...") and outlined in the grid when used.

## Done in v0.3.21
- Monster list: variants with identical stats are merged (2921 -> 2211 entries; e.g. Wyrm "Idle"/"Attacking" is just
  "Wyrm"). Monsters with id/version rules and Wilderness vs normal variants are never merged; partial merges get a short
  label ("Task only", "Post-quest / Quest"). Saved selections of merged variants still restore.
- Combat level shown next to every monster in the list ("Wyrm (lvl 97)"), the summary, and the collapsed header when it fits.
- Blowpipe darts shown: faded dart icon in the ammo slot ("Loaded in the blowpipe (not worn)") and in the style line.
- Overrides: new Darts choice (blowpipe); the Ammo choice now only applies to weapons that can fire it (crossbows keep
  their bolts). The fixed-item outline only shows when the slot really holds the fixed item; fixed ammo / darts are
  listed on the Ranged tab's Assumes line.

## Done in v0.3.20 (full review)
- Plugin Hub: the version now lives in version.properties (read by the plugin and by build.gradle). The Hub builds with
  its own build.gradle, so the old build-time fill-in would have shown "Version: dev" to Hub users.
- No compiler warnings with every check on: RuneLite's new sprite ids (gameval SpriteID), a redundant cast removed,
  the test launcher's generic warning suppressed. Removed the unused PlayerSetup.hitpoints.
- Spec planner: "with no spec" and "TTK with specs" now use the same exact kill-time method as the table's Avg. TTK
  (ruby bolts, Keris and Vardorvis included); likely outcomes are no longer under-counted when fewer than three plans
  exist; land chances are averaged over fights still going (claws on small monsters read low before).
- Doc comments on every class, public method and non-trivial helper; About text, README and the Reset All warning
  describe the spec planner, Max specs and the "with specs" rows.
- New test: a 1000-item bank with every spec weapon stays fast (about 3.5-6 s for all three tabs on Araxxor / Nex).

## Done in v0.3.19
- "Prayer bonus" row only shows when something is fixed in Prayer saver / slot overrides.
- Gear icons nudged 1px right to match the game's Worn Equipment tab (compared pixel by pixel; vertical position was already right).

## Done in v0.3.18
- Stats table: "DPS after specs" (the setup's DPS once every defence spec in the best plan has landed; BGS averaged over its damage) and "TTK with specs" (average kill with the best plan, misses counted). Avg. TTK stays the no-spec wiki number.
- Special attack section lists the DPS for each way the defence specs can land when there's more than one (e.g. one vs both mauls), and a DPS range plus average for BGS.

## Done in v0.3.11 to v0.3.17 (layout polish)
- Fixed the Spec planner row overlapping and the Defence reduction grid sitting off to the side (mismatched Swing
  alignment). Defence reduction inputs back to the original compact 4-column grid.
- "[x] Spec planner   Max specs [4]" on one line in the small font, centred on the same line, with a gap above.
- Defence reduction section: "Spec planner: ON (plans the rest of your bar)" (ON in green) under the note while it's
  ticked, wrapped to the panel width with a small gap above.

## Done in v0.3.10
- "Max specs" counter (1-4) beside the Spec planner tick box, shown only while it's ticked. Plans (and the setup picked around them) use at most that many specs per kill, counting Defence reduction specs entered in the panel. Saved; Reset All sets it back to 4.
- Defence reduction inputs back in a 2x2 grid, with each name above its box so nothing is cut off.

## Done in v0.3.9
- One setup for the whole kill: with Max DPS and Spec planner ticked, the plugin also tries the setups that are best once the likely specs have landed, and keeps the one with the fastest average kill with its own spec plan (misses included). No more "if it lands, switch to..." lines; a note shows when the setup was picked for the plan. Unticked: plain best setup, no spec advice.
- Defence reduction note is lighter, and each spec has its own row so the full names show (DWH hits, Elder maul hits, BGS damage, Arclight hits).

## Done in v0.3.8
- Defence reduction section: note that the entered specs are treated as guaranteed, and to leave them at 0 to let the spec planner weigh misses (tooltip matches).
- Spec planner re-picked your gear after each spec outcome and showed "If Elder maul lands: switch to X" (replaced in v0.3.9 by one setup picked around the plan).

## Done in v0.3.7
- "Spec planner" tick box in the Goal section turns the spec recommendation on/off (saved; Reset All turns it off).
- Special attack section tidied: the best plan is at the top with the attack style(s) to use, the defence-reduction note under it, then a divider and the rest. Runner-ups use different weapons from the best plan and each other, so no weapon is listed twice.

## Done in v0.3.6
- Special attack recommendation: every spec plan that fits in one bar (Elder maul, DWH, BGS, Arclight, Emberlight, Accursed sceptre, damage specs like claws, and mixes) is compared by average kill time. Each defence spec's chance to land is counted (misses don't drain, except 5% on Tekton); the rest of the kill uses the main setup at the lowered Defence. Shows the best plan with land chances and kill time vs no spec, two runner-ups, and defence specs that aren't worth it (with their attack type and hit chance). Burning claws' burn damage is counted. Replaces the old damage-per-bar spec list.
- Emberlight drains 15% vs demons (Arclight 10%).

## Done in v0.3.5
- Clearer Goal labels: "Max DPS (fastest kill)", "Balanced (least damage per kill)", "Max defence (least damage per second)"; tooltip, About text, results "goal:" line and README match.
- Prayer warning in the results when a hand-picked overhead blocks none of the attacks that reach you, or another prayer lets through 10%+ less damage (suggests that prayer). Uses the prayer that really blocks each attack (banshees, drakes, smoke devils...), only counts attacks that reach you with that tab's style, skips monsters with no attack data, Auto, None and Switch.

## Done in v0.3.4
- Reset All popup has a "Don't show this again" tick; turn the warning back on with "Ask before Reset All" in the plugin settings.

## Done in v0.3.3
- Reset All is red and asks for confirmation (warning popup listing what gets reset) before clearing anything.

## Done in v0.3.2
- Code clean-up: removed unused imports, fields and methods and the old "Best Setup" settings migration; inline
  class names replaced by imports; doc comments added to the main classes and entry points; settings listed in order.
- Reset All now also clears the four elemental fragment ticks.

## Done in v0.2.9
- Collapsed headers read "Monster: ..." and "Goal: ..."; About has clickable credit links (OSRS Wiki, Wiki DPS
  calculator, DPS calculator team on GitHub).

## Done in v0.2.8
- Goal / Protecting / "Keep DPS at least" moved into a collapsible "Goal" section (collapsed header shows e.g.
  "Max DPS, Auto prayer"); gap restored under the search bar.

## Done in v0.2.7
- "Auto (best)" prayer label fits; search box background shows on first open; Defence reduction note shortened to
  "(no melee)"; Monster is now a collapsible section (shows the picked monster in its header when collapsed).

## Done 2026-12-20
- **Spell choice:** "Magic (Spell, Mark of Darkness)" section with a Spell dropdown (Auto, or any spell). If the chosen spell can't be used (level, spellbook setting, or e.g. Demonbane on a non-demon), the best spell is used and the "Assumes" line says so.
- **Summary line:** now wraps over two lines inside the panel.
- **Ammo with Bowfa / crystal bow / blowpipe / thrown weapons:** the ammo slot is left empty unless an item helps without being fired.
- **Mark of Darkness:** Demonbane spells get 40% accuracy instead of 20% (doubled with Purging staff) and +25% damage (50% with Purging staff). All demonbane bonuses, weapons included, now scale with the demon's vulnerability (Duke Sucellus 70%, Yama 120%, ...), as in the wiki calculator.
- Build output moved to `%USERPROFILE%\.bis-finder\build`, because OneDrive locks files in the project folder while it syncs.

## Audit against the wiki DPS calculator (2026-12-20, v0.2.0)
Compared every rule in the wiki calculator's source (PlayerVsNPCCalc, BaseCalc, SpellMax, Equipment) with ours. Added:
- Elemental fragments (+2 max hit per element), Amulet of avarice + Forinthry surge vs revenants, Tumeken's shadow x4 in ToA,
  Keris partisan of amascut penalty only outside ToA, Keris partisan of the sun (<25% HP in ToA), Crystal blessing,
  Obligator (passive re-rolls, size bonus, 3-tick Smash), Ogre bows, Holy water, Sanguinesti +8 proc, Twinflame second hit,
  Seeking arrows (min hit 3), Ascension crossbows (halved diamond/onyx procs), Efaritay's aid and vampyre-slaying damage,
  salamander magic (Blaze) max hits, Gadderhammer vs shades, CoX Guardians (pickaxe + Mining).
- Boss rules: P2 Wardens, Verzik P1 limits, Tekton/Olm/Glowing crystal/Ice demon/Slagilith/Zogre reductions, Nightmare totems,
  Fragment of Seren, Tormented Demon (shielded), Hueycoatl tail, Yama's Glyphic Attenuation (prayer bonus), Respiratory system,
  Royal Titan elementals, Eclipse Moon clone, araxytes, always-max / one-hit / guaranteed-accuracy monsters, monsters that use
  Defence against magic, the full immunity lists, Kraken minimum 1.
- Kill time recalculated HP by HP when it depends on HP: Vardorvis (defence drops as he loses HP), ruby bolts, Keris of the sun.

### Phase setting (v0.2.1)
- A "Phase" dropdown appears for bosses with phases, same options as the wiki calculator: Tormented Demon, Araxxor (enraged),
  Hueycoatl (pillar), Royal Titans (melee range), Doom of Mokhaiotl, Abyssal Sire (transition), Yama (tank using magic),
  Maggot King (melee punish), Mad Angel, Bork, Ocellus.

### Still not modelled (niche)
- Special attacks the wiki also lacks or only partly models. Ones it has and we don't: Soulreaper axe, Sunspear, Scorching
  bow (burn only), Purging staff, Tonalztics of Ralos, Crimson kisten, Zorya's tome, Dawnbringer. Lightbearer spec regen.
- BGS damage beyond the monster's Defence draining its other stats (Strength, Attack, Magic, Ranged).
- Magic secateurs vs tanglefoots (Farming level); Dharok's set (needs current HP).
- Spec planner: drained Defence recovering during long kills; spec energy regenerating during the kill; spec weapons
  from another combat style (e.g. a DWH before switching to a bow).
- Also unmodelled in the wiki calculator (noted in Active effects): Blue Moon / Eclipse Moon set effects, recoil damage,
  and the specs it lists as unimplemented (Dragon hasta, Granite maul, Rune claws, Excalibur, ...).
- Damage taken: Dinh's bulwark's Block-style 20% reduction (Block deals no damage); slayer protective gear is assumed
  worn (the data's max hits already are the protected ones, e.g. aberrant spectres 8).

## Earlier ideas still open
- Recoil damage (Ring of recoil / suffering, Echo boots) based on damage taken.
- Optional in-plugin data update (off by default) between releases.
- Sideload a built jar so the plugin runs from the normal Jagex Launcher RuneLite.
- Rename the `best-setup` folder to `bis-finder`.
