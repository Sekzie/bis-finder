package com.bisfinder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import com.google.gson.Gson;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import org.junit.Test;

/** What you need to wear an item, from the OSRS Wiki's item pages. */
public class WearNeedsTest
{
	private static final GameData DATA = new GameData(new Gson());

	/** RuneLite has to know every quest and skill the data names, or the check would be skipped. */
	@Test
	public void namesExist()
	{
		int levels = 0;
		for (int id = 0; id < 40000; id++)
		{
			Equip e = DATA.item(id);
			if (e == null)
			{
				continue;
			}
			for (String[] quests : new String[][]{e.qs, e.qb})
			{
				Arrays.stream(quests == null ? new String[0] : quests).forEach(q -> assertTrue(e.n + ": " + q, WearNeeds.QUESTS.containsKey(q)));
			}
			if (e.rq != null)
			{
				levels++;
				e.rq.forEach((skill, level) -> assertTrue(e.n + ": " + skill + " " + level, Skill.valueOf(skill.toUpperCase()) != null && level > 1 && level <= 99));
			}
		}
		assertTrue("only " + levels + " items have levels", levels > 2000);
	}

	@Test
	public void matchesTheWiki()
	{
		for (String[] x : new String[][]{{"Abyssal whip", "{Attack=70}"}, {"Sarachnis cudgel", "{Attack=65}"}, {"Rune platebody", "{Defence=40} Dragon Slayer I"},
			{"Saradomin d'hide body", "{Defence=40, Ranged=70}"}, {"Green d'hide body", "{Defence=40, Ranged=40} Dragon Slayer I"}, {"Black d'hide body", "{Defence=40, Ranged=70}"},
			{"Dagon'hai robe top", "{Defence=40, Magic=70}"}, {"Ancient sceptre", "{Attack=50, Magic=70, Strength=60} Secrets of the North"},
			{"Broad bolts", "{Ranged=61, Slayer=55}"}, {"Air battlestaff", "{Attack=30, Magic=30}"}, {"Granite maul", "{Attack=50, Strength=50}"},
			{"Dragon scimitar", "{Attack=60} Monkey Madness I"}, {"Dragonfire shield", "{Defence=75} started Dragon Slayer I"}, {"Barrows gloves", "{}"},
			{"Elite void top", "{Attack=42, Defence=42, Hitpoints=42, Magic=42, Prayer=22, Ranged=42, Strength=42}"}, {"Slayer helmet", "{Defence=10}"},
			{"Zamorakian hasta", "{Attack=70} started Barbarian Training"}, {"Bow of Faerdhinen (c)", "{Agility=70, Ranged=80}"}, {"Dragon halberd", "{Attack=60, Strength=30} Regicide"},
			{"Rune halberd", "{Attack=40, Strength=20}"}, {"Initiate hauberk", "{Defence=20, Prayer=10} Recruitment Drive"}, {"Crystal helm (Ithell)", "{Agility=50, Defence=70}"},
			{"Adamant warhammer", "{Strength=30}"}, {"Helm of Neitiznot", "{Defence=55} The Fremennik Isles"}, {"Amulet of fury", "null"}})
		{
			Equip e = DATA.byName(x[0]);
			String needs = String.valueOf(e.rq == null ? null : new java.util.TreeMap<>(e.rq)) + (e.qs == null ? "" : " " + String.join(", ", e.qs))
				+ (e.qb == null ? "" : " started " + String.join(", ", e.qb));
			assertEquals(x[0], x[1], needs);
		}
	}

	private static Client player(Map<Skill, Integer> levels, Quest... done)
	{
		TestAccount a = new TestAccount();
		a.levels.putAll(levels);
		Arrays.stream(done).forEach(q -> a.quests.add(q.getId()));
		return TestAccountPlugin.pretend(null, a);
	}

	private static ItemComposition game(int... params)
	{
		Map<Integer, Integer> values = new HashMap<>();
		for (int i = 0; i < params.length; i += 2)
		{
			values.put(params[i], params[i + 1]);
		}
		return (ItemComposition) Proxy.newProxyInstance(WearNeedsTest.class.getClassLoader(), new Class<?>[]{ItemComposition.class}, (proxy, method, args) ->
			method.getName().equals("getIntValue") ? values.getOrDefault(args[0], 0) : null);
	}

	@Test
	public void levelsAndQuestsBothCount()
	{
		Map<Skill, Integer> levels = new HashMap<>(Map.of(Skill.ATTACK, 60, Skill.DEFENCE, 60, Skill.MAGIC, 50, Skill.RANGED, 61, Skill.SLAYER, 54));
		Equip platebody = DATA.byName("Rune platebody");
		Equip scimitar = DATA.byName("Dragon scimitar");
		WearNeeds none = new WearNeeds(player(levels));
		WearNeeds dragonSlayer = new WearNeeds(player(levels, Quest.DRAGON_SLAYER_I));
		assertFalse(none.met(platebody, game()));
		assertTrue(dragonSlayer.met(platebody, game()));
		assertFalse(dragonSlayer.met(scimitar, game()));
		assertFalse("61 Ranged isn't enough for broad bolts", none.met(DATA.byName("Broad bolts"), game()));
		assertFalse("god d'hide needs 70 Ranged, which the game's file leaves out", none.met(DATA.byName("Saradomin d'hide body"), game()));
		assertFalse("only 54 Slayer", new WearNeeds(player(levels)).met(DATA.byName("Slayer's staff"), game()));
		assertTrue("made with 66 Crafting, worn with 30 Attack and Magic", none.met(DATA.byName("Air battlestaff"), game(434, 12, 436, 66)));
		// not in the data yet: the game's own numbers, but only for skills that keep you from wearing it
		Equip unknown = new Equip();
		assertTrue(none.met(unknown, game()));
		assertFalse(none.met(unknown, game(434, 0, 436, 75)));
		assertFalse("the second skill", none.met(unknown, game(434, 4, 435, 1, 436, 60, 437, 70)));
		assertTrue(none.met(unknown, game(434, 12, 436, 66)));
	}
}
