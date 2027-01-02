package com.bisfinder;

import com.bisfinder.data.Equip;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

/**
 * Whether the player can wear an item: has the levels, and has done the quests. Use it on the client thread, and for one
 * look through the bank only, as it remembers what it has asked the game.
 */
final class WearNeeds
{
	/** Item params with a (skill, level) pair the item needs, used for items the bundled data has no levels for. */
	private static final int[][] GAME_LEVELS = {{434, 436}, {435, 437}, {191, 613}, {579, 614}, {610, 615}, {611, 616}, {612, 617}};
	/** Any other skill there is for making the item, e.g. 66 Crafting for an air battlestaff. */
	private static final Set<Skill> TO_WEAR = EnumSet.of(Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.HITPOINTS, Skill.RANGED, Skill.MAGIC,
		Skill.PRAYER, Skill.SLAYER, Skill.AGILITY, Skill.HUNTER, Skill.THIEVING);
	static final Map<String, Quest> QUESTS = Arrays.stream(Quest.values()).collect(Collectors.toMap(Quest::getName, q -> q, (a, b) -> a));

	private final Client client;
	private final Map<String, QuestState> asked = new HashMap<>();

	WearNeeds(Client client)
	{
		this.client = client;
	}

	/**
	 * @param e    the item's data
	 * @param item the game's own description of it
	 */
	boolean met(Equip e, ItemComposition item)
	{
		return (e.rq == null ? levels(item) : levels(e.rq)) && quests(e.qs, true) && quests(e.qb, false);
	}

	private boolean levels(Map<String, Integer> needed)
	{
		return needed.entrySet().stream().allMatch(n -> client.getRealSkillLevel(Skill.valueOf(n.getKey().toUpperCase(Locale.ROOT))) >= n.getValue());
	}

	private boolean levels(ItemComposition item)
	{
		Skill[] skills = Skill.values();
		for (int[] pair : GAME_LEVELS)
		{
			int skill = item.getIntValue(pair[0]);
			int level = item.getIntValue(pair[1]);
			if (level > 1 && skill >= 0 && skill < skills.length && TO_WEAR.contains(skills[skill]) && client.getRealSkillLevel(skills[skill]) < level)
			{
				return false;
			}
		}
		return true;
	}

	private boolean quests(String[] names, boolean finished)
	{
		if (names == null)
		{
			return true;
		}
		for (String name : names)
		{
			// a quest this version of RuneLite doesn't know yet doesn't keep gear out
			QuestState state = asked.computeIfAbsent(name, n -> QUESTS.containsKey(n) ? QUESTS.get(n).getState(client) : QuestState.FINISHED);
			if (finished ? state != QuestState.FINISHED : state == QuestState.NOT_STARTED)
			{
				return false;
			}
		}
		return true;
	}
}
