package com.bisfinder.calc;

import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.bisfinder.data.Monster;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Random setups checked against the OSRS Wiki's DPS calculator (December 2026): DPS, hit chance, max hit, kill time and
 * special attacks all agreed with it. A change in the formula that moves any of them shows up here. Setups with an item or
 * monster the game has changed since are left out.
 */
public class WikiCalculatorTest
{
	@Test
	public void agreesWithTheWikiCalculator()
	{
		GameData data = new GameData(new Gson());
		JsonArray setups = new Gson().fromJson(new InputStreamReader(getClass().getResourceAsStream("/com/bisfinder/wiki_calculator.json"),
			StandardCharsets.UTF_8), JsonArray.class);
		int checked = 0;
		for (JsonElement e : setups)
		{
			checked += check(data, e.getAsJsonObject()) ? 1 : 0;
		}
		System.out.println("WIKI CALCULATOR: " + checked + " of " + setups.size() + " setups checked");
		assertTrue("too few setups left that the game hasn't changed: make new ones", checked > 150);
	}

	/** Changes with any stat of these items or the monster. */
	private static int stats(Monster m, List<Gear> gear)
	{
		int sum = m.hp + 3 * m.def + 5 * m.mag + 1000 * m.fa + 17 * m.ws;
		for (int i = 0; m.d != null && i < m.d.length; i++)
		{
			sum += (i + 1) * m.d[i];
		}
		for (Gear g : gear)
		{
			for (int i = 0; i < 5; i++)
			{
				sum += (i + 1) * g.stats.o[i] + (i + 10) * g.stats.defence(i) + (i < 4 ? (i + 6) * g.stats.b[i] : 0);
			}
			sum += 31 * g.stats.sp;
		}
		return sum;
	}

	/** Returns false when the game has changed something in this setup, so its numbers no longer apply. */
	private static boolean check(GameData data, JsonObject c)
	{
		String version = c.has("v") ? c.get("v").getAsString() : "";
		Monster m = data.getMonsters().stream().filter(x -> x.id == c.get("m").getAsInt() && x.n.equals(c.get("n").getAsString())
			&& version.equals(x.v == null ? "" : x.v)).findFirst().orElse(null);
		Loadout l = new Loadout();
		List<Gear> gear = new ArrayList<>();
		for (JsonElement id : c.getAsJsonArray("g"))
		{
			Gear g = gear(data, id.getAsInt());
			l.set(g.slot, g);
			gear.add(g);
		}
		if (c.has("d"))
		{
			l.dart = gear(data, c.get("d").getAsInt());
			gear.add(l.dart);
		}
		if (m == null || stats(m, gear) != c.get("k").getAsInt())
		{
			return false;
		}
		String[] style = c.get("s").getAsString().split("\\|");
		l.style = CombatStyle.forCategory(l.weapon().stats.category()).stream().filter(s -> s.name.equals(style[0])
			&& s.type.name().equalsIgnoreCase(style[1]) && s.stance.name().equals(style[2])).findFirst().get();
		if (m.n.equals("Maggot King") && "Far".equals(m.v) && l.style.type.melee())
		{
			return true; // the calculator allows it, but his wiki page says melee can't reach him before 65% health
		}
		if (c.has("p"))
		{
			for (Spell s : Spell.values())
			{
				l.spell = s.displayName.equals(c.get("p").getAsString()) ? s : l.spell;
			}
		}

		int[] raid = ints(c, "r");
		Target.Raid party = new Target.Raid();
		party.partySize = raid[0];
		party.toaInvocation = raid[1];
		party.toaPathLevel = raid[2];
		party.coxChallengeMode = raid[3] == 1;
		party.partyMaxCombat = raid[4];
		party.partyMaxHp = raid[5];
		party.mining = ints(c, "l")[6];
		Target.Reductions r = new Target.Reductions();
		if (c.has("x"))
		{
			int[] x = ints(c, "x");
			r.dwh = x[0];
			r.elderMaul = x[1];
			r.bgsDamage = x[2];
			r.arclight = x[3];
			r.emberlight = x[4];
			r.ralos = x[5];
			r.accursed = x[6] == 1;
		}
		int hp = c.get("hp").getAsInt();
		// the wiki calculator always counts all of the HP, also in a phase that covers part of it
		m.ph = null;
		m.pp = null;
		Target t = new Target(m, r, party, c.has("ph") ? c.get("ph").getAsString() : null).atHp(hp);

		PlayerSetup p = player(c);
		String what = c.toString();
		JsonArray wiki = c.getAsJsonArray("e");
		DpsCalc.Eval eval = DpsCalc.evaluate(l, p, t, false, true);
		same(what, wiki.get(0), eval.dps);
		same(what, wiki.get(1), eval.accuracy);
		assertEquals(what, wiki.get(2).getAsInt(), eval.maxHit);
		same(what, wiki.get(3), DpsCalc.hitsToKill(l, p, t, eval)[hp] * eval.speed * 0.6);
		assertEquals("quick mode: " + what, eval.dps, DpsCalc.evaluate(l, p, t, false, false).dps, 1e-9);
		if (c.has("es"))
		{
			Loadout with = l.copy();
			with.spell = null;
			if (DpsCalc.SPELL_SPEC_STAVES.contains(l.weapon().name()))
			{
				with.style = CombatStyle.forCategory("Powered Staff").get(0);
			}
			DpsCalc.Eval spec = DpsCalc.evaluate(with, p, t, true, true);
			same("special: " + what, c.getAsJsonArray("es").get(0), spec.expected + DpsCalc.specBurn(l.weapon().name(), spec, t));
			same("special: " + what, c.getAsJsonArray("es").get(1), spec.accuracy);
		}
		return true;
	}

	private static PlayerSetup player(JsonObject c)
	{
		PlayerSetup p = new PlayerSetup();
		int[] levels = ints(c, "l");
		p.attack = levels[0];
		p.strength = levels[1];
		p.ranged = levels[2];
		p.magic = levels[3];
		p.defence = levels[4];
		p.baseMagic = levels[5];
		p.mining = levels[6];
		int[] boosts = ints(c, "b");
		p.meleeAccuracyPct = boosts[0];
		p.meleeStrengthPct = boosts[1];
		p.rangedAccuracyPct = boosts[2];
		p.rangedStrengthPct = boosts[3];
		p.magicAccuracyPct = boosts[4];
		p.magicDamagePrayer = boosts[5];
		String[] flags = c.get("f").getAsString().split("/", -1);
		p.onSlayerTask = flags[0].contains("t");
		p.inWilderness = flags[0].contains("w");
		p.kandarinDiary = flags[0].contains("k");
		p.charge = flags[0].contains("c");
		p.markOfDarkness = flags[0].contains("m");
		p.forinthrySurge = flags[0].contains("a");
		p.sunfireRunes = flags[0].contains("s");
		p.fragmentWind = flags[0].contains("1");
		p.fragmentWater = flags[0].contains("2");
		p.fragmentEarth = flags[0].contains("3");
		p.fragmentFire = flags[0].contains("4");
		p.soulreaperStacks = Integer.parseInt(flags[1]);
		return p;
	}

	private static Gear gear(GameData data, int id)
	{
		Equip e = data.item(id);
		return new Gear(id, e.n, e);
	}

	private static int[] ints(JsonObject c, String key)
	{
		return new Gson().fromJson(c.get(key), int[].class);
	}

	private static void same(String what, JsonElement wiki, double ours)
	{
		assertEquals(what, wiki.getAsDouble(), ours, 1e-6 * Math.max(1, Math.abs(ours)));
	}
}
