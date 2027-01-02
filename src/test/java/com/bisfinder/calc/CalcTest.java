package com.bisfinder.calc;

import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.bisfinder.data.Monster;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

public class CalcTest
{
	private static GameData data;

	@BeforeClass
	public static void load()
	{
		data = new GameData(new Gson());
	}

	private static Gear gear(String name)
	{
		return gear(name, null);
	}

	private static Gear gear(String name, String version)
	{
		Equip found = null;
		for (int id = 0; id < 40000 && found == null; id++)
		{
			Equip e = data.item(id);
			if (e != null && e.id == id && e.n.equals(name) && (version == null || version.equals(e.v)))
			{
				found = e;
			}
		}
		assertNotNull("item " + name, found);
		return new Gear(found.id, found.n, data.charged(found));
	}

	private static Monster monster(String name, String version)
	{
		for (Monster m : data.getMonsters())
		{
			// a version may have been merged into an identical variant's entry
			if (m.n.equals(name) && (version == null || version.equals(m.v)
				|| (m.mergedKeys != null && m.mergedKeys.stream().anyMatch(k -> k.endsWith("|" + version)))))
			{
				return m;
			}
		}
		throw new AssertionError("monster " + name);
	}

	private static PlayerSetup maxed(boolean prayers)
	{
		PlayerSetup p = new PlayerSetup();
		p.attack = p.strength = p.ranged = p.magic = p.baseMagic = 99;
		if (prayers)
		{
			p.meleeAccuracyPct = 120;
			p.meleeStrengthPct = 123;
			p.rangedAccuracyPct = 120;
			p.rangedStrengthPct = 123;
			p.magicAccuracyPct = 125;
			p.magicDamagePrayer = 40;
		}
		return p;
	}

	private static CombatStyle style(Gear weapon, String name)
	{
		for (CombatStyle s : CombatStyle.forCategory(weapon.stats.category()))
		{
			if (s.name.equals(name))
			{
				return s;
			}
		}
		throw new AssertionError("style " + name);
	}

	@Test
	public void unarmedMaxHit()
	{
		Loadout l = new Loadout();
		l.style = CombatStyle.forCategory("Unarmed").get(1); // Kick, aggressive
		DpsCalc.Eval e = DpsCalc.evaluate(l, maxed(false), new Target(monster("General Graardor", null), null), false, false);
		// (99 + 3 + 8) * 64 + 320) / 640 = 11
		assertEquals(11, e.maxHit);
	}

	@Test
	public void bowfaCrystalSlayerHelmMatchesInGameTest()
	{
		// From the wiki calculator's source: tested in-game, max hit 36
		Loadout l = new Loadout();
		Gear bow = gear("Bow of Faerdhinen", "Charged");
		l.set(Slots.WEAPON, bow);
		l.set(Slots.HEAD, gear("Slayer helmet (i)", ""));
		l.set(Slots.BODY, gear("Crystal body", "Active"));
		l.set(Slots.LEGS, gear("Crystal legs", "Active"));
		l.style = style(bow, "Accurate");
		PlayerSetup p = maxed(false);
		p.onSlayerTask = true;
		Monster m = monster("Araxxor", null);
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, new Target(m, null), false, true);
		assertEquals(36, e.maxHit);
	}

	/** Totals from the wiki DPS calculator screenshot (Araxxor, whip loadout, on task, no boosts/prayers). */
	@Test
	public void matchesWikiCalculatorAraxxorWhip()
	{
		Equip whip = new Equip();
		whip.id = -1;
		whip.n = whip.cn = "Abyssal whip";
		whip.v = "";
		whip.s = "weapon";
		whip.c = "Whip";
		whip.sp = 4;
		whip.o = new int[]{55, 144, 53, -58, 6};
		whip.b = new int[]{137, 0, 0, 4};
		Gear w = new Gear(-1, "Whole loadout", whip);
		Loadout l = new Loadout();
		l.set(Slots.WEAPON, w);
		l.set(Slots.HEAD, gear("Slayer helmet (i)", ""));
		l.style = style(w, "Flick");
		PlayerSetup p = maxed(false);
		p.onSlayerTask = true;
		Target t = new Target(monster("Araxxor", null), null);
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, true);
		assertEquals(39, e.maxHit);
		assertEquals(0.6250, e.accuracy, 0.00005);
		assertEquals(5.085, e.dps, 0.0005);
		// wiki "Avg. TTK" 203.1s
		assertEquals(203.1, DpsCalc.timeToKill(e, t.hp), 0.1);
	}

	@Test
	public void pvpOnlyGearIsLeftOut()
	{
		for (String n : new String[]{"Dark bow (bh)", "Barrelchest anchor (bh)", "Vesta's longsword (bh)", "Corrupted zuriel's hood (bh)",
			"Vesta's blighted longsword", "Statius's warhammer (Deadman Mode)", "Starter sword"})
		{
			assertTrue(n, gear(n).stats.pvpOnly());
		}
		for (String n : new String[]{"Dark bow", "Barrelchest anchor", "Voidwaker (Deadman)", "Dark bow (Deadman)", "Void knight top (or)",
			"Craw's bow", "Corrupted halberd (basic)"})
		{
			assertTrue(n, !gear(n).stats.pvpOnly());
		}
		// a new (bh) item isn't taken for its normal version
		assertEquals(null, data.byName("Abyssal whip (bh)"));
	}

	@Test
	public void ornamentedItemsCountAsTheirBase()
	{
		assertEquals(gear("Dark bow").name(), gear("Dark bow (Deadman)").name());
		assertEquals(gear("Toxic Staff of the Dead").name(), gear("Toxic staff (Deadman)").name());
		for (String n : new String[]{"Void melee helm", "Void ranger helm", "Void mage helm", "Void knight top", "Void knight robe",
			"Elite void top", "Elite void robe", "Void knight gloves"})
		{
			assertEquals(n, gear(n + " (or)").name());
		}
	}

	@Test
	public void raidScaling()
	{
		Monster akkha = monster("Akkha", null);
		Target.Raid raid = new Target.Raid();
		raid.toaInvocation = 300;
		Target t = new Target(akkha, null, raid);
		assertEquals(300, t.toaInvocation);
		assertTrue("ToA hp scales with invocation", t.hp > akkha.hp);

		Monster tekton = null;
		for (Monster m : data.getMonsters())
		{
			if (m.n.equals("Tekton") && m.has("xerician"))
			{
				tekton = m;
				break;
			}
		}
		assertNotNull(tekton);
		Target.Raid solo = new Target.Raid();
		Target.Raid team = new Target.Raid();
		team.partySize = 5;
		assertTrue("CoX defence scales with party size",
			new Target(tekton, null, team).defence > new Target(tekton, null, solo).defence);
	}

	@Test
	public void nylocasBossesScaleWithPartySize()
	{
		// the calculator's ToB lists leave these ids out; the data script adds them (EXTRA_RAID_TAGS)
		Target.Raid trio = new Target.Raid();
		trio.partySize = 3;
		Target.Raid five = new Target.Raid();
		five.partySize = 5;
		Target.Raid solo = new Target.Raid();
		Monster vasilias = monster("Nylocas Vasilias", "Normal");
		assertEquals(1875, new Target(vasilias, null, trio).hp);
		assertEquals(2500, new Target(vasilias, null, five).hp);
		// Entry mode: its own scaling (10/40 of full health solo)
		assertEquals(360, new Target(monster("Nylocas Vasilias", "Entry"), null, solo).hp);
		// Hard mode's Prinkipas, melee form, like its magic and ranged forms
		assertEquals(300, new Target(monster("Nylocas Prinkipas", "Melee"), null, trio).hp);
		assertEquals(300, new Target(monster("Nylocas Prinkipas", "Magic"), null, trio).hp);
	}

	/** A copy of a monster, to change one stat and compare. */
	private static Monster copy(Monster m)
	{
		Gson gson = new Gson();
		return gson.fromJson(gson.toJson(m), Monster.class);
	}

	/** A loadout of these items attacking in this style. */
	private static Loadout wear(String style, String... items)
	{
		Loadout l = new Loadout();
		for (String n : items)
		{
			Gear g = gear(n);
			l.set(g.slot, g);
		}
		l.style = style(l.weapon(), style);
		return l;
	}

	@Test
	public void negativeFlatArmourAddsDamage()
	{
		PlayerSetup p = maxed(true);
		Loadout whip = wear("Lash", "Abyssal whip");
		for (String[] m : new String[][]{{"Sulphur Nagua", "4"}, {"Gargoyle", "2"}, {"Blue Moon", "5"}})
		{
			int bonus = Integer.parseInt(m[1]);
			Monster real = monster(m[0], null);
			Monster flat = copy(real);
			flat.fa = 0;
			DpsCalc.Eval with = DpsCalc.evaluate(whip, p, new Target(real, null), false, true);
			DpsCalc.Eval without = DpsCalc.evaluate(whip, p, new Target(flat, null), false, true);
			assertEquals(m[0], without.maxHit + bonus, with.maxHit);
			// every hit that lands does that much more
			assertEquals(m[0], without.expected + bonus * without.accuracy, with.expected, 1e-9);
			assertTrue(with.notes.toString(), with.notes.stream().anyMatch(n -> n.startsWith("Weak armour: +" + bonus)));
		}
		// magic isn't affected
		assertEquals(0, cast("Kodai wand", Spell.FIRE_SURGE, p, "Gargoyle", null).notes.stream()
			.filter(n -> n.contains("armour")).count());
	}

	@Test
	public void fangRollsBothWaysInToa()
	{
		PlayerSetup p = maxed(false);
		Loadout l = wear("Stab", "Osmumten's fang");
		Monster akkha = monster("Akkha", null);
		long atk = (long) (p.attack + 8 + 3) * (l.weapon().stats.stab() + 64);
		long def = (long) (akkha.def + 9) * (akkha.d[0] + 64);
		double once = DpsCalc.normalAccuracy(atk, def);
		assertEquals(1 - (1 - once) * (1 - once), DpsCalc.evaluate(l, p, new Target(akkha, null), false, true).accuracy, 1e-9);
		Monster outside = copy(akkha);
		outside.rt = null;
		assertEquals(DpsCalc.fangAccuracy(atk, def), DpsCalc.evaluate(l, p, new Target(outside, null), false, true).accuracy, 1e-9);
	}

	@Test
	public void defenceFloorsStopDrainsWithoutRaisingDefence()
	{
		Target.Reductions specs = new Target.Reductions();
		specs.dwh = 2;
		specs.bgsDamage = 60;
		// Vardorvis can't be drained, but his Defence still falls with his health
		Monster vardorvis = monster("Vardorvis", "Post-quest");
		assertEquals(215, new Target(vardorvis, specs).defence);
		assertEquals(155, new Target(vardorvis, specs).atHp(100).defence);
		// Wardens: 100 Defence in phase 2 stays 100 (the floor of 120 is for the last phase)
		assertEquals(100, new Target(monster("Tumeken's Warden", "Active"), new Target.Reductions()).defence);
		assertTrue(new Target(monster("Tumeken's Warden", "Active"), specs).defence < 100);
		assertEquals(120, new Target(monster("Tumeken's Warden", "Damaged"), specs).defence);
		assertEquals(60, new Target(monster("Obelisk (Tombs of Amascut)", null), specs).defence);
		assertEquals(102, new Target(monster("Xarth", null), specs).defence);
		assertEquals(150, new Target(monster("Ocellus", "Phase 3"), specs).defence);
	}

	@Test
	public void rubyBoltsIgnoreCorpsHalving()
	{
		PlayerSetup p = maxed(true);
		Loadout l = wear("Rapid", "Rune crossbow", "Ruby bolts (e)");
		Monster corp = monster("Corporeal Beast", null);
		DpsCalc.Eval ruby = DpsCalc.evaluate(l, p, new Target(corp, null), false, true);
		// the bolts' effect still does its full 100
		assertEquals(100, ruby.maxHit);
		// the Gemstone Crab's cap is 60
		assertEquals(60, DpsCalc.evaluate(l, p, new Target(monster("Gemstone Crab", null), null), false, true).damagePmf.length - 1);
	}

	@Test
	public void freezingSpellsUseThePlayersOwnRoll()
	{
		PlayerSetup p = maxed(false);
		Monster maiden = monster("Nylocas Matomenos", "Normal Mode Maiden");
		Loadout l = wear("Spell", "Kodai wand");
		l.spell = Spell.ICE_BARRAGE;
		double atk = (p.magic + 9) * (l.weapon().stats.magic() + 64);
		double level = p.baseMagic + 9;
		assertEquals((atk - level * 64 + 1) / (level * 140),
			DpsCalc.evaluate(l, p, new Target(maiden, null), false, true).accuracy, 1e-9);
	}

	@Test
	public void standardSpellBonusNamesTheStaffWorn()
	{
		for (String staff : new String[]{"Twinflame staff", "Mystic smoke staff", "Smoke battlestaff"})
		{
			List<String> notes = cast(staff, Spell.FIRE_WAVE, maxed(false), "General Graardor", null).notes;
			assertTrue(notes.toString(), notes.contains(staff + ": +10% accuracy and damage (standard spells)"));
		}
	}

	@Test
	public void ibansStaffCastsIbanBlast()
	{
		PlayerSetup p = maxed(false);
		p.baseMagic = p.magic = 60;
		List<Gear> kit = new ArrayList<>();
		kit.add(gear("Iban's staff (u)"));
		kit.add(gear("Staff of fire"));
		// (without his earth weakness, which would make Earth Blast the better spell)
		Monster graardor = copy(monster("General Graardor", null));
		graardor.we = null;
		Optimizer.Result r = new Optimizer(kit, p, new Target(graardor, null)).best(Optimizer.Group.MAGIC);
		assertEquals("Iban's staff (u)", r.loadout.weapon().name());
		assertEquals(Spell.IBAN_BLAST, r.loadout.spell);
		assertEquals(25, r.eval.maxHit);
		assertEquals(0, cast("Staff of fire", Spell.IBAN_BLAST, p, "General Graardor", null).dps, 0);
	}

	@Test
	public void specWeaponsThatCantOrCouldntBeUsed()
	{
		PlayerSetup p = maxed(true);
		Target graardor = new Target(monster("General Graardor", null), new Target.Reductions());
		// Nightmare staff specs are built-in spells: offered even though the staff only autocasts
		Map<String, Optimizer.SpecOption> magic = specsOf(p, graardor, Optimizer.Group.MAGIC, "Kodai wand",
			"Volatile Nightmare staff", "Eldritch Nightmare staff", "Accursed sceptre (a)", "Eye of Ayak");
		assertTrue(magic.keySet().toString(), magic.keySet().containsAll(Arrays.asList("Volatile Nightmare staff",
			"Eldritch Nightmare staff", "Accursed sceptre (a)", "Eye of Ayak")));
		assertEquals(58 + 58 * (gear("Volatile Nightmare staff").stats.magicDmg() + p.magicDamagePrayer) / 1000, magic.get("Volatile Nightmare staff").eval.maxHit);
		assertEquals(5, magic.get("Eye of Ayak").eval.speed, 1e-9);
		// a blowpipe with no darts can't spec
		assertTrue(!specsOf(p, graardor, Optimizer.Group.RANGED, "Toxic blowpipe", "Rune crossbow", "Runite bolts").containsKey("Toxic blowpipe"));
		assertTrue(specsOf(p, graardor, Optimizer.Group.RANGED, "Toxic blowpipe", "Dragon dart", "Rune crossbow", "Runite bolts").containsKey("Toxic blowpipe"));
		// the macuahuitl's special attack belongs to the full Blood Moon set
		assertTrue(!specsOf(p, graardor, Optimizer.Group.MELEE, "Dual macuahuitl", "Abyssal whip").containsKey("Dual macuahuitl"));
	}

	/** The spec weapons a kit offers for one style, by name. */
	private static Map<String, Optimizer.SpecOption> specsOf(PlayerSetup p, Target t, Optimizer.Group group, String... items)
	{
		List<Gear> kit = new ArrayList<>();
		for (String n : items)
		{
			kit.add(gear(n));
		}
		Map<String, Optimizer.SpecOption> out = new HashMap<>();
		new Optimizer(kit, p, t).best(group).specs.forEach(o -> out.put(o.weapon.name(), o));
		return out;
	}

	@Test
	public void setupListsAmmoAndDartsToBring()
	{
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("Kree'arra", null), new Target.Reductions());
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Twisted bow", "Dragon arrow", "Zaryte crossbow", "Ruby dragon bolts (e)", "Runite bolts",
			"Toxic blowpipe", "Dragon dart", "Abyssal whip", "Rune arrow", "Scorching bow"})
		{
			kit.add(gear(n));
		}
		Optimizer opt = new Optimizer(kit, p, t);
		opt.lock(Slots.WEAPON, kit.get(0));
		Optimizer.Result r = opt.best(Optimizer.Group.RANGED);
		assertTrue(uses(r.specPlan.best, "Zaryte crossbow"));
		List<String> items = new ArrayList<>();
		r.carried().forEach(g -> items.add(g.name()));
		// the spec's bolts come along, and they're the enchanted ones its special attack needs
		assertTrue(items.toString(), items.contains("Zaryte crossbow") && items.contains("Ruby dragon bolts (e)"));
		assertTrue(items.toString(), !items.contains("Dragon arrow") && !items.contains("Runite bolts"));

		// a blowpipe switch brings its darts
		Target graardor = new Target(monster("General Graardor", null), new Target.Reductions());
		Optimizer blowpipe = new Optimizer(Arrays.asList(gear("Abyssal whip"), gear("Toxic blowpipe"), gear("Dragon dart")), p, graardor);
		blowpipe.setWeaponSwitch(Optimizer.Group.RANGED);
		Optimizer.Result m = blowpipe.best(Optimizer.Group.MELEE);
		assertEquals("Toxic blowpipe", m.weaponSwitch.weapon.name());
		assertEquals("Dragon dart", m.weaponSwitch.dart.name());
		assertTrue(m.carried().stream().anyMatch(g -> g.name().equals("Dragon dart")));

		// "Wear it on every style" ammo stays on: the switch is a bow that fires it, not the stronger crossbow
		Optimizer fixed = new Optimizer(kit, p, graardor);
		Gear runeArrow = kit.get(8);
		fixed.lock(Slots.AMMO, runeArrow);
		fixed.setAmmoEverywhere(true);
		fixed.setWeaponSwitch(Optimizer.Group.RANGED);
		Optimizer.Result f = fixed.best(Optimizer.Group.MELEE);
		assertEquals(runeArrow, f.loadout.get(Slots.AMMO));
		assertTrue(f.weaponSwitch.ammo == null || f.weaponSwitch.ammo == runeArrow);
	}

	@Test
	public void burnsSkipImmuneMonsters()
	{
		DpsCalc.Eval e = DpsCalc.evaluate(wear("Slash", "Burning claws"), maxed(true),
			new Target(monster("General Graardor", null), null), true, true);
		assertTrue(DpsCalc.specBurn("Burning claws", e, new Target(monster("General Graardor", null), null)) > 0);
		assertEquals(0, DpsCalc.specBurn("Burning claws", e, new Target(monster("Cerberus", null), null)), 0);
		assertEquals(0, DpsCalc.specBurn("Burning claws", e, new Target(monster("Tekton", null), null)), 0);
	}

	@Test
	public void lockedProselyteKeepsRestOptimized()
	{
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Amulet of torture", "Neitiznot faceguard", "Fire cape",
			"Bandos chestplate", "Bandos tassets", "Ferocious gloves", "Primordial boots", "Berserker ring (i)",
			"Avernic defender", "Proselyte hauberk", "Proselyte cuisse"})
		{
			owned.add(gear(n));
		}
		Gear hauberk = owned.get(10);
		Gear cuisse = owned.get(11);
		Optimizer opt = new Optimizer(owned, maxed(true), new Target(monster("General Graardor", null), null));
		opt.lock(Slots.BODY, hauberk);
		opt.lock(Slots.LEGS, cuisse);
		Optimizer.Result r = opt.best(Optimizer.Group.MELEE);
		assertEquals("Proselyte hauberk", r.loadout.get(Slots.BODY).name());
		assertEquals("Proselyte cuisse", r.loadout.get(Slots.LEGS).name());
		assertEquals("Abyssal whip", r.loadout.weapon().name());
		assertEquals("Amulet of torture", r.loadout.get(Slots.NECK).name());
		assertEquals("Primordial boots", r.loadout.get(Slots.FEET).name());
	}

	/** Quest bosses that only some attacks can hurt, and the same fights in the Nightmare Zone where anything can (OSRS Wiki). */
	@Test
	public void onlyTheRightAttacksHurtSomeQuestBosses()
	{
		List<Gear> owned = kit("Abyssal whip", "Dragon crossbow", "Diamond bolts (e)", "Kodai wand", "Sanguinesti staff", "Occult necklace",
			"Amulet of fury", "Elemental amulet", "Chaos gauntlets");
		for (Object[] x : new Object[][]{{"Salarin the twisted", null, false, false, " Strike"}, {"Slug Prince", null, true, false, null},
			{"Kamil", null, true, true, "Fire "}, {"Penance Queen", null, false, false, null}, {"Maggot King", "Far", false, true, ""},
			{"Kamil (Nightmare Zone)", "Hard Mode", true, true, ""}})
		{
			String name = (String) x[0];
			Target t = new Target(monster(name, (String) x[1]), null);
			Map<Optimizer.Group, Optimizer.Result> r = new HashMap<>();
			for (Optimizer.Group g : Optimizer.Group.values())
			{
				r.put(g, new Optimizer(owned, maxed(true), t).best(g));
			}
			assertEquals(name + " melee", x[2], works(r.get(Optimizer.Group.MELEE)));
			assertEquals(name + " ranged", x[3], works(r.get(Optimizer.Group.RANGED)));
			assertEquals(name + " magic", x[4] != null, works(r.get(Optimizer.Group.MAGIC)));
			if (x[4] != null && !((String) x[4]).isEmpty())
			{
				assertTrue(name, r.get(Optimizer.Group.MAGIC).loadout.spell.displayName.contains((String) x[4]));
			}
			if (name.equals("Salarin the twisted"))
			{
				// every Strike that lands does what a Fire Bolt's max hit is at 99 Magic (12), plus 2 from the amulet
				DpsCalc.Eval e = r.get(Optimizer.Group.MAGIC).eval;
				assertEquals(14, e.maxHit);
				assertEquals(e.accuracy * 14 / 3, e.dps, 1e-9);
			}
		}
		// a spell picked by hand that can't hurt him isn't used
		PlayerSetup p = maxed(true);
		p.spell = Spell.ICE_BARRAGE;
		assertFalse(new Optimizer(owned, p, new Target(monster("Kamil", null), null)).forcedSpellUsable());
	}

	/** Monsters that only some attacks hurt, from their OSRS Wiki pages: which weapons of a well-stocked bank do anything. */
	@Test
	public void onlyTheAttacksOnTheWikiHurt()
	{
		String[][] attacks = {{"stab", "Ghrazi rapier"}, {"slash", "Abyssal whip"}, {"crush", "Abyssal bludgeon"}, {"halberd", "Dragon halberd"},
			{"bow", "Magic shortbow", "Amethyst arrow"}, {"ice-arrows", "Magic shortbow", "Ice arrows"}, {"crossbow", "Rune crossbow", "Runite bolts"},
			{"ogre-bow", "Comp ogre bow", "Rune brutal"}, {"trident", "Trident of the Swamp"}, {"wind", "Kodai wand"}, {"water", "Kodai wand"},
			{"earth", "Kodai wand"}, {"fire", "Kodai wand"}, {"ice", "Kodai wand"}, {"claws", "Guthix staff"}};
		Map<String, Spell> spells = new HashMap<>();
		spells.put("wind", Spell.WIND_SURGE);
		spells.put("water", Spell.WATER_SURGE);
		spells.put("earth", Spell.EARTH_SURGE);
		spells.put("fire", Spell.FIRE_SURGE);
		spells.put("ice", Spell.ICE_BARRAGE);
		spells.put("claws", Spell.CLAWS_OF_GUTHIX);
		String melee = "stab slash crush halberd";
		String ranged = "bow ice-arrows crossbow ogre-bow";
		String magic = "trident wind water earth fire ice claws";
		for (String[] x : new String[][]{
			{"Derwen", null, "claws"}, {"Animated Rune Armour", null, melee}, {"Mother", null, melee + " " + ranged},
			{"Nylocas Toxobolos", "Small", ranged}, {"Nylocas Hagios", "Big", magic}, {"Nylocas Prinkipas", "Melee", melee},
			{"Mummy (Ancient Pyramid sarcophagus)", "Level 96", "fire"}, {"Black golem", null, "crush"}, {"White golem", null, "stab"},
			{"Chompy bird", null, "ogre-bow"}, {"H.A.M. Archer", null, ranged + " " + magic}, {"Skeleton Champion", null, ranged},
			{"Jogre Champion", null, melee + " " + magic}, {"Leon d'Cour", null, melee + " " + ranged + " trident"}, {"Sir Lancelot", null, melee},
			{"Fareed", null, melee + " " + ranged + " water"}, {"Fire Warrior of Lesarkus", null, "ice-arrows"},
			{"Judge of Yama", null, melee + " " + magic}, {"Air wizard", null, melee + " " + ranged + " trident water earth fire ice claws"},
			{"Tumeken's Warden", "Active", ranged}, {"Elidinis' Warden", "Active", magic}, {"Vulture", "Flying", ranged + " " + magic},
			{"Respiratory system", null, "halberd " + ranged + " " + magic}, {"Cave kraken", null, ranged + " " + magic}, {"Kolodion", "Demon", magic},
			{"Surok Magis", null, "wind water earth fire ice claws"}, {"Ennius Tullus", null, melee}, {"Lobstrosity", null, magic},
			{"Gelatinnoth Mother", null, melee + " " + ranged + " wind water earth fire"}, {"Koschei the deathless", null, ""},
			{"Ogre shaman", null, ""}, {"Zalcano", "Weakened", ""}, {"Angry bear", "Level 40", ""}, {"Angry bear", "Level 47", melee + " " + ranged + " " + magic}})
		{
			Target t = new Target(monster(x[0], x[1]), null);
			for (String[] a : attacks)
			{
				Loadout l = new Loadout();
				kit(Arrays.copyOfRange(a, 1, a.length)).forEach(g -> l.set(g.slot, g));
				Spell spell = spells.get(a[0]);
				String type = a[0].equals("halberd") ? "slash" : melee.contains(a[0]) ? a[0] : null;
				l.style = CombatStyle.forCategory(l.weapon().stats.category()).stream().filter(s -> (spell != null) == s.isAutocast()
					&& (type == null || s.type.name().equalsIgnoreCase(type))).findFirst().get();
				l.spell = spell;
				assertEquals(x[0] + ": " + a[0], Arrays.asList(x[2].split(" ")).contains(a[0]), DpsCalc.evaluate(l, maxed(true), t, false, false).dps > 0);
			}
		}
		// weapons made for the job
		for (String[] x : new String[][]{{"Angry goblin", "Level 45", "Anger battleaxe"}, {"Lobstrosity", null, "Brine sabre"}})
		{
			assertTrue(x[2], works(new Optimizer(kit(x[2]), maxed(true), new Target(monster(x[0], x[1]), null)).best(Optimizer.Group.MELEE)));
		}
		Equip spear = data.item(3176);
		Target shaikahan = new Target(monster("The Shaikahan", null), null);
		assertTrue(works(new Optimizer(Arrays.asList(new Gear(3176, "Dragon spear(kp)", spear)), maxed(true), shaikahan).best(Optimizer.Group.MELEE)));
		assertFalse(works(new Optimizer(kit("Dragon spear"), maxed(true), shaikahan).best(Optimizer.Group.MELEE)));
		// Broodoo victims take 3 at most
		assertEquals(3, new Optimizer(kit("Abyssal bludgeon"), maxed(true), new Target(monster("Broodoo victim", "White"), null)).best(Optimizer.Group.MELEE).eval.maxHit);
	}

	/** Rules of the fight: only a weapon, no prayers, no special attacks (OSRS Wiki: Champions' Challenge, Knight Waves Training Ground). */
	@Test
	public void fightsWithRulesOfTheirOwn()
	{
		List<Gear> owned = kit("Abyssal whip", "Dragon dagger", "Amulet of torture", "Bandos chestplate", "Dragon crossbow", "Diamond bolts (e)", "Kodai wand",
			"Trident of the Swamp", "Occult necklace");
		Target ghoul = new Target(monster("Ghoul Champion", null), null);
		for (Optimizer.Group g : new Optimizer.Group[]{Optimizer.Group.MELEE, Optimizer.Group.MAGIC})
		{
			Loadout l = new Optimizer(owned, maxed(true), ghoul).best(g).loadout;
			for (int slot : Slots.NON_WEAPON)
			{
				assertNull(l.toString(), l.get(slot));
			}
			assertNull("no runes for spells", l.spell);
		}
		assertFalse("no ammo to fire", works(new Optimizer(owned, maxed(true), ghoul).best(Optimizer.Group.RANGED)));
		Target knight = new Target(monster("Sir Gawain", null), null);
		assertEquals(new Optimizer(owned, maxed(false), knight).best(Optimizer.Group.MELEE).eval.dps,
			new Optimizer(owned, maxed(true), knight).best(Optimizer.Group.MELEE).eval.dps, 1e-9);
		assertNull(new Optimizer(owned, maxed(true), new Target(monster("Imp Champion", null), null)).best(Optimizer.Group.MELEE).specPlan);
		assertNotNull(new Optimizer(owned, maxed(true), new Target(monster("Giant Champion", null), null)).best(Optimizer.Group.MELEE).specPlan);
		// ice gloves keep your weapon in your hands next to Fareed and Flambeed; from a distance you don't need them
		owned.addAll(kit("Ice gloves", "Ferocious gloves", "Tormented bracelet"));
		Target flambeed = new Target(monster("Flambeed", null), null);
		assertEquals("Ice gloves", new Optimizer(owned, maxed(true), flambeed).best(Optimizer.Group.MELEE).loadout.get(Slots.HANDS).name());
		assertEquals("Tormented bracelet", new Optimizer(owned, maxed(true), flambeed).best(Optimizer.Group.MAGIC).loadout.get(Slots.HANDS).name());
	}

	private static boolean works(Optimizer.Result r)
	{
		return r != null && r.eval.dps > 0;
	}

	/** Recipe for Disaster, Dream Mentor and Bouncer's ghost: neither prayers that add damage nor ones that block it (OSRS Wiki). */
	@Test
	public void prayersDoNothingInTheFightsThatBanThem()
	{
		List<Gear> owned = kit("Abyssal whip", "Amulet of torture", "Bandos chestplate", "Dragon crossbow", "Diamond bolts (e)", "Kodai wand");
		for (String name : new String[]{"Agrith-Na-Na", "Flambeed", "Karamel", "Dessourt", "Gelatinnoth Mother", "Culinaromancer", "The Inadequacy",
			"The Everlasting", "The Untouchable", "The Illusive", "Bouncer (ghost)"})
		{
			Target t = new Target(monster(name, null), null);
			for (Optimizer.Group g : Optimizer.Group.values())
			{
				Optimizer.Result with = new Optimizer(owned, maxed(true), t).best(g);
				Optimizer.Result without = new Optimizer(owned, maxed(false), t).best(g);
				assertEquals(name, without.eval.dps, with.eval.dps, 1e-9);
				assertEquals(name, DefenceCalc.Protect.NONE, with.incoming.prayer);
				assertTrue(name, with.incoming.notes.contains("No prayers work in this fight"));
			}
		}
		Target dream = new Target(monster("The Everlasting (Nightmare Zone)", "Hard Mode"), null);
		assertEquals(DefenceCalc.Protect.MELEE, new Optimizer(owned, maxed(true), dream).best(Optimizer.Group.MELEE).incoming.prayer);
	}

	@Test
	public void incomingDamageMatchesHandCalculation()
	{
		// Unarmed, no gear, 99 defence, no prayer vs General Graardor (crush 60 max, ranged 15-35, 6-tick).
		Loadout l = new Loadout();
		l.style = CombatStyle.forCategory("Unarmed").get(0); // Punch, accurate: no defence stance bonus
		PlayerSetup p = maxed(false);
		Target t = new Target(monster("General Graardor", null), null);
		// melee: atk roll (9+280)*(120+64)=53176 vs def roll (8+99)*64=6848 -> acc 0.93559, avg 30
		// ranged: (9+350)*(100+64)=58876 vs 6848 -> acc 0.94183, avg 25
		// he uses melee 2/3 of the time and ranged 1/3 (OSRS Wiki, from Mod Ash)
		double melee = (1 - 6850.0 / (2 * 53177)) * 30 / 3.6;
		double ranged = (1 - 6850.0 / (2 * 58877)) * 25 / 3.6;
		// his bodyguards fight on all kill, every 5 ticks: melee 15, magic 15 (against 0.7 x 99 Magic + 0.3 x 99 Defence), ranged 21
		double strongstack = guard("Sergeant Strongstack", 15, 107 * 64);
		double steelwill = guard("Sergeant Steelwill", 15, (8 + 99 * 7 / 10 + 99 * 3 / 10) * 64);
		double grimspike = guard("Sergeant Grimspike", 21, 107 * 64);
		DefenceCalc.Incoming none = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.NONE, false);
		assertEquals((2 * melee + ranged) / 3 + strongstack + steelwill + grimspike, none.dps, 1e-6);
		assertEquals(none.dps, none.least, 0);
		DefenceCalc.Incoming pray = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.MELEE, false);
		assertEquals(ranged / 3 + steelwill + grimspike, pray.dps, 1e-6);
		DefenceCalc.Incoming auto = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, false);
		assertEquals(DefenceCalc.Protect.MELEE, auto.prayer);
	}

	/** What a bodyguard with one attack does every 5 ticks to a player with this defence roll. */
	private static double guard(String name, int max, int defenceRoll)
	{
		Monster m = monster(name, null);
		assertEquals(name, max, m.ak.get(0).m);
		String style = m.ak.get(0).r;
		int skill = style.equals("melee") ? m.atk : style.equals("ranged") ? m.rng : m.mag;
		int roll = (9 + skill) * (m.ob[style.equals("melee") ? 0 : style.equals("ranged") ? 1 : 2] + 64);
		return DpsCalc.normalAccuracy(roll, defenceRoll) * max / 2 / 3;
	}

	/** Damage taken where the wiki gives the numbers, worked out by hand for a player with no gear, 99 Defence and 99 Magic. */
	@Test
	public void bossDamageFollowsTheWiki()
	{
		PlayerSetup p = maxed(false);
		p.magic = 99;
		Loadout close = new Loadout();
		close.style = CombatStyle.forCategory("Unarmed").get(0);
		int roll = 107 * 64;
		// Kraken 28 and four tentacles 2, every 4 ticks: ranged accuracy against magic defence, whatever you pray
		Target kraken = new Target(monster("Kraken", "Kraken"), null);
		double big = DpsCalc.normalAccuracy(10 * 64, roll - 64) * 14 / 2.4;
		DefenceCalc.Incoming in = DefenceCalc.evaluate(close, p, kraken, DefenceCalc.Protect.AUTO, true);
		Monster tentacle = kraken.base.minions.get(0).monster;
		double small = 4 * DpsCalc.normalAccuracy((9 + tentacle.rng) * (tentacle.ob[1] + 64), roll - 64) / 2.4;
		assertEquals(big + small, in.dps, 1e-9);
		assertEquals(in.dps, DefenceCalc.evaluate(close, p, kraken, DefenceCalc.Protect.MAGIC, true).dps, 1e-9);
		// the Moons: 4, 8 and 20, and a miss ends it. Slash, +100 accuracy, every 6 ticks, and prayer does nothing
		double acc = DpsCalc.normalAccuracy((9 + 258) * 164, roll);
		for (String moon : new String[]{"Blood Moon", "Blue Moon", "Eclipse Moon"})
		{
			DefenceCalc.Incoming m = DefenceCalc.evaluate(close, p, new Target(monster(moon, moon.startsWith("Ecl") ? "Regular" : null), null),
				DefenceCalc.Protect.AUTO, true);
			assertEquals(moon, (acc * 2 + acc * acc * 4 + acc * acc * acc * 10) / 3.6, m.dps, 1e-9);
		}
		// King Black Dragon, every 4 ticks: melee a third of the time up close, a special breath another third (half from range)
		Target kbd = new Target(monster("King Black Dragon", null), null);
		assertEquals(5 / 3.0 / 2.4, DefenceCalc.evaluate(wear("Lash", "Abyssal whip", "Anti-dragon shield"), p, kbd, DefenceCalc.Protect.MELEE, false).dps, 1e-9);
		Loadout bow = wear("Rapid", "Magic shortbow (i)", "Amethyst arrow");
		assertEquals(7.5 / 2 / 2.4, DefenceCalc.evaluate(bow, p, kbd, DefenceCalc.Protect.AUTO, false).dps, 1e-9);
		assertEquals(25.0 / 2 / 2.4, DefenceCalc.evaluate(bow, p, kbd, DefenceCalc.Protect.NONE, false).dps, 1e-9);
		// K'ril's smash: 1 in 9 of his melee hits (two thirds of them all) while you pray against melee, 35-49 every 6 ticks
		Target kril = new Target(monster("K'ril Tsutsaroth", null), null);
		kril.base.minions.forEach(x -> assertEquals(1, x.present, 0));
		double magic = DpsCalc.normalAccuracy((9 + kril.base.mag) * (kril.base.ob[2] + 64), roll - 64) * 20 / 3;
		double guards = guard("Zakl'n Gritch", 21, roll) + guard("Balfrug Kreeyath", 16, roll - 64);
		assertEquals((magic + 42 * 2.0 / 27) / 3.6 + guards, DefenceCalc.evaluate(close, p, kril, DefenceCalc.Protect.MELEE, false).dps, 1e-9);
		// the Maiden always hits for about 36.5, half with prayer, every 10 ticks
		Target maiden = new Target(monster("The Maiden of Sugadinti", "Normal"), null);
		assertEquals(36.5 / 2 / 6, DefenceCalc.evaluate(close, p, maiden, DefenceCalc.Protect.AUTO, false).dps, 1e-9);
		// Duke's icicles: up to 11, or 5 with prayer, every 5 ticks; the slam is dodged
		Target duke = new Target(monster("Duke Sucellus", "Post-quest, Awake"), null);
		assertEquals(2.5 / 3, DefenceCalc.evaluate(close, p, duke, DefenceCalc.Protect.AUTO, false).dps, 1e-9);
	}

	/** Attacks you can dodge aren't counted, and say so. Where the wiki doesn't give the odds, the damage is a range. */
	@Test
	public void dodgedAttacksAndUnknownOdds()
	{
		PlayerSetup p = maxed(true);
		Loadout close = wear("Lash", "Abyssal whip");
		Loadout far = wear("Rapid", "Rune crossbow");
		for (String[] x : new String[][]{{"Vet'ion", "Normal"}, {"Calvar'ion", "Normal"}, {"Kephri", "Shielded"}, {"Pestilent Bloat", "Normal"},
			{"Ice demon", "Normal"}, {"Xarpus", "Normal mode"}, {"TzKal-Zuk", "Normal"}, {"Sol Heredit", null}, {"Verzik Vitur", "Normal mode, Phase 1"},
			{"Verzik Vitur", "Normal mode, Phase 2"}, {"Tekton", "Normal"}, {"The Whisperer", "Post-quest"}, {"Maggot King", "Far"}, {"Maggot King", "Nearby"}, {"Zulrah", "Magma"}})
		{
			Target t = new Target(monster(x[0], x[1]), null);
			for (Loadout l : new Loadout[]{close, far})
			{
				DefenceCalc.Incoming in = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, true);
				assertTrue(x[0], in.modelled);
				assertEquals(x[0], 0, in.dps, 1e-9);
				assertTrue(x[0] + in.notes, in.notes.stream().anyMatch(n -> n.startsWith("You can dodge these")));
			}
		}
		assertEquals("for his hellhounds", DefenceCalc.Protect.MELEE,
			DefenceCalc.evaluate(close, p, new Target(monster("Vet'ion", "Normal"), null), DefenceCalc.Protect.AUTO, true).prayer);
		// prayer stops part of it, the wiki doesn't say how much: from nothing to everything
		for (String[] x : new String[][]{{"Xamphur", null}, {"Robert the Strong", null}, {"Ezekiel", null}})
		{
			Target t = new Target(monster(x[0], x[1]), null);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(far, p, t, DefenceCalc.Protect.AUTO, true);
			assertEquals(x[0], 0, in.least, 0);
			assertEquals(x[0], DefenceCalc.evaluate(far, p, t, DefenceCalc.Protect.NONE, true).dps, in.dps, 1e-9);
			assertTrue(x[0], in.prayer != DefenceCalc.Protect.NONE);
		}
		// Kree'arra: mostly ranged, so at most half of his attacks are the magic one that gets through
		Target kree = new Target(monster("Kree'arra", null), null);
		List<Monster.Minion> guards = kree.base.minions;
		kree.base.minions = null;
		DefenceCalc.Incoming in = DefenceCalc.evaluate(far, p, kree, DefenceCalc.Protect.AUTO, true);
		assertEquals(DefenceCalc.Protect.RANGED, in.prayer);
		assertEquals(0, in.least, 0);
		double ranged = DefenceCalc.evaluate(far, p, kree, DefenceCalc.Protect.NONE, true).dps;
		assertEquals(ranged * 21 / 69 / 2, in.dps, 1e-9);
		kree.base.minions = guards;
		// Vorkath: the wiki's prayers, with and without a dragonfire shield
		Target vorkath = new Target(monster("Vorkath", "Post-quest"), null);
		assertEquals(DefenceCalc.Protect.MAGIC, DefenceCalc.evaluate(close, p, vorkath, DefenceCalc.Protect.AUTO, true).prayer);
		assertEquals(DefenceCalc.Protect.MAGIC, DefenceCalc.evaluate(far, p, vorkath, DefenceCalc.Protect.AUTO, true).prayer);
		assertEquals(DefenceCalc.Protect.RANGED, DefenceCalc.evaluate(wear("Rapid", "Rune crossbow", "Dragonfire ward"), p, vorkath,
			DefenceCalc.Protect.AUTO, true).prayer);
	}

	/** The shellbane gryphon knocks back anyone whose gear weighs under 40 kg (OSRS Wiki). */
	@Test
	public void gryphonWarnsAboutLightGear()
	{
		List<Gear> owned = kit("Abyssal whip", "Rune platebody", "Tortugan shield");
		Target t = new Target(monster("Shellbane gryphon", "Post-quest"), null);
		assertEquals("nothing to say without weights", null, new Optimizer(owned, maxed(true), t).best(Optimizer.Group.MELEE).protectionMissing);
		owned.get(1).weight = 9.979;
		assertTrue(new Optimizer(owned, maxed(true), t).best(Optimizer.Group.MELEE).protectionMissing.contains("10.0 kg"));
		owned.get(1).weight = 40;
		assertEquals(null, new Optimizer(owned, maxed(true), t).best(Optimizer.Group.MELEE).protectionMissing);
		assertFalse(Optimizer.needsWeight(monster("Giant Mole", null)));
	}

	/** A range always says why it's one. */
	@Test
	public void everyRangeIsExplained()
	{
		Loadout[] setups = {wear("Lash", "Abyssal whip"), wear("Rapid", "Rune crossbow")};
		int ranges = 0;
		for (Monster m : data.getMonsters())
		{
			for (Loadout l : m.bo ? setups : new Loadout[0])
			{
				DefenceCalc.Incoming in = DefenceCalc.evaluate(l, maxed(true), new Target(m, null), DefenceCalc.Protect.AUTO, true);
				assertTrue(m.n, in.least >= 0 && in.least <= in.dps + 1e-9);
				if (in.least < in.dps - 1e-9)
				{
					ranges++;
					assertEquals(m.n + in.notes, 1, in.notes.stream().filter(n -> n.contains("this is a range")).count());
				}
			}
		}
		assertTrue("ranges: " + ranges, ranges > 20);
	}

	/** What the wiki's calculator corrected on 2027-01-01. */
	@Test
	public void matchesTheWikiCalculatorsNewYearFixes()
	{
		PlayerSetup p = zeal();
		// Xarth resists magic with his Defence level (170), not his Magic level (350)
		Target xarth = new Target(monster("Xarth", null), null);
		Loadout trident = wear("Accurate", "Trident of the Swamp", "Occult necklace");
		assertEquals(170, xarth.defence);
		// the same attack roll as against a monster that does use its Magic level
		Target khazard = new Target(monster("General Khazard", null), null);
		long roll = (9 + khazard.magicLevel) * (khazard.defBonus[3] + 64);
		long attack = Math.round((roll + 2) / (2 * (1 - DpsCalc.evaluate(trident, p, khazard, false, false).accuracy)) - 1);
		assertTrue(attack > roll);
		assertEquals(DpsCalc.normalAccuracy(attack, (9 + 170) * (xarth.defBonus[3] + 64)), DpsCalc.evaluate(trident, p, xarth, false, false).accuracy, 1e-4);
		// enchanted bolts do nothing extra to a shielded Warden
		Target warden = new Target(monster("Elidinis' Warden", "Core-ejected"), null);
		for (Monster m : data.getMonsters())
		{
			warden = m.id == 11753 || m.id == 11754 ? new Target(m, null) : warden;
		}
		Loadout opal = wear("Rapid", "Rune crossbow", "Opal bolts (e)");
		Loadout ruby = wear("Rapid", "Rune crossbow", "Ruby bolts (e)");
		for (Loadout l : new Loadout[]{opal, ruby})
		{
			DpsCalc.Eval on = DpsCalc.evaluate(l, p, warden, false, true);
			assertTrue(on.notes.toString(), on.notes.stream().noneMatch(n -> n.contains("bolts (e)")));
		}
		// the dark bow's special counts dragon fire and seeking dragon arrows as dragon arrows: at least 8 a hit, 50% more
		Target mole = new Target(monster("Giant Mole", null), null);
		Loadout plain = wear("Rapid", "Dark bow", "Dragon arrow");
		for (String arrow : new String[]{"Dragon fire arrow", "Seeking dragon arrow"})
		{
			Loadout l = wear("Rapid", "Dark bow", arrow);
			DpsCalc.Eval normal = DpsCalc.evaluate(l, p, mole, false, false);
			DpsCalc.Eval spec = DpsCalc.evaluate(l, p, mole, true, false);
			assertEquals(arrow, 2 * Math.min(48, normal.maxHit / 2 * 15 / 10), spec.maxHit);
		}
		assertTrue(DpsCalc.evaluate(plain, p, mole, true, false).maxHit > 0);
		// the Eye of Ayak's special does 30% more than the finished max hit, so magic damage gear is rounded down first
		Loadout ayak = wear("Accurate", "Eye of Ayak", "Occult necklace", "Tormented bracelet", "Magus ring");
		for (int level = 83; level <= 112; level++)
		{
			p.magic = level;
			assertEquals(DpsCalc.evaluate(ayak, p, mole, false, false).maxHit * 13 / 10, DpsCalc.evaluate(ayak, p, mole, true, false).maxHit);
		}
	}

	/** Tombs of Amascut: 2% more damage for every 5 raid levels, up to 150% more. The wiki lists Akkha's 55, his max at the top. */
	@Test
	public void tombsDamageGrowsWithTheRaidLevel()
	{
		PlayerSetup p = maxed(true);
		Loadout close = wear("Lash", "Abyssal whip");
		Monster akkha = monster("Akkha", null);
		int[][] cases = {{0, 0, 100}, {150, 0, 160}, {300, 0, 220}, {300, 1, 237}, {300, 2, 248}, {500, 0, 250}, {600, 0, 250}};
		for (int[] c : cases)
		{
			Target.Raid raid = new Target.Raid();
			raid.toaInvocation = c[0];
			raid.toaPathLevel = c[1];
			assertEquals(c[2], new Target(akkha, new Target.Reductions(), raid, null).toaDamagePct);
		}
		assertEquals(55, akkha.ak.stream().filter(a -> a.p.equals("melee")).findFirst().get().m * 250 / 100);
		double before = 0;
		for (int level : new int[]{0, 150, 300, 500})
		{
			Target.Raid raid = new Target.Raid();
			raid.toaInvocation = level;
			double now = DefenceCalc.evaluate(close, p, new Target(akkha, new Target.Reductions(), raid, null), DefenceCalc.Protect.AUTO, false).dps;
			assertTrue("level " + level, now > before * 1.1);
			before = now;
		}
		assertEquals(100, new Target(monster("General Graardor", null), null).toaDamagePct);
	}

	@Test
	public void goalsPickTankOrDamageGear()
	{
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Bandos chestplate", "Bandos tassets", "Neitiznot faceguard",
			"Justiciar faceguard", "Justiciar chestguard", "Justiciar legguards", "Amulet of torture", "Barrows gloves"})
		{
			owned.add(gear(n));
		}
		Target t = new Target(monster("General Graardor", null), null);
		Optimizer dpsOpt = new Optimizer(owned, maxed(true), t);
		dpsOpt.setGoal(Optimizer.Goal.MAX_DPS, DefenceCalc.Protect.NONE);
		Optimizer.Result fast = dpsOpt.best(Optimizer.Group.MELEE);
		Optimizer tankOpt = new Optimizer(owned, maxed(true), t);
		tankOpt.setGoal(Optimizer.Goal.MAX_DEFENCE, DefenceCalc.Protect.NONE);
		Optimizer.Result tank = tankOpt.best(Optimizer.Group.MELEE);
		Optimizer balOpt = new Optimizer(owned, maxed(true), t);
		balOpt.setGoal(Optimizer.Goal.BALANCED, DefenceCalc.Protect.NONE);
		Optimizer.Result bal = balOpt.best(Optimizer.Group.MELEE);

		assertEquals("Bandos chestplate", fast.loadout.get(Slots.BODY).name());
		assertEquals("Justiciar chestguard", tank.loadout.get(Slots.BODY).name());
		assertTrue(tank.incoming.dps < fast.incoming.dps);
		double perKillFast = fast.incoming.dps * fast.ttkSeconds;
		double perKillBal = bal.incoming.dps * bal.ttkSeconds;
		System.out.printf("Graardor: fast %.3f dps / %.3f taken; tank %.3f / %.3f; balanced %.3f / %.3f (per kill %.0f vs %.0f)%n",
			fast.eval.dps, fast.incoming.dps, tank.eval.dps, tank.incoming.dps, bal.eval.dps, bal.incoming.dps, perKillFast, perKillBal);
		assertTrue(perKillBal <= perKillFast + 1e-6);
	}

	/** Kills per hour, up to a factor: damage a second once the time to eat is taken off. */
	private static double killsPerHour(Loadout l, PlayerSetup p, Target t, DefenceCalc.Incoming in, Food food)
	{
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, false);
		return e.dps * Optimizer.attacking(in, DpsCalc.healing(l, p, t, e), food);
	}

	/** Balanced: the most kills per hour once every piece of food costs its attack delay (OSRS Wiki). */
	@Test
	public void balancedCountsTheTimeToEat()
	{
		List<Gear> owned = kit("Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Masori mask (f)", "Masori body (f)",
			"Masori chaps (f)", "Avernic defender");
		double[] kept = new double[2];
		for (String boss : new String[]{"Sarachnis", "Cerberus", "General Graardor", "Giant Mole"})
		{
			Target t = new Target(monster(boss, null), null);
			for (Food food : new Food[]{Food.named("Trout", 99), Food.named("Lobster", 99), Food.SHARK})
			{
				Optimizer fast = new Optimizer(owned, zeal(), t);
				fast.setGoal(Optimizer.Goal.MAX_DPS, DefenceCalc.Protect.AUTO);
				Optimizer bal = new Optimizer(owned, zeal(), t);
				bal.setGoal(Optimizer.Goal.BALANCED, DefenceCalc.Protect.AUTO);
				bal.setFood(food);
				fast.setSpecPlanner(false);
				bal.setSpecPlanner(false);
				Optimizer.Result f = fast.best(Optimizer.Group.MELEE);
				Optimizer.Result b = bal.best(Optimizer.Group.MELEE);
				assertTrue(boss + food.name, killsPerHour(b.loadout, zeal(), t, b.incoming, food) >= killsPerHour(f.loadout, zeal(), t, f.incoming, food) - 1e-9);
				assertTrue(boss + food.name, b.eval.dps <= f.eval.dps + 1e-9 && b.incoming.dps <= f.incoming.dps + 1e-9);
				if (boss.equals("Giant Mole"))
				{
					assertEquals("nothing gets through prayer, so it's simply the fastest", f.eval.dps, b.eval.dps, 1e-9);
				}
				if (boss.equals("Sarachnis"))
				{
					kept[food.heals == 7 ? 0 : 1] = b.incoming.dps;
				}
			}
		}
		assertTrue("weak food makes tanky gear worth more", kept[0] <= kept[1] + 1e-9);
	}

	/** What food heals and how long it delays your next attack: the tables on the OSRS Wiki's Food page. */
	@Test
	public void foodCostsAttacks()
	{
		assertEquals(null, Food.named("Abyssal whip", 99));
		assertEquals(22, Food.named("Manta ray", 99).heals);
		assertEquals("hunter meat heals twice", 26, Food.named("Cooked moonlight antelope", 99).heals);
		int[][] anglerfish = {{10, 3}, {24, 4}, {39, 7}, {59, 11}, {79, 15}, {92, 17}, {93, 22}, {99, 22}};
		for (int[] a : anglerfish)
		{
			assertEquals("level " + a[0], a[1], Food.named("Anglerfish", a[0]).heals);
		}
		// fast food only takes 2 ticks: fewer attacks lost than with a manta ray that heals more
		String[] order = {"Halibut", "Cooked karambwan", "Cooked moonlight antelope", "Marlin", "Anglerfish", "Shark", "Monkfish", "Lobster", "Trout"};
		for (int i = 1; i < order.length; i++)
		{
			assertTrue(order[i - 1] + " before " + order[i], Food.named(order[i - 1], 99).fasterThan(Food.named(order[i], 99)));
		}
		assertEquals(1.2, Food.named("Halibut", 99).seconds(), 1e-9);
		assertEquals(1.8, Food.SHARK.seconds(), 1e-9);
	}

	/** Gear and spells that heal you: the rules and percentages of the OSRS Wiki's Life leech page. */
	@Test
	public void healingFromYourOwnAttacks()
	{
		PlayerSetup p = zeal();
		Target mole = new Target(monster("Giant Mole", null), null);
		Target zebak = new Target(monster("Zebak", "Normal"), null);
		Target warden = new Target(monster("Tumeken's Warden", "Damaged"), null);
		String[] guthan = {"Guthan's warspear", "Guthan's helm", "Guthan's platebody", "Guthan's chainskirt"};
		assertEquals(0.06, healed(wear("Flick", "Abyssal whip", "Amulet of blood fury"), p, mole), 1e-9);
		assertEquals(0, healed(wear("Flick", "Abyssal whip", "Amulet of fury"), p, mole), 1e-9);
		assertEquals("melee only", 0, healed(wear("Rapid", "Magic shortbow (i)", "Rune arrow", "Amulet of blood fury"), p, mole), 1e-9);
		assertEquals(0.25, healed(wear("Lunge", guthan), p, mole), 1e-9);
		assertEquals("both can happen", 0.31, healed(wear("Lunge", with(guthan, "Amulet of blood fury")), p, mole), 1e-9);
		assertEquals("needs the whole set", 0, healed(wear("Lunge", Arrays.copyOf(guthan, 3)), p, mole), 1e-9);
		assertEquals(0, healed(wear("Flick", "Abyssal whip", "Amulet of blood fury"), p, zebak), 1e-9);
		// blood spells: a quarter, 2% more for each piece of bloodbark, and a tenth more with an ancient sceptre
		String[] bark = {"Bloodbark helm", "Bloodbark body", "Bloodbark legs", "Bloodbark gauntlets", "Bloodbark boots"};
		assertEquals(0.25, healed(blood("Kodai wand"), p, mole), 1e-9);
		assertEquals(0.275, healed(blood("Blood ancient sceptre"), p, mole), 1e-9);
		assertEquals(0.27, healed(blood("Kodai wand", bark[0]), p, mole), 1e-9);
		assertEquals(0.35, healed(blood("Kodai wand", bark), p, mole), 1e-9);
		assertEquals(0.385, healed(blood("Ancient sceptre", bark), p, mole), 1e-9);
		assertEquals("no healing from the Wardens with them", 0, healed(blood("Kodai wand", bark), p, warden), 1e-9);
		Loadout ice = blood("Kodai wand", bark);
		ice.spell = Spell.ICE_BARRAGE;
		assertEquals(0, healed(ice, p, mole), 1e-9);
		// the staff's wiki page: 1/10 x (half the max hit + 8) / (half the max hit + 1.6), its max hit without the 8 more
		Loadout sang = wear("Accurate", "Sanguinesti staff", "Occult necklace");
		double half = (DpsCalc.evaluate(sang, p, mole, false, false).maxHit - 8) / 2.0;
		assertEquals((half + 8) / (half + 1.6) / 10, healed(sang, p, mole), 1e-3);
		assertTrue(healed(sang, p, warden) > 0.1);
		// 12.1% of onyx bolts' hits do a fifth more and heal a quarter of it
		assertEquals(0.121 * 1.2 * 0.25 / (1 + 0.121 * 0.2), healed(wear("Rapid", "Rune crossbow", "Onyx bolts (e)"), p, mole), 1e-3);
		assertEquals("a bow doesn't fire them", 0, healed(wear("Rapid", "Bow of Faerdhinen", "Onyx bolts (e)"), p, mole), 1e-9);
		assertEquals("the undead have no life to leech", 0, healed(wear("Rapid", "Rune crossbow", "Onyx bolts (e)"), p,
			new Target(monster("Vorkath", "Post-quest"), null)), 1e-9);
	}

	private static String[] with(String[] names, String more)
	{
		String[] out = Arrays.copyOf(names, names.length + 1);
		out[names.length] = more;
		return out;
	}

	private Loadout blood(String staff, String... more)
	{
		List<String> names = new ArrayList<>(Arrays.asList(more));
		names.add(0, staff);
		Loadout l = wear("Spell", names.toArray(new String[0]));
		l.spell = Spell.BLOOD_BARRAGE;
		return l;
	}

	/** Hitpoints healed for each point of damage dealt. */
	private static double healed(Loadout l, PlayerSetup p, Target t)
	{
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, false);
		return DpsCalc.healing(l, p, t, e) / e.dps;
	}

	/**
	 * Balanced's kills per hour against fights played out tick by tick: you attack, the boss attacks, and you eat at 60 health,
	 * which delays your next attack while the boss carries on.
	 */
	@Test
	public void balancedMatchesFightsPlayedOut()
	{
		java.util.Random random = new java.util.Random(11);
		PlayerSetup p = zeal();
		Object[][] fights = {
			{"Corporeal Beast", wear("Lunge", "Zamorakian hasta", "Amulet of fury", "Fighter torso"), Food.SHARK},
			{"Corporeal Beast", wear("Lunge", "Zamorakian hasta", "Amulet of blood fury", "Fighter torso"), Food.named("Cooked karambwan", 99)},
			{"K'ril Tsutsaroth", wear("Chop", "Arclight", "Dragon defender", "Fighter torso"), Food.named("Lobster", 99)},
			{"General Graardor", wear("Lunge", "Guthan's warspear", "Guthan's helm", "Guthan's platebody", "Guthan's chainskirt"), Food.SHARK},
			{"Sarachnis", wear("Pound", "Abyssal bludgeon", "Torva platebody", "Torva platelegs"), Food.named("Manta ray", 99)},
		};
		for (Object[] f : fights)
		{
			Target t = new Target(monster((String) f[0], null), null);
			Loadout l = (Loadout) f[1];
			Food food = (Food) f[2];
			DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, true);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, false);
			double healing = DpsCalc.healing(l, p, t, e) * e.speed * 0.6 / e.expected;
			double played = playOut(random, e, (in.least + in.dps) / 2, t.base.spd, healing, food);
			double expected = e.dps * Optimizer.attacking(in, DpsCalc.healing(l, p, t, e), food);
			System.out.printf("%s with %s: %.3f damage a second played out, Balanced counts %.3f, without eating %.3f (%.2f taken, %.2f healed)%n", f[0],
				l.weapon().name(), played, expected, e.dps, in.dps, DpsCalc.healing(l, p, t, e));
			assertEquals(f[0] + " " + l.weapon().name(), expected, played, 0.012 * played);
		}
	}

	/** Damage dealt per second over a very long fight in which all damage taken is eaten back. */
	private static double playOut(java.util.Random random, DpsCalc.Eval e, double taken, int bossSpeed, double healing, Food food)
	{
		double[] sums = new double[e.damagePmf.length];
		double sum = 0;
		for (int i = 0; i < sums.length; i++)
		{
			sum += e.damagePmf[i];
			sums[i] = sum;
		}
		int ticks = 3_000_000;
		int delay = (int) Math.round(food.seconds() / 0.6);
		int attack = 0;
		double life = 99;
		long dealt = 0;
		for (int tick = 1; tick <= ticks; tick++)
		{
			if (tick % bossSpeed == 0)
			{
				life -= 2 * random.nextDouble() * taken * bossSpeed * 0.6;
			}
			if (tick % 100 == 0)
			{
				life = Math.min(99, life + 1);
			}
			while (life <= 60)
			{
				life += food.heals;
				attack = Math.max(attack, tick) + delay;
			}
			if (tick >= attack)
			{
				double roll = random.nextDouble() * sum;
				int hit = Arrays.binarySearch(sums, roll);
				hit = Math.min(sums.length - 1, hit < 0 ? -hit - 1 : hit);
				dealt += hit;
				life = Math.min(99, life + healing * hit);
				attack = tick + (int) Math.round(e.speed);
			}
		}
		return dealt / (ticks * 0.6);
	}

	/** Zulrah's snakelings have 1 health, so Balanced wears a recoil ring there if you own one (OSRS Wiki). */
	@Test
	public void balancedWearsRecoilAtZulrah()
	{
		List<Gear> owned = kit("Toxic blowpipe", "Dragon dart", "Archers ring (i)", "Ring of recoil");
		Target t = new Target(monster("Zulrah", "Serpentine"), null);
		for (Optimizer.Goal goal : Optimizer.Goal.values())
		{
			Optimizer o = new Optimizer(owned, zeal(), t);
			o.setGoal(goal, DefenceCalc.Protect.AUTO);
			Optimizer.Result r = o.best(Optimizer.Group.RANGED);
			if (goal != Optimizer.Goal.MAX_DEFENCE)
			{
				assertEquals(goal == Optimizer.Goal.BALANCED ? "Ring of recoil" : "Archers ring (i)", r.loadout.get(Slots.RING).name());
			}
			assertEquals(null, r.protectionMissing);
		}
		Optimizer without = new Optimizer(owned.subList(0, 3), zeal(), t);
		without.setGoal(Optimizer.Goal.BALANCED, DefenceCalc.Protect.AUTO);
		assertTrue(without.best(Optimizer.Group.RANGED).protectionMissing.contains("ring of recoil"));
	}

	/** Sarachnis's web costs attacks without Aranea boots, for the fastest gear as much as for the tankiest. */
	@Test
	public void maxDefenceWorksWithoutAraneaBoots()
	{
		Target t = new Target(monster("Sarachnis", null), null);
		List<Gear> owned = kit("Abyssal bludgeon", "Torva full helm", "Torva platebody", "Torva platelegs", "Masori mask (f)", "Masori body (f)",
			"Masori chaps (f)", "Primordial boots");
		double[] taken = new double[2];
		for (Optimizer.Goal goal : new Optimizer.Goal[]{Optimizer.Goal.MAX_DPS, Optimizer.Goal.MAX_DEFENCE})
		{
			Optimizer o = new Optimizer(owned, zeal(), t);
			o.setSpecPlanner(false);
			o.setGoal(goal, DefenceCalc.Protect.AUTO);
			taken[goal == Optimizer.Goal.MAX_DPS ? 0 : 1] = o.best(Optimizer.Group.MELEE).incoming.dps;
		}
		assertTrue(taken[1] + " against " + taken[0], taken[1] < 0.7 * taken[0]);
	}

	@Test
	public void maxDefenceStillKeepsDps()
	{
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Dual macuahuitl", "Purging staff", "Abyssal whip", "Bandos chestplate", "Bandos tassets",
			"Justiciar faceguard", "Justiciar chestguard", "Justiciar legguards", "Amulet of torture", "Barrows gloves",
			"Primordial boots", "Fire cape", "Avernic defender"})
		{
			owned.add(gear(n));
		}
		owned.add(gear("Blood Moon chestplate", "New"));
		owned.add(gear("Blood Moon tassets", "New"));
		owned.add(gear("Blood Moon helm", "New"));
		Target t = new Target(monster("Araxxor", null), null);

		Optimizer fastOpt = new Optimizer(owned, maxed(true), t);
		Optimizer.Result fast = fastOpt.best(Optimizer.Group.MELEE);
		Optimizer tankOpt = new Optimizer(owned, maxed(true), t);
		tankOpt.setGoal(Optimizer.Goal.MAX_DEFENCE, DefenceCalc.Protect.AUTO);
		Optimizer.Result tank = tankOpt.best(Optimizer.Group.MELEE);
		System.out.printf("Araxxor max defence: %s, %.3f dps (max %.3f), taken %.3f vs %.3f, notes %s%n",
			tank.loadout.weapon().name(), tank.eval.dps, fast.eval.dps, tank.incoming.dps, fast.incoming.dps, tank.incoming.notes);
		assertTrue("keeps 75% of max DPS", tank.eval.dps >= 0.75 * fast.eval.dps - 1e-9);
		assertTrue(tank.incoming.dps <= fast.incoming.dps + 1e-9);
	}

	@Test
	public void twistedBowScalesWithMagic()
	{
		Loadout l = new Loadout();
		Gear tbow = gear("Twisted bow");
		l.set(Slots.WEAPON, tbow);
		l.set(Slots.AMMO, gear("Dragon arrow", "Unpoisoned"));
		l.style = style(tbow, "Rapid");
		PlayerSetup p = maxed(false);
		DpsCalc.Eval low = DpsCalc.evaluate(l, p, new Target(monster("General Graardor", null), null), false, false);
		DpsCalc.Eval high = DpsCalc.evaluate(l, p, new Target(monster("Kree'arra", null), null), false, false);
		assertTrue("tbow vs 200 magic should out-max 80 magic", high.maxHit > low.maxHit);
	}

	@Test
	public void voidwakerSpecAlwaysHits()
	{
		Loadout l = new Loadout();
		Gear vw = gear("Voidwaker");
		l.set(Slots.WEAPON, vw);
		l.style = CombatStyle.forCategory(vw.stats.category()).get(0);
		DpsCalc.Eval e = DpsCalc.evaluate(l, maxed(true), new Target(monster("Vorkath", "Post-quest"), null), true, false);
		assertEquals(1.0, e.accuracy, 1e-9);
	}

	@Test
	public void dwhLowersDefence()
	{
		Target.Reductions r = new Target.Reductions();
		r.dwh = 2;
		Target t = new Target(monster("General Graardor", null), r);
		// 250 -> 175 -> 123
		assertEquals(123, t.defence);
	}

	@Test
	public void optimizerPrefersSalveAndLanceOnVorkath()
	{
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Dragon hunter lance", "Abyssal whip", "Salve amulet(ei)", "Amulet of torture",
			"Slayer helmet (i)", "Neitiznot faceguard", "Fire cape", "Bandos chestplate", "Bandos tassets",
			"Ferocious gloves", "Primordial boots", "Berserker ring (i)", "Avernic defender"})
		{
			owned.add(gear(n, n.equals("Slayer helmet (i)") || n.equals("Salve amulet(ei)") ? "" : null));
		}
		PlayerSetup p = maxed(true);
		p.onSlayerTask = true;
		Optimizer.Result r = new Optimizer(owned, p, new Target(monster("Vorkath", "Post-quest"), null)).best(Optimizer.Group.MELEE);
		assertNotNull(r);
		assertEquals("Dragon hunter lance", r.loadout.weapon().name());
		System.out.printf("Vorkath melee: %.2f dps, max %d, acc %.3f, head %s, neck %s, notes %s%n", r.eval.dps, r.eval.maxHit,
			r.eval.accuracy, r.loadout.get(Slots.HEAD).name(), r.loadout.get(Slots.NECK).name(), r.eval.notes);

		// The two sensible options; the optimizer must be at least as good as both.
		Target t = new Target(monster("Vorkath", "Post-quest"), null);
		Loadout salve = r.loadout.copy();
		salve.set(Slots.NECK, gear("Salve amulet(ei)", ""));
		salve.set(Slots.HEAD, gear("Neitiznot faceguard"));
		Loadout helm = r.loadout.copy();
		helm.set(Slots.NECK, gear("Amulet of torture"));
		helm.set(Slots.HEAD, gear("Slayer helmet (i)", ""));
		double ds = DpsCalc.evaluate(salve, p, t, false, false).dps;
		double dh = DpsCalc.evaluate(helm, p, t, false, false).dps;
		System.out.printf("  salve+faceguard %.3f vs slayer helm+torture %.3f%n", ds, dh);
		assertTrue(r.eval.dps >= Math.max(ds, dh) - 1e-9);
	}

	/** Every item, once: variants that charge (or repair) into the same thing count as one, as in the plugin. */
	private static List<Gear> everyItem()
	{
		Map<Integer, Gear> all = new java.util.LinkedHashMap<>();
		for (int id = 0; id < 40000; id++)
		{
			Equip e = data.item(id);
			if (e != null && e.id == id && Slots.fromWiki(e.s) >= 0)
			{
				all.putIfAbsent(data.charged(e).id, new Gear(id, e.n, data.charged(e)));
			}
		}
		return new ArrayList<>(all.values());
	}

	@Test
	public void realisticBankIsFast()
	{
		List<Gear> all = everyItem();
		java.util.Collections.shuffle(all, new java.util.Random(42));
		List<Gear> owned = all.subList(0, 400);
		Target t = new Target(monster("Vorkath", "Post-quest"), null);
		long start = System.currentTimeMillis();
		Optimizer opt = new Optimizer(owned, maxed(true), t);
		for (Optimizer.Group g : Optimizer.Group.values())
		{
			opt.best(g);
		}
		long ms = System.currentTimeMillis() - start;
		System.out.println("400 RANDOM ITEMS took " + ms + " ms");
		assertTrue("too slow: " + ms + " ms", ms < 10000);
	}

	@Test
	public void bigBankWithSpecWeaponsIsFast() throws Exception
	{
		// worst case for the spec planner: a big bank plus every defence and damage spec weapon, on long kills
		List<Gear> all = everyItem();
		java.util.Collections.shuffle(all, new java.util.Random(7));
		List<Gear> owned = new ArrayList<>(all.subList(0, 1000));
		for (String n : new String[]{"Elder maul", "Dragon warhammer", "Bandos godsword", "Arclight", "Dragon claws", "Burning claws",
			"Abyssal dagger", "Voidwaker", "Inquisitor's mace", "Abyssal whip", "Zaryte crossbow", "Accursed sceptre", "Emberlight",
			"Darklight", "Crimson kisten", "Eye of Ayak", "Zorya's tome", "Tonalztics of Ralos", "Dual macuahuitl", "Lightbearer"})
		{
			owned.add(gear(n));
		}
		// the three styles run side by side, one optimizer each, as the plugin does
		java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
		try
		{
			for (String monster : new String[]{"Araxxor", "Nex"})
			{
				Target t = new Target(monster(monster, null), null);
				long start = System.currentTimeMillis();
				List<java.util.concurrent.Future<Optimizer.Result>> running = new ArrayList<>();
				for (Optimizer.Group g : Optimizer.Group.values())
				{
					Optimizer opt = new Optimizer(owned, maxed(true), t);
					running.add(pool.submit(() -> opt.best(g)));
				}
				for (java.util.concurrent.Future<Optimizer.Result> f : running)
				{
					f.get();
				}
				long ms = System.currentTimeMillis() - start;
				System.out.println("1000 ITEMS + SPEC WEAPONS vs " + monster + " took " + ms + " ms (3 threads)");
				assertTrue("too slow: " + ms + " ms", ms < 20000);
			}
		}
		finally
		{
			pool.shutdownNow();
		}
	}

	@Test
	public void optimizerUsesFullCrystalWithBowfa()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Bow of Faerdhinen", "Inactive"));
		owned.add(gear("Crystal helm", "Inactive"));
		owned.add(gear("Crystal body", "Inactive"));
		owned.add(gear("Crystal legs", "Inactive"));
		owned.add(gear("Masori body (f)"));
		owned.add(gear("Masori chaps (f)"));
		owned.add(gear("Masori mask (f)"));
		owned.add(gear("Necklace of anguish"));
		owned.add(gear("Pegasian boots"));
		owned.add(gear("Zaryte vambraces"));
		owned.add(gear("Venator ring"));
		Optimizer.Result r = new Optimizer(owned, maxed(true), new Target(monster("Araxxor", null), null)).best(Optimizer.Group.RANGED);
		assertNotNull(r);
		System.out.printf("Araxxor bowfa: %.2f dps, max %d, head %s body %s legs %s%n", r.eval.dps, r.eval.maxHit,
			r.loadout.get(Slots.HEAD).name(), r.loadout.get(Slots.BODY).name(), r.loadout.get(Slots.LEGS).name());
		assertTrue(r.eval.notes.toString(), r.eval.notes.stream().anyMatch(n -> n.startsWith("Crystal armour")));
	}

	@Test
	public void magicUsesFireOnFireWeakBoss()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Kodai wand"));
		owned.add(gear("Occult necklace"));
		owned.add(gear("Ancestral hat"));
		Optimizer.Result r = new Optimizer(owned, maxed(true), new Target(monster("Araxxor", null), null)).best(Optimizer.Group.MAGIC);
		assertNotNull(r);
		System.out.printf("Araxxor magic: %s %.2f dps max %d%n", r.loadout.spell, r.eval.dps, r.eval.maxHit);
		assertTrue(r.loadout.spell == Spell.FIRE_SURGE || r.loadout.spell.book == Spell.Book.ANCIENT);
	}

	@Test
	public void ammoFreeBowLeavesAmmoSlotEmpty()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Bow of Faerdhinen", "Inactive"));
		owned.add(gear("Rune javelin"));
		owned.add(gear("Necklace of anguish"));
		Optimizer.Result r = new Optimizer(owned, maxed(true), new Target(monster("Araxxor", null), null)).best(Optimizer.Group.RANGED);
		assertNotNull(r);
		assertEquals(null, r.loadout.get(Slots.AMMO));
	}

	@Test
	public void chosenSpellIsUsedWhenCastable()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Kodai wand"));
		PlayerSetup p = maxed(true);
		p.spell = Spell.FIRE_WAVE;
		Optimizer.Result r = new Optimizer(owned, p, new Target(monster("Araxxor", null), null)).best(Optimizer.Group.MAGIC);
		assertEquals(Spell.FIRE_WAVE, r.loadout.spell);
	}

	@Test
	public void chosenSpellFallsBackWhenItCantBeUsed()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Kodai wand"));
		PlayerSetup p = maxed(true);
		p.spell = Spell.DARK_DEMONBANE; // Araxxor isn't a demon
		Optimizer opt = new Optimizer(owned, p, new Target(monster("Araxxor", null), null));
		Optimizer.Result r = opt.best(Optimizer.Group.MAGIC);
		assertTrue(!opt.forcedSpellUsable());
		assertTrue(r.loadout.spell != Spell.DARK_DEMONBANE);
	}

	private static DpsCalc.Eval demonbane(String monster, String version, boolean mark)
	{
		Loadout l = new Loadout();
		Gear staff = gear("Kodai wand");
		l.set(Slots.WEAPON, staff);
		l.style = style(staff, "Spell");
		l.spell = Spell.DARK_DEMONBANE;
		PlayerSetup p = maxed(false);
		p.markOfDarkness = mark;
		return DpsCalc.evaluate(l, p, new Target(monster(monster, version), null), false, true);
	}

	@Test
	public void markOfDarknessBoostsDemonbane()
	{
		DpsCalc.Eval plain = demonbane("Abyssal demon", "Standard", false);
		DpsCalc.Eval marked = demonbane("Abyssal demon", "Standard", true);
		System.out.printf("Dark Demonbane vs Abyssal demon: %.3f -> %.3f dps, max %d -> %d%n", plain.dps, marked.dps, plain.maxHit, marked.maxHit);
		assertTrue(marked.notes.toString(), marked.notes.stream().anyMatch(n -> n.contains("+40% accuracy")));
		assertTrue(marked.notes.toString(), marked.notes.stream().anyMatch(n -> n.startsWith("Mark of Darkness: +25%")));
		assertTrue(marked.dps > plain.dps);
		assertEquals(plain.maxHit + plain.maxHit * 25 / 100, marked.maxHit);
		// Duke Sucellus only takes 70% of demonbane bonuses
		DpsCalc.Eval duke = demonbane("Duke Sucellus", "Post-quest, Awake", true);
		assertTrue(duke.notes.toString(), duke.notes.stream().anyMatch(n -> n.contains("+28% accuracy")));
		assertTrue(duke.notes.toString(), duke.notes.stream().anyMatch(n -> n.startsWith("Mark of Darkness: +17%")));
	}

	@Test
	public void araxxorOnlyMeleesUpCloseAndPrayerReduces()
	{
		Loadout l = new Loadout();
		Gear whip = gear("Abyssal whip");
		l.set(Slots.WEAPON, whip);
		l.style = style(whip, "Lash");
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("Araxxor", null), null);
		DefenceCalc.Incoming none = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.NONE, true);
		DefenceCalc.Incoming melee = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.MELEE, true);
		DefenceCalc.Incoming auto = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, true);
		System.out.printf("Araxxor whip taken: none %.3f, melee prayer %.3f, auto %s %.3f %s%n", none.dps, melee.dps, auto.prayer, auto.dps, auto.notes);
		assertEquals(DefenceCalc.Protect.MELEE, auto.prayer);
		assertTrue(melee.dps > 0 && melee.dps < none.dps * 0.2);

		// from range it uses ranged or magic, never melee
		Loadout r = new Loadout();
		Gear bow = gear("Bow of Faerdhinen", "Inactive");
		r.set(Slots.WEAPON, bow);
		r.style = CombatStyle.forCategory(bow.stats.category()).get(0);
		DefenceCalc.Incoming ranged = DefenceCalc.evaluate(r, p, t, DefenceCalc.Protect.AUTO, true);
		System.out.printf("Araxxor bowfa taken: %s %.3f %s%n", ranged.prayer, ranged.dps, ranged.notes);
		assertTrue(ranged.prayer != DefenceCalc.Protect.MELEE);
	}

	@Test
	public void warnsWhenPickedPrayerBlocksNothing()
	{
		PlayerSetup p = maxed(true);
		Loadout ranged = new Loadout();
		Gear bow = gear("Bow of Faerdhinen", "Inactive");
		ranged.set(Slots.WEAPON, bow);
		ranged.style = CombatStyle.forCategory(bow.stats.category()).get(0);

		// Serpentine Zulrah only uses ranged: Protect from Magic blocks nothing, Missiles blocks it all
		Target zulrah = new Target(monster("Zulrah", "Serpentine"), null);
		DefenceCalc.Incoming magic = DefenceCalc.evaluate(ranged, p, zulrah, DefenceCalc.Protect.MAGIC, true);
		System.out.println("Zulrah, Protect from Magic: " + magic.prayerWarning);
		assertNotNull(magic.prayerWarning);
		assertTrue(magic.prayerWarning.contains("doesn't block any"));
		assertTrue(magic.prayerWarning.contains("Protect from Missiles"));
		assertEquals(null, DefenceCalc.evaluate(ranged, p, zulrah, DefenceCalc.Protect.RANGED, true).prayerWarning);
		assertEquals(null, DefenceCalc.evaluate(ranged, p, zulrah, DefenceCalc.Protect.AUTO, true).prayerWarning);
		assertEquals(null, DefenceCalc.evaluate(ranged, p, zulrah, DefenceCalc.Protect.NONE, true).prayerWarning);

		// Callisto's melee doesn't reach you at range, so Protect from Melee blocks nothing there
		Target callisto = new Target(monster("Callisto", null), null);
		DefenceCalc.Incoming melee = DefenceCalc.evaluate(ranged, p, callisto, DefenceCalc.Protect.MELEE, true);
		System.out.println("Callisto at range, Protect from Melee: " + melee.prayerWarning);
		assertNotNull(melee.prayerWarning);
		assertTrue(melee.prayerWarning.contains("doesn't block any"));

		// a banshee's magic attack is blocked by Protect from Melee: no warning
		Loadout whip = new Loadout();
		Gear w = gear("Abyssal whip");
		whip.set(Slots.WEAPON, w);
		whip.style = style(w, "Lash");
		Target banshee = new Target(monster("Banshee", null), null);
		assertEquals(null, DefenceCalc.evaluate(whip, p, banshee, DefenceCalc.Protect.MELEE, true).prayerWarning);
		assertNotNull(DefenceCalc.evaluate(whip, p, banshee, DefenceCalc.Protect.MAGIC, true).prayerWarning);
	}

	private static SpecPlanner.Recommendation specPlanFor(String monster, String version, String... specWeapons)
	{
		return specPlanFor(SpecPlanner.MAX_SPECS, monster, version, specWeapons);
	}

	private static SpecPlanner.Recommendation specPlanFor(int maxSpecs, String monster, String version, String... specWeapons)
	{
		PlayerSetup p = maxed(true);
		Target t = new Target(monster(monster, version), null);
		Loadout main = new Loadout();
		Gear whip = gear("Abyssal whip");
		main.set(Slots.WEAPON, whip);
		main.set(Slots.BODY, gear("Bandos chestplate"));
		main.set(Slots.LEGS, gear("Bandos tassets"));
		main.style = style(whip, "Lash");
		List<Optimizer.SpecOption> options = new ArrayList<>();
		for (String name : specWeapons)
		{
			Gear w = gear(name);
			Loadout l = main.copy();
			l.set(Slots.WEAPON, w);
			Optimizer.SpecOption best = null;
			for (CombatStyle s : CombatStyle.forCategory(w.stats.category()))
			{
				if (s.isAutocast())
				{
					continue;
				}
				Loadout ls = l.copy();
				ls.style = s;
				DpsCalc.Eval e = DpsCalc.evaluate(ls, p, t, true, false);
				if (best == null || e.expected > best.eval.expected)
				{
					best = new Optimizer.SpecOption(w, DpsCalc.SPEC_COSTS.get(name), e, ls);
				}
			}
			options.add(best);
		}
		SpecPlanner.Recommendation r = SpecPlanner.recommend(main, p, t, options, 100, maxSpecs);
		// each weapon is listed once: in the best plan, one runner-up, or the skipped list
		List<Optimizer.SpecOption> listed = r.skipped.stream().map(s -> s.spec).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
		for (SpecPlanner.Plan pl : r.others)
		{
			listed.addAll(new java.util.HashSet<>(pl.specs));
		}
		if (r.best != null)
		{
			listed.addAll(new java.util.HashSet<>(r.best.specs));
		}
		assertEquals(new java.util.HashSet<>(listed).size(), listed.size());
		System.out.printf("%s: no spec %.1fs, best %s %.1fs %s, others %s, skipped %s%n", monster, r.noSpecTtk,
			r.best == null ? "none" : r.best.describe(), r.best == null ? 0 : r.best.ttk,
			r.best == null ? "" : java.util.Arrays.toString(r.best.landChance),
			r.others.stream().map(o -> o.describe() + " " + String.format("%.1f", o.ttk)).collect(java.util.stream.Collectors.toList()),
			r.skipped.stream().map(s -> s.spec.weapon.name() + " " + String.format("%.2f", s.lands))
				.collect(java.util.stream.Collectors.toList()));
		return r;
	}

	private static boolean uses(SpecPlanner.Plan plan, String weapon)
	{
		return plan != null && plan.specs.stream().anyMatch(o -> o.weapon.name().equals(weapon));
	}

	@Test
	public void specPlannerWeighsDefenceSpecsAgainstDamageSpecs()
	{
		String[] specs = {"Elder maul", "Dragon warhammer", "Burning claws", "Dragon claws"};
		// big HP and low crush defence: lowering defence pays off for the whole long kill
		SpecPlanner.Recommendation nex = specPlanFor("Nex", null, specs);
		assertTrue(uses(nex.best, "Elder maul"));
		assertTrue(nex.best.ttk < nex.noSpecTtk);
		// tiny HP: a defence spec can't pay for itself
		SpecPlanner.Recommendation giant = specPlanFor("Hill Giant", null, specs);
		assertTrue(!uses(giant.best, "Elder maul") && !uses(giant.best, "Dragon warhammer"));
		// hit chance follows the monster's crush defence: Araxxor 15, Dagannoth Rex 255
		SpecPlanner.Recommendation araxxor = specPlanFor("Araxxor", null, specs);
		SpecPlanner.Recommendation rex = specPlanFor("Dagannoth Rex", null, specs);
		assertTrue(uses(araxxor.best, "Elder maul") && araxxor.best.landChance[0] > 0.75);
		assertTrue(uses(rex.best, "Elder maul") && rex.best.landChance[0] < 0.3);
		// the second maul is likelier to land, as the first one may already have lowered defence
		assertTrue(araxxor.best.landChance[1] > araxxor.best.landChance[0]);
	}

	@Test
	public void specOutcomesGiveDpsAfterSpecs()
	{
		// Elder maul x2 at Araxxor: one landing and both landing are separate outcomes, both raise the DPS
		SpecPlanner.Recommendation maul = specPlanFor("Araxxor", null, "Elder maul");
		SpecPlanner.Plan plan = maul.best;
		Target t = new Target(monster("Araxxor", null), null);
		Loadout main = new Loadout();
		Gear whip = gear("Abyssal whip");
		main.set(Slots.WEAPON, whip);
		main.set(Slots.BODY, gear("Bandos chestplate"));
		main.set(Slots.LEGS, gear("Bandos tassets"));
		main.style = style(whip, "Lash");
		double before = DpsCalc.evaluate(main, maxed(true), t, false, false).dps;
		Target.Reductions two = new Target.Reductions();
		two.elderMaul = 2;
		double afterTwo = DpsCalc.evaluate(main, maxed(true), t.withReductions(two), false, false).dps;
		System.out.printf("Araxxor maul outcomes: before %.3f, after %.3f, %d outcomes%n", before, plan.afterDps, plan.outcomes.size());
		assertEquals(2, plan.outcomes.size());
		assertEquals(afterTwo, plan.afterDps, 1e-9);
		assertTrue(plan.afterDps > before);
		double total = 0;
		for (SpecPlanner.Outcome o : plan.outcomes)
		{
			assertTrue(o.avgDps > before && !o.bgs);
			total += o.chance;
		}
		assertTrue(total <= 1 + 1e-9);

		// BGS: the drain depends on the damage, so its DPS is a range around the average
		SpecPlanner.Recommendation bgs = specPlanFor("General Graardor", null, "Bandos godsword");
		assertNotNull(bgs.best);
		SpecPlanner.Outcome hit = bgs.best.outcomes.get(0);
		System.out.printf("Graardor BGS: hits %.0f%%, %.3f-%.3f (avg %.3f), after %.3f%n", hit.chance * 100, hit.minDps, hit.maxDps,
			hit.avgDps, bgs.best.afterDps);
		assertTrue(hit.bgs && hit.minDps < hit.maxDps && hit.minDps <= hit.avgDps && hit.avgDps <= hit.maxDps);
		assertEquals(hit.avgDps, bgs.best.afterDps, 1e-9);
	}

	@Test
	public void maxSpecsLimitsThePlan()
	{
		String[] specs = {"Elder maul", "Abyssal dagger", "Burning claws", "Dragon claws"};
		double previous = Double.MAX_VALUE;
		for (int max = 1; max <= SpecPlanner.MAX_SPECS; max++)
		{
			SpecPlanner.Recommendation r = specPlanFor(max, "Araxxor", null, specs);
			assertTrue(r.best.specs.size() <= max);
			for (SpecPlanner.Plan other : r.others)
			{
				assertTrue(other.specs.size() <= max);
			}
			// allowing more specs can only keep or improve the best average kill
			assertTrue(r.best.ttk <= previous + 1e-9);
			previous = r.best.ttk;
		}

		// specs entered as defence reductions count towards the limit
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Elder maul", "Dragon claws"})
		{
			owned.add(gear(n));
		}
		Target.Reductions one = new Target.Reductions();
		one.elderMaul = 1;
		Optimizer opt = new Optimizer(owned, maxed(true), new Target(monster("Araxxor", null), one));
		opt.setMaxSpecs(1);
		assertEquals(null, opt.best(Optimizer.Group.MELEE).specPlan);
		opt.setMaxSpecs(2);
		SpecPlanner.Recommendation left = opt.best(Optimizer.Group.MELEE).specPlan;
		assertTrue(left.best == null || left.best.specs.size() == 1);
	}

	@Test
	public void specPlannerPicksOneSetupForTheWholeKill()
	{
		List<Gear> owned = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Abyssal bludgeon", "Inquisitor's mace", "Soulreaper axe", "Dragon hunter lance",
			"Dual macuahuitl", "Elder maul", "Dragon claws", "Amulet of torture", "Neitiznot faceguard", "Fire cape", "Bandos chestplate",
			"Bandos tassets", "Ferocious gloves", "Primordial boots", "Berserker ring (i)", "Avernic defender"})
		{
			owned.add(gear(n));
		}
		List<Gear> noMace = new ArrayList<>(owned);
		noMace.removeIf(g -> g.name().equals("Inquisitor's mace") || g.name().equals("Abyssal bludgeon"));
		for (String monster : new String[]{"Araxxor", "General Graardor", "Tekton", "Araxxor (no mace)", "Tekton (no mace)"})
		{
			List<Gear> gearSet = monster.endsWith("(no mace)") ? noMace : owned;
			monster = monster.replace(" (no mace)", "");
			Target t = new Target(monster(monster, null), null);
			Optimizer planned = new Optimizer(gearSet, maxed(true), t);
			Optimizer.Result r = planned.best(Optimizer.Group.MELEE);
			Optimizer plain = new Optimizer(gearSet, maxed(true), t);
			plain.setSpecPlanner(false);
			Optimizer.Result r0 = plain.best(Optimizer.Group.MELEE);
			assertEquals(null, r0.specPlan);
			SpecPlanner.Recommendation withPlain = SpecPlanner.recommend(r0.loadout, maxed(true), t, r0.specs, 100, SpecPlanner.MAX_SPECS);
			System.out.printf("%s: plain %s %.1fs avg, picked %s %.1fs avg (%s)%n", monster, r0.loadout.weapon().name(),
				withPlain.ttk(), r.loadout.weapon().name(), r.specPlan.ttk(), r.specPlan.best == null ? "no spec" : r.specPlan.best.describe());
			// the setup picked with its plan is never slower on average than the plain best setup with its plan
			assertTrue(r.specPlan.ttk() <= withPlain.ttk() + 1e-6);
			assertEquals(r.pickedForSpecs, r.specPlan.ttk() < withPlain.ttk() - 1e-9);
		}
	}

	@Test
	public void identicalMonsterVariantsAreMerged()
	{
		List<Monster> wyrms = new ArrayList<>();
		List<Monster> zulrahs = new ArrayList<>();
		for (Monster m : data.getMonsters())
		{
			if (m.n.equals("Wyrm"))
			{
				wyrms.add(m);
			}
			if (m.n.equals("Zulrah"))
			{
				zulrahs.add(m);
			}
		}
		// Wyrm "Idle" and "Attacking" have identical stats: one entry, no variant label, level shown
		assertEquals(1, wyrms.size());
		Monster wyrm = wyrms.get(0);
		assertEquals("Wyrm", wyrm.displayName());
		assertEquals("Wyrm (lvl 97)", wyrm.levelName());
		assertTrue(wyrm.matches(wyrm.mergedKeys.get(0)) && wyrm.matches(wyrm.mergedKeys.get(1)));
		// Zulrah's forms differ (and have rules of their own): all kept
		assertEquals(3, zulrahs.size());
		// a Wilderness variant is never merged with a normal one (it turns on the Wilderness bonuses)
		for (Monster m : data.getMonsters())
		{
			if (m.mergedKeys != null)
			{
				long wild = m.mergedKeys.stream().filter(k -> k.contains("Wilderness")).count();
				assertTrue("mixed Wilderness group: " + m.displayName(), wild == 0 || wild == m.mergedKeys.size());
			}
		}
	}

	@Test
	public void ammoAndDartOverrides()
	{
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("General Graardor", null), null);
		// fixed arrows: the bow uses them...
		List<Gear> bowKit = new ArrayList<>();
		for (String n : new String[]{"Magic shortbow (i)", "Dragon arrow", "Amethyst arrow"})
		{
			bowKit.add(gear(n));
		}
		Optimizer bow = new Optimizer(bowKit, p, t);
		bow.lock(Slots.AMMO, gear("Amethyst arrow"));
		assertEquals("Amethyst arrow", bow.best(Optimizer.Group.RANGED).loadout.get(Slots.AMMO).name());
		// ...but a crossbow, which can't fire them, keeps its best bolts
		List<Gear> xbowKit = new ArrayList<>();
		for (String n : new String[]{"Rune crossbow", "Runite bolts", "Amethyst arrow"})
		{
			xbowKit.add(gear(n));
		}
		Optimizer xbow = new Optimizer(xbowKit, p, t);
		xbow.lock(Slots.AMMO, gear("Amethyst arrow"));
		Optimizer.Result xr = xbow.best(Optimizer.Group.RANGED);
		assertEquals("Rune crossbow", xr.loadout.weapon().name());
		assertEquals("Runite bolts", xr.loadout.get(Slots.AMMO).name());
		// blowpipe darts: the best by default, or the ones fixed
		List<Gear> bpKit = new ArrayList<>();
		for (String n : new String[]{"Toxic blowpipe", "Dragon dart", "Adamant dart"})
		{
			bpKit.add(gear(n));
		}
		Optimizer.Result best = new Optimizer(bpKit, p, t).best(Optimizer.Group.RANGED);
		assertEquals("Dragon dart", best.loadout.loadedDart().name());
		Optimizer fixed = new Optimizer(bpKit, p, t);
		fixed.lock(Slots.DARTS, gear("Adamant dart"));
		Optimizer.Result saved = fixed.best(Optimizer.Group.RANGED);
		assertEquals("Adamant dart", saved.loadout.loadedDart().name());
		assertTrue(saved.eval.dps < best.eval.dps);
	}

	@Test
	public void freeChargedAmmoUsesOnlyWeaponsThatUseNothingUp()
	{
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("General Graardor", null), null);
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Bow of Faerdhinen", "Twisted bow", "Dragon arrow", "Toxic blowpipe", "Dragon dart",
			"Rune crossbow", "Runite bolts"})
		{
			kit.add(gear(n));
		}
		Optimizer free = new Optimizer(kit, p, t);
		free.setFreeAmmoOnly(true);
		Optimizer.Result r = free.best(Optimizer.Group.RANGED);
		assertEquals("Bow of Faerdhinen", r.loadout.weapon().name());
		// specs that use ammo or darts aren't offered either
		for (Optimizer.SpecOption o : r.specs)
		{
			assertTrue(o.weapon.name().startsWith("Bow of Faerdhinen"));
		}
		// variants missing their ammo list borrow the base item's; free bows still fire nothing
		assertTrue(gear("Rune crossbow (or)").stats.am.length > 0 && gear("Dark bow (Deadman)").stats.am.length > 0);
		assertTrue(gear("Bow of Faerdhinen").stats.am == null || gear("Bow of Faerdhinen").stats.am.length == 0);
		// with Auto every weapon is allowed again
		Optimizer.Result any = new Optimizer(kit, p, t).best(Optimizer.Group.RANGED);
		assertTrue(any.eval.dps >= r.eval.dps);
	}

	@Test
	public void prayersOnPutABlessingInAFreeAmmoSlot()
	{
		Target t = new Target(monster("General Graardor", null), null);
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Bow of Faerdhinen", "Holy blessing", "Rada's blessing 4", "Rune crossbow",
			"Runite bolts"})
		{
			kit.add(gear(n));
		}
		// prayers on with a melee weapon or the Bowfa: the best prayer blessing goes in the ammo slot
		Optimizer prayers = new Optimizer(kit, maxed(true), t);
		Optimizer.Result melee = prayers.best(Optimizer.Group.MELEE);
		assertNotNull(melee.prayerAmmo);
		assertEquals(melee.prayerAmmo.name(), melee.loadout.get(Slots.AMMO).name());
		assertTrue(!melee.prayerAmmo.stats.firedAmmo() && melee.prayerAmmo.stats.prayer() > 0);
		// a Rada's blessing (2+) is preferred, for its teleports, even over a blessing with more prayer
		List<Gear> withCrystal = new ArrayList<>(kit);
		withCrystal.add(gear("Crystal blessing"));
		withCrystal.add(gear("Rada's blessing 2"));
		assertEquals("Rada's blessing 4", new Optimizer(withCrystal, maxed(true), t).best(Optimizer.Group.MELEE).prayerAmmo.name());
		List<Gear> lowRada = new ArrayList<>(kit);
		lowRada.removeIf(g -> g.name().equals("Rada's blessing 4"));
		lowRada.add(gear("Rada's blessing 1"));
		lowRada.add(gear("Rada's blessing 2"));
		lowRada.add(gear("Crystal blessing"));
		assertEquals("Rada's blessing 2", new Optimizer(lowRada, maxed(true), t).best(Optimizer.Group.MELEE).prayerAmmo.name());
		// without a Rada's blessing 2+, the blessing with the most prayer
		List<Gear> noRada = new ArrayList<>(kit);
		noRada.removeIf(g -> g.name().startsWith("Rada's"));
		noRada.add(gear("Crystal blessing"));
		assertEquals("Crystal blessing", new Optimizer(noRada, maxed(true), t).best(Optimizer.Group.MELEE).prayerAmmo.name());
		Optimizer.Result bowfa = prayers.best(Optimizer.Group.RANGED);
		if (bowfa.loadout.weapon().name().startsWith("Bow of Faerdhinen"))
		{
			assertNotNull(bowfa.prayerAmmo);
		}
		// a crossbow fires bolts from that slot: no blessing
		List<Gear> xbowKit = new ArrayList<>(kit.subList(2, 6));
		assertEquals(null, new Optimizer(xbowKit, maxed(true), t).best(Optimizer.Group.RANGED).prayerAmmo);
		// no prayers at all (no overhead, no offensive prayer): left alone
		Optimizer none = new Optimizer(kit, maxed(false), t);
		none.setGoal(Optimizer.Goal.MAX_DPS, DefenceCalc.Protect.NONE);
		assertEquals(null, none.best(Optimizer.Group.MELEE).prayerAmmo);
	}

	@Test
	public void equalDpsPrefersLessDamageTaken()
	{
		// Fighter torso and Blood Moon chestplate both give +4 strength: same DPS with the fang
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Osmumten's fang", "Fighter torso", "Blood Moon chestplate"})
		{
			kit.add(gear(n));
		}
		// Dagannoth Prime only uses magic: Blood Moon (+40 magic defence) beats the torso (-10)
		Optimizer prime = new Optimizer(kit, maxed(true), new Target(monster("Dagannoth Prime", null), null));
		prime.setGoal(Optimizer.Goal.MAX_DPS, DefenceCalc.Protect.NONE);
		assertEquals("Blood Moon chestplate", prime.best(Optimizer.Group.MELEE).loadout.get(Slots.BODY).name());
		// Dagannoth Rex only slashes: the torso's 85 slash defence beats Blood Moon's 80
		Optimizer rex = new Optimizer(kit, maxed(true), new Target(monster("Dagannoth Rex", null), null));
		rex.setGoal(Optimizer.Goal.MAX_DPS, DefenceCalc.Protect.NONE);
		assertEquals("Fighter torso", rex.best(Optimizer.Group.MELEE).loadout.get(Slots.BODY).name());
	}

	@Test
	public void attackMixNoteForMixedMonsters()
	{
		PlayerSetup p = maxed(true);
		Target wyrm = new Target(monster("Wyrm", null), null);
		Loadout melee = new Loadout();
		Gear whip = gear("Abyssal whip");
		melee.set(Slots.WEAPON, whip);
		melee.style = style(whip, "Lash");
		assertTrue(DefenceCalc.evaluate(melee, p, wyrm, DefenceCalc.Protect.AUTO, true).notes
			.contains("In melee range it mixes its attacks (melee, magic). The wiki doesn't say how often it uses each, so this is a range"));
		Loadout ranged = new Loadout();
		Gear bow = gear("Bow of Faerdhinen", "Inactive");
		ranged.set(Slots.WEAPON, bow);
		ranged.style = CombatStyle.forCategory(bow.stats.category()).get(0);
		assertTrue(DefenceCalc.evaluate(ranged, p, wyrm, DefenceCalc.Protect.AUTO, true).notes
			.contains("Out of melee range: only its magic attack can reach you"));
		// single-style monsters get no note
		for (String n : DefenceCalc.evaluate(melee, p, new Target(monster("Dagannoth Rex", null), null), DefenceCalc.Protect.AUTO,
			true).notes)
		{
			assertTrue(!n.contains("mixes") && !n.contains("Out of melee range"));
		}
	}

	@Test
	public void bossPhasesAreListedApart()
	{
		assertEquals(Arrays.asList("Abyssal Sire (Phase 1)", "Abyssal Sire (Phase 2)", "Abyssal Sire (Phase 3 (stage 1))",
			"Abyssal Sire (Phase 3 (stage 2))"), listed("Abyssal Sire"));
		assertEquals(Arrays.asList("TzKal-Zuk (Enraged)", "TzKal-Zuk (Normal)"), listed("TzKal-Zuk"));
		assertEquals(4, listed("Galvek").size());
		assertEquals(9, listed("Verzik Vitur").size());
		// the same fight before and after the quest, and look-alikes that aren't bosses, are still listed once
		assertEquals(Arrays.asList("Brutus (Charging)", "Brutus (Post-quest / Quest)"), listed("Brutus"));
		assertEquals(Collections.singletonList("Wyrm"), listed("Wyrm"));
		assertEquals("Same stats as: Attacking, Idle", monster("Wyrm", "Idle").mergedNote());
		for (Monster m : data.getMonsters())
		{
			assertTrue(m.displayName(), !m.bo || m.mergedKeys == null
				|| Arrays.asList("Brutus", "Demonic Brutus", "Dagon'hai Monk", "Me").contains(m.n));
		}
		// a moment when it can't be damaged isn't listed, and a saved choice of it still finds the boss
		for (String warden : new String[]{"Tumeken's Warden", "Elidinis' Warden"})
		{
			assertEquals(Arrays.asList(warden + " (Active)", warden + " (Core-ejected)", warden + " (Damaged)", warden + " (Enraged)"),
				listed(warden));
		}
		assertTrue(monster("Tumeken's Warden", "Damaged").matches("11764|Invulnerable"));
		assertFalse(monster("Tumeken's Warden", "Enraged").matches("11764|Invulnerable"));
	}

	private static List<String> listed(String name)
	{
		return data.getMonsters().stream().filter(m -> m.n.equals(name)).map(Monster::displayName).collect(Collectors.toList());
	}

	private static int phaseHp(String name, String version, String picked)
	{
		return new Target(monster(name, version), null, null, picked).hp;
	}

	@Test
	public void phasesCoverTheirShareOfTheHp()
	{
		for (String head : new String[]{"Serpentine", "Electric", "Fire", "Extinguished"})
		{
			assertEquals(275, phaseHp("Alchemical Hydra", head, null));
		}
		// phases that follow each other add up to the whole boss
		assertEquals(425, phaseHp("Abyssal Sire", "Phase 2", null) + phaseHp("Abyssal Sire", "Phase 3 (stage 1)", null)
			+ phaseHp("Abyssal Sire", "Phase 3 (stage 2)", null));
		assertEquals(2500, phaseHp("Yama", "Normal", null) + phaseHp("Yama", "Phase 3", null));
		assertEquals(1200, phaseHp("TzKal-Zuk", "Normal", null) + phaseHp("TzKal-Zuk", "Enraged", null));
		assertEquals(580, phaseHp("Zebak", "Normal", null) + phaseHp("Zebak", "Enraged", null));
		assertEquals(5250, phaseHp("Ocellus", "Phase 3", "Phase 3") + phaseHp("Ocellus", "Phase 3", "Phase 4 Standard"));
		// bosses whose health comes back: the Wardens by 20% and hard mode Verzik by 30%, both at 5%
		assertEquals(220, phaseHp("Tumeken's Warden", "Enraged", null));
		// each of the Wardens' four skull sets takes 5.3% (46) off before that
		for (String warden : new String[]{"Tumeken's Warden", "Elidinis' Warden"})
		{
			assertEquals(836 - 4 * 46, phaseHp(warden, "Damaged", null));
		}
		Target damaged = new Target(monster("Tumeken's Warden", "Damaged"), null);
		assertEquals(880, damaged.healthNow());
		assertEquals("just before the first set", 705, damaged.atHp(damaged.hp - 175).healthNow());
		assertEquals("and after it", 704 - 46, damaged.atHp(damaged.hp - 176).healthNow());
		assertEquals("after the last one", 176 - 46, damaged.atHp(176 - 46 - 44).healthNow());
		assertEquals(45, damaged.atHp(1).healthNow());
		// (her HP is scaled down to 2,625 for a solo raid)
		assertEquals(2625, phaseHp("Verzik Vitur", "Normal mode, Phase 3", null));
		assertEquals(2625 * 130 / 100, phaseHp("Verzik Vitur", "Hard mode, Phase 3", null));
		// a choice in the Fight phase box: Araxxor is enraged for his last quarter
		assertEquals(1020, phaseHp("Araxxor", null, "Standard"));
		assertEquals(255, phaseHp("Araxxor", null, "Enraged"));
		// forms with HP of their own keep all of it
		assertEquals(255, phaseHp("Kalphite Queen", "Airborne", null));

		// raid scaling comes first
		Target.Raid raid = new Target.Raid();
		raid.toaInvocation = 300;
		Target enraged = new Target(monster("Zebak", "Enraged"), null, raid);
		assertEquals(enraged.fullHp / 4, enraged.hp);
		assertTrue(enraged.fullHp > 580);
		// and the kill time is for that HP
		Loadout whip = wear("Flick", "Abyssal whip");
		Target fire = new Target(monster("Alchemical Hydra", "Fire"), null);
		DpsCalc.Eval e = DpsCalc.evaluate(whip, maxed(true), fire, false, true);
		assertEquals(DpsCalc.timeToKill(e, 275), DpsCalc.timeToKill(whip, maxed(true), fire, e), 1e-9);
	}

	@Test
	public void rubyBoltsUseTheHealthTheBossHasLeft()
	{
		Loadout l = wear("Rapid", "Armadyl crossbow", "Ruby dragon bolts (e)");
		// 20% of the health left, up to 100: Galvek starts his last phase with 300 of his 1,200
		assertTrue(rubyNote(l, "Yama", "Normal").contains("(100 damage at the start of this phase)"));
		assertTrue(rubyNote(l, "Galvek", "Water").contains("(100 damage at the start of this phase)"));
		assertTrue(rubyNote(l, "Galvek", "Earth").contains("(60 damage at the start of this phase)"));
		assertTrue(rubyNote(l, "General Graardor", null).contains("(51 damage at full HP)"));
		// a stretch at high health does more per attack than the last one, with everything else the same
		Target water = new Target(monster("Galvek", "Water"), null);
		Target earth = new Target(monster("Galvek", "Earth"), null);
		assertEquals(water.hp, earth.hp);
		DpsCalc.Eval atWater = DpsCalc.evaluate(l, maxed(true), water, false, true);
		DpsCalc.Eval atEarth = DpsCalc.evaluate(l, maxed(true), earth, false, true);
		assertTrue(DpsCalc.timeToKill(l, maxed(true), water, atWater) < DpsCalc.timeToKill(l, maxed(true), earth, atEarth));
	}

	private static String rubyNote(Loadout l, String name, String version)
	{
		return String.join("\n", DpsCalc.evaluate(l, maxed(true), new Target(monster(name, version), null), false, true).notes);
	}

	@Test
	public void phasesOnlyCountTheAttacksUsedInThem()
	{
		Loadout l = wear("Flick", "Abyssal whip");
		assertTrue(incoming(l, "Abyssal Sire", "Phase 2").modelled);
		for (String still : new String[]{"Phase 1", "Phase 3 (stage 1)", "Phase 3 (stage 2)"})
		{
			assertFalse(still, incoming(l, "Abyssal Sire", still).modelled);
			assertNotNull(still, monster("Abyssal Sire", still).nt);
		}
		// the Sire can't be killed in phase 1, so there's nothing to plan specs for; the systems you do kill are listed
		String[] owned = {"Abyssal whip", "Dragon claws", "Elder maul"};
		assertEquals(null, new Optimizer(kit(owned), maxed(true), new Target(monster("Abyssal Sire", "Phase 1"), null))
			.best(Optimizer.Group.MELEE).specPlan);
		assertNotNull(new Optimizer(kit(owned), maxed(true), new Target(monster("Abyssal Sire", "Phase 2"), null))
			.best(Optimizer.Group.MELEE).specPlan);
		assertTrue(monster("Respiratory system", null).bo);
		assertEquals(Arrays.asList("melee", "magic"), styles("Galvek", "Fire"));
		assertEquals(Arrays.asList("ranged", "magic"), styles("Galvek", "Water"));
		assertEquals(Arrays.asList("ranged", "magic"), styles("Maggot King", "Far"));
		assertEquals("up close he only slams, which you dodge", null, monster("Maggot King", "Nearby").ak);
	}

	private static DefenceCalc.Incoming incoming(Loadout l, String name, String version)
	{
		return DefenceCalc.evaluate(l, maxed(true), new Target(monster(name, version), null), DefenceCalc.Protect.AUTO, true);
	}

	private static List<String> styles(String name, String version)
	{
		return monster(name, version).ak.stream().map(a -> a.p).distinct().collect(Collectors.toList());
	}

	@Test
	public void fixedAmmoCanBeWornOnEveryStyle()
	{
		Target t = new Target(monster("General Graardor", null), null);
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Rune arrow", "Rada's blessing 4"})
		{
			kit.add(gear(n));
		}
		// normally the arrows aren't worn with a melee weapon: the blessing goes there instead
		Optimizer normal = new Optimizer(kit, maxed(true), t);
		normal.lock(Slots.AMMO, gear("Rune arrow"));
		assertEquals("Rada's blessing 4", normal.best(Optimizer.Group.MELEE).loadout.get(Slots.AMMO).name());
		// "Wear it on every style": the arrows stay on for a weapon switch, and no blessing is added
		Optimizer everywhere = new Optimizer(kit, maxed(true), t);
		everywhere.lock(Slots.AMMO, gear("Rune arrow"));
		everywhere.setAmmoEverywhere(true);
		Optimizer.Result r = everywhere.best(Optimizer.Group.MELEE);
		assertEquals("Rune arrow", r.loadout.get(Slots.AMMO).name());
		assertEquals(null, r.prayerAmmo);
	}

	@Test
	public void wikiCalculatorExtrasForDamageTakenAndNotes()
	{
		PlayerSetup p = maxed(true);
		Loadout l = new Loadout();
		Gear whip = gear("Abyssal whip");
		l.set(Slots.WEAPON, whip);
		l.style = style(whip, "Lash");
		// a Neitiznot shield caps troll throwers' rocks at 2
		Target troll = new Target(monster("Thrower Troll", null), null);
		double without = DefenceCalc.evaluate(l, p, troll, DefenceCalc.Protect.NONE, false).dps;
		Loadout shield = l.copy();
		shield.set(Slots.SHIELD, gear("Neitiznot shield"));
		DefenceCalc.Incoming with = DefenceCalc.evaluate(shield, p, troll, DefenceCalc.Protect.NONE, true);
		assertTrue(with.dps < without);
		assertTrue(with.notes.contains("Neitiznot shield: troll rocks hit at most 2"));
		// effects the wiki calculator doesn't model are noted rather than silently left out
		Loadout recoil = l.copy();
		recoil.set(Slots.RING, gear("Ring of recoil"));
		assertTrue(DpsCalc.evaluate(recoil, p, troll, false, true).notes.contains("Recoil damage isn't counted"));
	}

	@Test
	public void weaponSwitchAndExport() throws Exception
	{
		Target t = new Target(monster("General Graardor", null), null);
		List<Gear> kit = new ArrayList<>();
		for (String n : new String[]{"Abyssal whip", "Rune crossbow", "Runite bolts", "Rada's blessing 4", "Dragon claws"})
		{
			kit.add(gear(n));
		}
		Optimizer opt = new Optimizer(kit, maxed(true), t);
		opt.setWeaponSwitch(Optimizer.Group.RANGED);
		Optimizer.Result r = opt.best(Optimizer.Group.MELEE);
		// the melee setup gets a ranged switch, and its bolts take the ammo slot (no blessing)
		assertEquals("Abyssal whip", r.loadout.weapon().name());
		assertNotNull(r.weaponSwitch);
		assertEquals("Rune crossbow", r.weaponSwitch.weapon.name());
		assertEquals("Runite bolts", r.weaponSwitch.ammo.name());
		assertEquals("Runite bolts", r.loadout.get(Slots.AMMO).name());
		assertTrue(r.weaponSwitch.eval.dps > 0);
		// carried: the spec weapon and the switch weapon; all items: worn + carried
		List<String> carried = new ArrayList<>();
		r.carried().forEach(g -> carried.add(g.name()));
		assertTrue(carried.contains("Rune crossbow"));
		assertTrue(r.allItems().size() >= carried.size() + 2);
		// no switch for the same style, none when switched off
		assertEquals(null, opt.best(Optimizer.Group.RANGED).weaponSwitch);
		assertEquals(null, new Optimizer(kit, maxed(true), t).best(Optimizer.Group.MELEE).weaponSwitch);

		// Inventory Setups import text: {"setup": {name, inv[28], eq[14], hc}, "layout": []}
		com.google.gson.JsonObject json = new Gson().fromJson(
			com.bisfinder.SetupExport.inventorySetups(new Gson(), "BIS: test", "notes", r), com.google.gson.JsonObject.class);
		com.google.gson.JsonObject setup = json.getAsJsonObject("setup");
		assertEquals("BIS: test", setup.get("name").getAsString());
		assertEquals(14, setup.getAsJsonArray("eq").size());
		assertEquals(28, setup.getAsJsonArray("inv").size());
		assertEquals(r.loadout.weapon().displayId, setup.getAsJsonArray("eq").get(Slots.WEAPON).getAsJsonObject().get("id").getAsInt());
		assertTrue(setup.getAsJsonArray("eq").get(Slots.HEAD).isJsonNull());
		assertEquals(r.carried().get(0).displayId, setup.getAsJsonArray("inv").get(0).getAsJsonObject().get("id").getAsInt());
		assertTrue(setup.has("hc") && json.getAsJsonArray("layout").size() == 0);
	}

	@Test
	public void chargeAddsTenToGodSpellWithCape()
	{
		Loadout l = new Loadout();
		Gear staff = gear("Saradomin staff");
		l.set(Slots.WEAPON, staff);
		l.set(Slots.CAPE, gear("Imbued Saradomin cape"));
		l.style = style(staff, "Spell");
		l.spell = Spell.SARADOMIN_STRIKE;
		PlayerSetup p = maxed(false);
		Target t = new Target(monster("Araxxor", null), null);
		int plain = DpsCalc.evaluate(l, p, t, false, true).maxHit;
		p.charge = true;
		int charged = DpsCalc.evaluate(l, p, t, false, true).maxHit;
		System.out.printf("Saradomin Strike: %d -> %d with Charge%n", plain, charged);
		assertTrue(plain >= 20 && charged >= plain + 10);
		l.spell = Spell.FLAMES_OF_ZAMORAK; // wrong staff
		assertEquals(0, DpsCalc.evaluate(l, p, t, false, true).maxHit);
	}

	@Test
	public void optimizerPicksTomeForMatchingSpell()
	{
		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Kodai wand"));
		owned.add(gear("Tome of Fire", "Charged"));
		owned.add(gear("Mage's book"));
		Optimizer.Result r = new Optimizer(owned, maxed(true), new Target(monster("Araxxor", null), null)).best(Optimizer.Group.MAGIC);
		System.out.printf("Araxxor magic shield: %s with %s, notes %s%n", r.loadout.get(Slots.SHIELD).name(), r.loadout.spell, r.eval.notes);
		assertEquals("Tome of Fire", r.loadout.get(Slots.SHIELD).name());
		assertEquals("fire", r.loadout.spell.element);

		// Tome of Water: +20% accuracy and +10% damage on water spells
		Loadout l = new Loadout();
		Gear kodai = gear("Kodai wand");
		l.set(Slots.WEAPON, kodai);
		l.style = style(kodai, "Spell");
		l.spell = Spell.WATER_SURGE;
		Target t = new Target(monster("Araxxor", null), null);
		DpsCalc.Eval without = DpsCalc.evaluate(l, maxed(true), t, false, true);
		l.set(Slots.SHIELD, gear("Tome of Water", "Charged"));
		DpsCalc.Eval with = DpsCalc.evaluate(l, maxed(true), t, false, true);
		assertTrue(with.notes.toString(), with.notes.stream().anyMatch(n -> n.startsWith("Tome of Water: +20% accuracy")));
		assertTrue(with.accuracy > without.accuracy && with.maxHit > without.maxHit);
	}

	@Test
	public void yamaMagicMatchesWikiCalculator()
	{
		// Purging staff + Dark Demonbane + Mark of Darkness, no prayer or potion, as the wiki calculator (Tank using magic)
		Loadout l = new Loadout();
		Gear staff = gear("Purging staff");
		l.set(Slots.WEAPON, staff);
		l.style = style(staff, "Spell");
		l.spell = Spell.DARK_DEMONBANE;
		PlayerSetup p = maxed(false);
		p.markOfDarkness = true;
		Target t = new Target(monster("Yama", "Normal"), null);
		assertEquals(60, t.defBonus[3]);
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, true);

		long atk = (long) (99 + 9) * (staff.stats.magic() + 64);
		atk += atk * (80 * 120 / 100) / 100; // demonbane 40% x2 (Purging staff), Yama 120% vulnerable
		long def = (long) (250 + 9) * (60 + 64);
		double acc = atk > def ? 1 - (def + 2.0) / (2.0 * (atk + 1)) : atk / (2.0 * (def + 1));
		int base = 30 + 30 * staff.stats.magicDmg() / 1000;
		int max = base + (base * 50 / 100) * 120 / 100;
		System.out.printf("Yama purging: acc %.4f (hand %.4f), max %d (hand %d), dps %.3f%n", e.accuracy, acc, e.maxHit, max, e.dps);
		assertEquals(acc, e.accuracy, 1e-9);
		assertEquals(max, e.maxHit);

		// Auto prayer assumes switching against Yama's ranged and magic attacks
		DefenceCalc.Incoming in = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, true);
		assertEquals(DefenceCalc.Protect.SWITCH, in.prayer);
		assertEquals(0, in.dps, 1e-9);
	}

	private static DpsCalc.Eval cast(String staff, Spell spell, PlayerSetup p, String monster, String version)
	{
		Loadout l = new Loadout();
		Gear w = gear(staff);
		l.set(Slots.WEAPON, w);
		l.style = style(w, "Spell");
		l.spell = spell;
		return DpsCalc.evaluate(l, p, new Target(monster(monster, version), null), false, true);
	}

	@Test
	public void fragmentsAddTwoToTheirElement()
	{
		PlayerSetup p = maxed(false);
		int fire = cast("Kodai wand", Spell.FIRE_SURGE, p, "Abyssal demon", "Standard").maxHit;
		int water = cast("Kodai wand", Spell.WATER_SURGE, p, "Abyssal demon", "Standard").maxHit;
		p.fragmentFire = true;
		int fireFrag = cast("Kodai wand", Spell.FIRE_SURGE, p, "Abyssal demon", "Standard").maxHit;
		int waterNoFrag = cast("Kodai wand", Spell.WATER_SURGE, p, "Abyssal demon", "Standard").maxHit;
		Gear kodai = gear("Kodai wand");
		// base 24 -> 26 before the magic damage bonus (Kodai)
		assertEquals(26 + 26 * kodai.stats.magicDmg() / 1000, fireFrag);
		assertEquals(24 + 24 * kodai.stats.magicDmg() / 1000, fire);
		assertEquals(water, waterNoFrag);
	}

	@Test
	public void tumekensShadowIsStrongerInsideToa()
	{
		PlayerSetup p = maxed(false);
		Loadout l = new Loadout();
		Gear shadow = gear("Tumeken's shadow", "Charged");
		l.set(Slots.WEAPON, shadow);
		l.style = CombatStyle.forCategory(shadow.stats.category()).get(0);
		DpsCalc.Eval out = DpsCalc.evaluate(l, p, new Target(monster("Abyssal demon", "Standard"), null), false, true);
		DpsCalc.Eval in = DpsCalc.evaluate(l, p, new Target(monster("Akkha", null), null), false, true);
		int base = 99 / 3 + 1;
		int dmg = shadow.stats.magicDmg();
		assertEquals(base + base * Math.min(1000, dmg * 3) / 1000, out.maxHit);
		assertEquals(base + base * Math.min(1000, dmg * 4) / 1000, in.maxHit);
	}

	@Test
	public void avariceBoostsAgainstRevenants()
	{
		Loadout l = new Loadout();
		Gear whip = gear("Abyssal whip");
		l.set(Slots.WEAPON, whip);
		l.style = style(whip, "Lash");
		PlayerSetup p = maxed(false);
		Target rev = new Target(monster("Revenant knight", null), null);
		int plain = DpsCalc.evaluate(l, p, rev, false, true).maxHit;
		l.set(Slots.NECK, gear("Amulet of avarice"));
		int avarice = DpsCalc.evaluate(l, p, rev, false, true).maxHit;
		p.forinthrySurge = true;
		int surge = DpsCalc.evaluate(l, p, rev, false, true).maxHit;
		System.out.printf("Revenant knight whip max: %d, avarice %d, surge %d%n", plain, avarice, surge);
		assertTrue(avarice > plain && surge > avarice);
	}

	@Test
	public void vardorvisKillTimeAccountsForFallingDefence()
	{
		Loadout l = new Loadout();
		Gear whip = gear("Abyssal whip");
		l.set(Slots.WEAPON, whip);
		l.style = style(whip, "Lash");
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("Vardorvis", "Post-quest"), null);
		assertEquals(215, t.defence);
		assertEquals(145, t.atHp(0).defence);
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, false, true);
		double flat = DpsCalc.timeToKill(e, t.hp);
		double scaled = DpsCalc.timeToKill(l, p, t, e);
		System.out.printf("Vardorvis whip TTK: %.1fs at full-HP defence, %.1fs with falling defence%n", flat, scaled);
		assertTrue(scaled < flat);
	}

	@Test
	public void bossDamageRules()
	{
		PlayerSetup p = maxed(false);
		// Tekton takes a fifth of magic damage
		DpsCalc.Eval tekton = cast("Kodai wand", Spell.FIRE_SURGE, p, "Tekton", "Normal");
		assertTrue(tekton.notes.toString(), tekton.notes.stream().anyMatch(n -> n.startsWith("Tekton")));
		// Fire Warrior of Lesarkus only takes damage from ice arrows
		assertEquals(0, cast("Kodai wand", Spell.FIRE_SURGE, p, "Fire Warrior of Lesarkus", null).dps, 1e-9);
		// Scurrius's giant rats die in one hit
		Loadout l = new Loadout();
		Gear whip = gear("Abyssal whip");
		l.set(Slots.WEAPON, whip);
		l.style = style(whip, "Lash");
		DpsCalc.Eval rat = DpsCalc.evaluate(l, p, new Target(monster("Giant rat (Scurrius)", null), null), false, true);
		assertEquals(1.0, rat.accuracy, 1e-9);
	}

	@Test
	public void sanguinestiAndTwinflameExtras()
	{
		PlayerSetup p = maxed(false);
		Loadout l = new Loadout();
		Gear sang = gear("Sanguinesti staff", "Charged");
		l.set(Slots.WEAPON, sang);
		l.style = CombatStyle.forCategory(sang.stats.category()).get(0);
		DpsCalc.Eval e = DpsCalc.evaluate(l, p, new Target(monster("Abyssal demon", "Standard"), null), false, true);
		int base = 99 / 3;
		int max = base + base * sang.stats.magicDmg() / 1000;
		assertEquals(max + 8, e.maxHit); // 20% chance of +8

		DpsCalc.Eval twin = cast("Twinflame staff", Spell.FIRE_BOLT, p, "Abyssal demon", "Standard");
		assertTrue(twin.notes.toString(), twin.notes.stream().anyMatch(n -> n.startsWith("Twinflame")));
	}

	@Test
	public void phasesChangeTheFight()
	{
		PlayerSetup p = maxed(true);
		Monster td = monster("Tormented Demon", "1");
		assertEquals("Shielded", new Target(td, null).phase);

		// Tormented Demon: unshielded removes the 20% reduction, always hits, and slow crush gets bonus damage
		Loadout maul = new Loadout();
		Gear em = gear("Elder maul");
		maul.set(Slots.WEAPON, em);
		maul.style = style(em, "Pound");
		DpsCalc.Eval shielded = DpsCalc.evaluate(maul, p, new Target(td, null, null, "Shielded"), false, true);
		DpsCalc.Eval open = DpsCalc.evaluate(maul, p, new Target(td, null, null, "Unshielded"), false, true);
		System.out.printf("TD elder maul: shielded %.3f dps, unshielded %.3f dps (max %d -> %d)%n", shielded.dps, open.dps, shielded.maxHit, open.maxHit);
		assertEquals(1.0, open.accuracy, 1e-9);
		assertTrue(open.dps > shielded.dps * 1.5);

		// Araxxor enraged: +35 defence
		Monster arax = monster("Araxxor", null);
		assertEquals(new Target(arax, null).defence + 35, new Target(arax, null, null, "Enraged").defence);

		// Yama: -30 magic defence when the tank isn't using magic
		assertEquals(-30, new Target(monster("Yama", "Normal"), null, null, "Tank not using magic").defBonus[3]);

		// Royal Titans: 6x ranged accuracy from outside melee range
		Loadout bow = new Loadout();
		Gear bowfa = gear("Bow of Faerdhinen", "Inactive");
		bow.set(Slots.WEAPON, bowfa);
		bow.style = CombatStyle.forCategory(bowfa.stats.category()).get(0);
		Monster branda = monster("Branda the Fire Queen", null);
		double near = DpsCalc.evaluate(bow, p, new Target(branda, null), false, true).accuracy;
		double far = DpsCalc.evaluate(bow, p, new Target(branda, null, null, "Out of Melee Range"), false, true).accuracy;
		System.out.printf("Branda bowfa accuracy: %.4f in melee range, %.4f out of it%n", near, far);
		assertTrue(far > near);

		// the phase survives the HP-by-HP time to kill
		assertEquals("Unshielded", new Target(td, null, null, "Unshielded").atHp(10).phase);
	}

	@Test
	public void meleeSpecsOnlyWhereMeleeReaches()
	{
		assertTrue(!DpsCalc.meleeSpecsCanHit(monster("Zulrah", "Serpentine")));
		assertTrue(!DpsCalc.meleeSpecsCanHit(monster("Kree'arra", null)));
		assertTrue(!DpsCalc.meleeSpecsCanHit(monster("Kraken", "Kraken")));
		assertTrue(DpsCalc.meleeSpecsCanHit(monster("Araxxor", null)));
		assertTrue(DpsCalc.meleeSpecsCanHit(monster("General Graardor", null)));
	}

	@Test
	public void newVariantsUseTheirBaseItem()
	{
		assertEquals("Abyssal whip", data.byName("Abyssal whip").n);
		assertEquals("Abyssal whip", data.byName("Abyssal whip (deadman)").n);
		assertEquals(null, data.byName("Totally new item"));
	}

	@Test
	public void newItemsFromRuneLiteStatsAreUsed()
	{
		// a made-up new helmet, built the way the plugin builds one from RuneLite's item stats
		Equip helm = new Equip();
		helm.id = 999999;
		helm.n = "Brand new helm";
		helm.s = "head";
		helm.o = new int[]{0, 40, 0, 0, 0};
		helm.b = new int[]{12, 0, 0, 0};
		helm.d = new int[]{0, 0, 0, 0, 0};
		helm.fromRuneLite = true;

		List<Gear> owned = new ArrayList<>();
		owned.add(gear("Abyssal whip"));
		owned.add(gear("Neitiznot faceguard"));
		owned.add(new Gear(helm.id, helm.n, helm));
		Optimizer.Result r = new Optimizer(owned, maxed(true), new Target(monster("General Graardor", null), null)).best(Optimizer.Group.MELEE);
		assertEquals("Brand new helm", r.loadout.get(Slots.HEAD).name());
		assertTrue(r.eval.notes.toString(), r.eval.notes.stream().anyMatch(n -> n.startsWith("Brand new helm: new item")));
	}

	/** The owned items with these names. */
	private static List<Gear> kit(String... names)
	{
		List<Gear> out = new ArrayList<>();
		for (String n : names)
		{
			out.add(gear(n));
		}
		return out;
	}

	/** A maxed player with a super combat and Zeal. */
	private static PlayerSetup zeal()
	{
		PlayerSetup p = maxed(false);
		p.attack = p.strength = 118;
		p.meleeAccuracyPct = 125;
		p.meleeStrengthPct = 128;
		return p;
	}

	@Test
	public void crimsonKistenSpecMatchesTheWikisRanges()
	{
		PlayerSetup p = zeal();
		Loadout l = wear("Pummel", "Crimson kisten", "Inquisitor's great helm", "Inquisitor's hauberk", "Inquisitor's plateskirt",
			"Amulet of rancour", "Infernal cape", "Ferocious gloves", "Ultor ring");
		Target sarachnis = new Target(monster("Sarachnis", null), null);
		DpsCalc.Eval normal = DpsCalc.evaluate(l, p, sarachnis, false, true);
		DpsCalc.Eval spec = DpsCalc.evaluate(l, p, sarachnis, true, true);
		double a = normal.accuracy;
		int max = normal.maxHit;
		int[] ways = {4, 6, 4, 1};
		double expected = 0;
		for (int i = 0; i < 4; i++)
		{
			// 70-110%, 90-130%, 110-150% and 130-170% of the max hit, ends rounded down
			expected += ways[i] * Math.pow(a, i + 1) * Math.pow(1 - a, 3 - i) * (max * (70 + 20 * i) / 100 + max * (110 + 20 * i) / 100) / 2.0;
		}
		System.out.printf("Kisten vs Sarachnis: acc %.4f max %d spec avg %.3f max %d%n", a, max, spec.expected, spec.maxHit);
		assertEquals(expected, spec.expected, 1e-9);
		assertEquals(max * 170 / 100, spec.maxHit);
		assertEquals("all four rolls miss", Math.pow(1 - a, 4), spec.damagePmf[0], 1e-9);
	}

	@Test
	public void crimsonKistenOnlyLeadsWhenClearlyFaster()
	{
		String[] worn = {"Obligator", "Inquisitor's great helm", "Inquisitor's hauberk", "Inquisitor's plateskirt",
			"Amulet of rancour", "Infernal cape", "Ferocious gloves", "Ultor ring", "Crimson kisten"};
		Target t = new Target(monster("Sarachnis", null), null);
		List<Gear> both = kit(worn);
		both.add(gear("Dragon claws"));
		SpecPlanner.Recommendation close = new Optimizer(both, zeal(), t).best(Optimizer.Group.MELEE).specPlan;
		System.out.printf("Sarachnis: %s %.2fs, %s %.2fs%n", close.best.describe(), close.best.ttk, close.others.get(0).describe(),
			close.others.get(0).ttk);
		assertTrue(close.best.specs.stream().allMatch(o -> o.weapon.name().equals("Dragon claws")));
		assertTrue(close.others.get(0).specs.stream().allMatch(o -> o.weapon.name().equals("Crimson kisten")));
		// much better than a weak spec, so there it does lead
		List<Gear> weak = kit(worn);
		weak.add(gear("Dragon mace"));
		SpecPlanner.Recommendation clear = new Optimizer(weak, zeal(), t).best(Optimizer.Group.MELEE).specPlan;
		assertTrue(clear.best.specs.stream().anyMatch(o -> o.weapon.name().equals("Crimson kisten")));
	}

	@Test
	public void specStepsAddUpToTheTimeSaved()
	{
		String[] worn = {"Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Amulet of torture", "Infernal cape",
			"Ferocious gloves", "Avernic defender"};
		Target t = new Target(monster("Sol Heredit", null), null);
		List<Gear> maul = kit(worn);
		maul.add(gear("Elder maul"));
		SpecPlanner.Recommendation r = new Optimizer(maul, zeal(), t).best(Optimizer.Group.MELEE).specPlan;
		assertEquals(2, r.best.steps.size());
		SpecPlanner.Step first = r.best.steps.get(0);
		SpecPlanner.Step second = r.best.steps.get(1);
		System.out.printf("Sol Heredit: 2 mauls save %.2fs (1st %.2fs, 2nd %.2fs if it lands)%n", r.saves(r.best), first.saves, second.saves);
		assertFalse(first.afterLanding);
		assertTrue(second.afterLanding);
		// the first step alone is what a one-spec plan saves
		Optimizer single = new Optimizer(maul, zeal(), t);
		single.setMaxSpecs(1);
		SpecPlanner.Recommendation one = single.best(Optimizer.Group.MELEE).specPlan;
		assertEquals(one.saves(one.best), first.saves, 1e-6);
		assertTrue("a second maul adds less than the first", second.saves > 0 && second.saves < first.saves);

		List<Gear> claws = kit(worn);
		claws.add(gear("Dragon claws"));
		SpecPlanner.Recommendation c = new Optimizer(claws, zeal(), t).best(Optimizer.Group.MELEE).specPlan;
		double sum = c.best.steps.stream().mapToDouble(s -> s.saves).sum() + c.best.later.stream().mapToDouble(s -> s.saves).sum();
		assertEquals("damage specs add up", c.saves(c.best), sum, 1e-6);
	}

	@Test
	public void someMonstersOnlyMeleeUpClose()
	{
		Loadout close = wear("Flick", "Abyssal whip", "Torva platebody");
		Loadout far = wear("Rapid", "Rune crossbow");
		PlayerSetup p = maxed(true);
		for (String name : new String[]{"Sarachnis", "Venenatis", "Spindel", "Dark beast", "Night beast", "Lava Strykewyrm"})
		{
			Target t = new Target(monster(name, null), null);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(close, p, t, DefenceCalc.Protect.AUTO, true);
			assertEquals(name, DefenceCalc.Protect.MELEE, in.prayer);
			if (!name.equals("Sarachnis")) // her magic spawns still hurt: see sarachnisSpawnsCountInDamageTaken
			{
				assertEquals(name, 0, in.dps, 1e-9);
			}
			assertTrue(name, DefenceCalc.evaluate(far, p, t, DefenceCalc.Protect.AUTO, true).prayer != DefenceCalc.Protect.MELEE);
		}
		// prayer only takes part of the edge off these
		for (String name : new String[]{"Callisto", "Artio"})
		{
			Target t = new Target(monster(name, null), null);
			double prayed = DefenceCalc.evaluate(close, p, t, DefenceCalc.Protect.MELEE, true).dps;
			double open = DefenceCalc.evaluate(close, p, t, DefenceCalc.Protect.NONE, true).dps;
			assertEquals(name, DefenceCalc.Protect.MELEE, DefenceCalc.evaluate(close, p, t, DefenceCalc.Protect.AUTO, true).prayer);
			assertEquals(name, 0.5, prayed / open, 1e-9);
		}
		// these mix their attacks, with melee twice as often as the rest
		for (String name : new String[]{"General Graardor", "K'ril Tsutsaroth"})
		{
			Target t = new Target(monster(name, null), null);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(close, p, t, DefenceCalc.Protect.AUTO, true);
			assertEquals(name, DefenceCalc.Protect.MELEE, in.prayer);
			assertTrue(name + in.notes, in.notes.stream().anyMatch(n -> n.contains("melee 67%") && n.contains("33%")));
		}
		// Corp melees 40% of the time; the wiki advises Protect from Magic
		assertEquals(DefenceCalc.Protect.MAGIC, DefenceCalc.evaluate(close, p, new Target(monster("Corporeal Beast", null), null),
			DefenceCalc.Protect.AUTO, true).prayer);
		// Vorkath mixes his attacks up close
		assertTrue(DefenceCalc.evaluate(close, p, new Target(monster("Vorkath", null), null), DefenceCalc.Protect.AUTO, true).dps > 0);
	}

	/** One random total from a damage distribution. */
	private static int roll(double[] pmf, java.util.Random rnd)
	{
		double x = rnd.nextDouble();
		for (int d = 0; d < pmf.length; d++)
		{
			x -= pmf[d];
			if (x < 0)
			{
				return d;
			}
		}
		return pmf.length - 1;
	}

	/**
	 * Average kill time of {@code kills} fights played out attack by attack: the plan's opening, then each later spec on the
	 * first attack once its energy is back. The monster's Defence is followed level by level as it comes back. Only for
	 * damage specs, Elder maul, Dragon warhammer and Bandos godsword.
	 */
	private static double simulate(Optimizer.Result r, PlayerSetup p, Target t, int energy, int regenTicks, int kills)
	{
		SpecPlanner.Plan plan = r.specPlan.best;
		Map<String, DpsCalc.Eval> evals = new HashMap<>();
		java.util.Random rnd = new java.util.Random(7);
		double total = 0;
		for (int k = 0; k < kills; k++)
		{
			int def = t.defence;
			double levelBack = t.regainTicks() * rnd.nextDouble();
			int hp = t.hp;
			double ticks = 0;
			int left = energy;
			int next = 0;
			int regens = 0;
			List<Double> burns = new ArrayList<>(); // when each 1 damage lands
			double dead = -1;
			while (dead < 0)
			{
				while ((regens + 1) * regenTicks <= ticks)
				{
					regens++;
					left = Math.min(100, left + 10);
				}
				for (; levelBack <= ticks; levelBack += t.regainTicks())
				{
					def = Math.min(t.defence, def + 1);
				}
				Optimizer.SpecOption o = next < plan.specs.size() && left >= plan.specs.get(next).cost ? plan.specs.get(next) : null;
				Loadout worn = o == null ? r.loadout : o.loadout;
				int now = DpsCalc.hpDependent(worn, t) ? hp : t.hp;
				Target.Reductions red = new Target.Reductions();
				red.bgsDamage = t.defence - def;
				DpsCalc.Eval e = evals.computeIfAbsent((o == null ? "main" : o.weapon.name()) + def + "|" + now, x ->
					DpsCalc.evaluate(worn, p, now == t.hp ? t.withReductions(red) : t.withReductions(red).atHp(now), o != null, true));
				int dmg = roll(e.damagePmf, rnd);
				hp -= dmg;
				double until = ticks + e.speed;
				if (o != null)
				{
					left -= o.cost;
					next++;
					String name = o.weapon.name();
					def -= dmg == 0 ? 0 : name.equals("Elder maul") ? def * 35 / 100 : name.equals("Dragon warhammer") ? def * 3 / 10
						: name.equals("Bandos godsword") ? dmg : 0;
					def = Math.max(t.lowestDefence, def);
					until = name.equals("Granite maul") ? ticks : name.equals("Dragon thrownaxe") ? until + 1 - r.eval.speed : until;
					int burning = 0;
					if (name.equals("Burning claws"))
					{
						int roll = 1;
						while (roll <= 3 && rnd.nextDouble() >= e.accuracy)
						{
							roll++;
						}
						for (int i = 0; i < 3; i++)
						{
							burning += roll <= 3 && rnd.nextDouble() < 0.15 * roll ? 1 : 0;
						}
					}
					for (int i = 0; i < burning * 10; i++)
					{
						burns.add(ticks + 4 * (i % 10 + 1));
					}
				}
				java.util.Collections.sort(burns);
				dead = hp <= 0 ? until : -1;
				while (dead < 0 && !burns.isEmpty() && burns.get(0) <= until)
				{
					hp--;
					dead = hp <= 0 ? burns.get(0) : -1;
					burns.remove(0);
				}
				ticks = until;
			}
			total += dead * 0.6;
		}
		return total / kills;
	}

	@Test
	public void laterSpecsMatchSimulatedKills()
	{
		String[] melee = {"Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Amulet of torture", "Infernal cape",
			"Ferocious gloves", "Avernic defender", "Primordial boots"};
		// ruby bolts hit for a share of the HP that's left, and Vardorvis's Defence falls with his HP
		String[] ranged = {"Rune crossbow", "Ruby dragon bolts (e)", "Masori body (f)", "Masori chaps (f)", "Necklace of anguish"};
		Object[][] cases = {{"Sol Heredit", 100, "Dragon claws"}, {"Sol Heredit", 50, "Dragon claws"}, {"Nex", 100, "Dragon claws"},
			{"Nex", 100, "Elder maul"}, {"Araxxor", 0, "Dragon claws"}, {"General Graardor", 30, "Dragon warhammer"},
			{"Vardorvis", 100, "Dragon claws"}, {"Araxxor", 100, "Zaryte crossbow"}, {"Nex", 100, "Zaryte crossbow"},
			// over before the burn is, lowered Defence that soon comes back, a drain that depends on the hit, and hits between attacks
			{"Guthan the Infested", 100, "Burning claws"}, {"Giant Mole", 100, "Burning claws"}, {"Guthan the Infested", 100, "Dragon claws"},
			{"The Nightmare", 100, "Elder maul"}, {"Corporeal Beast", 100, "Dragon warhammer"}, {"Araxxor", 100, "Bandos godsword"},
			{"General Graardor", 100, "Granite maul"}, {"General Graardor", 100, "Dragon thrownaxe"}};
		for (Object[] c : cases)
		{
			for (boolean lightbearer : new boolean[]{false, true})
			{
				boolean crossbow = c[2].equals("Zaryte crossbow") || c[2].equals("Dragon thrownaxe");
				List<Gear> owned = kit(crossbow ? ranged : melee);
				owned.add(gear((String) c[2]));
				Target t = new Target(monster((String) c[0], null), null);
				Optimizer opt = new Optimizer(owned, zeal(), t);
				opt.setStartEnergy((int) c[1]);
				if (lightbearer)
				{
					opt.lock(Slots.RING, gear("Lightbearer"));
				}
				Optimizer.Result r = opt.best(crossbow ? Optimizer.Group.RANGED : Optimizer.Group.MELEE);
				SpecPlanner.Plan plan = r.specPlan.best;
				if (plan == null)
				{
					System.out.printf("SIM %s %s%% %s lb=%b: no plan (%.1fs)%n", c[0], c[1], c[2], lightbearer, r.specPlan.noSpecTtk);
					continue;
				}
				double played = simulate(r, zeal(), t, (int) c[1], lightbearer ? 25 : 50, 8000);
				StringBuilder later = new StringBuilder();
				plan.later.forEach(s -> later.append(String.format(" %s@%.0fs(%.0f%%, %.2fs)", s.spec.weapon.name(), s.at, s.chance * 100, s.saves)));
				System.out.printf("SIM %s %s%% lb=%b: no spec %.2f, planned %.2f, simulated %.2f, opening %s%s%n", c[0], c[1], lightbearer,
					r.specPlan.noSpecTtk, plan.ttk, played, plan.opening.isEmpty() ? "-" : plan.describe(), later);
				assertEquals(c[0] + " " + c[1] + "% " + c[2] + " " + lightbearer, played, plan.ttk, Math.max(0.25, played * 0.006));
			}
		}
	}

	/** The plan for the only special attack weapon among these items, the first being the main weapon. */
	private static Optimizer.Result withSpec(String monster, String version, Optimizer.Group group, String... items)
	{
		return new Optimizer(kit(items), zeal(), new Target(monster(monster, version), null)).best(group);
	}

	@Test
	public void specsBetweenAttacksTakeNoTime()
	{
		// a hit that takes no time saves what the main weapon needs for the same damage
		Optimizer.Result maul = withSpec("Nex", null, Optimizer.Group.MELEE, "Abyssal whip", "Torva platebody", "Granite maul");
		SpecPlanner.Plan plan = maul.specPlan.best;
		assertEquals("Granite maul", plan.opening.get(0).weapon.name());
		assertEquals(60, plan.cost);
		assertEquals(plan.opening.get(0).eval.expected / maul.eval.dps, plan.steps.isEmpty() ? 0 : plan.steps.get(0).saves, 0.15);

		// a thrownaxe flies the tick after an attack and holds up the next one by 4: nothing lost with a 5 tick crossbow
		Optimizer.Result axe = withSpec("Nex", null, Optimizer.Group.RANGED, "Rune crossbow", "Runite bolts", "Masori body (f)", "Dragon thrownaxe");
		assertEquals("Rune crossbow", axe.loadout.weapon().name());
		assertEquals(5, axe.eval.speed, 0);
		plan = axe.specPlan.best;
		assertEquals("Dragon thrownaxe", plan.opening.get(0).weapon.name());
		assertEquals("Rapid", plan.opening.get(0).style().name);
		assertEquals(plan.opening.get(0).eval.expected / axe.eval.dps, plan.steps.get(0).saves, 0.15);
	}

	@Test
	public void specsUseTheStyleThatSavesTheMostTime()
	{
		// Accurate hits a little harder, but Rapid gets the next attack out a tick sooner
		for (String weapon : new String[]{"Zaryte crossbow", "Magic shortbow (i)", "Dragon knife"})
		{
			String ammo = weapon.startsWith("Magic") ? "Amethyst arrow" : "Runite bolts";
			Optimizer.Result r = withSpec("General Graardor", null, Optimizer.Group.RANGED, "Bow of Faerdhinen (c)", "Crystal helm", "Crystal body",
				"Crystal legs", weapon, ammo);
			for (Optimizer.SpecOption o : r.specs)
			{
				assertEquals(weapon, "Rapid", o.style().name);
			}
			assertFalse(r.specs.isEmpty());
		}
		// a maul that lands more often or one that hits harder: it depends on the boss, so both are weighed
		for (String[] c : new String[][]{{"Vorkath", "Pound"}, {"Cerberus", "Pummel"}})
		{
			Optimizer.Result maul = withSpec(c[0], null, Optimizer.Group.MELEE, "Abyssal whip", "Elder maul");
			List<Optimizer.SpecOption> styles = new ArrayList<>(maul.specs);
			styles.removeIf(o -> !o.weapon.name().equals("Elder maul"));
			assertEquals(c[0], 2, styles.size());
			assertEquals(c[0], c[1], maul.specPlan.best.opening.get(0).style().name);
		}
	}

	@Test
	public void scorchingBowSpecOnlyWorksOnDemons()
	{
		String[] items = {"Bow of Faerdhinen (c)", "Crystal helm", "Crystal body", "Crystal legs", "Scorching bow", "Dragon arrow"};
		Optimizer.Result demon = withSpec("K'ril Tsutsaroth", null, Optimizer.Group.RANGED, items);
		assertTrue(demon.specs.stream().anyMatch(o -> o.weapon.name().equals("Scorching bow")));
		assertEquals(5, DpsCalc.specBurn("Scorching bow", demon.eval, demon.target), 0);
		assertTrue(withSpec("General Graardor", null, Optimizer.Group.RANGED, items).specs.isEmpty());
	}

	@Test
	public void firstHitSpecsCantMissAndOnlyOpenTheFight()
	{
		String[] items = {"Rune crossbow", "Runite bolts", "Masori body (f)", "Dorgeshuun crossbow", "Bone bolts"};
		Optimizer.Result r = withSpec("Kalphite Queen", "Crawling", Optimizer.Group.RANGED, items);
		SpecPlanner.Plan plan = r.specPlan.best;
		assertEquals("Dorgeshuun crossbow", plan.opening.get(0).weapon.name());
		assertEquals(1, plan.specs.size());
		assertEquals(1, plan.landChance[0], 0);
		assertTrue("it lowers Defence by what it hits", plan.afterDps > r.eval.dps);
		// she has been hit by the time she takes off, and here she has been drained already
		assertTrue(withSpec("Kalphite Queen", "Airborne", Optimizer.Group.RANGED, items).specs.isEmpty());
		Target.Reductions maul = new Target.Reductions();
		maul.elderMaul = 1;
		assertTrue(new Optimizer(kit(items), zeal(), new Target(monster("Kalphite Queen", "Crawling"), maul)).best(Optimizer.Group.RANGED).specs.isEmpty());
	}

	@Test
	public void dragonCrossbowAndSunspearSpecsMatchTheWiki()
	{
		// a hit from 1 to the max, 20% more of it, and no bolt effect
		Target t = new Target(monster("General Graardor", null), null);
		Loadout l = wear("Rapid", "Dragon crossbow", "Ruby dragon bolts (e)");
		DpsCalc.Eval plain = DpsCalc.evaluate(wear("Rapid", "Dragon crossbow", "Runite bolts"), zeal(), t, false, true);
		DpsCalc.Eval spec = DpsCalc.evaluate(l, zeal(), t, true, true);
		int top = spec.damagePmf.length - 1;
		assertEquals("every sixth amount is skipped", 0, spec.damagePmf[5], 0);
		assertTrue(spec.damagePmf[6] > 0 && top % 6 != 5);
		assertEquals(plain.accuracy, spec.accuracy, 1e-9);
		assertEquals(spec.accuracy, 1 - spec.damagePmf[0], 1e-9);

		// always 70% of the max hit plus 1, and half as much again on vampyres
		Loadout spear = wear("Lunge", "Sunspear");
		DpsCalc.Eval hit = DpsCalc.evaluate(spear, zeal(), t, false, true);
		DpsCalc.Eval lunge = DpsCalc.evaluate(spear, zeal(), t, true, true);
		assertEquals(hit.maxHit * 7 / 10 + 1, lunge.maxHit);
		assertEquals(hit.accuracy, lunge.damagePmf[lunge.maxHit], 1e-9);
		assertEquals(1 - hit.accuracy, lunge.damagePmf[0], 1e-9);
	}

	@Test
	public void loweredDefenceComesBackAtEachMonstersPace()
	{
		// ticks per level (OSRS Wiki)
		Object[][] pace = {{"Corporeal Beast", 20}, {"The Nightmare", 5}, {"Phosani's Nightmare", 5}, {"Tekton", 15}, {"Vasa Nistirio", 10},
			{"Vespula", 10}, {"Vespine soldier", 16}, {"Abyssal portal", 45}, {"Glowing crystal", 9}, {"Guardian (Chambers of Xeric)", 8},
			{"Skeletal Mystic", 25}, {"Lizardman shaman (Chambers of Xeric)", 20}, {"Count Draynor", 5},
			{"Pestilent Bloat", 30}, {"General Graardor", 100}};
		for (Object[] c : pace)
		{
			assertEquals((String) c[0], (int) c[1], new Target(monster((String) c[0], null), null).regainTicks(), 0);
		}
		// at the Nightmare 30 levels are back within a minute and a half: a maul is worth far less there than its DPS says
		Optimizer.Result r = withSpec("The Nightmare", null, Optimizer.Group.MELEE, "Abyssal whip", "Torva platebody", "Elder maul");
		SpecPlanner.Plan plan = r.specPlan.best;
		double ifItStayed = r.specPlan.noSpecTtk * (1 - r.eval.dps / plan.afterDps) * plan.landChance[0];
		assertTrue(plan.steps.get(0).saves < ifItStayed / 2);
	}

	@Test
	public void loweredDefenceCountsInLaterPhases()
	{
		String[] items = {"Abyssal whip", "Torva platebody", "Torva platelegs", "Dragon warhammer"};
		double previous = Double.MAX_VALUE;
		for (String phase : new String[]{"Serpentine", "Electric", "Fire", "Extinguished"})
		{
			Optimizer opt = new Optimizer(kit(items), zeal(), new Target(monster("Alchemical Hydra", phase), null));
			opt.setMaxSpecs(1);
			SpecPlanner.Recommendation r = opt.best(Optimizer.Group.MELEE).specPlan;
			double saves = r.best == null ? 0 : r.saves(r.best);
			assertTrue(phase + ": the sooner it lands, the more phases it helps in", saves < previous);
			assertEquals(phase, !phase.equals("Extinguished"), r.best != null && r.best.laterPhases > 0.5);
			previous = saves;
		}
		for (String[] b : new String[][]{{"Dusk", "First form", "Second form"}, {"Zebak", "Normal", "Enraged"}})
		{
			assertEquals(b[2], monster(b[0], b[1]).then.v);
			Optimizer opt = new Optimizer(kit("Abyssal whip", "Dragon warhammer"), zeal(), new Target(monster(b[0], b[1]), null));
			SpecPlanner.Recommendation r = opt.best(Optimizer.Group.MELEE).specPlan;
			assertTrue(b[0], r.best != null && r.best.laterPhases > 0);
		}
		// these get their Defence back in between
		for (String[] b : new String[][]{{"Galvek", "Fire"}, {"Maggot King", "Far"}, {"Tumeken's Warden", "Damaged"}})
		{
			assertEquals(b[0], null, monster(b[0], b[1]).then);
		}
	}

	@Test
	public void voidOrbsTakeMaxHits()
	{
		Loadout whip = wear("Flick", "Abyssal whip", "Torva platebody");
		Loadout bow = wear("Rapid", "Rune crossbow", "Runite bolts");
		Loadout staff = wear("Accurate", "Sanguinesti staff", "Ahrim's robetop", "Ahrim's robeskirt");
		Loadout plate = wear("Accurate", "Warped sceptre", "Dharok's platebody", "Dharok's platelegs", "Avernic defender");
		Object[][] cases = {{"Void Rift", whip, true}, {"Void Rift", bow, true}, {"Void Rift", staff, true}, {"Void Siphon", whip, false},
			{"Void Siphon", bow, true}, {"Void Siphon", staff, false}, {"Void Augmenter", bow, false}, {"Void Augmenter", staff, true},
			{"Void Augmenter", plate, false}};
		for (Object[] c : cases)
		{
			DpsCalc.Eval e = DpsCalc.evaluate((Loadout) c[1], zeal(), new Target(monster((String) c[0], null), null), false, true);
			assertEquals(c[0] + " " + ((Loadout) c[1]).weapon().name(), c[2], e.damagePmf[0] == 0 && e.accuracy == 1);
		}
	}

	@Test
	public void whisperersHealCountsInTheKill()
	{
		Target t = new Target(monster("The Whisperer", "Post-quest"), null);
		assertEquals(1040, t.hp);
		assertFalse("still the whole kill", t.partOfKill());
		assertEquals(900, t.healthNow());
		assertEquals(500, t.atHp(640).healthNow());
		assertEquals(140, t.atHp(140).healthNow());
	}

	@Test
	public void lightbearerIsWornOnlyWhenItKillsFaster()
	{
		String[] worn = {"Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Amulet of torture", "Infernal cape",
			"Ferocious gloves", "Avernic defender", "Primordial boots", "Berserker ring", "Dragon claws", "Lightbearer"};
		String[] without = Arrays.copyOf(worn, worn.length - 1);
		int swaps = 0;
		for (String name : new String[]{"Sol Heredit", "Araxxor", "Sarachnis", "Hill Giant"})
		{
			Target t = new Target(monster(name, null), null);
			Optimizer.Result with = new Optimizer(kit(worn), zeal(), t).best(Optimizer.Group.MELEE);
			Optimizer.Result ultor = new Optimizer(kit(without), zeal(), t).best(Optimizer.Group.MELEE);
			boolean picked = with.loadout.get(Slots.RING).name().equals("Lightbearer");
			System.out.printf("LIGHTBEARER %s: %s, %.2fs with it owned, %.2fs with the damage ring%n", name,
				with.loadout.get(Slots.RING).name(), with.specPlan.ttk(), ultor.specPlan.ttk());
			assertEquals(name, picked, with.lightbearerSaves > 0);
			assertEquals(name, ultor.specPlan.ttk() - with.specPlan.ttk(), with.lightbearerSaves, 1e-6);
			if (picked)
			{
				swaps++;
				assertEquals("Berserker ring", with.lightbearerReplaces.name());
				assertTrue(with.pickedForSpecs && with.eval.dps < ultor.eval.dps);
			}
		}
		assertTrue("worth it in a long kill", swaps > 0);
		// too short a kill for energy to come back: the damage ring stays on
		assertEquals("Berserker ring", new Optimizer(kit(worn), zeal(), new Target(monster("Hill Giant", null), null))
			.best(Optimizer.Group.MELEE).loadout.get(Slots.RING).name());
		// a ring you fixed is never swapped
		Optimizer fixed = new Optimizer(kit(worn), zeal(), new Target(monster("Nex", null), null));
		fixed.lock(Slots.RING, gear("Berserker ring"));
		assertEquals("Berserker ring", fixed.best(Optimizer.Group.MELEE).loadout.get(Slots.RING).name());
	}

	@Test
	public void startingEnergyLimitsTheOpening()
	{
		Target t = new Target(monster("Araxxor", null), null);
		double previous = Double.MAX_VALUE;
		for (int energy = 0; energy <= 100; energy += 25)
		{
			Optimizer opt = new Optimizer(kit("Abyssal whip", "Torva platebody", "Torva platelegs", "Dragon claws", "Elder maul"), zeal(), t);
			opt.setStartEnergy(energy);
			SpecPlanner.Recommendation r = opt.best(Optimizer.Group.MELEE).specPlan;
			assertTrue(r.best.cost <= energy);
			assertEquals(r.best.specs.size(), r.best.opening.size() + r.best.later.size());
			assertTrue("more energy is never slower", r.ttk() <= previous + 1e-6);
			previous = r.ttk();
			for (SpecPlanner.Step s : r.best.later)
			{
				// 50% takes 5 lots of 10% from empty, one every 30 seconds
				assertTrue(s.at >= (energy == 0 ? 150 : energy == 25 ? 90 : 0));
			}
		}
		// a maul pays off at the start; by the time energy is back, claws save more
		Optimizer full = new Optimizer(kit("Abyssal whip", "Torva platebody", "Torva platelegs", "Dragon claws", "Elder maul"), zeal(), t);
		SpecPlanner.Plan plan = full.best(Optimizer.Group.MELEE).specPlan.best;
		assertEquals("Elder maul", plan.opening.get(0).weapon.name());
		assertFalse(plan.later.isEmpty());
		assertEquals("Dragon claws", plan.later.get(plan.later.size() - 1).spec.weapon.name());
	}

	private static DefenceCalc.Incoming taken(Loadout l, Target t, DefenceCalc.Protect protect)
	{
		return DefenceCalc.evaluate(l, maxed(true), t, protect, true);
	}

	@Test
	public void sarachnisSpawnsCountInDamageTaken()
	{
		Target t = new Target(monster("Sarachnis", null), null);
		assertEquals(2, t.base.minions.size());
		Loadout bare = wear("Flick", "Abyssal whip");
		PlayerSetup p = maxed(false);
		DefenceCalc.Incoming in = DefenceCalc.evaluate(bare, p, t, DefenceCalc.Protect.AUTO, true);
		assertEquals(DefenceCalc.Protect.MELEE, in.prayer);
		// magic spawn: (9+100)*64=6976 vs (8+69+29)*64=6784 (99 magic and defence), max 11, 4 ticks, there for 99% of the kill
		double acc = 1 - 6786.0 / (2 * 6977);
		assertEquals(acc * 5.5 / 2.4 * 0.99, in.dps, 1e-6);
		assertTrue(in.notes.toString(), in.notes.stream().anyMatch(n -> n.contains("Spawn of Sarachnis")));
		// without the prayer her melee and the melee spawns get through too
		assertTrue(DefenceCalc.evaluate(bare, p, t, DefenceCalc.Protect.NONE, true).dps > in.dps * 3);

		// so magic defence decides the armour: Torva is the worst of the three
		double torva = taken(wear("Flick", "Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs"), t, DefenceCalc.Protect.AUTO).dps;
		double inq = taken(wear("Flick", "Abyssal whip", "Inquisitor's great helm", "Inquisitor's hauberk", "Inquisitor's plateskirt"), t,
			DefenceCalc.Protect.AUTO).dps;
		double masori = taken(wear("Flick", "Abyssal whip", "Masori mask (f)", "Masori body (f)", "Masori chaps (f)"), t,
			DefenceCalc.Protect.AUTO).dps;
		System.out.printf("Sarachnis damage taken/s: Torva %.3f, Inquisitor's %.3f, Masori %.3f%n", torva, inq, masori);
		assertTrue(masori < inq && inq < torva);
		Optimizer balanced = new Optimizer(kit("Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Masori mask (f)",
			"Masori body (f)", "Masori chaps (f)"), zeal(), t);
		balanced.setGoal(Optimizer.Goal.BALANCED, DefenceCalc.Protect.AUTO);
		assertEquals("Masori body (f)", balanced.best(Optimizer.Group.MELEE).loadout.get(Slots.BODY).name());
	}

	@Test
	public void araneaBootsAreWornWhereWebsCostAttacks()
	{
		String[] owned = {"Abyssal whip", "Torva platebody", "Primordial boots", "Aranea boots", "Rune crossbow", "Runite bolts",
			"Pegasian boots"};
		Target sarachnis = new Target(monster("Sarachnis", null), null);
		Optimizer.Result melee = new Optimizer(kit(owned), zeal(), sarachnis).best(Optimizer.Group.MELEE);
		assertEquals("Aranea boots", melee.loadout.get(Slots.FEET).name());
		// the DPS shown is still the wiki calculator's
		assertEquals(DpsCalc.evaluate(melee.loadout, zeal(), sarachnis, false, false).dps, melee.eval.dps, 1e-9);
		assertEquals("Pegasian boots", new Optimizer(kit(owned), zeal(), sarachnis).best(Optimizer.Group.RANGED).loadout.get(Slots.FEET).name());
		assertEquals("Primordial boots", new Optimizer(kit(owned), zeal(), new Target(monster("Araxxor", null), null))
			.best(Optimizer.Group.MELEE).loadout.get(Slots.FEET).name());
		Optimizer fixed = new Optimizer(kit(owned), zeal(), sarachnis);
		fixed.lock(Slots.FEET, gear("Primordial boots"));
		Optimizer.Result r = fixed.best(Optimizer.Group.MELEE);
		assertEquals("Primordial boots", r.loadout.get(Slots.FEET).name());
		assertTrue(r.eval.notes.toString(), r.eval.notes.stream().anyMatch(n -> n.contains("Aranea boots prevent it")));

		// Araxxor from a distance: every other ranged attack is stopped
		Target araxxor = new Target(monster("Araxxor", null), null);
		String[] mage = {"Sanguinesti staff", "Ancestral robe top", "Ancestral robe bottom"};
		Loadout without = wear("Accurate", mage);
		Loadout with = without.copy();
		with.set(Slots.FEET, gear("Aranea boots"));
		double before = taken(without, araxxor, DefenceCalc.Protect.NONE).dps;
		double after = taken(with, araxxor, DefenceCalc.Protect.NONE).dps;
		assertEquals("no defence bonuses, so exactly half", before / 2, after, 1e-9);
	}

	@Test
	public void colosseumKeepsArrowsForTheRangedSwitch()
	{
		String[] owned = {"Abyssal whip", "Torva platebody", "Twisted bow", "Dragon arrow", "Rada's blessing 4", "Toxic blowpipe", "Dragon dart"};
		Target sol = new Target(monster("Sol Heredit", null), null);
		Optimizer.Result r = new Optimizer(kit(owned), zeal(), sol).best(Optimizer.Group.MELEE);
		assertEquals("Dragon arrow", r.loadout.get(Slots.AMMO).name());
		assertEquals("Twisted bow", r.switchAmmoFor.name());
		assertEquals(null, r.prayerAmmo);
		// a blowpipe holds its own darts, so the blessing stays
		Optimizer.Result pipe = new Optimizer(kit("Abyssal whip", "Torva platebody", "Rada's blessing 4", "Toxic blowpipe", "Dragon dart"),
			zeal(), sol).best(Optimizer.Group.MELEE);
		assertEquals("Rada's blessing 4", pipe.loadout.get(Slots.AMMO).name());
		assertEquals(null, pipe.switchAmmo);
		// anywhere else the blessing stays too
		Optimizer.Result other = new Optimizer(kit(owned), zeal(), new Target(monster("General Graardor", null), null))
			.best(Optimizer.Group.MELEE);
		assertEquals("Rada's blessing 4", other.loadout.get(Slots.AMMO).name());
	}

	@Test
	public void bossesHitAsHardAndAsOftenAsTheWikiSays()
	{
		Loadout close = wear("Flick", "Abyssal whip", "Torva platebody");
		Loadout far = wear("Rapid", "Rune crossbow");
		// the wiki advises Protect from Magic at both of these, and a hand-picked one gets no warning
		for (String name : new String[]{"Corporeal Beast", "Kalphite Queen"})
		{
			Target t = new Target(monster(name, null), null);
			assertEquals(DefenceCalc.Protect.MAGIC, taken(close, t, DefenceCalc.Protect.AUTO).prayer);
			assertEquals(null, taken(close, t, DefenceCalc.Protect.MAGIC).prayerWarning);
		}
		// only a third of Corp's magic is blocked
		Target corp = new Target(monster("Corporeal Beast", null), null);
		assertEquals(2.0 / 3, taken(far, corp, DefenceCalc.Protect.MAGIC).dps / taken(far, corp, DefenceCalc.Protect.NONE).dps, 1e-9);
		// the Kalphite Queen's ranged and magic always hit, up to 31, every 4 ticks
		Target queen = new Target(monster("Kalphite Queen", "Crawling"), null);
		assertEquals(15.5 / 2.4, taken(far, queen, DefenceCalc.Protect.NONE).dps, 1e-9);
		// Obor's attacks depend on the prayer, and his ranged is only halved
		Target obor = new Target(monster("Obor", null), null);
		double melee = taken(close, obor, DefenceCalc.Protect.NONE).dps * 2 - taken(close, obor, DefenceCalc.Protect.MELEE).dps * 2;
		double ranged = taken(close, obor, DefenceCalc.Protect.MELEE).dps * 2;
		assertEquals(melee * 2 / 3 + ranged / 3 / 2, taken(close, obor, DefenceCalc.Protect.RANGED).dps, 1e-9);
		// Mithril dragons don't use ranged up close
		Target mithril = new Target(monster("Mithril dragon", null), null);
		assertTrue(taken(close, mithril, DefenceCalc.Protect.NONE).notes.toString().contains("melee 60%, magic 40%"));
		assertTrue(taken(far, mithril, DefenceCalc.Protect.NONE).notes.toString().contains("ranged 60%, magic 40%"));
		assertEquals(taken(close, mithril, DefenceCalc.Protect.NONE).dps, taken(close, mithril, DefenceCalc.Protect.RANGED).dps, 1e-9);
		// prayer only takes part of these away
		Object[][] through = {{"Abyssal Sire", 26.0 / 66, "Phase 2"}, {"Vardorvis", 0.25, null}, {"Callisto", 0.5, null},
			{"Mad Angel", 5.0 / 31, null}};
		for (Object[] b : through)
		{
			Target t = new Target(monster((String) b[0], (String) b[2]), null);
			double open = taken(close, t, DefenceCalc.Protect.NONE).dps;
			assertTrue(b[0] + " " + open, open > 1.5);
			assertEquals((String) b[0], (double) b[1], taken(close, t, DefenceCalc.Protect.MELEE).dps / open, 1e-9);
			assertEquals((String) b[0], DefenceCalc.Protect.MELEE, taken(close, t, DefenceCalc.Protect.AUTO).prayer);
		}
		// Callisto's swipe never does less than 35 when it hits
		assertEquals(35, monster("Callisto", null).ak.get(0).n);
	}

	@Test
	public void tradeOffComparesWithTheOtherGoal()
	{
		String[] owned = {"Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Masori mask (f)", "Masori body (f)",
			"Masori chaps (f)", "Avernic defender"};
		Target t = new Target(monster("Sarachnis", null), null);
		Optimizer.Result fast = new Optimizer(kit(owned), zeal(), t).best(Optimizer.Group.MELEE);
		Optimizer slow = new Optimizer(kit(owned), zeal(), t);
		slow.setGoal(Optimizer.Goal.BALANCED, DefenceCalc.Protect.AUTO);
		Optimizer.Result tank = slow.best(Optimizer.Group.MELEE);
		double saved = fast.incoming.dps * fast.ttkSeconds - tank.incoming.dps * tank.ttkSeconds;
		System.out.printf("Sarachnis trade: %.1f less damage, %.1fs slower%n", -fast.trade.damage, fast.trade.seconds);
		assertEquals(-saved, fast.trade.damage, 1e-6);
		assertEquals(tank.ttkSeconds - fast.ttkSeconds, fast.trade.seconds, 1e-6);
		assertEquals("and the other way round", -fast.trade.seconds, tank.trade.seconds, 1e-6);
	}

	/** The best score any setup from these items can reach, found by trying every one (weapon and style included). */
	private static double tryEverySetup(Map<Integer, List<Gear>> bySlot, PlayerSetup p, Target t, Optimizer.Group group, Optimizer.Goal goal,
		double floor)
	{
		double best = Double.NEGATIVE_INFINITY;
		for (Gear w : bySlot.get(Slots.WEAPON))
		{
			for (CombatStyle style : CombatStyle.forCategory(w.stats.category()))
			{
				if (group.matches(style.type) && !style.isAutocast())
				{
					Loadout l = new Loadout();
					l.set(Slots.WEAPON, w);
					l.style = style;
					best = Math.max(best, tryEverySetup(l, 0, bySlot, p, t, goal, floor));
				}
			}
		}
		return best;
	}

	private static double tryEverySetup(Loadout l, int next, Map<Integer, List<Gear>> bySlot, PlayerSetup p, Target t, Optimizer.Goal goal,
		double floor)
	{
		if (next == Slots.NON_WEAPON.length)
		{
			double dps = DpsCalc.evaluate(l, p, t, false, false).dps;
			if (dps <= 0 || goal == Optimizer.Goal.MAX_DPS)
			{
				return dps <= 0 ? Double.NEGATIVE_INFINITY : dps;
			}
			DefenceCalc.Incoming in = DefenceCalc.evaluate(l, p, t, DefenceCalc.Protect.AUTO, false);
			return goal == Optimizer.Goal.BALANCED ? killsPerHour(l, p, t, in, Food.SHARK) : dps < floor ? Double.NEGATIVE_INFINITY : -in.dps;
		}
		int slot = Slots.NON_WEAPON[next];
		boolean usable = bySlot.containsKey(slot) && (slot != Slots.SHIELD || !l.weapon().stats.twoHanded());
		// the search never goes bare to save a little damage, so with the other goals neither does this
		double best = usable && goal != Optimizer.Goal.MAX_DPS ? Double.NEGATIVE_INFINITY : tryEverySetup(l, next + 1, bySlot, p, t, goal, floor);
		if (usable)
		{
			for (Gear g : bySlot.getOrDefault(slot, new ArrayList<>()))
			{
				l.set(slot, g);
				best = Math.max(best, tryEverySetup(l, next + 1, bySlot, p, t, goal, floor));
			}
			l.set(slot, null);
		}
		return best;
	}

	@Test
	public void searchFindsTheBestOfEverySetup()
	{
		// each needs several slots changed at once: the slot-by-slot search used to stop short of the best max hit
		Object[][] cases = {
			{"Sol Heredit", Optimizer.Group.MELEE, "Scythe of Vitur", "Oathplate helm", "Torva full helm", "Oathplate chest", "Torva platebody",
				"Oathplate legs", "Torva platelegs", "Bellator ring", "Ultor ring", "Amulet of rancour", "Amulet of torture", "Infernal cape",
				"Ferocious gloves", "Barrows gloves", "Primordial boots"},
			{"K'ril Tsutsaroth", Optimizer.Group.MELEE, "Emberlight", "Avernic defender", "Inquisitor's hauberk", "Torva platebody", "Oathplate chest",
				"Inquisitor's plateskirt", "Torva platelegs", "Oathplate legs", "Torva full helm", "Oathplate helm", "Ultor ring", "Bellator ring",
				"Amulet of rancour", "Ferocious gloves", "Primordial boots"},
			// healing counts for Balanced: the amulet of blood fury, and Guthan's set as a whole
			{"Corporeal Beast", Optimizer.Group.MELEE, "Zamorakian hasta", "Guthan's warspear", "Guthan's helm", "Guthan's platebody",
				"Guthan's chainskirt", "Helm of Neitiznot", "Fighter torso", "Bandos chestplate", "Bandos tassets", "Amulet of blood fury",
				"Amulet of torture", "Dragon defender", "Barrows gloves", "Berserker ring (i)", "Dragon boots"},
			{"Tormented Demon", Optimizer.Group.MELEE, "Emberlight", "Inquisitor's mace", "Avernic defender", "Inquisitor's great helm", "Torva full helm",
				"Inquisitor's hauberk", "Torva platebody", "Inquisitor's plateskirt", "Torva platelegs", "Ultor ring", "Infernal cape"},
			// an atlatl hits harder with melee strength, so melee gear belongs in a ranged setup
			{"General Graardor", Optimizer.Group.RANGED, "Eclipse atlatl", "Atlatl dart", "Eclipse Moon helm", "Eclipse Moon chestplate",
				"Eclipse Moon tassets", "Infernal cape", "Ava's assembler", "Amulet of strength", "Necklace of anguish", "Berserker ring (i)",
				"Archers ring (i)", "Barrows gloves"},
			{"General Graardor", Optimizer.Group.RANGED, "Bow of Faerdhinen", "Crystal helm", "Crystal body", "Crystal legs", "Masori mask (f)",
				"Masori body (f)", "Masori chaps (f)", "Necklace of anguish", "Ava's assembler", "Venator ring", "Barrows gloves", "Zaryte vambraces"},
		};
		for (Object[] c : cases)
		{
			List<Gear> owned = kit(Arrays.copyOfRange(c, 2, c.length, String[].class));
			Map<Integer, List<Gear>> bySlot = owned.stream().collect(java.util.stream.Collectors.groupingBy(g -> g.slot));
			Target t = new Target(monster((String) c[0], null), null);
			PlayerSetup p = zeal();
			Optimizer.Group group = (Optimizer.Group) c[1];
			for (Optimizer.Goal goal : Optimizer.Goal.values())
			{
				Optimizer opt = new Optimizer(owned, p, t);
				opt.setSpecPlanner(false);
				opt.setGoal(goal, DefenceCalc.Protect.AUTO);
				Optimizer.Result r = opt.best(group);
				if (goal != Optimizer.Goal.MAX_DPS && !r.incoming.modelled)
				{
					continue;
				}
				double floor = 0.75 * tryEverySetup(bySlot, p, t, group, Optimizer.Goal.MAX_DPS, 0);
				double best = tryEverySetup(bySlot, p, t, group, goal, floor);
				double ours = goal == Optimizer.Goal.MAX_DPS ? r.eval.dps : goal == Optimizer.Goal.BALANCED ? killsPerHour(r.loadout, p, t, r.incoming, Food.SHARK)
					: -r.incoming.dps;
				assertTrue(c[0] + " " + c[2] + " " + goal + ": best " + best + ", found " + ours, ours >= best - (goal == Optimizer.Goal.MAX_DPS ? 1e-9 : 1e-3));
			}
		}
	}

	@Test
	public void weaponsUseAmmoThatCanHurtTheMonster()
	{
		// only broad bolts hurt a Kurask, so owning stronger bolts mustn't rule the crossbow out
		Target kurask = new Target(monster("Kurask", "Normal"), null);
		Optimizer.Result r = new Optimizer(kit("Zaryte crossbow", "Ruby dragon bolts (e)", "Broad bolts"), zeal(), kurask).best(Optimizer.Group.RANGED);
		assertEquals("Broad bolts", r.loadout.get(Slots.AMMO).name());
		assertTrue(r.eval.dps > 0);
	}

	@Test
	public void halberdsReachAviansies()
	{
		PlayerSetup p = zeal();
		Target t = new Target(monster("Aviansie", "Level 69"), null);
		assertTrue(DpsCalc.evaluate(wear("Jab", "Noxious halberd"), p, t, false, false).dps > 0);
		assertEquals(0, DpsCalc.evaluate(wear("Lash", "Abyssal whip"), p, t, false, false).dps, 0);
	}

	@Test
	public void protectiveGearIsWornWhereItsNeeded()
	{
		PlayerSetup p = zeal();
		String[] owned = {"Abyssal whip", "Ghrazi rapier", "Scythe of Vitur", "Avernic defender", "Mirror shield", "Elemental shield", "Dragonfire shield",
			"Torva full helm", "Earmuffs", "Torva platebody", "Primordial boots", "Granite boots", "Rune crossbow", "Runite bolts", "Elder maul"};
		Object[][] cases = {{"Basilisk", Slots.SHIELD, "Mirror shield"}, {"Skeletal Wyvern", Slots.SHIELD, "Dragonfire shield"},
			{"Banshee", Slots.HEAD, "Earmuffs"}, {"Drake", Slots.FEET, "Granite boots"}};
		for (Object[] c : cases)
		{
			Target t = new Target(monster((String) c[0], null), null);
			for (Optimizer.Goal goal : Optimizer.Goal.values())
			{
				Optimizer opt = new Optimizer(kit(owned), p, t);
				opt.setGoal(goal, DefenceCalc.Protect.AUTO);
				Optimizer.Result r = opt.best(Optimizer.Group.MELEE);
				assertEquals(c[0] + " " + goal, c[2], r.loadout.get((int) c[1]).name());
				assertEquals(null, r.protectionMissing);
				assertTrue(r.eval.notes.toString(), r.eval.notes.stream().anyMatch(n -> n.contains("needed here")));
				if ((int) c[1] == Slots.SHIELD)
				{
					// two-handers would mean taking the shield off, for special attacks too
					assertFalse(r.loadout.weapon().stats.twoHanded());
					assertTrue(r.specs.stream().noneMatch(o -> o.weapon.stats.twoHanded()));
				}
			}
		}
		// from a distance the wyvern's breath doesn't reach you (one search can do several styles in a row)
		Optimizer wyvern = new Optimizer(kit("Abyssal whip", "Dragonfire shield", "Twisted buckler", "Avernic defender", "Rune crossbow", "Runite bolts"), p,
			new Target(monster("Skeletal Wyvern", null), null));
		assertEquals("Dragonfire shield", wyvern.best(Optimizer.Group.MELEE).loadout.get(Slots.SHIELD).name());
		assertEquals("Twisted buckler", wyvern.best(Optimizer.Group.RANGED).loadout.get(Slots.SHIELD).name());
		assertEquals("Dragonfire shield", wyvern.best(Optimizer.Group.MELEE).loadout.get(Slots.SHIELD).name());
		// nothing owned that protects, or a slot fixed to something else: say so
		Target basilisk = new Target(monster("Basilisk", null), null);
		Optimizer.Result none = new Optimizer(kit("Abyssal whip", "Avernic defender"), p, basilisk).best(Optimizer.Group.MELEE);
		assertTrue(none.protectionMissing, none.protectionMissing.contains("mirror shield") && none.protectionMissing.contains("own"));
		Optimizer fixed = new Optimizer(kit("Abyssal whip", "Avernic defender", "Mirror shield"), p, basilisk);
		fixed.lock(Slots.SHIELD, gear("Avernic defender"));
		assertNotNull(fixed.best(Optimizer.Group.MELEE).protectionMissing);
		// only a two-hander for the style: still shown, with the warning
		Optimizer.Result bow = new Optimizer(kit("Twisted bow", "Dragon arrow", "Mirror shield"), p, basilisk).best(Optimizer.Group.RANGED);
		assertEquals("Twisted bow", bow.loadout.weapon().name());
		assertNotNull(bow.protectionMissing);
		// the elite Kourend diary makes Karuulm's floor safe
		p.karuulmSafe = true;
		assertEquals("Primordial boots", new Optimizer(kit(owned), p, new Target(monster("Drake", null), null)).best(Optimizer.Group.MELEE)
			.loadout.get(Slots.FEET).name());
	}

	@Test
	public void lanternsIconsAndEthereum()
	{
		PlayerSetup p = zeal();
		// nothing hurts harpie bugs without a lit lantern in the shield slot, so no two-handers either
		Target bugs = new Target(monster("Harpie Bug Swarm", null), null);
		Optimizer.Result r = new Optimizer(kit("Abyssal whip", "Scythe of Vitur", "Avernic defender", "Bug lantern"), p, bugs).best(Optimizer.Group.MELEE);
		assertEquals("Bug lantern", r.loadout.get(Slots.SHIELD).name());
		assertNotNull(new Optimizer(kit("Abyssal whip", "Avernic defender"), p, bugs).best(Optimizer.Group.MELEE).protectionMissing);
		// Protect from Melee stops a cave horror's howl, so the icon is only for going without it
		Target horror = new Target(monster("Cave horror", null), null);
		for (DefenceCalc.Protect prayer : new DefenceCalc.Protect[]{DefenceCalc.Protect.AUTO, DefenceCalc.Protect.NONE})
		{
			Optimizer opt = new Optimizer(kit("Abyssal whip", "Amulet of torture", "Witchwood icon"), p, horror);
			opt.setGoal(Optimizer.Goal.MAX_DPS, prayer);
			assertEquals(prayer == DefenceCalc.Protect.AUTO ? "Amulet of torture" : "Witchwood icon", opt.best(Optimizer.Group.MELEE).loadout.get(Slots.NECK).name());
		}
		// a charged bracelet of ethereum stops three quarters of a revenant's damage: the tank's gloves, not the fastest ones
		p.inWilderness = true;
		Target rev = new Target(monster("Revenant dragon", null), null);
		Loadout l = wear("Lash", "Abyssal whip", "Barrows gloves");
		double bare = DefenceCalc.evaluate(wear("Lash", "Abyssal whip"), p, rev, DefenceCalc.Protect.NONE, false).dps;
		assertEquals(bare / 4, DefenceCalc.evaluate(wear("Lash", "Abyssal whip", "Bracelet of ethereum"), p, rev, DefenceCalc.Protect.NONE, true).dps, 1e-9);
		assertTrue(DefenceCalc.evaluate(l, p, rev, DefenceCalc.Protect.NONE, false).dps > bare / 2);
		for (Optimizer.Goal goal : Optimizer.Goal.values())
		{
			Optimizer opt = new Optimizer(kit("Abyssal whip", "Barrows gloves", "Bracelet of ethereum"), p, rev);
			opt.setGoal(goal, DefenceCalc.Protect.AUTO);
			assertEquals(goal == Optimizer.Goal.MAX_DPS ? "Barrows gloves" : "Bracelet of ethereum", opt.best(Optimizer.Group.MELEE).loadout.get(Slots.HANDS).name());
		}
	}

	@Test
	public void switchingPrayersBlocksWhatTheWikiSays()
	{
		PlayerSetup p = zeal();
		Loadout melee = wear("Lash", "Abyssal whip", "Rune platebody");
		Loadout bow = wear("Rapid", "Magic shortbow (i)", "Amethyst arrow", "Rune platebody");
		// what gets through the right prayer: nothing at the Hydra and Phosani's, some at the others
		Object[][] cases = {{"Alchemical Hydra", "Extinguished", 0.0}, {"Phosani's Nightmare", null, 0.0},
			{"The Nightmare", null, 0.2}, {"The Hueycoatl", "Normal", 2.0 / 14}, {"Great Olm", "Head (Normal)", 0.25},
			{"Verzik Vitur", "Normal mode, Phase 3", 0.5}};
		for (Object[] c : cases)
		{
			Target t = new Target(monster((String) c[0], (String) c[1]), null);
			DefenceCalc.Incoming auto = DefenceCalc.evaluate(melee, p, t, DefenceCalc.Protect.AUTO, true);
			assertEquals((String) c[0], DefenceCalc.Protect.SWITCH, auto.prayer);
			assertEquals((String) c[0], (double) c[2] * DefenceCalc.evaluate(melee, p, t, DefenceCalc.Protect.NONE, false).dps, auto.dps, 1e-9);
		}
		// Yama: up to 46 without prayer; melee still does 6 through it, and 22 in his last phase (3 for the others)
		Target yama = new Target(monster("Yama", "Normal"), null);
		assertTrue(yama.base.ak.stream().allMatch(a -> a.m == 46));
		double normal = DefenceCalc.evaluate(melee, p, yama, DefenceCalc.Protect.AUTO, false).dps;
		double last = DefenceCalc.evaluate(melee, p, new Target(monster("Yama", "Phase 3"), null), DefenceCalc.Protect.AUTO, false).dps;
		assertTrue(normal > 0 && last > normal * 3);
		// Callisto's magic is a rare orb: from a distance it's all ranged, and one prayer stops it
		DefenceCalc.Incoming callisto = DefenceCalc.evaluate(bow, p, new Target(monster("Callisto", null), null), DefenceCalc.Protect.AUTO, true);
		assertEquals(DefenceCalc.Protect.RANGED, callisto.prayer);
		assertEquals(0, callisto.dps, 1e-9);
		// a single style needs no switching
		assertEquals(DefenceCalc.Protect.MELEE, DefenceCalc.evaluate(melee, p, new Target(monster("Sarachnis", null), null), DefenceCalc.Protect.AUTO, true).prayer);
	}

	@Test
	public void partOfTheDamageGetsThroughPrayer()
	{
		PlayerSetup p = zeal();
		Loadout melee = wear("Lash", "Abyssal whip", "Rune platebody");
		Loadout bow = wear("Rapid", "Magic shortbow (i)", "Amethyst arrow", "Rune platebody");
		// bosses with one attack style, and how much of it the right prayer lets through
		Object[][] cases = {{"Duke Sucellus", "Post-quest, Awake", 5.0 / 11}, {"The Maiden of Sugadinti", "Normal", 0.5}, {"Vardorvis", "Post-quest", 0.25},
			{"Demonic Brutus", "Brutus", 4.0 / 43}, {"Bork", null, 8.0 / 30}, {"Dusk", "First form", 0.2},
			{"Giant Mole", null, 0.0}, {"Vanguard", "Melee", 0.5}, {"Vanguard", "Ranged", 0.5}, {"Vanguard", "Magic", 0.5},
			{"Vasa Nistirio", "Normal", 0.5}, {"Kob", null, 27.0 / 57}, {"Giant rat (Scurrius)", null, 0.25}, {"Fragment of Seren", null, 0.25}};
		for (Object[] c : cases)
		{
			Target t = new Target(monster((String) c[0], (String) c[1]), null);
			double none = DefenceCalc.evaluate(melee, p, t, DefenceCalc.Protect.NONE, false).dps;
			assertTrue((String) c[0], none > 0);
			assertEquals((String) c[0], (double) c[2] * none, DefenceCalc.evaluate(melee, p, t, DefenceCalc.Protect.AUTO, false).dps, 1e-9);
		}
		// Doom: only his tongue gets through, and only up close
		Target doom = new Target(monster("Doom of Mokhaiotl", "Delve 1"), null);
		assertEquals(0, DefenceCalc.evaluate(bow, p, doom, DefenceCalc.Protect.AUTO, false).dps, 1e-9);
		assertTrue(DefenceCalc.evaluate(melee, p, doom, DefenceCalc.Protect.AUTO, false).dps > 0);
		// The Nightmare's attacks hit 20% harder through the wrong prayer, and the right one stops 80%
		Target nightmare = new Target(monster("The Nightmare", null), null);
		double none = DefenceCalc.evaluate(melee, p, nightmare, DefenceCalc.Protect.NONE, false).dps;
		assertEquals(0.2 * none, DefenceCalc.evaluate(melee, p, nightmare, DefenceCalc.Protect.SWITCH, false).dps, 1e-9);
		assertEquals(1.2 * none, DefenceCalc.evaluate(melee, p, nightmare, DefenceCalc.Protect.MELEE, false).dps, 1e-9);
		// the Rondache takes 2 off what's left after the prayer, not before: a quarter of Vardorvis' 38 is 9 at most
		Target vardorvis = new Target(monster("Vardorvis", "Post-quest"), null);
		DefenceCalc.Incoming bare = DefenceCalc.evaluate(wear("Lash", "Abyssal whip"), p, vardorvis, DefenceCalc.Protect.MELEE, false);
		DefenceCalc.Incoming rondache = DefenceCalc.evaluate(wear("Lash", "Abyssal whip", "Rondache"), p, vardorvis, DefenceCalc.Protect.MELEE, false);
		assertTrue(rondache.dps > 0 && rondache.dps < bare.dps * 0.7);
		// a quarter of Verac's attacks ignore your defence and go through prayer, for up to 15 instead of 23, every 5 ticks
		Target verac = new Target(monster("Verac the Defiled", null), null);
		assertEquals(0.25 * 7.5 / 3, DefenceCalc.evaluate(melee, p, verac, DefenceCalc.Protect.MELEE, false).dps, 1e-9);
		assertTrue(DefenceCalc.evaluate(melee, p, verac, DefenceCalc.Protect.NONE, false).dps > 0.25 * 11.5 / 3);
		// Treus Dayth: Protect from Missiles takes his pickaxes from 15 to 10
		Target treus = new Target(monster("Treus Dayth", null), null);
		assertEquals(10.0 / 15 * DefenceCalc.evaluate(bow, p, treus, DefenceCalc.Protect.NONE, false).dps,
			DefenceCalc.evaluate(bow, p, treus, DefenceCalc.Protect.RANGED, false).dps, 1e-9);
	}

	/** Damage a second, the most it can be. */
	private static double taken(Loadout l, PlayerSetup p, Target t, DefenceCalc.Protect prayer)
	{
		return DefenceCalc.evaluate(l, p, t, prayer, false).dps;
	}

	/** Which styles reach you and how often, where the monsters' OSRS Wiki pages say so. */
	@Test
	public void attackStylesFollowTheWiki()
	{
		DefenceCalc.Protect none = DefenceCalc.Protect.NONE;
		DefenceCalc.Protect melee = DefenceCalc.Protect.MELEE;
		DefenceCalc.Protect ranged = DefenceCalc.Protect.RANGED;
		DefenceCalc.Protect magic = DefenceCalc.Protect.MAGIC;
		PlayerSetup p = zeal();
		// no armour, so a style's hit chance is the same whichever weapon is in hand
		Loadout close = wear("Lash", "Abyssal whip");
		Loadout far = wear("Rapid", "Rune crossbow");
		// half and half from further away, and predictable enough to switch prayers
		for (String[] x : new String[][]{{"Venenatis", null}, {"Spindel", null}, {"Hydra", null}, {"Alchemical Hydra", "Fire"}})
		{
			Target t = new Target(monster(x[0], x[1]), null);
			assertEquals(x[0], taken(far, p, t, none), taken(far, p, t, ranged) + taken(far, p, t, magic), 1e-9);
			assertTrue(x[0], taken(far, p, t, magic) > 0);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(far, p, t, DefenceCalc.Protect.AUTO, false);
			assertEquals(x[0], DefenceCalc.Protect.SWITCH, in.prayer);
			assertEquals(x[0], 0, in.dps, 1e-9);
			assertEquals(x[0] + ": no range, the odds are known", in.least, in.dps, 0);
		}
		// the Corporeal Beast's three magic attacks are as common as each other from a distance, and prayer stops a third
		Target corp = new Target(monster("Corporeal Beast", null), null);
		DefenceCalc.Incoming beast = DefenceCalc.evaluate(far, p, corp, magic, false);
		assertEquals(beast.least, beast.dps, 0);
		assertEquals(2.0 / 3 * taken(far, p, corp, none), beast.dps, 1e-9);
		// Akkha takes turns with all three, and walks up to you for the melee ones
		Target akkha = new Target(monster("Akkha", null), null);
		assertTrue(taken(far, p, akkha, melee) < taken(far, p, akkha, none));
		assertEquals(taken(far, p, akkha, DefenceCalc.Protect.SWITCH), DefenceCalc.evaluate(far, p, akkha, DefenceCalc.Protect.AUTO, false).least, 1e-9);
		// Dusk swaps styles half of the time if you keep up with the right prayer
		Target dusk = new Target(monster("Dusk", "Second form"), null);
		assertEquals("the odds are known", DefenceCalc.evaluate(close, p, dusk, none, false).least, taken(close, p, dusk, none), 0);
		DefenceCalc.Protect auto = DefenceCalc.Protect.AUTO;
		assertEquals(DefenceCalc.Protect.SWITCH, DefenceCalc.evaluate(close, p, dusk, auto, false).prayer);
		// what each style does alone, M and R, from two prayers: (0.2 M + 2 R) / 3 with melee, (2 M + 7/15 R) / 3 with missiles
		double withMelee = 3 * taken(close, p, dusk, melee);
		double withMissiles = 3 * taken(close, p, dusk, ranged);
		double r = (10 * withMelee - withMissiles) / (20 - 7.0 / 15);
		double m = (withMelee - 2 * r) / 0.2;
		assertEquals((m + r) / 2, taken(close, p, dusk, none), 1e-9);
		// following his last attack, two in three are blocked and one isn't
		assertEquals((m * (2 * 0.2 + 1) + r * (2 * 7.0 / 15 + 1)) / 6, taken(close, p, dusk, DefenceCalc.Protect.SWITCH), 1e-9);
		// Scurrius is mostly melee, and you can react to the rest in time
		assertEquals(0, taken(close, p, new Target(monster("Scurrius", "Solo"), null), auto), 1e-9);
		// melee when you're next to them, ranged otherwise
		for (String name : new String[]{"Venator", "Giant Sea Snake", "Abyssal guardian", "Killerwatt"})
		{
			Target t = new Target(monster(name, null), null);
			assertEquals(name, 0, DefenceCalc.evaluate(close, p, t, melee, false).least, 1e-9);
			assertTrue(name, taken(close, p, t, ranged) > 0);
			assertTrue(name, taken(far, p, t, melee) > 0);
		}
		assertEquals(0, taken(close, p, new Target(monster("Giant Sea Snake", null), null), melee), 1e-9);
		// the other way round: Karamel throws things at you up close, and casts from further away (no prayers work there)
		Target karamel = new Target(monster("Karamel", null), null);
		List<String> up = DefenceCalc.evaluate(close, p, karamel, none, true).notes;
		List<String> away = DefenceCalc.evaluate(far, p, karamel, none, true).notes;
		assertTrue(up.toString(), up.stream().anyMatch(n -> n.startsWith("Defending against: ranged")));
		assertTrue(away.toString(), away.stream().anyMatch(n -> n.startsWith("Defending against: magic")));
		// these go for the style you aren't praying against, so a prayer only helps against the one it blocks
		for (String name : new String[]{"Saradomin wizard", "Revenant dragon", "Kroy"})
		{
			Target t = new Target(monster(name, null), null);
			assertTrue(name, taken(close, p, t, melee) > 0);
			assertTrue(name, taken(close, p, t, magic) > 0);
			DefenceCalc.Incoming in = DefenceCalc.evaluate(close, p, t, magic, false);
			assertEquals(name, in.least, in.dps, 0);
		}
		// Zulrah's tanzanite form is random but mostly magic: pray against that, and up to half of it is ranged
		Target zulrah = new Target(monster("Zulrah", "Tanzanite"), null);
		DefenceCalc.Incoming snake = DefenceCalc.evaluate(far, p, zulrah, DefenceCalc.Protect.AUTO, false);
		assertEquals(magic, snake.prayer);
		assertEquals(0, snake.least, 1e-9);
		assertTrue(snake.dps > 0);
		// Verzik's second form and the Wardens' last one only do what you can dodge
		for (String[] x : new String[][]{{"Verzik Vitur", "Normal mode, Phase 2"}, {"Tumeken's Warden", "Enraged"}, {"Ocellus", "Phase 2"}})
		{
			assertEquals(x[0], 0, taken(close, p, new Target(monster(x[0], x[1]), null), none), 0);
		}
	}

	/** Max hits come from the monsters' info boxes on the OSRS Wiki, which the formula from their stats often misses. */
	@Test
	public void maxHitsComeFromTheInfoBoxes()
	{
		Object[][] hits = {{"Abomination", null, 23, 23}, {"Lizardman shaman", "Standard", 31, 21}, {"Drake", null, 15, 15}, {"Jal-Nib", null, 4},
			{"Ket-Zek", "Standard", 49, 55}, {"Aviansie", "Level 89", 12}, {"Dark beast", null, 17, 8}, {"Acidic Araxyte", null, 15},
			{"Colossal Hydra", null, 34, 34}, {"Justiciar Zachariah", null, 26, 43}, {"Gorak", "Level 145", 14}};
		for (Object[] h : hits)
		{
			Monster m = monster((String) h[0], (String) h[1]);
			int[] expected = Arrays.stream(h, 2, h.length).mapToInt(x -> (Integer) x).sorted().toArray();
			assertArrayEquals((String) h[0], expected, m.ak.stream().mapToInt(a -> a.m).sorted().toArray());
		}
		assertEquals("typeless: no prayer helps", "none", monster("Gorak", "Level 145").ak.get(0).p);
		Monster.Attack jaguar = monster("Jaguar warrior", null).ak.get(0);
		assertEquals("three hits at once", 3, jaguar.x);
	}

	@Test
	public void someAttacksAlwaysHit()
	{
		PlayerSetup p = zeal();
		Loadout bare = wear("Lash", "Abyssal whip");
		Loadout tank = wear("Lash", "Abyssal whip", "Torva full helm", "Torva platebody", "Torva platelegs", "Avernic defender");
		for (String[] boss : new String[][]{{"Duke Sucellus", "Post-quest, Awake"}, {"The Maiden of Sugadinti", "Normal"}})
		{
			Target t = new Target(monster(boss[0], boss[1]), null);
			double a = DefenceCalc.evaluate(bare, p, t, DefenceCalc.Protect.NONE, false).dps;
			assertTrue(boss[0], a > 0);
			assertEquals(boss[0] + ": armour makes no difference", a, DefenceCalc.evaluate(tank, p, t, DefenceCalc.Protect.NONE, false).dps, 1e-9);
		}
		Target graardor = new Target(monster("General Graardor", null), null);
		assertTrue("others do miss", DefenceCalc.evaluate(tank, p, graardor, DefenceCalc.Protect.NONE, false).dps
			< DefenceCalc.evaluate(bare, p, graardor, DefenceCalc.Protect.NONE, false).dps * 0.9);
	}

	@Test
	public void someBossesCannotBeDrained()
	{
		Target.Reductions r = new Target.Reductions();
		r.dwh = 1;
		r.accursed = true;
		r.ayak = 40;
		String[][] immune = {{"Duke Sucellus", "Awakened, Awake"}, {"The Leviathan", "Awakened"}, {"The Whisperer", "Awakened"}, {"Vardorvis", "Awakened"},
			{"Yama", "Glyphic Attenuation"}, {"Yama", "Glyphic Attenuation, Phase 3"}, {"Demonic Brutus", "Brutus"}, {"Blood Moon", null},
			{"Blue Moon", null}, {"Eclipse Moon", "Regular"}, {"Verzik Vitur", "Normal mode, Phase 3"}};
		for (String[] boss : immune)
		{
			Target before = new Target(monster(boss[0], boss[1]), null);
			Target after = new Target(monster(boss[0], boss[1]), r);
			assertEquals(boss[0], before.defence, after.defence);
			assertEquals(boss[0], before.magicLevel, after.magicLevel);
			assertArrayEquals(boss[0], before.defBonus, after.defBonus);
		}
		for (String[] boss : new String[][]{{"Duke Sucellus", "Post-quest, Awake"}, {"The Leviathan", "Post-quest"}, {"The Whisperer", "Post-quest"}, {"Yama", "Normal"}})
		{
			assertTrue(boss[0], new Target(monster(boss[0], boss[1]), r).defence < new Target(monster(boss[0], boss[1]), null).defence);
		}
		// so the planner leaves the warhammer at home there, and brings it to the ones it works on
		assertFalse(uses(specPlanFor("Blood Moon", null, "Dragon warhammer", "Dragon claws").best, "Dragon warhammer"));
		assertFalse(uses(specPlanFor("Duke Sucellus", "Awakened, Awake", "Dragon warhammer", "Dragon claws").best, "Dragon warhammer"));
		assertTrue(uses(specPlanFor("The Whisperer", "Post-quest", "Elder maul", "Dragon claws").best, "Elder maul"));
	}

	@Test
	public void bossesThatStopBoltsAndSpells()
	{
		PlayerSetup p = zeal();
		Target yama = new Target(monster("Yama", "Normal"), null);
		Target contract = new Target(monster("Yama", "Glyphic Attenuation"), null);
		Target brutus = new Target(monster("Demonic Brutus", "Brutus"), null);
		for (String gem : new String[]{"Ruby", "Diamond", "Onyx", "Opal", "Pearl", "Dragonstone"})
		{
			Loadout with = wear("Rapid", "Armadyl crossbow", gem + " dragon bolts (e)");
			Loadout plain = wear("Rapid", "Armadyl crossbow", "Dragon bolts");
			assertTrue(gem, dps(with, p, yama) > dps(plain, p, yama) * 1.01);
			assertEquals(gem, dps(plain, p, brutus), dps(with, p, brutus), 1e-9);
			boolean stopped = gem.equals("Ruby") || gem.equals("Diamond");
			assertEquals(gem, !stopped, dps(with, p, contract) > dps(plain, p, contract) * 1.01);
			assertEquals(gem, gem.equals("Ruby"), DpsCalc.hpDependent(with, yama));
			assertFalse(gem, DpsCalc.hpDependent(with, contract) || DpsCalc.hpDependent(with, brutus));
		}
		// his contracts also make him faster and stronger
		assertEquals(7, contract.base.spd);
		assertTrue(contract.base.ak.stream().allMatch(a -> a.m == 53));
		// the Archive Guardian shrugs off Ancient Magicks, Xamphur every spell
		Target guardian = new Target(monster("Archive Guardian", "Grounded"), null);
		assertEquals(0, cast("Kodai wand", Spell.ICE_BARRAGE, p, "Archive Guardian", "Grounded").dps, 0);
		assertTrue(cast("Kodai wand", Spell.FIRE_SURGE, p, "Archive Guardian", "Grounded").dps > 0);
		assertEquals(0, cast("Kodai wand", Spell.FIRE_SURGE, p, "Xamphur", null).dps, 0);
		Optimizer.Result mage = new Optimizer(kit("Kodai wand", "Ancestral robe top"), p, guardian).best(Optimizer.Group.MAGIC);
		assertEquals("fire", mage.loadout.spell.element);
	}

	private static double dps(Loadout l, PlayerSetup p, Target t)
	{
		return DpsCalc.evaluate(l, p, t, false, false).dps;
	}

	@Test
	public void slotsAreNotLeftEmptyWhenSomethingCanGoThere()
	{
		Target t = new Target(monster("General Graardor", null), null);
		// none of this armour adds melee damage, but going without would only hurt
		Optimizer.Result r = new Optimizer(kit("Abyssal whip", "Rune platelegs", "Adamant platelegs", "Rune platebody", "Rune full helm",
			"Lightbearer", "Ring of wealth (i)"), zeal(), t).best(Optimizer.Group.MELEE);
		assertEquals("Rune platelegs", r.loadout.get(Slots.LEGS).name());
		assertEquals("Rune platebody", r.loadout.get(Slots.BODY).name());
		assertEquals("Rune full helm", r.loadout.get(Slots.HEAD).name());
		assertEquals("Lightbearer", r.loadout.get(Slots.RING).name());
		double bare = DpsCalc.evaluate(wear("Lash", "Abyssal whip"), zeal(), t, false, false).dps;
		assertEquals("no damage lost", bare, r.eval.dps, 1e-9);
		// armour that costs a mage a lot of accuracy stays off
		Optimizer.Result mage = new Optimizer(kit("Trident of the Swamp", "Torva platebody"), zeal(), t).best(Optimizer.Group.MAGIC);
		double without = DpsCalc.evaluate(wear("Accurate", "Trident of the Swamp"), zeal(), t, false, false).dps;
		assertTrue(mage.eval.dps >= without * 0.99 - 1e-9);
	}

	@Test
	public void zoryasTomeSpecCountsItsBoostedCasts()
	{
		PlayerSetup p = zeal();
		Target t = new Target(monster("General Graardor", null), null);
		Loadout l = wear("Accurate", "Zorya's tome", "Ancestral robe top", "Ancestral robe bottom", "Occult necklace");
		DpsCalc.Eval normal = DpsCalc.evaluate(l, p, t, false, true);
		DpsCalc.Eval spec = DpsCalc.evaluate(l, p, t, true, true);
		// the wiki calculator's numbers: +150% accuracy, +60% damage
		assertEquals(normal.maxHit * 160 / 100, spec.maxHit);
		assertTrue(spec.accuracy > normal.accuracy);
		// played out: the special, then three casts with the same rolls at 2 ticks each if it landed
		java.util.Random rnd = new java.util.Random(3);
		double damage = 0;
		double ticks = 0;
		int tries = 200000;
		for (int i = 0; i < tries; i++)
		{
			boolean hit = rnd.nextDouble() < spec.accuracy;
			damage += hit ? rnd.nextInt(spec.maxHit + 1) : 0;
			ticks += 3;
			for (int k = 0; hit && k < 3; k++)
			{
				damage += rnd.nextDouble() < spec.accuracy ? rnd.nextInt(spec.maxHit + 1) : 0;
				ticks += 2;
			}
		}
		double casts = DpsCalc.extraCasts(gear("Zorya's tome"), spec);
		assertEquals(damage / tries, spec.expected * (1 + casts), 0.5);
		assertEquals(ticks / tries, 3 + casts * 2, 0.05);
		// so it's the special to use with a trident on a long kill
		SpecPlanner.Recommendation r = new Optimizer(kit("Trident of the Swamp", "Zorya's tome", "Eye of Ayak", "Ancestral robe top",
			"Ancestral robe bottom", "Occult necklace"), p, t).best(Optimizer.Group.MAGIC).specPlan;
		assertTrue(uses(r.best, "Zorya's tome"));
	}

	@Test
	public void tonalzticsSpecLowersDefenceByMagic()
	{
		PlayerSetup p = zeal();
		Monster zulrah = monster("Zulrah", "Serpentine");
		Target t = new Target(zulrah, null);
		Target.Reductions two = new Target.Reductions();
		two.ralos = 2;
		assertEquals(t.defence - 2 * (t.magicLevel / 8), new Target(zulrah, two).defence);
		SpecPlanner.Recommendation r = new Optimizer(kit("Toxic blowpipe", "Dragon dart", "Tonalztics of Ralos", "Masori body (f)"), p, t)
			.best(Optimizer.Group.RANGED).specPlan;
		assertNotNull(r);
		System.out.printf("Zulrah with Tonalztics: %s, %.1fs instead of %.1fs%n", r.best == null ? "none" : r.best.describe(), r.ttk(), r.noSpecTtk);
	}

	@Test
	public void ursineChainmaceSpecAddsDamageOverTime()
	{
		PlayerSetup p = zeal();
		p.inWilderness = true;
		Target t = new Target(monster("Vet'ion", "Normal"), null);
		Loadout l = wear("Pummel", "Ursine chainmace");
		DpsCalc.Eval normal = DpsCalc.evaluate(l, p, t, false, true);
		DpsCalc.Eval spec = DpsCalc.evaluate(l, p, t, true, true);
		assertEquals("same hit, better odds", normal.maxHit, spec.maxHit);
		assertEquals(20 * spec.accuracy, DpsCalc.specBurn("Ursine chainmace", spec, t), 1e-9);
	}

	@Test
	public void defenceCantBeLoweredPastTheWikisLimits()
	{
		Target.Reductions lots = new Target.Reductions();
		lots.bgsDamage = 1000;
		assertEquals(60, new Target(monster("Doom of Mokhaiotl", "Delve 1"), lots).defence);
		assertEquals(125, new Target(monster("Phantom Muspah", "Ranged"), lots).defence);
		// it comes back after every screech, so damage specs are the ones to use
		Target maggot = new Target(monster("Maggot King", "Far"), lots);
		assertEquals(maggot.base.def, maggot.defence);
		SpecPlanner.Recommendation r = new Optimizer(kit("Abyssal whip", "Elder maul", "Dragon warhammer", "Dragon claws", "Torva platebody"), zeal(),
			new Target(monster("Maggot King", "Nearby"), null)).best(Optimizer.Group.MELEE).specPlan;
		assertEquals("Dragon claws", r.best.specs.get(0).weapon.name());
	}

	@Test
	public void atlatlIsBoostedByRangedPrayersOnly()
	{
		// OSRS Wiki: Strength level and bonus, but "it does not benefit from melee prayers. Ranged prayers boost both"
		Loadout l = wear("Rapid", "Eclipse atlatl", "Atlatl dart", "Amulet of strength");
		Target t = new Target(monster("General Graardor", null), null);
		PlayerSetup p = maxed(false);
		int none = DpsCalc.evaluate(l, p, t, false, false).maxHit;
		p.meleeStrengthPct = 128;
		assertEquals(none, DpsCalc.evaluate(l, p, t, false, false).maxHit);
		p.rangedStrengthPct = 123;
		assertTrue(DpsCalc.evaluate(l, p, t, false, false).maxHit > none);
	}

	@Test
	public void armadylCrossbowSpecDoublesBoltEffects()
	{
		assertEquals(50, (int) DpsCalc.SPEC_COSTS.get("Armadyl crossbow"));
		Loadout l = wear("Rapid", "Armadyl crossbow", "Diamond dragon bolts (e)");
		Target t = new Target(monster("General Graardor", null), null);
		for (boolean diary : new boolean[]{false, true})
		{
			PlayerSetup p = maxed(true);
			p.kandarinDiary = diary;
			for (boolean spec : new boolean[]{false, true})
			{
				DpsCalc.Eval e = DpsCalc.evaluate(l, p, t, spec, true);
				// 10% (20% with the special), and the diary's extra 1% isn't doubled; the effect ignores accuracy
				double chance = (spec ? 0.2 : 0.1) + (diary ? 0.01 : 0);
				int bolts = e.maxHit;
				int max = 0;
				while (max * 115 / 100 < bolts)
				{
					max++;
				}
				double normal = (max * (max + 1) / 2.0 + 1) / (max + 1); // a 0 that lands is raised to 1
				double effect = (bolts * (bolts + 1) / 2.0 + 1) / (bolts + 1);
				assertEquals(spec + " " + diary, (1 - chance) * e.accuracy * normal + chance * effect, e.expected, 0.03);
			}
		}
	}

	@Test
	public void clawsTakeMonsterRulesOnEachHit()
	{
		PlayerSetup p = maxed(true);
		for (String claws : new String[]{"Dragon claws", "Burning claws"})
		{
			Loadout l = wear("Slash", claws);
			Monster knight = monster("Elite Black Knight", null);
			assertEquals(7, knight.fa);
			Monster bare = copy(knight);
			bare.fa = 0;
			DpsCalc.Eval with = DpsCalc.evaluate(l, p, new Target(knight, null), true, true);
			DpsCalc.Eval without = DpsCalc.evaluate(l, p, new Target(bare, null), true, true);
			// played out: every hitsplat that lands loses 7 damage
			java.util.Random rnd = new java.util.Random(5);
			int max = DpsCalc.evaluate(l, p, new Target(bare, null), false, false).maxHit;
			double flat = 0;
			double armoured = 0;
			int tries = 400000;
			for (int i = 0; i < tries; i++)
			{
				for (int hit : claws.equals("Dragon claws") ? dragonClaws(rnd, with.accuracy, max) : burningClaws(rnd, with.accuracy, max))
				{
					flat += Math.abs(hit);
					armoured += hit > 0 ? Math.max(0, hit - 7) : -hit;
				}
			}
			assertEquals(claws, flat / tries, without.expected, 0.12);
			assertEquals(claws + " against flat armour", armoured / tries, with.expected, 0.12);
			assertTrue(with.expected < without.expected - 7);
		}
		// Blue Moon takes 5 more from every hit
		Monster moon = monster("Blue Moon", null);
		Monster bare = copy(moon);
		bare.fa = 0;
		Loadout l = wear("Slash", "Dragon claws");
		double more = DpsCalc.evaluate(l, p, new Target(moon, null), true, false).expected - DpsCalc.evaluate(l, p, new Target(bare, null), true, false).expected;
		assertTrue("up to 4 hits: " + more, more > 8);
	}

	/** One use of the dragon claws' special (OSRS Wiki); a miss that still does 1 damage is negative. */
	private static int[] dragonClaws(java.util.Random rnd, double acc, int max)
	{
		for (int roll = 0; roll < 4; roll++)
		{
			if (rnd.nextDouble() < acc)
			{
				int low = max * (4 - roll) / 4;
				int d = low + rnd.nextInt(max);
				return roll == 0 ? new int[]{d / 2, d / 4, d / 8, d / 8 + 1} : roll == 1 ? new int[]{d / 2, d / 4, d / 4 + 1}
					: roll == 2 ? new int[]{d / 2, d / 2 + 1} : new int[]{d + 1};
			}
		}
		return rnd.nextInt(3) < 2 ? new int[]{-1, -1} : new int[0];
	}

	private static int[] burningClaws(java.util.Random rnd, double acc, int max)
	{
		for (int roll = 0; roll < 3; roll++)
		{
			if (rnd.nextDouble() < acc)
			{
				int low = max * (3 - roll) / 4;
				int d = low + rnd.nextInt(max + 1);
				return roll == 0 ? new int[]{d / 2, d / 4, d / 4} : roll == 1 ? new int[]{Math.max(0, d / 2 - 1), Math.max(0, d / 2 - 1), 2}
					: new int[]{Math.max(0, d - 2), 1, 1};
			}
		}
		int r = rnd.nextInt(5);
		return r == 0 ? new int[0] : r < 3 ? new int[]{-1} : new int[]{-1, -1};
	}

	@Test
	public void voidwakerSpecDealsMagicDamage()
	{
		PlayerSetup p = maxed(true);
		Loadout l = wear("Slash", "Voidwaker");
		Monster knight = monster("Elite Black Knight", null);
		Monster bare = copy(knight);
		bare.fa = 0;
		assertEquals("flat armour doesn't stop it", DpsCalc.evaluate(l, p, new Target(bare, null), true, false).expected,
			DpsCalc.evaluate(l, p, new Target(knight, null), true, false).expected, 1e-9);
		// the Great Olm's head takes a third of magic damage, Dusk none at all
		Target olm = new Target(monster("Great Olm", "Head (Normal)"), null);
		assertTrue(DpsCalc.evaluate(l, p, olm, true, false).maxHit * 2 < DpsCalc.evaluate(l, p, new Target(bare, null), true, false).maxHit);
		assertEquals(0, DpsCalc.evaluate(l, p, new Target(monster("Dusk", "First form"), null), true, false).maxHit);
		assertTrue(DpsCalc.evaluate(l, p, new Target(monster("Dusk", "First form"), null), false, false).maxHit > 0);
	}

	@Test
	public void hitsThatNeedTheFirstOneToLand()
	{
		PlayerSetup p = maxed(true);
		Target t = new Target(monster("General Graardor", null), null);
		Loadout l = wear("Lunge", "Abyssal dagger");
		DpsCalc.Eval dagger = DpsCalc.evaluate(l, p, t, true, true);
		assertEquals("one roll for both hits", 1 - dagger.accuracy, dagger.damagePmf[0], 1e-9);
		l = wear("Pound", "Dual macuahuitl");
		DpsCalc.Eval club = DpsCalc.evaluate(l, p, t, false, true);
		assertEquals("a miss with the first hit is a miss with both", 1 - club.accuracy, club.damagePmf[0], 1e-9);
		double total = 0;
		for (int i = 0; i < club.damagePmf.length; i++)
		{
			total += i * club.damagePmf[i];
		}
		assertEquals(total, club.expected, 1e-9);
		// Karil's second hit is half the first one, so an odd total like max + 0 can't come up with it
		l = wear("Rapid", "Karil's crossbow", "Bolt rack", "Karil's coif", "Karil's leathertop", "Karil's leatherskirt", "Amulet of the Damned");
		DpsCalc.Eval karil = DpsCalc.evaluate(l, p, t, false, true);
		int max = karil.maxHit * 2 / 3 + (karil.maxHit * 2 % 3 == 0 ? 0 : 1);
		assertEquals(max + max / 2, karil.maxHit);
		assertEquals("the biggest total needs the biggest hit", 0.25 * karil.accuracy / (max + 1), karil.damagePmf[karil.maxHit], 1e-9);
		// a miss does 1 damage to the Hueycoatl's tail when crush is your best bonus, the second hit's too
		l = wear("Pound", "Dual macuahuitl");
		assertEquals(0, DpsCalc.evaluate(l, p, new Target(monster("The Hueycoatl", "Tail"), null), false, true).damagePmf[1], 1e-12);
	}

	@Test
	public void lockedAndBrokenItemsCountAsUsable()
	{
		Target t = new Target(monster("General Graardor", null), null);
		double[] dps = new double[3];
		String[] versions = {"Charged", "Locked + Charged", "Locked + Uncharged"};
		for (int i = 0; i < 3; i++)
		{
			Loadout l = wear("Rapid", "Rune crossbow", "Broad bolts");
			l.set(Slots.CAPE, gear("Dizana's quiver", versions[i]));
			dps[i] = DpsCalc.evaluate(l, maxed(true), t, false, false).dps;
		}
		assertEquals(dps[0], dps[1], 1e-9);
		assertEquals(dps[0], dps[2], 1e-9);
		assertEquals("Undamaged", gear("Dharok's platebody", "0").stats.v);
		assertEquals("New", gear("Blood Moon helm", "Broken").stats.v);
		assertEquals("Uncharged", gear("Amulet of glory", "Uncharged").stats.v);
	}

	@Test
	public void godswordDrainsMagicOnceDefenceIsGone()
	{
		Monster crab = monster("Rock Crab", "Active");
		Target.Reductions r = new Target.Reductions();
		r.bgsDamage = 200;
		assertEquals(0, new Target(crab, r).magicLevel);
		Monster zulrah = monster("Zulrah", "Serpentine");
		r.bgsDamage = zulrah.def + zulrah.str + zulrah.atk + 20;
		assertEquals(zulrah.mag - 20, new Target(zulrah, r).magicLevel);
		r.bgsDamage = zulrah.def - 1;
		assertEquals(zulrah.mag, new Target(zulrah, r).magicLevel);
		// Ocellus: a minimum in phases 1 and 3, none for the Blade in phase 2
		r.bgsDamage = 1000;
		assertEquals(129, new Target(monster("Ocellus", "Phase 1"), r).defence);
		assertEquals(0, new Target(monster("Ocellus", "Phase 2"), r).defence);
		assertEquals(150, new Target(monster("Ocellus", "Phase 3"), r).defence);
	}

	@Test
	public void eyeOfAyakSpecLowersMagicDefence()
	{
		Monster araxxor = monster("Araxxor", null);
		Target.Reductions r = new Target.Reductions();
		r.ayak = 10;
		Target t = new Target(araxxor, null);
		assertEquals(Math.max(0, t.defBonus[3] - 10), new Target(araxxor, r).defBonus[3]);
		r.ayak = 10000;
		assertEquals(0, new Target(araxxor, r).defBonus[3]);
		Monster guardian = monster("Archive Guardian", null);
		assertEquals("its Magic defence can't be lowered", new Target(guardian, null).defBonus[3], new Target(guardian, r).defBonus[3]);
		// against a boss with lots of Magic defence, two specials at the start speed up every cast after them
		PlayerSetup p = maxed(true);
		Target sarachnis = new Target(monster("Sarachnis", null), null);
		assertEquals(150, sarachnis.defBonus[3]);
		Optimizer.Result with = new Optimizer(kit("Eye of Ayak", "Ancestral robe top", "Ancestral robe bottom", "Occult necklace"), p, sarachnis)
			.best(Optimizer.Group.MAGIC);
		assertTrue(uses(with.specPlan.best, "Eye of Ayak"));
		assertTrue(with.specPlan.best.afterDps > with.eval.dps * 1.02);
		assertTrue(with.specPlan.best.outcomes.stream().anyMatch(o -> o.landed.equals("Eye of Ayak")));
	}

	@Test
	public void darklightSpecWorksLikeArclights()
	{
		Target t = new Target(monster("K'ril Tsutsaroth", null), null);
		SpecPlanner.Recommendation dark = new Optimizer(kit("Abyssal whip", "Darklight", "Rune platebody"), zeal(), t).best(Optimizer.Group.MELEE).specPlan;
		assertNotNull(dark);
		assertEquals(SpecPlanner.Kind.ARCLIGHT, SpecPlanner.kind(gear("Darklight"), t));
		if (dark.best != null && uses(dark.best, "Darklight"))
		{
			assertTrue(dark.best.outcomes.stream().allMatch(o -> o.landed.startsWith("Darklight")));
		}
	}

	@Test
	public void demonbaneStrengthOfUnusualDemons()
	{
		assertEquals(200, new Target(monster("Void Flare", null), null).demonbaneVulnerability());
		assertEquals(25, new Target(monster("Jelly (Dreadnoth)", null), null).demonbaneVulnerability());
		assertEquals(100, new Target(monster("Black demon", null), null).demonbaneVulnerability());
	}

	@Test
	public void raidMonstersAlwaysHaveHealthAndGuardiansFollowMining()
	{
		for (Monster m : data.getMonsters())
		{
			assertTrue(m.displayName(), m.hp <= 0 || new Target(m, null).hp >= 1);
		}
		Target.Raid raid = new Target.Raid();
		raid.mining = 60;
		Monster guardian = monster("Guardian (Chambers of Xeric)", "Normal");
		assertEquals(151 + 60, new Target(guardian, null, raid).hp);
		assertEquals(151 + 99, new Target(guardian, null).hp);
	}

	@Test
	public void spellsFitTheStaffAndGear()
	{
		PlayerSetup p = maxed(true);
		// the Twinflame staff only hits twice below surges
		Target zilyana = new Target(monster("Commander Zilyana", null), null);
		Optimizer.Result r = new Optimizer(kit("Twinflame staff", "Occult necklace", "Ahrim's robetop"), p, zilyana).best(Optimizer.Group.MAGIC);
		assertTrue(String.valueOf(r.loadout.spell), r.loadout.spell.displayName.endsWith(" Wave"));
		// chaos gauntlets lift bolts (12 + 3) past the first blasts (13)
		p.magic = p.baseMagic = 45;
		r = new Optimizer(kit("Staff of fire", "Chaos gauntlets"), p, zilyana).best(Optimizer.Group.MAGIC);
		assertTrue(String.valueOf(r.loadout.spell), r.loadout.spell.displayName.endsWith(" Bolt"));
		r = new Optimizer(kit("Staff of fire", "Leather gloves"), p, zilyana).best(Optimizer.Group.MAGIC);
		assertTrue(String.valueOf(r.loadout.spell), r.loadout.spell.displayName.endsWith(" Blast"));
		// a tome, its amulet and its spell only pay off together: found among weapons that do more without them
		p = maxed(true);
		p.magic = p.baseMagic = 62;
		Target nylo = new Target(monster("Nylocas Prinkipas", "Magic"), null);
		String[] owned = {"Zorya's tome", "Volatile Nightmare staff", "Ancestral hat", "Virtus mask", "Imbued Guthix cape", "Occult necklace",
			"Elemental amulet", "Ahrim's robetop", "Twisted ancestral robe bottom", "Tome of Fire", "Arcane spirit shield", "Bloodbark gauntlets", "Brimstone ring"};
		Optimizer.Result best = new Optimizer(kit(owned), p, nylo).best(Optimizer.Group.MAGIC);
		for (String weapon : new String[]{"Zorya's tome", "Volatile Nightmare staff"})
		{
			Optimizer opt = new Optimizer(kit(owned), p, nylo);
			opt.lock(Slots.WEAPON, gear(weapon));
			assertTrue(weapon, opt.best(Optimizer.Group.MAGIC).eval.dps <= best.eval.dps + 1e-9);
		}
	}

	/** An endgame bank is the hard case for the search: hundreds of items that could all be the best one somewhere. */
	@Test
	public void richBankIsFast() throws Exception
	{
		Map<Integer, List<Gear>> bySlot = new HashMap<>();
		for (Gear g : everyItem())
		{
			if (!g.stats.pvpOnly())
			{
				bySlot.computeIfAbsent(g.slot, k -> new ArrayList<>()).add(g);
			}
		}
		java.util.Set<Gear> bank = new java.util.LinkedHashSet<>();
		for (List<Gear> slot : bySlot.values())
		{
			// the best 14 for each kind of attack and for defence
			for (int kind = 0; kind < 4; kind++)
			{
				final int k = kind;
				slot.sort(java.util.Comparator.comparingInt((Gear g) -> -(k == 0 ? g.stats.str() * 3 + Math.max(g.stats.stab(), Math.max(g.stats.slash(), g.stats.crush()))
					: k == 1 ? g.stats.rangedStr() * 3 + g.stats.ranged() : k == 2 ? g.stats.magicDmg() + g.stats.magic()
					: g.stats.defence(0) + g.stats.defence(1) + g.stats.defence(2) + g.stats.defence(3) + g.stats.defence(4))));
				bank.addAll(slot.subList(0, Math.min(14, slot.size())));
			}
		}
		DpsCalc.SPEC_COSTS.keySet().forEach(n -> bank.add(gear(n)));
		List<Gear> owned = new ArrayList<>(bank);
		java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
		try
		{
			for (String[] m : new String[][]{{"The Maiden of Sugadinti", "Normal"}, {"Yama", "Glyphic Attenuation"}, {"Sarachnis", null}})
			{
				Target t = new Target(monster(m[0], m[1]), null);
				long start = System.currentTimeMillis();
				List<java.util.concurrent.Future<Optimizer.Result>> running = new ArrayList<>();
				for (Optimizer.Group g : Optimizer.Group.values())
				{
					running.add(pool.submit(() -> new Optimizer(owned, maxed(true), t).best(g)));
				}
				for (java.util.concurrent.Future<Optimizer.Result> f : running)
				{
					assertNotNull(f.get());
				}
				long ms = System.currentTimeMillis() - start;
				System.out.println(owned.size() + " GOOD ITEMS vs " + m[0] + " took " + ms + " ms (3 threads)");
				assertTrue("too slow: " + ms + " ms", ms < 15000);
			}
		}
		finally
		{
			pool.shutdownNow();
		}
	}

	@Test
	public void blowpipesOnlyTakeDartsThatFit()
	{
		Target t = new Target(monster("General Graardor", null), null);
		Gear dragonP = gear("Dragon dart", "Poison++");
		Object[][] cases = {
			{"Toxic blowpipe", new String[]{"Dragon dart", "Rune dart"}, "Dragon dart"},
			{"Rosewood blowpipe", new String[]{"Dragon dart", "Amethyst dart", "Rune dart", "Mithril dart"}, "Rune dart"},
			{"Ironwood blowpipe", new String[]{"Rune dart", "Adamant dart", "Black dart"}, "Adamant dart"},
			{"Camphor blowpipe", new String[]{"Dragon dart", "Iron dart"}, "Iron dart"}};
		for (Object[] c : cases)
		{
			List<Gear> owned = new ArrayList<>();
			owned.add(gear((String) c[0]));
			owned.add(dragonP);
			for (String dart : (String[]) c[1])
			{
				owned.add(gear(dart, "Unpoisoned"));
			}
			Optimizer opt = new Optimizer(owned, maxed(true), t);
			opt.lock(Slots.WEAPON, owned.get(0));
			assertEquals(c[2], opt.best(Optimizer.Group.RANGED).loadout.loadedDart().displayName);
		}
		// no darts to be seen: they're in the blowpipe, so rune ones are assumed (and said so) unless another kind is picked
		List<Gear> owned = kit("Toxic blowpipe", "Rosewood blowpipe", "Ironwood blowpipe");
		data.blowpipeDarts().forEach(d -> owned.add(Gear.maybeLoaded(d)));
		assertEquals(9, data.blowpipeDarts().size());
		for (int i = 0; i < 3; i++)
		{
			Optimizer opt = new Optimizer(owned, maxed(true), t);
			opt.lock(Slots.WEAPON, owned.get(i));
			Optimizer.Result r = opt.best(Optimizer.Group.RANGED);
			assertEquals(i < 2 ? "Rune dart" : "Adamant dart", r.loadout.loadedDart().displayName);
			assertTrue(r.eval.notes.toString(), r.eval.notes.stream().anyMatch(n -> n.startsWith("No darts in your bank")));
			assertTrue("only what the bank shows", r.allItems().stream().noneMatch(g -> g.displayName.endsWith(" dart")));
		}
		Optimizer opt = new Optimizer(owned, maxed(true), t);
		Gear dragon = Gear.maybeLoaded(gear("Dragon dart", "Unpoisoned").stats);
		opt.lock(Slots.DARTS, dragon);
		Optimizer.Result r = opt.best(Optimizer.Group.RANGED);
		assertEquals("Toxic blowpipe", r.loadout.weapon().name());
		assertEquals(dragon, r.loadout.loadedDart());
		assertTrue(r.eval.notes.stream().noneMatch(n -> n.startsWith("No darts in your bank")));
		// and they're never thrown or worn: they may not exist
		List<Gear> only = kit("Toxic blowpipe");
		data.blowpipeDarts().forEach(d -> only.add(Gear.maybeLoaded(d)));
		assertTrue(new Optimizer(only, maxed(true), t).best(Optimizer.Group.RANGED).specs.stream().noneMatch(o -> o.weapon.name().endsWith(" dart")));
	}

	/** Items and monsters get renamed now and then: every name the rules look for has to exist in the data. */
	@Test
	public void namesInTheRulesExist() throws Exception
	{
		java.util.Set<String> items = new java.util.HashSet<>();
		for (int id = 0; id < 40000; id++)
		{
			Equip e = data.item(id);
			if (e != null)
			{
				items.add(e.n);
				items.add(e.name());
			}
		}
		java.util.Set<String> monsters = new java.util.HashSet<>();
		data.getMonsters().forEach(m -> monsters.add(m.n));
		for (String weapon : DpsCalc.SPEC_COSTS.keySet())
		{
			assertTrue("special attack weapon " + weapon, items.contains(weapon));
		}
		java.util.Set<String> unknown = new java.util.TreeSet<>();
		String name = "\"((?:[^\"\\\\]|\\\\.)+)\"";
		for (String file : new String[]{"DpsCalc", "Target", "DefenceCalc", "Protection", "Optimizer", "SpecPlanner"})
		{
			String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/bisfinder/calc/" + file + ".java")),
				java.nio.charset.StandardCharsets.UTF_8);
			java.util.regex.Matcher worn = java.util.regex.Pattern.compile("wearing(?:All)?\\(([^;{}]*?)\\)(?:\\)|;| |$)").matcher(src);
			while (worn.find())
			{
				java.util.regex.Matcher m = java.util.regex.Pattern.compile(name).matcher(worn.group(1));
				while (m.find())
				{
					if (!items.contains(m.group(1)) && m.group(1).trim().equals(m.group(1)))
					{
						unknown.add(file + ": item " + m.group(1));
					}
				}
			}
			java.util.regex.Matcher target = java.util.regex.Pattern.compile("(?:t\\.name|m\\.n|t\\.base\\.n)\\.equals\\(" + name + "\\)").matcher(src);
			while (target.find())
			{
				if (!monsters.contains(target.group(1)))
				{
					unknown.add(file + ": monster " + target.group(1));
				}
			}
		}
		// not in the calculator's data (yet), so harmless
		unknown.remove("DpsCalc: item Bone claws");
		unknown.remove("DpsCalc: item Silverlight (dyed)");
		unknown.remove("DpsCalc: item Emerald sickle");
		assertEquals(new java.util.TreeSet<String>(), unknown);
	}
}
