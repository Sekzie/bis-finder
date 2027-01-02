package com.bisfinder.calc;

import java.util.LinkedHashMap;
import java.util.Map;

/** What a piece of food heals, for the time that eating costs. From the table on the OSRS Wiki's Food page. */
public final class Food
{
	/** Most food delays your next attack by 3 ticks (OSRS Wiki). */
	static final double SECONDS = 1.8;
	/** Assumed when no food is seen in the bank or inventory. */
	public static final Food SHARK = new Food("Shark", 20);

	/** Eaten in one bite, heals at once and has the usual delay: no brews, pies or combo food. */
	private static final Map<String, Integer> HEALS = new LinkedHashMap<>();

	static
	{
		String[] names = {"Marlin", "Manta ray", "Dark crab", "Tuna potato", "Bluefin", "Sea turtle", "Shark", "Curry", "Yellowfin", "Rainbow crab meat",
			"Haddock", "Giant krill", "Jumbo squid", "Monkfish", "Potato with cheese", "Ixcoztic white", "Swordtip squid", "Swordfish", "Blue crab meat",
			"Bass", "Lobster", "Tuna", "Salmon", "Pike", "Red crab meat", "Trout"};
		int[] heals = {24, 22, 22, 22, 22, 21, 20, 19, 19, 19, 18, 17, 17, 16, 16, 16, 15, 14, 14, 13, 12, 10, 9, 8, 8, 7};
		for (int i = 0; i < names.length; i++)
		{
			HEALS.put(names[i], heals[i]);
		}
	}

	public final String name;
	public final int heals;

	private Food(String name, int heals)
	{
		this.name = name;
		this.heals = heals;
	}

	/** The food with this item name, or null when it isn't one that's counted. */
	public static Food named(String item)
	{
		Integer heals = HEALS.get(item);
		return heals == null ? null : new Food(item, heals);
	}

	/** Seconds of attacking that eating back one point of damage costs. */
	double secondsPerDamage()
	{
		return SECONDS / heals;
	}
}
