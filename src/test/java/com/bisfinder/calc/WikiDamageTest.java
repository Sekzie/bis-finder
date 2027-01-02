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
 * Damage taken in random gear, checked against the code of the OSRS Wiki's DPS calculator (January 2027): your defence roll and
 * the damage a second of one of the monster's attacks, without a protection prayer. Setups with an item or monster the game has
 * changed since are left out.
 */
public class WikiDamageTest
{
	@Test
	public void agreesWithTheWikiCalculator()
	{
		GameData data = new GameData(new Gson());
		JsonArray setups = new Gson().fromJson(new InputStreamReader(getClass().getResourceAsStream("/com/bisfinder/wiki_damage.json"),
			StandardCharsets.UTF_8), JsonArray.class);
		int checked = 0;
		for (JsonElement e : setups)
		{
			checked += check(data, e.getAsJsonObject()) ? 1 : 0;
		}
		System.out.println("WIKI DAMAGE: " + checked + " of " + setups.size() + " setups checked");
		assertTrue("too few setups left that the game hasn't changed: make new ones", checked > 200);
	}

	/** Returns false when the game has changed something in this setup, so its numbers no longer apply. */
	private static boolean check(GameData data, JsonObject c)
	{
		Monster m = data.getMonsters().stream().filter(x -> x.id == c.get("m").getAsInt() && x.n.equals(c.get("n").getAsString())
			&& c.get("v").getAsString().equals(x.v == null ? "" : x.v)).findFirst().orElse(null);
		if (m == null || m.ob == null)
		{
			return false;
		}
		Loadout l = new Loadout();
		int sum = m.atk + 3 * m.rng + 5 * m.mag + 7 * (m.ob[0] + m.ob[1] + m.ob[2]) + 11 * m.spd;
		for (JsonElement id : c.getAsJsonArray("g"))
		{
			Equip e = data.item(id.getAsInt());
			Gear g = new Gear(e.id, e.n, e);
			l.set(g.slot, g);
			for (int i = 0; i < 5; i++)
			{
				sum += (i + 2) * e.defence(i);
			}
		}
		if (sum != c.get("k").getAsInt())
		{
			return false;
		}
		String[] style = c.get("s").getAsString().split("\\|");
		l.style = CombatStyle.forCategory(l.weapon().stats.category()).stream().filter(s -> s.name.equals(style[0])
			&& s.type.name().equalsIgnoreCase(style[1]) && s.stance.name().equals(style[2])).findFirst().get();
		PlayerSetup p = new PlayerSetup();
		p.defence = c.getAsJsonArray("l").get(0).getAsInt();
		p.magic = c.getAsJsonArray("l").get(1).getAsInt();
		pray(p, c.get("p").getAsInt());
		Monster.Attack a = new Monster.Attack();
		a.d = c.getAsJsonArray("a").get(0).getAsString();
		a.r = c.getAsJsonArray("a").get(1).getAsString();
		a.p = a.r;
		a.m = c.getAsJsonArray("a").get(2).getAsInt();
		List<String> notes = new ArrayList<>();
		String what = c.toString();
		assertEquals(what, c.getAsJsonArray("e").get(1).getAsLong(), DefenceCalc.defenceRoll(l, p, a));
		double wiki = c.getAsJsonArray("e").get(0).getAsDouble();
		assertEquals(what, wiki, DefenceCalc.attackDps(l, l.names(), p, m, new Target(m, null), a, false, 1, notes), 1e-6 * Math.max(1, wiki));
		return true;
	}

	/** The calculator's numbers for the prayers that raise Defence (or Magic defence). */
	private static void pray(PlayerSetup p, int prayer)
	{
		switch (prayer)
		{
			case 12: // Chivalry
				p.meleeDefencePct = 120;
				break;
			case 13: // Piety
			case 21: // Zeal
				p.meleeDefencePct = 125;
				break;
			case 19: // Deadeye
				p.rangedDefencePct = 105;
				break;
			case 14: // Rigour
				p.rangedDefencePct = 125;
				break;
			case 11: // Mystic Might
				p.magicMagicDefencePct = 115;
				break;
			case 20: // Mystic Vigour
				p.magicDefencePct = 105;
				p.magicMagicDefencePct = 118;
				break;
			case 15: // Augury
				p.magicDefencePct = 125;
				p.magicMagicDefencePct = 125;
				break;
			default:
				break;
		}
	}
}
