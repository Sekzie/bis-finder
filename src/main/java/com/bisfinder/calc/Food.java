package com.bisfinder.calc;

import java.util.HashMap;
import java.util.Map;

/** What a piece of food heals and how long it keeps you from attacking. From the tables on the OSRS Wiki's Food page. */
public final class Food
{
	private static final double SECONDS_PER_TICK = 0.6;
	/** Ticks that food delays your next attack by: most of it, and the fast food that can be eaten along with other food. */
	private static final int USUAL_DELAY = 3;
	private static final int FAST_DELAY = 2;
	/** Assumed when no food is seen in the bank or inventory. */
	public static final Food SHARK = new Food("Shark", 20, USUAL_DELAY);
	private static final String ANGLERFISH = "Anglerfish";

	/**
	 * Food eaten in one go: no brews, drinks that lower your stats, or pies and pizzas (11 a bite at most). Hunter meat heals in
	 * two parts, both counted.
	 */
	private static final Map<String, Food> ALL = new HashMap<>();

	static
	{
		Object[][] heals = {{24, "Marlin"}, {22, "Manta ray", "Tuna potato", "Dark crab", "Bluefin"}, {21, "Sea turtle"}, {20, "Shark", "Mushroom potato"},
			{19, "Curry", "Ugthanki kebab", "Yellowfin", "Rainbow crab meat"}, {18, "Haddock"}, {17, "Giant krill", "Jumbo squid"},
			{16, "Monkfish", "Potato with cheese", "Egg potato"}, {15, "Swordtip squid", "Cooked jubbly"},
			{14, "Swordfish", "Blue crab meat", "Chilli potato", "Potato with butter"}, {13, "Bass", "Tuna and corn"}, {12, "Lobster"},
			{11, "Rainbow fish", "Lava eel", "Stew", "Cooked chompy"}, {10, "Tuna"}, {9, "Salmon"}, {8, "Pike", "Red crab meat"}, {7, "Trout", "Cod"},
			{26, "Cooked moonlight antelope"}, {23, "Cooked dashing kebbit"}, {21, "Cooked sunlight antelope"}, {19, "Cooked pyre fox"},
			{17, "Cooked kyatt"}, {14, "Cooked graahk"}, {12, "Cooked barb-tailed kebbit"}, {11, "Cooked larupia"}, {8, "Cooked wild kebbit"}};
		for (Object[] row : heals)
		{
			for (int i = 1; i < row.length; i++)
			{
				ALL.put((String) row[i], new Food((String) row[i], (Integer) row[0], USUAL_DELAY));
			}
		}
		ALL.put("Halibut", new Food("Halibut", 20, FAST_DELAY));
		ALL.put("Cooked karambwan", new Food("Cooked karambwan", 18, FAST_DELAY));
	}

	public final String name;
	public final int heals;
	/** Ticks it delays your next attack by. */
	private final int delay;

	private Food(String name, int heals, int delay)
	{
		this.name = name;
		this.heals = heals;
		this.delay = delay;
	}

	/**
	 * The food with this item name, or null when it isn't one that's counted.
	 * @param hitpoints your Hitpoints level, which decides what an anglerfish heals
	 */
	public static Food named(String item, int hitpoints)
	{
		return ANGLERFISH.equals(item)
			? new Food(item, hitpoints / 10 + 2 * (hitpoints / 25) + 5 * (hitpoints / 93) + 2, USUAL_DELAY) : ALL.get(item);
	}

	/** Seconds of attacking that eating one costs. */
	public double seconds()
	{
		return delay * SECONDS_PER_TICK;
	}

	/** Seconds of attacking that eating back one point of damage costs. */
	double secondsPerDamage()
	{
		return seconds() / heals;
	}

	/** Whether eating this costs fewer attacks than {@code other} for the same health. */
	public boolean fasterThan(Food other)
	{
		return secondsPerDamage() < other.secondsPerDamage() - 1e-12;
	}
}
