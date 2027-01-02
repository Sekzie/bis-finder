package com.bisfinder;

import com.bisfinder.data.Equip;
import com.bisfinder.data.GameData;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;

/** A made-up account to test with: levels, prayer unlocks and a bank, read from a text file in resources/com/bisfinder/accounts. */
final class TestAccount
{
	private static final Map<String, Integer> HEARTS = Map.of("Imbued heart", ItemID.IMBUED_HEART, "Saturated heart", ItemID.SATURATED_HEART);
	/** What can be unlocked, and the varbit and value that say so. */
	private static final Map<String, int[]> UNLOCKS = Map.of(
		"knight waves", new int[]{VarbitID.KR_KNIGHTWAVES_STATE, 8},
		"zeal", new int[]{VarbitID.PRAYER_ZEAL_UNLOCKED, 1},
		"rigour", new int[]{VarbitID.PRAYER_RIGOUR_UNLOCKED, 1},
		"deadeye", new int[]{VarbitID.PRAYER_DEADEYE_UNLOCKED, 1},
		"augury", new int[]{VarbitID.PRAYER_AUGURY_UNLOCKED, 1},
		"mystic vigour", new int[]{VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED, 1},
		"kandarin hard diary", new int[]{VarbitID.KANDARIN_DIARY_HARD_COMPLETE, 1});
	private static final Map<String, Quest> QUESTS = Map.of("ancient magicks", Quest.DESERT_TREASURE_I, "arceuus spells", Quest.A_KINGDOM_DIVIDED);

	private static final Set<String> NOT_NORMAL = Set.of("Broken", "Locked", "0");
	private static final Set<String> NORMAL = Set.of("Normal", "Regular", "New", "Undamaged");
	private static final int MAX_ITEM_ID = 40000;

	final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
	/** Every unlock's varbit, 0 for the ones this account doesn't have. */
	final Map<Integer, Integer> varbits = new HashMap<>();
	/** Ids of the quests this account has done. */
	final Set<Integer> quests = new HashSet<>();
	final Set<Integer> items = new LinkedHashSet<>();

	static TestAccount read(String file, GameData data)
	{
		TestAccount a = new TestAccount();
		UNLOCKS.values().forEach(u -> a.varbits.put(u[0], 0));
		try (InputStream in = TestAccount.class.getResourceAsStream("accounts/" + file);
			BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)))
		{
			for (String line = lines.readLine(); line != null; line = lines.readLine())
			{
				if (!line.trim().isEmpty() && !line.startsWith("#"))
				{
					a.add(line.trim(), data);
				}
			}
		}
		catch (IOException e)
		{
			throw new IllegalStateException("Can't read " + file, e);
		}
		return a;
	}

	private void add(String line, GameData data)
	{
		int colon = line.indexOf(':');
		String kind = colon < 0 ? "" : line.substring(0, colon);
		for (String part : line.substring(colon + 1).split(","))
		{
			String s = part.trim();
			if (s.isEmpty())
			{
				continue;
			}
			if (kind.equals("levels"))
			{
				String[] skill = s.split(" ");
				levels.put(Skill.valueOf(skill[0].toUpperCase()), Integer.parseInt(skill[1]));
			}
			else if (kind.equals("quests"))
			{
				Arrays.stream(Quest.values()).filter(q -> s.equals("all") || q.getName().equals(s)).forEach(q -> quests.add(q.getId()));
				if (!s.equals("all") && !WearNeeds.QUESTS.containsKey(s))
				{
					throw new IllegalArgumentException("Unknown quest: " + s);
				}
			}
			else if (kind.equals("unlocked"))
			{
				if (QUESTS.containsKey(s))
				{
					quests.add(QUESTS.get(s).getId());
					continue;
				}
				int[] u = UNLOCKS.get(s);
				if (u == null)
				{
					throw new IllegalArgumentException("Unknown unlock: " + s + ", use one of " + UNLOCKS.keySet());
				}
				varbits.put(u[0], u[1]);
			}
			else if (HEARTS.containsKey(s))
			{
				items.add(HEARTS.get(s));
			}
			else
			{
				Equip e = data.byName(s);
				if (e == null)
				{
					throw new IllegalArgumentException("Unknown item: " + s);
				}
				items.add(good(e, data).id);
			}
		}
	}

	/** The item as you'd normally own it: the name alone can also mean its broken, used up or locked version. */
	private static Equip good(Equip e, GameData data)
	{
		if (!NOT_NORMAL.contains(e.v))
		{
			return e;
		}
		for (int id = 1; id < MAX_ITEM_ID; id++)
		{
			Equip other = data.item(id);
			if (other != null && other.id == id && other.n.equals(e.n) && NORMAL.contains(other.v))
			{
				return other;
			}
		}
		return e;
	}

	int level(Skill skill)
	{
		return levels.getOrDefault(skill, 1);
	}

	/** The game's combat level formula. */
	int combatLevel()
	{
		double base = (level(Skill.DEFENCE) + level(Skill.HITPOINTS) + level(Skill.PRAYER) / 2) / 4.0;
		double best = Arrays.stream(new double[]{level(Skill.ATTACK) + level(Skill.STRENGTH), Math.floor(level(Skill.RANGED) * 1.5),
			Math.floor(level(Skill.MAGIC) * 1.5)}).max().getAsDouble();
		return (int) (base + best * 0.325);
	}
}
